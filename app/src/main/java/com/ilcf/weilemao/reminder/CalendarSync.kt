package com.ilcf.weilemao.reminder

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.util.TimeZone

/**
 * 用手机自带的日历提醒：把待上门的单和每晚汇总写进一个专门的本地日历「喂了猫上门」，每条都带提醒。
 *
 * 为什么：一加 / OPPO（ColorOS）锁屏时不按时把闹钟交给普通 App（全部权限都给了也一样），
 * 只有系统自带的时钟、日历能准时。让日历来提醒，就绕开了这个限制。
 *
 * - 本地日历（ACCOUNT_TYPE_LOCAL）：只在这台手机上，不同步到任何云端
 * - 门锁密码不写进日历
 * - 每次重排都和数据库对一遍：改了时间就更新，取消 / 删除 / 完成的就从日历里去掉
 *
 * 每条日历事件用 SYNC_DATA1 记"它对应哪张单"（v:单号 / s:日期 / t:测试），
 * SYNC_DATA2 记内容指纹，内容没变的不动，变了的删掉重建。
 */
class CalendarSync(private val context: Context) {

    private val prefs = context.getSharedPreferences("calendar_sync", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    /** 要写进日历的一条事件 */
    data class Entry(
        val key: String,
        val title: String,
        val description: String,
        val location: String,
        val start: Long,
        val end: Long,
        /** 提前几分钟提醒（0 = 到点提醒） */
        val reminderMinutes: Int,
    ) {
        /** 内容指纹：任何一项变了，就删掉重建 */
        val signature: String
            get() = "$title|$description|$location|$start|$end|$reminderMinutes".hashCode().toString()
    }

    // —— 开关 ——

    /** 默认值：一加 / OPPO / realme（ColorOS）默认用日历提醒，其他手机默认用 App 自己的提醒 */
    private val defaultEnabled: Boolean =
        Build.MANUFACTURER.lowercase() in setOf("oneplus", "oppo", "realme")

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, defaultEnabled)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** 开关开着、权限也给了，才真的用日历提醒；否则继续用 App 自己的提醒 */
    fun isActive(): Boolean = isEnabled() && hasPermission()

    // —— 同步 ——

    /** 让日历里的事件和 [wanted] 一致。返回（新建几条, 删掉几条） */
    fun sync(wanted: List<Entry>): Pair<Int, Int> {
        val calendarId = ensureCalendarId() ?: return 0 to 0
        val wantedByKey = wanted.associateBy { it.key }
        val keep = mutableSetOf<String>()
        val deleteIds = mutableListOf<Long>()
        val now = System.currentTimeMillis()

        resolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.SYNC_DATA1,
                CalendarContract.Events.SYNC_DATA2,
                CalendarContract.Events.DTSTART,
            ),
            "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0",
            arrayOf(calendarId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val key = cursor.getString(1).orEmpty()
                val signature = cursor.getString(2).orEmpty()
                val start = cursor.getLong(3)
                val keepThis = if (key.startsWith(TEST_PREFIX)) {
                    // 测试事件：响过一小时后再清掉
                    start > now - 60 * 60_000L
                } else {
                    val want = wantedByKey[key]
                    // 内容没变就留着；同一个 key 万一有两条，只留第一条
                    want != null && want.signature == signature && keep.add(key)
                }
                if (!keepThis) deleteIds += id
            }
        }

        val toInsert = wanted.filter { it.key !in keep }
        deleteEvents(deleteIds)
        insertEntries(calendarId, toInsert)
        return toInsert.size to deleteIds.size
    }

    /** 测试提醒：一条日历事件，到点提醒 */
    fun addTestEvent(at: Long) {
        val calendarId = ensureCalendarId() ?: return
        insertEntries(
            calendarId,
            listOf(
                Entry(
                    key = "$TEST_PREFIX$at",
                    title = "喂了猫测试提醒",
                    description = "锁屏时亮屏弹出、有声音，就说明提醒设置好了",
                    location = "",
                    start = at,
                    end = at + 5 * 60_000L,
                    reminderMinutes = 0,
                ),
            ),
        )
    }

    /** 关掉日历提醒时：把整个「喂了猫上门」日历删掉（里面的事件一起没了） */
    fun deleteCalendar() {
        if (!hasPermission()) return
        val id = findCalendarId() ?: return
        resolver.delete(ContentUris.withAppendedId(asSyncAdapter(CalendarContract.Calendars.CONTENT_URI), id), null, null)
    }

    private fun deleteEvents(ids: List<Long>) {
        ids.chunked(BATCH).forEach { chunk ->
            val ops = ArrayList<ContentProviderOperation>()
            chunk.forEach { id ->
                ops += ContentProviderOperation
                    .newDelete(ContentUris.withAppendedId(asSyncAdapter(CalendarContract.Events.CONTENT_URI), id))
                    .build()
            }
            resolver.applyBatch(CalendarContract.AUTHORITY, ops)
        }
    }

    /**
     * 每条事件 = "插入事件 + 插入提醒"两步，提醒用 withValueBackReference 引用同一批里事件的位置，
     * 所以分批时按"条"分（每批 [BATCH] 条），每批单独构建，位置不会错。
     */
    private fun insertEntries(calendarId: Long, entries: List<Entry>) {
        entries.chunked(BATCH).forEach { chunk ->
            val ops = ArrayList<ContentProviderOperation>()
            chunk.forEach { entry ->
                val eventIndex = ops.size
                ops += ContentProviderOperation.newInsert(asSyncAdapter(CalendarContract.Events.CONTENT_URI))
                    .withValue(CalendarContract.Events.CALENDAR_ID, calendarId)
                    .withValue(CalendarContract.Events.TITLE, entry.title)
                    .withValue(CalendarContract.Events.DESCRIPTION, entry.description)
                    .withValue(CalendarContract.Events.EVENT_LOCATION, entry.location)
                    .withValue(CalendarContract.Events.DTSTART, entry.start)
                    .withValue(CalendarContract.Events.DTEND, entry.end)
                    .withValue(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                    .withValue(CalendarContract.Events.HAS_ALARM, 1)
                    .withValue(CalendarContract.Events.SYNC_DATA1, entry.key)
                    .withValue(CalendarContract.Events.SYNC_DATA2, entry.signature)
                    .build()
                ops += ContentProviderOperation.newInsert(CalendarContract.Reminders.CONTENT_URI)
                    .withValueBackReference(CalendarContract.Reminders.EVENT_ID, eventIndex)
                    .withValue(CalendarContract.Reminders.MINUTES, entry.reminderMinutes)
                    .withValue(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                    .build()
            }
            resolver.applyBatch(CalendarContract.AUTHORITY, ops)
        }
    }

    private fun findCalendarId(): Long? = resolver.query(
        CalendarContract.Calendars.CONTENT_URI,
        arrayOf(CalendarContract.Calendars._ID),
        "${CalendarContract.Calendars.ACCOUNT_NAME} = ? AND ${CalendarContract.Calendars.ACCOUNT_TYPE} = ?",
        arrayOf(ACCOUNT_NAME, CalendarContract.ACCOUNT_TYPE_LOCAL),
        null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    private fun ensureCalendarId(): Long? {
        if (!hasPermission()) return null
        findCalendarId()?.let { return it }
        val values = ContentValues().apply {
            put(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
            put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(CalendarContract.Calendars.NAME, ACCOUNT_NAME)
            put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, "喂了猫上门")
            put(CalendarContract.Calendars.CALENDAR_COLOR, CALENDAR_COLOR)
            put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
            put(CalendarContract.Calendars.OWNER_ACCOUNT, ACCOUNT_NAME)
            put(CalendarContract.Calendars.VISIBLE, 1)
            put(CalendarContract.Calendars.SYNC_EVENTS, 1)
            put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
        }
        val uri = resolver.insert(asSyncAdapter(CalendarContract.Calendars.CONTENT_URI), values)
        return uri?.lastPathSegment?.toLongOrNull()
    }

    /** 以"同步程序"身份写：自己的本地日历要这样才能建、才能写 SYNC_DATA、删除才是真删除 */
    private fun asSyncAdapter(uri: Uri): Uri = uri.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, ACCOUNT_NAME)
        .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    companion object {
        private const val KEY_ENABLED = "enabled"
        private const val ACCOUNT_NAME = "喂了猫"
        private const val CALENDAR_COLOR = 0xFFE8772E.toInt()
        private const val TEST_PREFIX = "t:"
        private const val BATCH = 100
        const val VISIT_PREFIX = "v:"
        const val SUMMARY_PREFIX = "s:"
    }
}
