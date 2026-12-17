package com.ilcf.weilemao.ui.screen.backup

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.BackupManager
import com.ilcf.weilemao.data.BackupSummary
import com.ilcf.weilemao.data.CsvExporter
import com.ilcf.weilemao.data.RestoreException
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.util.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.ilcf.weilemao.util.CrashLogger
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * 备份与恢复页。
 * 用 SAF（系统的"选择保存位置/选择文件"界面）读写文件：不需要存储权限，用户想存哪就存哪。
 */
class BackupViewModel(
    private val appContext: Context,
    private val backupManager: BackupManager,
    private val csvExporter: CsvExporter,
    private val crashLogger: CrashLogger,
    settingsRepository: SettingsRepository,
    photoDao: PhotoDao,
    photoStorage: PhotoStorage,
) : ViewModel() {

    val lastBackupAt: StateFlow<Long?> = settingsRepository.observeLastBackupAt()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 上门照片一共几张、多大（勾选框旁边显示） */
    val visitPhotoStats: StateFlow<String> = photoDao.observeAllPaths()
        .map { paths -> "${paths.size} 张，约 ${PhotoStorage.formatSize(photoStorage.totalBytes(paths))}" }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** 备份时带不带上门照片。默认带（宁可大一点也别漏），想快速备份时取消勾选 */
    var includeVisitPhotos by mutableStateOf(true)

    /** 正在干活时的进度文字；null = 空闲 */
    var busyText by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    /** 恢复成功后的提示（关掉提示就重启 App） */
    var restoreDoneText by mutableStateOf<String?>(null)
        private set

    val busy: Boolean get() = busyText != null

    fun dismissMessage() {
        message = null
    }

    fun backupFileName() = backupManager.suggestedFileName()
    fun csvFileName() = csvExporter.suggestedFileName()

    /** 备份到用户选的位置 */
    fun backupTo(uri: Uri) = runBusy("正在备份…") {
        val summary = appContext.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            backupManager.writeBackup(out, includeVisitPhotos = includeVisitPhotos, onProgress = ::onPhotoProgress)
        } ?: error("打不开要保存的位置")
        message = "备份完成：${describe(summary)}"
    }

    /** 备份到缓存，然后交给分享面板（发到微信文件传输助手） */
    fun backupForShare(onReady: (File) -> Unit) = runBusy("正在备份…") {
        val (file, _) = backupManager.writeBackupToCache(includeVisitPhotos, ::onPhotoProgress)
        onReady(file)
    }

    fun exportCsvTo(uri: Uri) = runBusy("正在导出…") {
        val count = appContext.contentResolver.openOutputStream(uri, "wt")?.use { csvExporter.write(it) }
            ?: error("打不开要保存的位置")
        message = "已导出 $count 行"
    }

    fun exportCsvForShare(onReady: (File) -> Unit) = runBusy("正在导出…") {
        val (file, _) = csvExporter.writeToCache(appContext)
        onReady(file)
    }

    fun restoreFrom(uri: Uri) = runBusy("正在恢复，别退出…") {
        try {
            val summary = appContext.contentResolver.openInputStream(uri)?.use { backupManager.restore(it) }
                ?: error("打不开选的文件")
            restoreDoneText = "恢复完成：${describe(summary)}\n\nApp 会重新启动，让所有页面读到新数据。"
        } catch (e: RestoreException) {
            message = e.message
        }
    }

    fun latestAutoBackup(): File? = backupManager.latestAutoBackup()

    private fun onPhotoProgress(done: Int, total: Int) {
        busyText = "正在打包照片 $done / $total"
    }

    private fun describe(summary: BackupSummary) = buildString {
        append("${summary.clients} 个客户、${summary.visits} 张上门单、${summary.photos} 张照片")
        if (!summary.visitPhotosIncluded) {
            append("（这份备份没带上门照片")
            if (summary.missingPhotos > 0) append("，有 ${summary.missingPhotos} 张在这台手机上找不到")
            append("）")
        } else if (summary.missingPhotos > 0) {
            append("（有 ${summary.missingPhotos} 张照片文件找不到，已跳过）")
        }
    }

    private fun runBusy(startText: String, block: suspend () -> Unit) {
        if (busy) return
        busyText = startText
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                crashLogger.log(startText, e)
                message = "出错了：${e.message ?: e.javaClass.simpleName}"
            } finally {
                busyText = null
            }
        }
    }
}
