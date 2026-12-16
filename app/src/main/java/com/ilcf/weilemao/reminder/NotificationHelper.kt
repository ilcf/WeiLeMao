package com.ilcf.weilemao.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ilcf.weilemao.MainActivity
import com.ilcf.weilemao.R

/**
 * 发通知。
 *
 * 通知渠道（Channel）：安卓 8 起每条通知都要归到一个"渠道"里，
 * 用户可以在系统设置里单独开关某个渠道、改提示音。我们分三个：上门提醒、每晚汇总、钥匙归还。
 */
class NotificationHelper(private val context: Context) {

    /** App 启动时调一次。渠道已经存在时再建不会覆盖用户改过的设置 */
    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_VISIT, "上门提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "每张上门单开始前提醒"
                },
                NotificationChannel(CHANNEL_SUMMARY, "每晚汇总", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "每晚告诉你明天有几单"
                },
                NotificationChannel(CHANNEL_KEY, "钥匙归还", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "最后一次上门结束后提醒还钥匙"
                },
            ),
        )
    }

    fun showVisitReminder(visitId: Long, title: String, text: String) {
        notify(
            id = NOTIFY_VISIT_BASE + visitId.toInt(),
            builder = baseBuilder(CHANNEL_VISIT, title, text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(openAppIntent(visitId)),
        )
    }

    fun showSummary(title: String, text: String) {
        notify(
            id = NOTIFY_SUMMARY,
            builder = baseBuilder(CHANNEL_SUMMARY, title, text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(openAppIntent(null)),
        )
    }

    fun showKeyReturn(addressId: Long, clientName: String, addressLabel: String) {
        notify(
            id = NOTIFY_KEY_BASE + addressId.toInt(),
            builder = baseBuilder(
                CHANNEL_KEY,
                "记得归还钥匙",
                "$clientName（$addressLabel）的上门都结束了，钥匙还在你手上",
            ).setContentIntent(openAppIntent(null)),
        )
    }

    private fun baseBuilder(channel: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            // 内容长时（比如明天 8 单的列表）展开能看全
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            // 锁屏上也显示内容（客户名、时间不算敏感；门锁密码从来不进通知）
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)

    /** 点通知打开 App；带 visitId 时直接进那张单的详情 */
    private fun openAppIntent(visitId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (visitId != null) putExtra(MainActivity.EXTRA_OPEN_VISIT_ID, visitId)
        }
        // requestCode 不同，才不会被别的通知的 PendingIntent 覆盖掉 extra
        val requestCode = visitId?.toInt() ?: 0
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    @SuppressLint("MissingPermission") // 下面已经检查过权限
    private fun notify(id: Int, builder: NotificationCompat.Builder) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    companion object {
        const val CHANNEL_VISIT = "visit_reminder"
        const val CHANNEL_SUMMARY = "nightly_summary"
        const val CHANNEL_KEY = "key_return"

        private const val NOTIFY_SUMMARY = 1
        private const val NOTIFY_VISIT_BASE = 100_000
        private const val NOTIFY_KEY_BASE = 200_000_000
    }
}
