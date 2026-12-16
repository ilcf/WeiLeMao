package com.ilcf.weilemao.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/**
 * 闪退记录器。
 *
 * 没有 Android Studio 就看不到实时日志，App 闪退了也不知道为什么。
 * 这里在 App 崩溃的瞬间把错误信息写进一个文件，下次打开 App 在"设置"里能查看、复制，
 * 发给我就能定位问题。只保留最近一次。
 */
class CrashLogger(private val context: Context) {

    private val file: File get() = File(context.filesDir, FILE_NAME)

    /** 在 Application.onCreate 里调用一次 */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { write(thread, throwable) }
            // 交还给系统原来的处理（弹出"已停止运行"、结束进程）
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** 没闪退、但后台出错了（比如提醒、备份失败）也记一笔，方便排查 */
    fun log(title: String, throwable: Throwable) {
        runCatching { write(Thread.currentThread(), throwable, title) }
    }

    fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear() {
        runCatching { file.delete() }
    }

    private fun write(thread: Thread, throwable: Throwable, title: String? = null) {
        val text = buildString {
            if (title != null) appendLine("【没闪退，后台出错】$title")
            appendLine("时间：${TimeFormat.full(System.currentTimeMillis())}")
            appendLine("App 版本：${versionName()}")
            appendLine("手机：${Build.MANUFACTURER} ${Build.MODEL}，Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
            appendLine("线程：${thread.name}")
            appendLine()
            append(throwable.stackTraceToString())
        }
        file.writeText(text)
    }

    @Suppress("DEPRECATION")
    private fun versionName(): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        info.versionName ?: "未知"
    }.getOrDefault("未知")

    companion object {
        private const val FILE_NAME = "last_crash.txt"
    }
}
