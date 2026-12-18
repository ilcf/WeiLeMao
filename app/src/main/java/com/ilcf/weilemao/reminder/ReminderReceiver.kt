package com.ilcf.weilemao.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ilcf.weilemao.AppContainer
import com.ilcf.weilemao.WeiLeMaoApplication
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 系统闹钟响了会叫醒这里（哪怕 App 没在运行，系统会先把 App 启动起来）。
 *
 * goAsync()：广播接收器默认要在几毫秒内干完活，查数据库来不及；
 * goAsync 告诉系统"我还要一会儿"，干完再 finish()，最多给 10 秒左右。
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as WeiLeMaoApplication).container
        // 先记一笔"几点收到的"（在任何耗时操作之前），用来查提醒有没有被系统拖延
        val typeName = when (intent.action) {
            ACTION_VISIT -> "上门提醒"
            ACTION_SUMMARY -> "每晚汇总"
            ACTION_TEST -> "测试提醒"
            else -> "未知提醒"
        }
        container.reminderLog.record("收到$typeName", plannedAt = intent.getLongExtra(EXTRA_TRIGGER_AT, 0L))
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // 返回自己再响几遍（0 = 这次没发通知，不用响）
                val ringTimes = when (intent.action) {
                    ACTION_VISIT -> if (showVisit(container, intent.getLongExtra(EXTRA_VISIT_ID, -1L))) 2 else 0
                    ACTION_SUMMARY -> {
                        showSummary(container)
                        1
                    }
                    ACTION_TEST -> {
                        container.notificationHelper.showTestReminder(
                            "测试提醒 ${TimeFormat.time(System.currentTimeMillis())}",
                            "听到声音、感到振动，说明提醒设置好了 👍",
                        )
                        2
                    }
                    else -> 0
                }
                if (ringTimes > 0) container.reminderLog.record("通知已发：$typeName")
                // 先重排（很快）：补上新进入 14 天窗口的单，登记明晚的汇总
                container.reminderScheduler.rescheduleAll()
                // 再响铃振动（几秒钟）
                if (ringTimes > 0) container.reminderAlerter.ring(ringTimes)
            } catch (e: Exception) {
                // 提醒失败不能让 App 崩，记一笔就行
                container.crashLogger.log("提醒处理失败", e)
            } finally {
                pending.finish()
            }
        }
    }

    /** 返回是否发了通知 */
    private suspend fun showVisit(container: AppContainer, visitId: Long): Boolean {
        val item = container.visitDao.getListItem(visitId) ?: return false
        val visit = item.visit
        if (visit.status != VisitStatus.PENDING) return false
        val now = System.currentTimeMillis()
        val minutesLeft = ((visit.plannedStart - now) / 60_000L).toInt()
        // 防御：万一是过期的旧闹钟（单的时间已经改远了），不打扰
        val lead = container.settingsRepository.remindMinutesBefore()
        if (minutesLeft > lead + 5 || minutesLeft < -30) return false

        val title = if (minutesLeft > 0) "$minutesLeft 分钟后上门：${item.clientName}" else "该上门了：${item.clientName}"
        val text = buildString {
            append(TimeFormat.time(visit.plannedStart))
            append(" · ").append(item.addressLabel)
            if (item.catCount > 0) append(" · ${item.catCount} 只猫")
        }
        container.notificationHelper.showVisitReminder(visitId, title, text)
        return true
    }

    private suspend fun showSummary(container: AppContainer) {
        val tomorrow = LocalDate.now().plusDays(1)
        val items = container.visitDao.getPendingListBetween(
            TimeFormat.startOfDay(tomorrow),
            TimeFormat.startOfDay(tomorrow.plusDays(1)),
        )
        val day = TimeFormat.dateWithWeekday(tomorrow)
        if (items.isEmpty()) {
            container.notificationHelper.showSummary("明天没有安排", "$day 没有上门单，好好休息")
        } else {
            val list = items.joinToString("\n") { "${TimeFormat.time(it.visit.plannedStart)}  ${it.clientName} · ${it.addressLabel}" }
            container.notificationHelper.showSummary("明天共 ${items.size} 单", "$day\n$list")
        }
    }

    companion object {
        const val ACTION_VISIT = "com.ilcf.weilemao.action.VISIT_REMINDER"
        const val ACTION_SUMMARY = "com.ilcf.weilemao.action.NIGHTLY_SUMMARY"
        const val ACTION_TEST = "com.ilcf.weilemao.action.TEST_REMINDER"
        const val EXTRA_VISIT_ID = "visit_id"
        const val EXTRA_TRIGGER_AT = "trigger_at"
    }
}
