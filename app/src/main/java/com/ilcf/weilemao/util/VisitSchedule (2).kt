package com.ilcf.weilemao.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 批量排期的日期计算。纯计算，不碰数据库，方便单独测试。
 *
 * 例：1/28～2/5，每天，09:00 和 18:00 → 9 天 × 2 次 = 18 个时间点
 * 例：1/28～2/5，隔一天（everyNDays = 2），09:00 → 1/28、1/30、2/1、2/3、2/5 共 5 个
 */
object VisitSchedule {

    /** 一次最多生成多少张，防止手滑选成一整年 */
    const val MAX_VISITS = 200

    fun generate(
        startDate: LocalDate,
        endDate: LocalDate,
        everyNDays: Int,
        times: List<LocalTime>,
    ): List<LocalDateTime> {
        if (endDate.isBefore(startDate) || times.isEmpty() || everyNDays < 1) return emptyList()
        val sortedTimes = times.distinct().sorted()
        val result = mutableListOf<LocalDateTime>()
        var date = startDate
        while (!date.isAfter(endDate) && result.size < MAX_VISITS) {
            sortedTimes.forEach { time -> result += date.atTime(time) }
            date = date.plusDays(everyNDays.toLong())
        }
        return result.take(MAX_VISITS)
    }
}
