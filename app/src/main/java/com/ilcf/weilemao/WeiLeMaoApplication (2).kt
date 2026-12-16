package com.ilcf.weilemao

import android.app.Application

/**
 * 整个 App 的入口（比 Activity 更早创建，活得也最久）。
 * 这里做两件事：创建 AppContainer；装上闪退记录器。
 */
class WeiLeMaoApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.crashLogger.install()
    }
}
