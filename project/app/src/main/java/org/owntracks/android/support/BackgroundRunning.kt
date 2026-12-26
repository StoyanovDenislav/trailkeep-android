package org.owntracks.android.support

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import org.owntracks.android.BaseApp.Companion.NOTIFICATION_CHANNEL_EVENTS
import org.owntracks.android.R
import org.owntracks.android.ui.status.BatteryOptimizingIntents

/**
 * Whether Android lets the app run in the background, and the phone makers' own app killers on top
 * of that. Only standard, user-visible switches: no tricks to stay awake.
 */
object BackgroundRunning {
  private const val NOTIFICATION_TAG = "background_running"
  // Once per process while it stays off: swiping the warning away isn't answered with a new one.
  @Volatile private var warned = false

  /** Exempt from Android's battery optimisation (Settings: "Unrestricted"). */
  fun isUnrestricted(context: Context): Boolean =
      context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(
          context.packageName,
      )

  /** Phone makers that stop background apps beyond Android's own rules (dontkillmyapp.com). */
  enum class OemLimits(@StringRes val steps: Int) {
    XIAOMI(R.string.backgroundRunningStepsXiaomi),
    SAMSUNG(R.string.backgroundRunningStepsSamsung),
    OTHER(R.string.backgroundRunningStepsOther),
  }

  /** null on phones without extra limits (Pixel, GrapheneOS, other plain Android). */
  fun oemLimits(manufacturer: String? = Build.MANUFACTURER): OemLimits? =
      when (manufacturer?.lowercase()) { // null in unit tests
        "xiaomi",
        "redmi",
        "poco" -> OemLimits.XIAOMI
        "samsung" -> OemLimits.SAMSUNG
        "huawei",
        "honor",
        "oppo",
        "realme",
        "oneplus",
        "vivo",
        "meizu",
        "asus",
        "nokia",
        "hmd global",
        "lenovo",
        "tecno",
        "infinix",
        "sony" -> OemLimits.OTHER
        else -> null
      }

  /**
   * Opens the maker's autostart page where one is known, else the app's own settings page (battery
   * and autostart are there on most phones). False if nothing could be opened.
   */
  fun openOemSettings(context: Context): Boolean {
    val known =
        listOf(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ),
            ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            ),
            ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            ),
            ComponentName(
                "com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            ),
        )
    val appDetails =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri(),
        )
    val candidates =
        known
            .filter { it.packageName.startsWith(prefixFor(Build.MANUFACTURER)) }
            .map { Intent().setComponent(it) } + appDetails
    return candidates.any { context.tryStart(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
  }

  private fun prefixFor(manufacturer: String) =
      when (manufacturer.lowercase()) {
        "xiaomi",
        "redmi",
        "poco" -> "com.miui"
        "huawei",
        "honor" -> "com.huawei"
        "oppo",
        "realme",
        "oneplus" -> "com.coloros"
        "vivo" -> "com.vivo"
        else -> "-" // no known page: straight to the app's settings
      }

  private fun Context.tryStart(intent: Intent): Boolean =
      try {
        startActivity(intent)
        true
      } catch (_: ActivityNotFoundException) {
        false
      } catch (_: SecurityException) { // some makers don't export the page
        false
      }

  /**
   * Shows "Background running was turned off" while the exemption is missing, and removes it once
   * it's back. Called when the service starts (after a reboot or OS update) and on every ping.
   */
  @SuppressLint("MissingPermission") // checked below
  fun checkAndNotify(context: Context, setupCompleted: Boolean) {
    val manager = NotificationManagerCompat.from(context)
    if (!setupCompleted || isUnrestricted(context)) {
      manager.cancel(NOTIFICATION_TAG, 0)
      warned = false
      return
    }
    if (warned) return
    val canPost =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled()
    if (!canPost) return
    val fix =
        PendingIntent.getActivity(
            context,
            NOTIFICATION_TAG.hashCode(),
            BatteryOptimizingIntents(context).directPackageIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK,
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_EVENTS)
        .setSmallIcon(R.drawable.ic_owntracks_80)
        .setContentTitle(context.getString(R.string.backgroundRunningOffTitle))
        .setContentText(context.getString(R.string.backgroundRunningOffText))
        .setStyle(
            NotificationCompat.BigTextStyle()
                .bigText(context.getString(R.string.backgroundRunningOffText)),
        )
        .setColor(context.getColor(R.color.tk_alert))
        .setOnlyAlertOnce(true)
        .setContentIntent(fix)
        .setAutoCancel(true)
        .build()
        .let { manager.notify(NOTIFICATION_TAG, 0, it) }
    warned = true
  }
}
