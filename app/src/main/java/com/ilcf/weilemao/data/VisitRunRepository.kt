package com.ilcf.weilemao.data

import android.location.Location
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.PhotoStorage

/** 这个地址的最后一张单结束了、钥匙还在手上：提醒还钥匙 */
data class KeyReturnHint(val addressId: Long, val clientName: String, val addressLabel: String)

/**
 * 上门执行流程的写操作。原则：每点一下就立刻写数据库，不依赖"保存"按钮。
 * 这样哪怕 App 在楼道里被系统杀掉，重新打开内容一样不少。
 */
class VisitRunRepository(
    database: AppDatabase,
    private val photoStorage: PhotoStorage,
) {
    private val visitDao = database.visitDao()
    private val checklistDao = database.checklistDao()
    private val statusDao = database.catVisitStatusDao()
    private val photoDao = database.photoDao()
    private val addressDao = database.addressDao()
    private val clientDao = database.clientDao()

    private fun now() = System.currentTimeMillis()

    /** 进入执行页：待上门 → 进行中。已经是进行中/已完成的不动 */
    suspend fun start(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        if (visit.status == VisitStatus.PENDING) {
            visitDao.update(visit.copy(status = VisitStatus.IN_PROGRESS, updatedAt = now()))
        }
    }

    /** 取消这次上门（已记录的内容保留，之后可以在详情页恢复） */
    suspend fun cancel(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        if (visit.status == VisitStatus.PENDING || visit.status == VisitStatus.IN_PROGRESS) {
            visitDao.update(visit.copy(status = VisitStatus.CANCELLED, updatedAt = now()))
        }
    }

    /**
     * 撤回为待上门（手滑点错"开始上门"时用）。
     * 只有什么都还没记录时才允许：没打卡、没勾任何项、没填猫咪状态、没拍照。返回是否撤回成功。
     */
    suspend fun revertToPending(visitId: Long): Boolean {
        val visit = visitDao.getById(visitId) ?: return false
        if (visit.status != VisitStatus.IN_PROGRESS) return false
        val nothingRecorded = visit.actualArrivalAt == null &&
            checklistDao.getVisitItems(visitId).none { it.isDone || it.undoneReason.isNotBlank() } &&
            statusDao.getByVisit(visitId).none { it.seen != null || it.note.isNotBlank() } &&
            photoDao.getByVisit(visitId).isEmpty()
        if (!nothingRecorded) return false
        visitDao.update(visit.copy(status = VisitStatus.PENDING, updatedAt = now()))
        return true
    }

    /** 到达打卡：先记时间（立刻写），位置拿到后再补 */
    suspend fun checkIn(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        visitDao.update(visit.copy(actualArrivalAt = now(), updatedAt = now()))
    }

    suspend fun saveArrivalLocation(visitId: Long, location: Location) {
        val visit = visitDao.getById(visitId) ?: return
        visitDao.update(
            visit.copy(arrivalLatitude = location.latitude, arrivalLongitude = location.longitude, updatedAt = now()),
        )
    }

    suspend fun setItemDone(item: VisitChecklistItem, done: Boolean) {
        checklistDao.updateVisitItem(
            item.copy(isDone = done, doneAt = if (done) now() else null, updatedAt = now()),
        )
    }

    suspend fun setItemReason(item: VisitChecklistItem, reason: String) {
        checklistDao.updateVisitItem(item.copy(undoneReason = reason, updatedAt = now()))
    }

    suspend fun saveCatStatus(status: CatVisitStatus) {
        statusDao.upsert(status.copy(updatedAt = now()))
    }

    suspend fun saveNote(visitId: Long, note: String) {
        val visit = visitDao.getById(visitId) ?: return
        visitDao.update(visit.copy(note = note, updatedAt = now()))
    }

    /**
     * 照片已经存好文件了，这里写数据库。
     * 如果是从某个"需拍照"的检查项拍的，顺手把那一项勾上。
     */
    suspend fun addPhoto(photo: Photo): Long {
        val time = now()
        // 报告最多放 9 张：已经满了的话，新照片默认不进报告（可以在执行页里手动换）
        val includedCount = photoDao.getByVisit(photo.visitId).count { it.includeInReport }
        val include = photo.includeInReport && includedCount < MAX_REPORT_PHOTOS
        val id = photoDao.insert(photo.copy(includeInReport = include, createdAt = time, updatedAt = time))
        val itemId = photo.checklistItemId
        if (itemId != null) {
            checklistDao.getVisitItems(photo.visitId).firstOrNull { it.id == itemId }?.let { item ->
                if (!item.isDone) setItemDone(item, true)
            }
        }
        return id
    }

    suspend fun updatePhoto(photo: Photo) {
        photoDao.update(photo.copy(updatedAt = now()))
    }

    /** 设置这张照片进不进报告。要放进去但已经满 9 张时不改，返回 false */
    suspend fun setIncludeInReport(photo: Photo, include: Boolean): Boolean {
        if (include && !photo.includeInReport) {
            val includedCount = photoDao.getByVisit(photo.visitId).count { it.includeInReport }
            if (includedCount >= MAX_REPORT_PHOTOS) return false
        }
        photoDao.update(photo.copy(includeInReport = include, updatedAt = now()))
        return true
    }

    /** 删照片：数据库记录和文件都删 */
    suspend fun deletePhoto(photo: Photo) {
        photoDao.delete(photo)
        photoStorage.delete(photo.filePath)
    }

    /** 批量删照片（照片管理页）：记录和 App 里的文件一起删；相册里的那份不动 */
    suspend fun deletePhotos(photos: List<Photo>) {
        if (photos.isEmpty()) return
        photos.map { it.id }.chunked(500).forEach { photoDao.deleteByIds(it) }
        photos.forEach { photoStorage.delete(it.filePath) }
    }

    /**
     * 结束上门：记离开时间，状态 → 已完成。
     * 已完成的单回来修改后再"结束"，不覆盖原来的离开时间。
     */
    suspend fun finish(visitId: Long): KeyReturnHint? {
        val visit = visitDao.getById(visitId) ?: return null
        val time = now()
        visitDao.update(
            visit.copy(
                status = VisitStatus.COMPLETED,
                actualDepartureAt = visit.actualDepartureAt ?: time,
                updatedAt = time,
            ),
        )
        // 只在"第一次结束"时检查钥匙（回来修改记录再结束的，不重复提醒）
        if (visit.status != VisitStatus.IN_PROGRESS) return null
        val address = addressDao.getById(visit.addressId) ?: return null
        if (address.keyStatus != KeyStatus.RECEIVED) return null
        if (visitDao.countActiveByAddress(address.id) > 0) return null
        val clientName = clientDao.getById(visit.clientId)?.name.orEmpty()
        return KeyReturnHint(address.id, clientName, address.label.ifBlank { address.fullAddress })
    }

    suspend fun markReportGenerated(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        visitDao.update(visit.copy(reportGeneratedAt = now(), updatedAt = now()))
    }

    companion object {
        /** 服务报告里最多放几张照片（九宫格） */
        const val MAX_REPORT_PHOTOS = 9
    }
}
