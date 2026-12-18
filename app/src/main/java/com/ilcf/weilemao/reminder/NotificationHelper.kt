package com.ilcf.weilemao.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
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
 *
 * **渠道一旦建好，提示音、重要程度就改不了了**（系统规定，防止 App 偷偷改用户设置）。
 * 要换提示音只能换一个新的渠道 id，并把旧渠道删掉——所以 id 后面带了 _v2。
 *
 * 上门提醒和测试提醒带"全屏提醒"（和闹钟 App 一样）：锁屏时点亮屏幕、在锁屏上面弹出提醒页；
 * 正在用手机时，系统会自动改成顶部横幅，不会打断你。
 */
class NotificationHelper(private val context: Context) {

    /** 自定义提示音：res/raw/reminder_sound.mp3 */
    private val soundUri: Uri = Uri.parse(
        "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.reminder_sound}",
    )

    /** App 启动时调一次。渠道已经存在时再建不会覆盖用户改过的设置 */
    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // 阶段 5 的旧渠道（系统默认提示音）删掉，免得设置里出现两套
        OLD_CHANNELS.forEach { manager.deleteNotificationChannel(it) }

        val audio = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        fun channel(id: String, name: String, desc: String) =
            NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                description = desc
                setSound(soundUri, audio)
                enableVibration(true)
                vibrationPattern = VIBRATION
                enableLights(true)
                // 锁屏上显示完整内容（客户名、时间不算敏感；门锁密码从来不进通知）
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }

        manager.createNotificationChannels(
            listOf(
                // 提醒守护的常驻通知：没声音、不弹出，只在通知栏里放着
                NotificationChannel(CHANNEL_KEEPER, "提醒守护（常驻）", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "让 App 在后台保持醒着，提醒才能准时。可以在设置里关掉"
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
                channel(CHANNEL_VISIT, "上门提醒", "每张上门单开始前提醒（锁屏时会亮屏弹出）"),
                channel(CHANNEL_SUMMARY, "每晚汇总", "每晚告诉你明天有几单"),
                channel(CHANNEL_KEY, "钥匙归还", "最后一次上门结束后提醒还钥匙"),
            ),
        )
    }

    /** 上门提醒：锁屏时亮屏全屏弹出 */
    fun showVisitReminder(visitId: Long, title: String, text: String) {
        val notificationId = NOTIFY_VISIT_BASE + visitId.toInt()
        notify(
            id = notificationId,
            builder = baseBuilder(CHANNEL_VISIT, title, text)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(openAppIntent(visitId))
                .setFullScreenIntent(alertIntent(notificationId, visitId, title, text), true),
        )
    }

    /** 设置页「测试提醒」：和上门提醒走同一条路（同一个渠道、同样全屏弹出），测的才准 */
    fun showTestReminder(title: String, text: String) {
        notify(
            id = NOTIFY_TEST,
            builder = baseBuilder(CHANNEL_VISIT, title, text)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setContentIntent(openAppIntent(null))
                .setFullScreenIntent(alertIntent(NOTIFY_TEST, null, title, text), true),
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

    /** 提醒守护的常驻通知 */
    fun buildKeeperNotification(text: String): android.app.Notification =
        NotificationCompat.Builder(context, CHANNEL_KEEPER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("喂了猫 · 提醒守护中")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(null))
            .build()

    /** 服务已经开着时，只更新通知上的文字 */
    @SuppressLint("MissingPermission") // notifyAllowed() 里检查过
    fun updateKeeperNotification(text: String) {
        if (!notifyAllowed()) return
        NotificationManagerCompat.from(context).notify(NOTIFY_KEEPER, buildKeeperNotification(text))
    }

    /** 关掉某条通知（全屏提醒页点「知道了」时用，提示音也会跟着停） */
    fun cancel(notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    private fun baseBuilder(channel: String, title: String, text: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            // 内容长时（比如明天 8 单的列表）展开能看全
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // 下面三项给安卓 7 及以下用（安卓 8 起以渠道设置为准）
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(soundUri)
            .setVibrate(VIBRATION)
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

    /** 全屏提醒页 */
    private fun alertIntent(notificationId: Int, visitId: Long?, title: String, text: String): PendingIntent {
        val intent = Intent(context, ReminderAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(ReminderAlertActivity.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(ReminderAlertActivity.EXTRA_TITLE, title)
            putExtra(ReminderAlertActivity.EXTRA_TEXT, text)
            if (visitId != null) putExtra(ReminderAlertActivity.EXTRA_VISIT_ID, visitId)
        }
        return PendingIntent.getActivity(
            context,
            ALERT_REQUEST_BASE + notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notifyAllowed(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // 下面已经检查过权限
    private fun notify(id: Int, builder: NotificationCompat.Builder) {
        if (!notifyAllowed()) return
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    companion object {
        const val CHANNEL_VISIT = "visit_reminder_v2"
        const val CHANNEL_SUMMARY = "nightly_summary_v2"
        const val CHANNEL_KEY = "key_return_v2"
        const val CHANNEL_KEEPER = "reminder_keeper"
        const val NOTIFY_KEEPER = 3
        private val OLD_CHANNELS = listOf("visit_reminder", "nightly_summary", "key_return")

        /** 振动：停 0 → 振 400ms → 停 200 → 振 400ms */
        private val VIBRATION = longArrayOf(0, 400, 200, 400)

        private const val NOTIFY_SUMMARY = 1
        private const val NOTIFY_TEST = 2
        private const val NOTIFY_VISIT_BASE = 100_000
        private const val NOTIFY_KEY_BASE = 200_000_000
        private const val ALERT_REQUEST_BASE = 1_000_000
    }
}
