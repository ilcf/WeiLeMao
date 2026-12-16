package com.ilcf.weilemao.util

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.ilcf.weilemao.reminder.NotificationHelper

/** 提醒能不能准时弹出，取决于这三样设置 */
data class PermissionStatus(
    /** 通知：安卓 13 起要用户同意；用户也可能在系统设置里关掉 */
    val notifications: Boolean,
    /** 精确闹钟：安卓 12 起要权限（我们声明了 USE_EXACT_ALARM，正常是自动给的） */
    val exactAlarm: Boolean,
    /** 电池优化设为"不限制"：不然国产系统会在后台把 App 杀掉，闹钟可能不响 */
    val batteryUnrestricted: Boolean,
    /** 全屏提醒：锁屏时亮屏弹出（安卓 14 起要权限，自己装的 App 默认有） */
    val fullScreen: Boolean,
    /**
     * 「上门提醒」这一类通知没被设成静默 / 不弹出（重要程度要是"高"）。
     * 小米、一加常对新装 App 默认降级，权限都给了也只会静静躺在通知栏里。
     */
    val visitChannel: Boolean,
) {
    /** 影响提醒的几项（电池那项是"建议"，单独提示） */
    val remindersReady: Boolean get() = notifications && exactAlarm && fullScreen && visitChannel
    val allGood: Boolean get() = remindersReady && batteryUnrestricted

    companion object {

        fun check(context: Context): PermissionStatus {
            val notifications = NotificationManagerCompat.from(context).areNotificationsEnabled()
            val exactAlarm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
            val power = context.getSystemService(PowerManager::class.java)
            val battery = power?.isIgnoringBatteryOptimizations(context.packageName) == true
            val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
            val visitChannel = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                (
                    context.getSystemService(NotificationManager::class.java)
                        ?.getNotificationChannel(NotificationHelper.CHANNEL_VISIT)
                        ?.importance ?: NotificationManager.IMPORTANCE_HIGH
                    ) >= NotificationManager.IMPORTANCE_HIGH
            return PermissionStatus(notifications, exactAlarm, battery, fullScreen, visitChannel)
        }

        /** 「上门提醒」这一类通知的设置页（重要程度、悬浮、锁屏、铃声都在这里） */
        fun openVisitChannelSettings(context: Context) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_VISIT)
            } else {
                appDetailsIntent(context)
            }
            if (!start(context, intent, toastOnFail = false)) openNotificationSettings(context)
        }

        /** 全屏提醒授权页（安卓 14+） */
        fun openFullScreenSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                start(
                    context,
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")),
                )
            }
        }

        /** 本 App 的通知设置页 */
        fun openNotificationSettings(context: Context) {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                appDetailsIntent(context)
            }
            start(context, intent)
        }

        /** 精确闹钟授权页（安卓 12+） */
        fun openExactAlarmSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                start(
                    context,
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            }
        }

        /**
         * 弹出系统对话框"允许喂了猫在后台运行？"。
         * 有的手机不认这个对话框，就退到电池优化列表，让用户自己找到喂了猫改成"不限制"。
         */
        @SuppressLint("BatteryLife") // 这是自己装的 App，不上应用商店，可以直接请求
        fun requestIgnoreBatteryOptimization(context: Context) {
            val direct = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}"),
            )
            if (!start(context, direct, toastOnFail = false)) {
                start(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        /** 本 App 的"应用详情"页（自启动、后台耗电等厂商设置一般从这里进） */
        fun openAppDetails(context: Context) {
            start(context, appDetailsIntent(context))
        }

        private fun appDetailsIntent(context: Context) =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

        private fun start(context: Context, intent: Intent, toastOnFail: Boolean = true): Boolean = try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            if (toastOnFail) SystemActions.toast(context, "这台手机打不开这个设置页，请在系统设置里手动找到「喂了猫」")
            false
        } catch (e: SecurityException) {
            if (toastOnFail) SystemActions.toast(context, "这台手机打不开这个设置页，请在系统设置里手动找到「喂了猫」")
            false
        }
    }
}
