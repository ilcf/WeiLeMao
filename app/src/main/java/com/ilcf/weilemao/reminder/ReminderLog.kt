package com.ilcf.weilemao.reminder

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 提醒记录：最近 20 次提醒"计划几点响、实际几点收到"。
 * 提醒不准时，看这里就知道是系统拖延了（实际比计划晚）、还是根本没收到（没有记录）。
 * 存在本机（SharedPreferences），不进数据库、不进备份。
 */
class ReminderLog(context: Context) {

    private val prefs = context.getSharedPreferences("reminder_log", Context.MODE_PRIVATE)

    fun record(type: String, plannedAt: Long, receivedAt: Long) {
        val line = "$receivedAt|$plannedAt|$type"
        val lines = (listOf(line) + raw()).take(MAX_LINES)
        prefs.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    /** 给人看的记录，最新的在前 */
    fun readable(): List<String> {
        val day = SimpleDateFormat("M/d", Locale.US)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US)
        return raw().mapNotNull { line ->
            val parts = line.split("|", limit = 3)
            if (parts.size < 3) return@mapNotNull null
            val received = parts[0].toLongOrNull() ?: return@mapNotNull null
            val planned = parts[1].toLongOrNull() ?: 0L
            val type = parts[2]
            buildString {
                append(day.format(Date(received))).append(" ").append(type).append("：")
                if (planned > 0) {
                    append("计划 ").append(time.format(Date(planned)))
                    append("，收到 ").append(time.format(Date(received)))
                    val lateSeconds = (received - planned) / 1000
                    append(
                        when {
                            lateSeconds < 60 -> "（准时）"
                            lateSeconds < 3600 -> "（晚了 ${lateSeconds / 60} 分钟）"
                            else -> "（晚了 ${lateSeconds / 3600} 小时 ${lateSeconds % 3600 / 60} 分）"
                        },
                    )
                } else {
                    append("收到 ").append(time.format(Date(received)))
                }
            }
        }
    }

    private fun raw(): List<String> =
        prefs.getString(KEY, null)?.split("\n")?.filter { it.isNotBlank() }.orEmpty()

    private companion object {
        const val KEY = "lines"
        const val MAX_LINES = 20
    }
}
