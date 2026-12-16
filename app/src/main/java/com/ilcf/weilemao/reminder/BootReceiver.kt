package com.ilcf.weilemao.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ilcf.weilemao.WeiLeMaoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手机重启、App 升级、改了时间/时区、精确闹钟权限变化：系统登记的闹钟可能丢了或不准了，全部重新登记。
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as WeiLeMaoApplication).container
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                container.reminderScheduler.rescheduleAll()
            } catch (e: Exception) {
                container.crashLogger.log("重新登记提醒失败", e)
            } finally {
                pending.finish()
            }
        }
    }
}
