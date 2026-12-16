package com.ilcf.weilemao

import android.app.Application

/**
 * 整个 App 的入口（比 Activity 更早创建，活得也最久）。
 * 这里只做一件事：创建 AppContainer，让全 App 共用同一个数据库等对象。
 */
class WeiLeMaoApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
