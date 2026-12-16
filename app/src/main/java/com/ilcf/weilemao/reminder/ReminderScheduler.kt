package com.ilcf.weilemao.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 提醒调度：把"每张单的提前提醒"和"每晚汇总"登记到系统闹钟（AlarmManager）。
 *
 * 思路：不在每个改单的地方分别更新提醒（迟早漏掉一处），而是**每次都整体重排**：
 * 取消上次登记过、这次不需要的；把这次需要的全部重新登记（同一张单重复登记会覆盖，不会响两次）。
 *
 * 什么时候重排：
 * - App 活着时，盯着"待上门的单 + 提前量 + 汇总时间"，任何一个变了就重排（见 [start]）
 * - 闹钟响过之后（ReminderReceiver）
 * - 手机重启、App 升级、改时区（BootReceiver）——系统重启后闹钟会全部丢失，必须重新登记
 */
class ReminderScheduler(
    private val context: Context,
    private val visitDao: VisitDao,
    private val settingsRepository: SettingsRepository,
) {
    private val alarmManager: AlarmManager? = context.getSystemService(AlarmManager::class.java)
    /** 记录上次登记了哪些单的提醒（这是"本机状态"，不进数据库、不进备份） */
    private val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private val mutex = Mutex()

    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(
                visitDao.observePendingFrom(System.currentTimeMillis() - DAY_MILLIS),
                settingsRepository.observeRemindMinutesBefore(),
                settingsRepository.observeNightlySummaryTime(),
            ) { _, _, _ -> }
                // 连续改好几张单（比如整批改时间）时，等停下来半秒再重排一次
                .debounce(500)
                .collect { rescheduleAll() }
        }
    }

    suspend fun rescheduleAll() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val leadMillis = settingsRepository.remindMinutesBefore() * 60_000L

            // 只登记未来 14 天内的（系统对一个 App 的闹钟数量有上限）；更远的，之后每晚汇总时会滚动补上
            val wanted: Map<Long, Long> = visitDao.getPendingFrom(now)
                .asSequence()
                .filter { it.plannedStart < now + WINDOW_MILLIS }
                .map { it.id to it.plannedStart - leadMillis }
                // 提醒时间已经过了（比如 30 分钟后的单、提前量是 60 分钟）就不提醒了
                .filter { (_, triggerAt) -> triggerAt > now }
                .take(MAX_ALARMS)
                .toMap()

            val previous = prefs.getStringSet(KEY_SCHEDULED_IDS, emptySet()).orEmpty()
                .mapNotNull { it.toLongOrNull() }
            (previous - wanted.keys).forEach { cancel(visitIntent(it, create = false)) }
            wanted.forEach { (visitId, triggerAt) -> setAlarm(triggerAt, visitIntent(visitId, create = true)) }
            prefs.edit().putStringSet(KEY_SCHEDULED_IDS, wanted.keys.map { it.toString() }.toSet()).apply()

            scheduleSummary(settingsRepository.nightlySummaryTime(), now)
        }
    }

    /** 下一次每晚汇总：今天的时间点还没到就今天，过了就明天 */
    private fun scheduleSummary(time: LocalTime, now: Long) {
        val today = LocalDate.now()
        var triggerAt = TimeFormat.toMillis(LocalDateTime.of(today, time))
        if (triggerAt <= now) triggerAt = TimeFormat.toMillis(LocalDateTime.of(today.plusDays(1), time))
        setAlarm(triggerAt, summaryIntent(create = true))
    }

    /** 测试提醒：1 分钟后响一次（设置页「测试提醒」按钮），用来确认锁屏时能不能准时弹出 */
    fun scheduleTest() {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_TEST)
            .setData(Uri.parse("weilemao://test"))
        setAlarm(System.currentTimeMillis() + 60_000L, pending(intent, create = true))
    }

    /** 能用精确闹钟吗（安卓 12 起要权限；我们声明了 USE_EXACT_ALARM，正常是自动给的） */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager?.canScheduleExactAlarms() == true

    private fun setAlarm(triggerAt: Long, pendingIntent: PendingIntent?) {
        val manager = alarmManager ?: return
        if (pendingIntent == null) return
        try {
            // AllowWhileIdle：手机锁屏省电（Doze）时也照样响
            if (canScheduleExact()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                // 没有精确闹钟权限：退一步用不精确的，系统可能推迟几分钟到十几分钟
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun cancel(pendingIntent: PendingIntent?) {
        if (pendingIntent == null) return
        alarmManager?.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    /**
     * 每张单一个 PendingIntent。用 data 里的地址（weilemao://visit/12）区分不同的单——
     * 系统判断"是不是同一个闹钟"时看 action 和 data，不看 extra。
     * create = false 时只查找已有的，没有就返回 null（取消用）。
     */
    private fun visitIntent(visitId: Long, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_VISIT)
            .setData(Uri.parse("weilemao://visit/$visitId"))
            .putExtra(ReminderReceiver.EXTRA_VISIT_ID, visitId)
        return pending(intent, create)
    }

    private fun summaryIntent(create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_SUMMARY)
            .setData(Uri.parse("weilemao://summary"))
        return pending(intent, create)
    }

    private fun pending(intent: Intent, create: Boolean): PendingIntent? {
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    companion object {
        private const val KEY_SCHEDULED_IDS = "scheduled_visit_ids"
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        private const val WINDOW_MILLIS = 14 * DAY_MILLIS
        private const val MAX_ALARMS = 300
    }
}
