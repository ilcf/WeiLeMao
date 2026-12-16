package com.ilcf.weilemao.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * 时间的转换和显示。
 *
 * 数据库存"毫秒时间戳"，界面上用 LocalDate（日期）/ LocalTime（时间）/ LocalDateTime（日期+时间），
 * 两者之间的转换都按手机本地时区，全集中在这里，别的地方不要自己算。
 */
object TimeFormat {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val shortFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val dateFormatter = DateTimeFormatter.ofPattern("M月d日")
    private val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    // —— 转换 ——

    fun toMillis(dateTime: LocalDateTime): Long = dateTime.atZone(zone).toInstant().toEpochMilli()

    fun toLocalDateTime(millis: Long): LocalDateTime = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun toLocalDate(millis: Long): LocalDate = toLocalDateTime(millis).toLocalDate()

    fun toLocalTime(millis: Long): LocalTime = toLocalDateTime(millis).toLocalTime()

    /** 某天 0 点的时间戳（查"某天的上门单"用：[startOfDay(d), startOfDay(d+1)) ） */
    fun startOfDay(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    /** 一周从星期几开始（跟随手机地区设置，中国是周一；和月视图用的规则一致） */
    fun firstDayOfWeek(): DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    /** date 所在那一周的第一天 */
    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek()))

    /** 当天 0 点起过了多少分钟（日历时间轴定位用） */
    fun minutesOfDay(millis: Long): Int {
        val time = toLocalTime(millis)
        return time.hour * 60 + time.minute
    }

    /*
     * 注意：Material 3 的日期选择器用的是"UTC 当天 0 点"的毫秒数，不是本地时区。
     * 不转换的话，在东八区早上 8 点前选日期会差一天。下面两个函数专门处理这个坑。
     */
    fun utcMillisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

    fun localDateToUtcMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    // —— 显示 ——

    /** 例：1月28日 09:00 */
    fun short(millis: Long): String = toLocalDateTime(millis).format(shortFormatter)

    /** 例：2027-01-28 09:00:00 */
    fun full(millis: Long): String = toLocalDateTime(millis).format(fullFormatter)

    /** 例：09:00 */
    fun time(millis: Long): String = toLocalDateTime(millis).format(timeFormatter)

    fun time(time: LocalTime): String = time.format(timeFormatter)

    /** 例：09:00–10:00 */
    fun timeRange(startMillis: Long, durationMinutes: Int): String =
        "${time(startMillis)}–${time(startMillis + durationMinutes * 60_000L)}"

    /** 例：周四 */
    fun weekday(date: LocalDate): String = weekdays[date.dayOfWeek.value - 1]

    /** 例：1月28日 */
    fun date(date: LocalDate): String = date.format(dateFormatter)

    /** 例：1月28日 周四 */
    fun dateWithWeekday(date: LocalDate): String = "${date(date)} ${weekday(date)}"

    /** 例：45分钟、1小时、1小时30分 */
    fun duration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "${m}分钟"
            m == 0 -> "${h}小时"
            else -> "${h}小时${m}分"
        }
    }
}
