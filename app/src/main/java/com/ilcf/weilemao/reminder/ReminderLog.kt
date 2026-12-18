package com.ilcf.weilemao.reminder

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 提醒记录：最近 40 条和提醒有关的事，用来查"提醒到底卡在哪一步"。
 *
 * 会记这几种：
 * - 「登记」：测试提醒登记进系统闹钟了（计划几点响）
 * - 「App 启动」：App 的进程从零启动（被系统杀掉后重新拉起、或者你手动打开）
 * - 「收到」：系统把"时间到了"送到了 App（和计划时间一比，就知道有没有被拖延）
 * - 「通知已发」：App 把通知交给系统了
 *
 * 用 commit() 同步写盘，不用 apply()：App 刚记完就被系统冻结或杀掉，记录也不会丢。
 * 存在本机（SharedPreferences），不进数据库、不进备份。
 */
class ReminderLog(context: Context) {

    private val prefs = context.getSharedPreferences("reminder_log", Context.MODE_PRIVATE)

    /** @param plannedAt 计划时间（有就写，用来算晚了多少）；0 = 没有 */
    @Synchronized
    fun record(event: String, plannedAt: Long = 0L) {
        val line = "${System.currentTimeMillis()}|$plannedAt|$event"
        val lines = (listOf(line) + raw()).take(MAX_LINES)
        prefs.edit().putString(KEY, lines.joinToString("\n")).commit()
    }

    fun count(): Int = raw().size

    fun clear() {
        prefs.edit().remove(KEY).commit()
    }

    /** 给人看的记录，最新的在前 */
    fun readable(): List<String> {
        val time = SimpleDateFormat("M/d HH:mm:ss", Locale.US)
        val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
        return raw().mapNotNull { line ->
            val parts = line.split("|", limit = 3)
            if (parts.size < 3) return@mapNotNull null
            val at = parts[0].toLongOrNull() ?: return@mapNotNull null
            val planned = parts[1].toLongOrNull() ?: 0L
            buildString {
                append(time.format(Date(at))).append("  ").append(parts[2])
                if (planned > 0) {
                    append("（计划 ").append(clock.format(Date(planned)))
                    val lateSeconds = (at - planned) / 1000
                    when {
                        lateSeconds < -1 -> append("）")
                        lateSeconds < 60 -> append("，准时）")
                        lateSeconds < 3600 -> append("，晚了 ${lateSeconds / 60} 分钟）")
                        else -> append("，晚了 ${lateSeconds / 3600} 小时 ${lateSeconds % 3600 / 60} 分）")
                    }
                }
            }
        }
    }

    private fun raw(): List<String> =
        prefs.getString(KEY, null)?.split("\n")?.filter { it.isNotBlank() }.orEmpty()

    private companion object {
        const val KEY = "lines"
        const val MAX_LINES = 40
    }
}
