package com.ilcf.weilemao.util

import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.SeenStatus

/** 猫咪状态的文字表示（执行页"上次记录"、报告里用） */
object StatusText {

    /** 一行摘要，如：见到 · 进食吃光 · 饮水正常 · 排便正常 · 无呕吐 · 活泼。没填的项跳过 */
    fun summary(status: CatVisitStatus?): String {
        if (status == null) return "没有记录"
        val parts = listOfNotNull(
            status.seen?.label,
            status.eating?.let { "进食${it.label}" },
            status.drinking?.let { "饮水${it.label}" },
            status.toilet?.let { "排便${it.label}" },
            status.vomit?.let { if (it.isAbnormal) "有呕吐" else "无呕吐" },
            status.spirit?.let { "精神${it.label}" },
        )
        return if (parts.isEmpty()) "没有记录" else parts.joinToString(" · ")
    }

    /** 这只猫这次有没有异常（报告里标红、执行页提醒） */
    fun hasAbnormal(status: CatVisitStatus?): Boolean {
        if (status == null) return false
        return status.seen == SeenStatus.NOT_FOUND ||
            status.eating?.isAbnormal == true ||
            status.drinking?.isAbnormal == true ||
            status.toilet?.isAbnormal == true ||
            status.vomit?.isAbnormal == true ||
            status.spirit?.isAbnormal == true
    }

    /** 这只猫的状态有没有填（至少填了"是否见到"） */
    fun isFilled(status: CatVisitStatus?): Boolean = status?.seen != null
}
