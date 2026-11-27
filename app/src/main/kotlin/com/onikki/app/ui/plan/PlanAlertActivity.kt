package com.onikki.app.ui.plan

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.onikki.app.MainActivity
import com.onikki.app.domain.notifications.PLAN_SNOOZE_MINUTES
import com.onikki.app.domain.notifications.PlanNotifier
import com.onikki.app.domain.plan.NotifyLevel
import com.onikki.app.ui.components.OnIkkiButton
import com.onikki.app.ui.components.OnIkkiButtonVariant
import com.onikki.app.ui.theme.LocalOnIkkiColors
import com.onikki.app.ui.theme.OnIkkiFontFamily
import com.onikki.app.ui.theme.OnIkkiTheme
import com.onikki.app.ui.theme.OnIkkiType
import com.onikki.app.ui.theme.muted
import java.time.LocalTime

/**
 * A "Juda muhim" plan block starting: an alarm-style screen over the lock screen or over whatever app
 * is open (like the note alert). The ringing lives in the notification, so every exit cancels it.
 */
class PlanAlertActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        val nid = intent.getIntExtra(EXTRA_NID, 0)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val dismiss = {
            NotificationManagerCompat.from(this).cancel(nid)
            finish()
        }
        setContent {
            OnIkkiTheme {
                BackHandler(onBack = dismiss)
                val colors = LocalOnIkkiColors.current
                val now = LocalTime.now()
                Box(modifier = Modifier.fillMaxSize().background(colors.background).systemBarsPadding().padding(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(text = "JUDA MUHIM · REJA", color = colors.warmAccent, style = OnIkkiType.kicker)
                        Text(text = "%02d:%02d".format(now.hour, now.minute), color = colors.text, fontSize = 56.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily)
                        Text(text = title, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
                        if (text.isNotBlank()) Text(text = text, color = colors.text.muted(0.7f), fontSize = 15.sp, fontFamily = OnIkkiFontFamily, textAlign = TextAlign.Center)
                    }
                    Column(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OnIkkiButton(text = "Boshladim", onClick = dismiss, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OnIkkiButton(
                                text = "$PLAN_SNOOZE_MINUTES daqiqadan keyin",
                                onClick = { PlanNotifier.snooze(this@PlanAlertActivity, nid, title, text, NotifyLevel.URGENT); finish() },
                                variant = OnIkkiButtonVariant.SECONDARY,
                                modifier = Modifier.weight(1f)
                            )
                            OnIkkiButton(
                                text = "Rejani ochish",
                                onClick = {
                                    NotificationManagerCompat.from(this@PlanAlertActivity).cancel(nid)
                                    startActivity(Intent(this@PlanAlertActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                                    finish()
                                },
                                variant = OnIkkiButtonVariant.SECONDARY,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val EXTRA_NID = "nid"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"

        fun intent(context: Context, nid: Int, title: String, text: String): Intent =
            Intent(context, PlanAlertActivity::class.java)
                .putExtra(EXTRA_NID, nid).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
