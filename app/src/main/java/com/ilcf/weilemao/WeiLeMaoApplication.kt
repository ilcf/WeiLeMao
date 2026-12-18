package com.ilcf.weilemao

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 整个 App 的入口（比 Activity 更早创建，活得也最久）。
 * 这里做几件事：创建 AppContainer；装上闪退记录器；建通知渠道；启动提醒调度。
 */
class WeiLeMaoApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** 跟 App 进程同生共死的协程作用域：提醒调度在这里一直盯着数据变化 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.crashLogger.install()
        // 记一笔进程启动：被系统杀掉后又被闹钟拉起来，还是你手动打开的，对照「收到」的时间就能看出来
        container.reminderLog.record("App 启动")
        container.notificationHelper.createChannels()
        container.reminderScheduler.start(appScope)
    }
}
