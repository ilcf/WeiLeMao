package com.ilcf.weilemao.reminder

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ilcf.weilemao.WeiLeMaoApplication

/**
 * 提醒守护：一个"前台服务"，通知栏常驻一条安静的通知（"下一次上门：…"）。
 *
 * 为什么要它：一加 / OPPO（ColorOS）会把后台 App 冻结，连闹钟都送不进来，要等打开 App 才补发。
 * 有前台服务的 App 系统不会冻结（音乐、导航 App 也是这么在后台活着的）。
 *
 * 它什么活都不干，不耗电，只是让 App 保持"醒着"。有待上门的单时才开，单都做完了就自己关掉。
 * 设置页可以关掉（小米等不冻结后台的手机默认就是关的）。
 */
class ReminderKeeperService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as WeiLeMaoApplication).container
        // 被系统杀掉后自动重启时 intent 是 null，先用默认文字，App 启动后的重排会马上更新成"下一次上门"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: DEFAULT_TEXT
        val notification = container.notificationHelper.buildKeeperNotification(text)
        try {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIFY_KEEPER,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                },
            )
        } catch (e: Exception) {
            container.reminderLog.record("提醒守护启动失败：${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        // START_STICKY：万一被系统杀了，系统会尽快把它重新拉起来
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val DEFAULT_TEXT = "正在为你准时提醒上门"

        /** 服务是不是正在运行（同一个进程里看这个就够了） */
        @Volatile
        var running = false
            private set

        /**
         * 开启服务，或者已经开着就更新通知文字。
         * 安卓 12 起，App 在后台时不允许新开前台服务（开机、闹钟响时除外），开不了就记一笔、下次 App 打开时再开。
         */
        fun startOrUpdate(context: Context, text: String) {
            val container = (context.applicationContext as WeiLeMaoApplication).container
            if (running) {
                container.notificationHelper.updateKeeperNotification(text)
                return
            }
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ReminderKeeperService::class.java).putExtra(EXTRA_TEXT, text),
                )
                container.reminderLog.record("提醒守护已开启")
            } catch (e: Exception) {
                container.reminderLog.record("提醒守护这次没开成（App 在后台），下次打开 App 时会再开")
            }
        }

        fun stop(context: Context) {
            if (!running) return
            context.stopService(Intent(context, ReminderKeeperService::class.java))
        }
    }
}
