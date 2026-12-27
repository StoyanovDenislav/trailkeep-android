package org.owntracks.android.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import okhttp3.Request
import org.owntracks.android.model.Parser
import org.owntracks.android.net.http.HttpMessageProcessorEndpoint
import org.owntracks.android.preferences.Preferences
import org.owntracks.android.preferences.types.ConnectionMode
import timber.log.Timber

/**
 * Friends' SOS within seconds while the phone sleeps, without Google: one quiet streaming connection
 * to the Trailkeep server's GET /api/sos/stream (Server-Sent Events), the way ntfy's "instant
 * delivery" works. The server sends an event (a JSON array shaped like the /pub answer) on connect
 * and whenever someone in our circle starts or ends an SOS or an admin tests SOS on this phone, plus
 * a keepalive comment every 4 minutes. Events go through the HTTP endpoint's own incoming path, so
 * contacts, the map and [FriendSosNotifier] handle them exactly like a /pub answer.
 *
 * Nothing polls: the radio wakes the CPU when data arrives. An inexact-at-worst alarm about every
 * 15 minutes checks the stream heard something lately and reconnects if not. HTTP mode only; a server
 * without the endpoint (a stock OwnTracks recorder) answers 4xx and is retried about once an hour.
 */
@Singleton
class SosStream
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val preferences: Preferences,
    private val messageProcessor: MessageProcessor,
    private val parser: Parser,
) : Preferences.OnPreferenceChangeListener {
  private val lock = Object()
  private var started = false
  private var worker: Thread? = null // the running connection loop; replaced or nulled to stop it
  @Volatile private var call: Call? = null
  @Volatile private var connected = false
  @Volatile private var lastDataAt = 0L
  private var failures = 0
  private var heldUntil = 0L // after a 4xx: no retry before this (elapsedRealtime)
  private var skipDelay = false
  private var currentNetwork: Network? = null

  private val alarmManager by lazy { context.getSystemService(AlarmManager::class.java) }
  private val connectivityManager by lazy {
    context.getSystemService(ConnectivityManager::class.java)
  }
  private val wakeLock by lazy {
    context
        .getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "trailkeep:sosstream")
        .apply { setReferenceCounted(false) }
  }
  private val watchdogIntent by lazy {
    PendingIntent.getBroadcast(
        context,
        0,
        Intent(ACTION_WATCHDOG).setPackage(context.packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
  }
  private val watchdogReceiver =
      object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onWatchdog()
      }
  private val networkCallback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          synchronized(lock) {
            if (network != currentNetwork) {
              currentNetwork = network
              reconnectNow("network changed")
            }
          }
        }

        override fun onLost(network: Network) {
          synchronized(lock) { if (network == currentNetwork) currentNetwork = null }
        }
      }

  fun start() {
    synchronized(lock) {
      if (started) return
      started = true
      preferences.registerOnPreferenceChangedListener(this)
      activate()
    }
  }

  fun stop() {
    synchronized(lock) {
      if (!started) return
      started = false
      preferences.unregisterOnPreferenceChangedListener(this)
      deactivate()
    }
  }

  override fun onPreferenceChanged(properties: Set<String>) {
    if (properties.none { it in RESTART_ON }) return
    synchronized(lock) {
      Timber.i("SOS stream: connection settings changed, restarting")
      heldUntil = 0
      deactivate()
      if (started) activate()
    }
  }

  private fun activate() {
    if (preferences.mode != ConnectionMode.HTTP) {
      Timber.i("SOS stream: off, not in HTTP mode")
      return
    }
    if (worker != null) return
    Timber.i("SOS stream: starting")
    failures = 0
    ContextCompat.registerReceiver(
        context,
        watchdogReceiver,
        IntentFilter(ACTION_WATCHDOG),
        ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    currentNetwork = connectivityManager.activeNetwork
    try {
      connectivityManager.registerDefaultNetworkCallback(networkCallback)
    } catch (e: RuntimeException) {
      Timber.w(e, "SOS stream: no network callback, relying on the watchdog")
    }
    scheduleWatchdog()
    worker = thread(name = "sos-stream", isDaemon = true) { loop(Thread.currentThread()) }
  }

  private fun deactivate() {
    worker ?: return
    Timber.i("SOS stream: stopping")
    worker = null
    context.unregisterReceiver(watchdogReceiver)
    try {
      connectivityManager.unregisterNetworkCallback(networkCallback)
    } catch (_: RuntimeException) {}
    alarmManager.cancel(watchdogIntent)
    lock.notifyAll()
    call?.cancel()
    if (wakeLock.isHeld) wakeLock.release()
  }

  /** Under [lock]: drop the current connection (or wait) and connect again now. */
  private fun reconnectNow(why: String) {
    if (worker == null) return
    Timber.i("SOS stream: reconnecting now ($why)")
    wakeLock.acquire(CONNECT_WAKE_MS) // released once the connection is up or has failed
    failures = 0
    skipDelay = true
    lock.notifyAll()
    call?.cancel()
  }

  private fun onWatchdog() {
    synchronized(lock) {
      if (worker == null) return
      scheduleWatchdog()
      val now = SystemClock.elapsedRealtime()
      when {
        now < heldUntil ->
            Timber.d("SOS stream: watchdog, server has no stream; next try in ${(heldUntil - now) / 60_000} min")
        isSosStreamStale(connected, lastDataAt, now) ->
            reconnectNow("watchdog: nothing heard for ${(now - lastDataAt) / 1000} s")
        else -> Timber.d("SOS stream: watchdog, healthy")
      }
    }
  }

  private fun scheduleWatchdog() {
    val at = SystemClock.elapsedRealtime() + WATCHDOG_MS
    try {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, watchdogIntent)
      } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, watchdogIntent)
      }
    } catch (e: Exception) {
      Timber.e(e, "SOS stream: could not schedule the watchdog")
    }
  }

  private enum class Outcome {
    HEARD_FROM_SERVER, // got at least the initial event: backoff starts over
    FAILED,
    NO_STREAM, // 4xx: not a Trailkeep server, or not signed in
  }

  // Timed waits don't advance while the CPU sleeps; the watchdog alarm wakes the loop if needed.
  private fun loop(me: Thread) {
    while (true) {
      synchronized(lock) {
        while (worker === me && SystemClock.elapsedRealtime() < heldUntil) {
          lock.wait(heldUntil - SystemClock.elapsedRealtime())
        }
        if (worker !== me) return
      }
      val outcome = connectOnce(me)
      synchronized(lock) {
        if (worker !== me) return
        when (outcome) {
          Outcome.NO_STREAM -> heldUntil = SystemClock.elapsedRealtime() + NO_STREAM_RETRY_MS
          Outcome.HEARD_FROM_SERVER -> failures = 0
          Outcome.FAILED -> {}
        }
        if (skipDelay || outcome == Outcome.NO_STREAM) {
          skipDelay = false
        } else {
          val delay = sosBackoffMs(failures++)
          Timber.i("SOS stream: reconnecting in ${delay / 1000} s")
          lock.wait(delay)
          skipDelay = false
        }
      }
    }
  }

  /** Tells the server this phone received the admin's test SOS [id]. Best-effort, in the background. */
  fun confirmTest(id: Long) {
    val client = messageProcessor.httpEndpoint?.httpClientAndConfiguration?.client ?: return
    val base = preferences.url.toHttpUrlOrNull() ?: return
    val url = base.resolve("api/sos/test-ack") ?: return
    val username = base.username.ifEmpty { preferences.username }
    val password = base.password.ifEmpty { preferences.password }
    val body = "{\"id\":$id,\"device\":" + JSONObject.quote(preferences.deviceId) + "}"
    val request =
        Request.Builder()
            .url(url.newBuilder().username("").password("").build())
            .header(HttpMessageProcessorEndpoint.HEADER_USERAGENT, HttpMessageProcessorEndpoint.USERAGENT)
            .apply {
              if (username.isNotEmpty() && password.isNotEmpty())
                  header(HttpMessageProcessorEndpoint.HEADER_AUTHORIZATION, Credentials.basic(username, password))
            }
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
    client
        .newCall(request)
        .enqueue(
            object : Callback {
              override fun onFailure(call: Call, e: IOException) {
                Timber.w("Test SOS receipt not sent: ${e.message}")
              }

              override fun onResponse(call: Call, response: Response) {
                response.use { Timber.i("Test SOS receipt: HTTP ${it.code}") }
              }
            },
        )
  }

  private fun connectOnce(me: Thread): Outcome {
    // the endpoint's client carries the TLS setup (CA, client certificate); it's created asynchronously
    val endpoint = messageProcessor.httpEndpoint
    val client = endpoint?.httpClientAndConfiguration?.client
    if (endpoint == null || client == null) {
      Timber.d("SOS stream: HTTP endpoint not ready yet")
      releaseConnectWakeLock()
      return Outcome.FAILED
    }
    // credentials from live preferences, so a just-changed password is used straight away
    val base = preferences.url.toHttpUrlOrNull()
    val url = base?.resolve("api/sos/stream") // relative: keeps a path prefix (https://host/tk/pub)
    if (base == null || url == null) {
      releaseConnectWakeLock()
      return Outcome.NO_STREAM
    }
    val username = base.username.ifEmpty { preferences.username }
    val password = base.password.ifEmpty { preferences.password }
    val request =
        Request.Builder()
            .url(url.newBuilder().username("").password("").build())
            .header(HttpMessageProcessorEndpoint.HEADER_USERAGENT, HttpMessageProcessorEndpoint.USERAGENT)
            .header("Accept", "text/event-stream")
            .apply {
              if (username.isNotEmpty() && password.isNotEmpty())
                  header(HttpMessageProcessorEndpoint.HEADER_AUTHORIZATION, Credentials.basic(username, password))
            }
            .build()
    val c =
        client.newBuilder().readTimeout(STALE_AFTER_MS, TimeUnit.MILLISECONDS).build().newCall(request)
    synchronized(lock) {
      if (worker !== me) return Outcome.FAILED
      call = c
    }
    var heard = false
    try {
      c.execute().use { response ->
        if (!response.isSuccessful) {
          val code = response.code
          return if (code in 400..499 && code != 429) {
            Timber.i("SOS stream: server answered $code, no stream there; trying again in an hour")
            Outcome.NO_STREAM
          } else {
            Timber.w("SOS stream: server answered $code")
            Outcome.FAILED
          }
        }
        connected = true
        lastDataAt = SystemClock.elapsedRealtime()
        Timber.i("SOS stream: connected to ${url.host}")
        releaseConnectWakeLock()
        val source = response.body.source()
        val sse = SseLineParser()
        while (true) {
          val line = source.readUtf8Line() ?: break
          lastDataAt = SystemClock.elapsedRealtime()
          val data = sse.feed(line) ?: continue
          wakeLock.acquire(EVENT_WAKE_MS) // times out: processing continues on other threads
          heard = true
          deliver(endpoint, data)
        }
        Timber.i("SOS stream: closed by the server")
      }
    } catch (e: IOException) {
      Timber.i("SOS stream: disconnected (${e.javaClass.simpleName}: ${e.message})")
    } finally {
      synchronized(lock) {
        if (call === c) { // a newer connection may already have replaced this one
          call = null
          connected = false
        }
      }
      releaseConnectWakeLock()
    }
    return if (heard) Outcome.HEARD_FROM_SERVER else Outcome.FAILED
  }

  private fun deliver(endpoint: HttpMessageProcessorEndpoint, data: String) {
    try {
      val messages = parser.fromJson(ByteArrayInputStream(data.toByteArray()))
      Timber.i("SOS stream: event with ${messages.size} messages")
      messages.forEach(endpoint::onMessageReceived) // the same path as a /pub answer
    } catch (e: Exception) {
      Timber.w(e, "SOS stream: could not read an event")
    }
  }

  private fun releaseConnectWakeLock() {
    if (wakeLock.isHeld) wakeLock.release()
  }

  companion object {
    private const val ACTION_WATCHDOG = "org.owntracks.android.SOS_STREAM_WATCHDOG"
    private const val WATCHDOG_MS = 15 * 60_000L
    internal const val STALE_AFTER_MS = 9 * 60_000L // two missed 4-minute keepalives, plus slack
    private const val NO_STREAM_RETRY_MS = 60 * 60_000L
    private const val CONNECT_WAKE_MS = 30_000L
    private const val EVENT_WAKE_MS = 10_000L
    private val RESTART_ON =
        Preferences.PREFERENCES_THAT_WIPE_QUEUE_AND_CONTACTS + Preferences::password.name
  }
}

/** Reconnect delay after [failures] failed attempts in a row: 5 s, doubling, at most 5 minutes. */
internal fun sosBackoffMs(failures: Int): Long = (5_000L shl failures.coerceIn(0, 6)).coerceAtMost(300_000L)

/** The stream is dead if it's not connected, or if not even a keepalive arrived lately. */
internal fun isSosStreamStale(connected: Boolean, lastDataAt: Long, now: Long): Boolean =
    !connected || now - lastDataAt > SosStream.STALE_AFTER_MS

/** Server-Sent Events, line by line: [feed] returns an event's data once its blank line arrives. */
internal class SseLineParser {
  private val data = StringBuilder()
  private var hasData = false

  fun feed(line: String): String? {
    if (line.isEmpty()) {
      if (!hasData) return null
      return data.toString().also {
        data.clear()
        hasData = false
      }
    }
    if (line.startsWith(":")) return null // comment: the keepalive
    val field = line.substringBefore(':')
    if (field == "data") {
      if (hasData) data.append('\n')
      data.append(line.substringAfter(':', "").removePrefix(" "))
      hasData = true
    }
    return null // event, id and retry don't matter here
  }
}
