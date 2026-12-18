package com.ilcf.weilemao.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.ilcf.weilemao.MainActivity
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
 * 用的是 setAlarmClock（"闹钟"级别），不是普通的精确闹钟：
 * 一加（ColorOS）等系统会把后台 App 冻结，普通精确闹钟到点也送不进来，要等打开 App 才补发；
 * 闹钟级别的提醒各家系统都放行（不然用户的起床闹钟也会失灵）。
 * 代价：状态栏会出现一个小闹钟图标，下拉/锁屏可能显示"下一个闹钟"的时间。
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
    private val reminderLog: ReminderLog,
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
            val pendingVisits = visitDao.getPendingFrom(now)
            val wanted: Map<Long, Long> = pendingVisits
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
            wanted.forEach { (visitId, triggerAt) -> setAlarm(triggerAt, visitIntent(visitId, create = true, triggerAt = triggerAt)) }
            prefs.edit().putStringSet(KEY_SCHEDULED_IDS, wanted.keys.map { it.toString() }.toSet()).apply()

            scheduleSummary(settingsRepository.nightlySummaryTime(), now)
            updateKeeper(pendingVisits.firstOrNull()?.id)
        }
    }

    // —— 提醒守护（前台服务）——

    /** 默认值：一加 / OPPO / realme（ColorOS，会冻结后台 App）默认开，其他手机默认关 */
    private val keeperDefault: Boolean =
        Build.MANUFACTURER.lowercase() in setOf("oneplus", "oppo", "realme")

    fun isKeeperEnabled(): Boolean = prefs.getBoolean(KEY_KEEPER, keeperDefault)

    /** 设置页开关；改完调用方要再调一次 [rescheduleAll]，服务才会跟着开 / 关 */
    fun setKeeperEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEPER, enabled).apply()
    }

    /** 有待上门的单、而且开关开着 → 开着服务（通知上显示下一单）；否则关掉 */
    private suspend fun updateKeeper(nextVisitId: Long?) {
        if (!isKeeperEnabled() || nextVisitId == null) {
            ReminderKeeperService.stop(context)
            return
        }
        val next = visitDao.getListItem(nextVisitId)
        val text = if (next == null) {
            "正在为你准时提醒上门"
        } else {
            val day = TimeFormat.toLocalDate(next.visit.plannedStart)
            val dayText = when (day) {
                LocalDate.now() -> "今天"
                LocalDate.now().plusDays(1) -> "明天"
                else -> TimeFormat.dateWithWeekday(day)
            }
            "下一次上门：$dayText ${TimeFormat.time(next.visit.plannedStart)} ${next.clientName} · ${next.addressLabel}"
        }
        withContext(Dispatchers.Main) { ReminderKeeperService.startOrUpdate(context, text) }
    }

    /** 下一次每晚汇总：今天的时间点还没到就今天，过了就明天 */
    private fun scheduleSummary(time: LocalTime, now: Long) {
        val today = LocalDate.now()
        var triggerAt = TimeFormat.toMillis(LocalDateTime.of(today, time))
        if (triggerAt <= now) triggerAt = TimeFormat.toMillis(LocalDateTime.of(today.plusDays(1), time))
        setAlarm(triggerAt, summaryIntent(create = true, triggerAt = triggerAt))
    }

    /** 测试提醒：1 分钟后响一次（设置页「测试提醒」按钮），用来确认锁屏时能不能准时弹出 */
    fun scheduleTest() {
        val triggerAt = System.currentTimeMillis() + 60_000L
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_TEST)
            .setData(Uri.parse("weilemao://test"))
            .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        setAlarm(triggerAt, pending(intent, create = true))
        reminderLog.record(
            if (canScheduleExact()) "登记测试提醒（闹钟级别）" else "登记测试提醒（没有精确闹钟权限，可能会晚）",
            plannedAt = triggerAt,
        )
    }

    /** 能用精确闹钟吗（安卓 12 起要权限；我们声明了 USE_EXACT_ALARM，正常是自动给的） */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager?.canScheduleExactAlarms() == true

    private fun setAlarm(triggerAt: Long, pendingIntent: PendingIntent?) {
        val manager = alarmManager ?: return
        if (pendingIntent == null) return
        try {
            if (canScheduleExact()) {
                // 闹钟级别：锁屏省电、后台冻结时也照样准时送到。
                // showIntent = 用户点状态栏/锁屏上的"下一个闹钟"时打开哪里（打开 App）
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showAppIntent()), pendingIntent)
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
    private fun visitIntent(visitId: Long, create: Boolean, triggerAt: Long = 0L): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_VISIT)
            .setData(Uri.parse("weilemao://visit/$visitId"))
            .putExtra(ReminderReceiver.EXTRA_VISIT_ID, visitId)
            // 计划几点响，收到时记进「提醒记录」，好对比晚了多少
            .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        return pending(intent, create)
    }

    private fun summaryIntent(create: Boolean, triggerAt: Long = 0L): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_SUMMARY)
            .setData(Uri.parse("weilemao://summary"))
            .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        return pending(intent, create)
    }

    /** 点状态栏 / 锁屏上的"下一个闹钟"：打开 App */
    private fun showAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        SHOW_REQUEST_CODE,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun pending(intent: Intent, create: Boolean): PendingIntent? {
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    companion object {
        private const val KEY_SCHEDULED_IDS = "scheduled_visit_ids"
        private const val KEY_KEEPER = "keeper_enabled"
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        private const val WINDOW_MILLIS = 14 * DAY_MILLIS
        private const val MAX_ALARMS = 300
        private const val SHOW_REQUEST_CODE = 9_000
    }
}
