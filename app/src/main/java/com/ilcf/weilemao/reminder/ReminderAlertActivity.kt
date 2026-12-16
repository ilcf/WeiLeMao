package com.ilcf.weilemao.reminder

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ilcf.weilemao.MainActivity
import com.ilcf.weilemao.WeiLeMaoApplication
import com.ilcf.weilemao.ui.theme.WeiLeMaoTheme

/**
 * 全屏提醒页：和闹钟 App 响铃时的界面一样，锁屏时点亮屏幕、显示在锁屏上面。
 *
 * 由通知的 fullScreenIntent 拉起：
 * - 锁屏 / 黑屏时：系统直接打开这个页面（亮屏）
 * - 正在用手机时：系统不打开它，只在顶部弹横幅
 */
class ReminderAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge()

        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val visitId = intent.getLongExtra(EXTRA_VISIT_ID, -1L).takeIf { it > 0 }
        val notifications = (application as WeiLeMaoApplication).container.notificationHelper

        setContent {
            WeiLeMaoTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("🐱", fontSize = 72.sp)
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(48.dp))
                        if (visitId != null) {
                            Button(
                                onClick = {
                                    notifications.cancel(notificationId)
                                    openVisit(visitId)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp),
                            ) { Text("查看上门单", style = MaterialTheme.typography.titleMedium) }
                            Spacer(Modifier.height(12.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                notifications.cancel(notificationId)
                                finish()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                        ) { Text("知道了", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }

    /** 显示在锁屏上面 + 点亮屏幕 */
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    /** 查看上门单：要先解锁（锁屏上不能直接看客户资料），解锁成功再打开 App */
    private fun openVisit(visitId: Long) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isKeyguardLocked) {
            launchVisit(visitId)
            return
        }
        val callback = object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                launchVisit(visitId)
            }
        }
        keyguard.requestDismissKeyguard(this, callback)
    }

    private fun launchVisit(visitId: Long) {
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        intent.putExtra(MainActivity.EXTRA_OPEN_VISIT_ID, visitId)
        startActivity(intent)
        finish()
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_VISIT_ID = "visit_id"
    }
}
