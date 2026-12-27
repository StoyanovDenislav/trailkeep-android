package org.owntracks.android.ui.sos

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import org.owntracks.android.R
import org.owntracks.android.services.FriendSosAlarm
import org.owntracks.android.ui.map.MapActivity

/** A friend's SOS (or an admin test) over the lock screen, while the alarm sounds. */
@AndroidEntryPoint
class FriendSosActivity : AppCompatActivity() {
  @Inject lateinit var alarm: FriendSosAlarm

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(true)
      setTurnScreenOn(true)
    } else {
      @Suppress("DEPRECATION")
      window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
    }
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    setContentView(R.layout.ui_friend_sos)
    val root = findViewById<View>(R.id.friendSosRoot)
    val label = findViewById<TextView>(R.id.friendSosLabel)
    val title = findViewById<TextView>(R.id.friendSosTitle)
    val body = findViewById<TextView>(R.id.friendSosBody)
    val show = findViewById<Button>(R.id.friendSosShow)
    findViewById<Button>(R.id.friendSosStop).setOnClickListener { alarm.stop() }

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        alarm.alert.collect { a ->
          if (a == null) return@collect finish()
          label.setText(if (a.test) R.string.friendSosLabelTest else R.string.friendSosLabel)
          val background = getColor(if (a.test) R.color.tk_discreet_surface else R.color.tk_sos_screen)
          root.setBackgroundColor(background)
          show.setTextColor(background) // white button, text in the screen's colour
          title.text = a.title
          body.text = a.body
          show.visibility = if (a.contactId != null) View.VISIBLE else View.GONE
          show.setOnClickListener {
            alarm.stop()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
              getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this@FriendSosActivity, null)
            }
            startActivity(
                Intent(this@FriendSosActivity, MapActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("_args", bundleOf(MapActivity.BUNDLE_KEY_CONTACT_ID to a.contactId)),
            )
          }
        }
      }
    }
  }
}
