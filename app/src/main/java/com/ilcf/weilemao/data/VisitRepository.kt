package com.ilcf.weilemao.data

import androidx.room.withTransaction
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.PhotoStorage
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalTime

/** 建单 / 改单时页面传进来的内容 */
data class VisitInput(
    val clientId: Long,
    val addressId: Long,
    /** 按显示顺序 */
    val catIds: List<Long>,
    val templateId: Long?,
    val durationMinutes: Int,
    val note: String,
)

/**
 * 上门单的写操作。
 *
 * 建一张单 = 写三样东西（放在一个事务里）：
 * 1. visits 表一行
 * 2. 每只猫一行空的 cat_visit_status（现场再填状态；这张表也记录了"这张单有哪几只猫"）
 * 3. 从模板复制出检查项；"按猫展开"的条目每只猫一条，如"花花：添干粮"
 */
class VisitRepository(
    private val database: AppDatabase,
    private val photoStorage: PhotoStorage,
) {

    private val visitDao = database.visitDao()
    private val catDao = database.catDao()
    private val statusDao = database.catVisitStatusDao()
    private val checklistDao = database.checklistDao()

    private fun now() = System.currentTimeMillis()

    /** 一次建多张（批量排期）。seriesId 不为空时这批单共享它，以后可整批操作 */
    suspend fun createVisits(input: VisitInput, starts: List<Long>, seriesId: String? = null): List<Long> {
        if (starts.isEmpty()) return emptyList()
        val time = now()
        val cats = loadCats(input.catIds)
        val templateItems = loadTemplateItems(input.templateId)

        return database.withTransaction {
            starts.map { start ->
                val visitId = visitDao.insert(
                    Visit(
                        clientId = input.clientId,
                        addressId = input.addressId,
                        plannedStart = start,
                        durationMinutes = input.durationMinutes,
                        note = input.note.trim(),
                        seriesId = seriesId,
                        templateId = input.templateId,
                        createdAt = time,
                        updatedAt = time,
                    ),
                )
                statusDao.insertAll(
                    cats.map { CatVisitStatus(visitId = visitId, catId = it.id, createdAt = time, updatedAt = time) },
                )
                checklistDao.insertVisitItems(buildChecklist(visitId, templateItems, cats, time))
                visitId
            }
        }
    }

    suspend fun createVisit(input: VisitInput, start: Long): Long = createVisits(input, listOf(start)).first()

    /**
     * 修改一张"待上门"的单。已开始/已完成/已取消的单不让改，返回 false。
     * 猫或模板变了，就按新的猫和模板重新生成检查项。
     */
    suspend fun updatePendingVisit(visitId: Long, input: VisitInput, start: Long): Boolean {
        val visit = visitDao.getById(visitId) ?: return false
        if (visit.status != VisitStatus.PENDING) return false

        val time = now()
        val oldCatIds = statusDao.getByVisit(visitId).map { it.catId }.toSet()
        val newCatIds = input.catIds.toSet()
        val catsChanged = oldCatIds != newCatIds
        val templateChanged = visit.templateId != input.templateId
        val cats = loadCats(input.catIds)
        val templateItems = loadTemplateItems(input.templateId)
        // 模板如果已经被删了，就不重新生成检查项（不然这张单的检查项会被清空），保留原来的
        val templateGone = input.templateId != null && checklistDao.getTemplateById(input.templateId) == null

        database.withTransaction {
            visitDao.update(
                visit.copy(
                    addressId = input.addressId,
                    plannedStart = start,
                    durationMinutes = input.durationMinutes,
                    note = input.note.trim(),
                    templateId = input.templateId,
                    updatedAt = time,
                ),
            )
            if (catsChanged) {
                (oldCatIds - newCatIds).forEach { statusDao.delete(visitId, it) }
                statusDao.insertAll(
                    (newCatIds - oldCatIds).map {
                        CatVisitStatus(visitId = visitId, catId = it, createdAt = time, updatedAt = time)
                    },
                )
            }
            if ((catsChanged || templateChanged) && !templateGone) {
                checklistDao.deleteVisitItems(visitId)
                checklistDao.insertVisitItems(buildChecklist(visitId, templateItems, cats, time))
            }
        }
        return true
    }

    /** 取消（只有待上门的能取消）。记录保留，不删除 */
    /**
     * 取消一张单（待上门、进行中都可以）。单不删除，显示为"已取消"，之后可以恢复。
     * 进行中的单取消后，已经记录的打卡、勾选、照片都保留；恢复后变回"待上门"，再点开始上门接着记。
     */
    suspend fun cancelVisit(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        if (visit.status == VisitStatus.PENDING || visit.status == VisitStatus.IN_PROGRESS) {
            visitDao.update(visit.copy(status = VisitStatus.CANCELLED, updatedAt = now()))
        }
    }

    /**
     * 彻底删除一张单（任何状态都可以）：单、检查项、猫咪状态、照片记录、App 里的照片文件全部删掉，不能恢复。
     * 已经存到手机相册的照片不受影响。
     */
    suspend fun deleteVisit(visitId: Long) {
        val photos = database.photoDao().getByVisit(visitId)
        database.withTransaction { visitDao.deleteById(visitId) }
        // 数据库删成功了再删文件；反过来的话，删库失败会留下"有记录没文件"的照片
        photos.forEach { photoStorage.delete(it.filePath) }
    }

    /** 误点取消了，恢复成待上门 */
    suspend fun restoreVisit(visitId: Long) {
        val visit = visitDao.getById(visitId) ?: return
        if (visit.status == VisitStatus.CANCELLED) {
            visitDao.update(visit.copy(status = VisitStatus.PENDING, updatedAt = now()))
        }
    }

    /**
     * 整批改时间：这一批里待上门的单，日期不变，时间改成 newTime。
     * fromTime 不为空时只改原来是这个时间点的（一天排了好几次时用，如只把 18:00 那档改成 19:00）。
     * 返回改了几张。
     */
    suspend fun changeSeriesTime(seriesId: String, fromTime: LocalTime?, newTime: LocalTime): Int {
        val time = now()
        val targets = visitDao.getPendingBySeries(seriesId).filter { visit ->
            fromTime == null || TimeFormat.toLocalTime(visit.plannedStart).withSecond(0).withNano(0) == fromTime
        }
        val updated = targets.map { visit ->
            val date = TimeFormat.toLocalDate(visit.plannedStart)
            visit.copy(plannedStart = TimeFormat.toMillis(date.atTime(newTime)), updatedAt = time)
        }
        visitDao.updateAll(updated)
        return updated.size
    }

    /** 整批取消：这一批里待上门的全部取消。返回取消了几张 */
    suspend fun cancelSeries(seriesId: String): Int {
        val time = now()
        val updated = visitDao.getPendingBySeries(seriesId).map {
            it.copy(status = VisitStatus.CANCELLED, updatedAt = time)
        }
        visitDao.updateAll(updated)
        return updated.size
    }

    private suspend fun loadCats(catIds: List<Long>): List<Cat> {
        if (catIds.isEmpty()) return emptyList()
        val byId = catDao.getByIds(catIds).associateBy { it.id }
        return catIds.mapNotNull { byId[it] }
    }

    private suspend fun loadTemplateItems(templateId: Long?): List<ChecklistTemplateItem> =
        if (templateId == null) emptyList() else checklistDao.getTemplateItems(templateId)

    /** 模板条目 → 这张单的检查项。按猫展开的条目给每只猫各生成一条 */
    private fun buildChecklist(
        visitId: Long,
        templateItems: List<ChecklistTemplateItem>,
        cats: List<Cat>,
        time: Long,
    ): List<VisitChecklistItem> {
        var order = 0
        return templateItems.flatMap { item ->
            if (item.perCat && cats.isNotEmpty()) {
                cats.map { cat ->
                    VisitChecklistItem(
                        visitId = visitId,
                        text = "${cat.name}：${item.text}",
                        catId = cat.id,
                        sortOrder = order++,
                        requiresPhoto = item.requiresPhoto,
                        createdAt = time,
                        updatedAt = time,
                    )
                }
            } else {
                listOf(
                    VisitChecklistItem(
                        visitId = visitId,
                        text = item.text,
                        sortOrder = order++,
                        requiresPhoto = item.requiresPhoto,
                        createdAt = time,
                        updatedAt = time,
                    ),
                )
            }
        }
    }
}
