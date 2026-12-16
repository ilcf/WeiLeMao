package com.ilcf.weilemao.util

import android.content.Context
import android.content.Intent

/**
 * 重启 App：恢复备份后用。
 * 数据库、各页面的 ViewModel 里都还缓存着旧数据，最干净的办法是整个进程重来一遍。
 */
object AppRestarter {

    fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        val restart = Intent.makeRestartActivityTask(launch.component)
        context.startActivity(restart)
        // 结束当前进程；系统马上按上面的 Intent 重新启动 App
        Runtime.getRuntime().exit(0)
    }
}
