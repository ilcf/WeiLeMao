package com.ilcf.weilemao.util

import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitStatus

/**
 * 时间冲突检测。两张单的时间段 [开始, 开始+时长) 有重叠就算冲突。
 * 已取消的单不参与。
 *
 * 例：A 09:00–10:00，B 09:30–10:30 → 冲突；A 09:00–10:00，B 10:00–11:00 → 不冲突（刚好接上）。
 */
object ConflictDetector {

    private fun Visit.endMillis(): Long = plannedStart + durationMinutes * 60_000L

    /** 一组单里所有有冲突的单的 id */
    fun conflictingIds(visits: List<Visit>): Set<Long> {
        val active = visits.filter { it.status != VisitStatus.CANCELLED }.sortedBy { it.plannedStart }
        val result = mutableSetOf<Long>()
        for (i in active.indices) {
            val a = active[i]
            val aEnd = a.endMillis()
            for (j in i + 1 until active.size) {
                val b = active[j]
                // 已按开始时间排好序：b 开始时 a 已经结束，后面的更不可能和 a 重叠
                if (b.plannedStart >= aEnd) break
                result += a.id
                result += b.id
            }
        }
        return result
    }

    /** 和某个时间段重叠的单（新建/编辑时提示用）。excludeId：编辑时排除自己 */
    fun overlapping(
        startMillis: Long,
        durationMinutes: Int,
        others: List<Visit>,
        excludeId: Long? = null,
    ): List<Visit> {
        val end = startMillis + durationMinutes * 60_000L
        return others.filter {
            it.id != excludeId &&
                it.status != VisitStatus.CANCELLED &&
                it.plannedStart < end &&
                startMillis < it.endMillis()
        }
    }
}
