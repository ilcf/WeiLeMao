package com.ilcf.weilemao.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 时间显示。数据库存毫秒时间戳，显示时按手机本地时区转换。 */
object TimeFormat {

    private val shortFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** 例：1月28日 09:00 */
    fun short(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(shortFormatter)

    /** 例：2027-01-28 09:00:00 */
    fun full(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fullFormatter)
}
