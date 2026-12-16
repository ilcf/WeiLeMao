package com.ilcf.weilemao.ui.screen.report

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.util.ReportCat
import com.ilcf.weilemao.util.ReportData
import com.ilcf.weilemao.util.ReportRenderer
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/**
 * 报告预览：选照片（最多 9 张）、改总备注、生成长图、分享。
 * 打开时自动生成一次；改了内容后要重新生成（分享时会自动重新生成）。
 */
class ReportViewModel(
    private val visitId: Long,
    private val visitDao: VisitDao,
    private val clientDao: ClientDao,
    private val catDao: CatDao,
    private val statusDao: CatVisitStatusDao,
    private val checklistDao: ChecklistDao,
    private val photoDao: PhotoDao,
    private val settingsRepository: SettingsRepository,
    private val runRepository: VisitRunRepository,
    private val renderer: ReportRenderer,
) : ViewModel() {

    val photos: StateFlow<List<Photo>> = photoDao.observeByVisit(visitId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var note by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set
    var generating by mutableStateOf(false)
        private set
    /** 最近一次生成的长图文件 */
    var reportFile by mutableStateOf<File?>(null)
        private set
    /** 生成之后又改过照片或备注 = 预览不是最新的 */
    var stale by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            note = visitDao.getById(visitId)?.note.orEmpty()
            // 默认选中前 9 张：超过 9 张的，后面的先取消选中
            val included = photoDao.getByVisit(visitId).filter { it.includeInReport }
            included.drop(MAX_PHOTOS).forEach { runRepository.updatePhoto(it.copy(includeInReport = false)) }
            loaded = true
            generate()
        }
    }

    fun togglePhoto(photo: Photo) {
        val selectedCount = photos.value.count { it.includeInReport }
        if (!photo.includeInReport && selectedCount >= MAX_PHOTOS) {
            message = "报告里最多放 $MAX_PHOTOS 张照片，先取消一张再选"
            return
        }
        stale = true
        viewModelScope.launch { runRepository.updatePhoto(photo.copy(includeInReport = !photo.includeInReport)) }
    }

    fun updateNote(value: String) {
        note = value
        stale = true
    }

    fun dismissMessage() {
        message = null
    }

    /** 生成长图；onDone 拿到文件（分享用） */
    fun generate(onDone: (File) -> Unit = {}) {
        if (generating) return
        generating = true
        viewModelScope.launch {
            try {
                runRepository.saveNote(visitId, note)
                val file = renderer.render(buildData())
                runRepository.markReportGenerated(visitId)
                reportFile = file
                stale = false
                onDone(file)
            } catch (e: Exception) {
                message = "生成报告失败：${e.message}"
            } finally {
                generating = false
            }
        }
    }

    /** 分享：预览是最新的就直接分享，不是就先重新生成 */
    fun prepareShare(onReady: (File) -> Unit) {
        val file = reportFile
        if (file != null && !stale && file.exists()) onReady(file) else generate(onReady)
    }

    private suspend fun buildData(): ReportData {
        val visit = visitDao.getById(visitId) ?: error("上门单不存在")
        val client = clientDao.getById(visit.clientId)
        val statuses = statusDao.getByVisit(visitId)
        val catsById = catDao.getByIds(statuses.map { it.catId }).associateBy { it.id }
        val avatars = catDao.getPhotosByClient(visit.clientId)
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
            .groupBy { it.catId }
            .mapValues { (_, list) -> list.first().filePath }
        val selectedPhotos = photoDao.getByVisit(visitId)
            .filter { it.includeInReport }
            .sortedBy { it.takenAt }
            .take(MAX_PHOTOS)

        return ReportData(
            visitId = visitId,
            clientName = client?.name.orEmpty(),
            date = TimeFormat.toLocalDate(visit.actualArrivalAt ?: visit.plannedStart),
            arrivalMillis = visit.actualArrivalAt,
            departureMillis = visit.actualDepartureAt,
            cats = statuses.mapNotNull { status ->
                catsById[status.catId]?.let { cat -> ReportCat(cat.name, avatars[cat.id], status) }
            },
            checklist = checklistDao.getVisitItems(visitId),
            photoPaths = selectedPhotos.map { it.filePath },
            note = note.trim(),
            servicePerson = settingsRepository.servicePersonName(),
        )
    }

    companion object {
        const val MAX_PHOTOS = 9
    }
}
