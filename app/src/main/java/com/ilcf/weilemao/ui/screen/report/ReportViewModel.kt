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
import com.ilcf.weilemao.util.ReportCat
import com.ilcf.weilemao.util.ReportData
import com.ilcf.weilemao.util.ReportRenderer
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.launch
import java.io.File

/**
 * 报告页：每次打开都按数据库里的最新记录生成一次长图，然后预览、分享。
 * 这里不改任何内容；要改照片、状态、备注，去「修改上门记录」，改完回来就是新的。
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

    var generating by mutableStateOf(true)
        private set
    /** 生成好的长图文件 */
    var reportFile by mutableStateOf<File?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        generate()
    }

    fun dismissMessage() {
        message = null
    }

    private fun generate(onDone: (File) -> Unit = {}) {
        generating = true
        viewModelScope.launch {
            try {
                val file = renderer.render(buildData())
                runRepository.markReportGenerated(visitId)
                reportFile = file
                onDone(file)
            } catch (e: Exception) {
                message = "生成报告失败：${e.message}"
            } finally {
                generating = false
            }
        }
    }

    /** 分享：图在就直接分享；万一被系统清掉了（放在缓存目录），就重新生成一次 */
    fun prepareShare(onReady: (File) -> Unit) {
        if (generating) return
        val file = reportFile
        if (file != null && file.exists()) onReady(file) else generate(onReady)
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
            .take(VisitRunRepository.MAX_REPORT_PHOTOS)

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
            note = visit.note.trim(),
            servicePerson = settingsRepository.servicePersonName(),
        )
    }
}
