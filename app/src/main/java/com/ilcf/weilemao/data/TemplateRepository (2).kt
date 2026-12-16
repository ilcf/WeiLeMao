package com.ilcf.weilemao.data

import androidx.room.withTransaction
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem

/**
 * 模板编辑页上的一条草稿。
 * key：界面上用来区分每一行的编号（已有条目用数据库 id，新加的用负数），调顺序时不会串。
 */
data class TemplateItemDraft(
    val key: Long,
    val existingId: Long?,
    val text: String,
    val requiresPhoto: Boolean,
    val perCat: Boolean,
)

/** 检查清单模板的写操作 */
class TemplateRepository(private val database: AppDatabase) {

    private val checklistDao = database.checklistDao()

    private fun now() = System.currentTimeMillis()

    /**
     * 保存模板和它的全部条目（一个事务）。templateId = 0 是新建。返回模板 id。
     * 改模板不影响已经建好的上门单——那些单的检查项是建单时复制过去的。
     */
    suspend fun saveTemplate(
        templateId: Long,
        name: String,
        items: List<TemplateItemDraft>,
        originalItems: List<ChecklistTemplateItem>,
    ): Long {
        val time = now()
        val cleanItems = items.filter { it.text.isNotBlank() }
        val keptIds = cleanItems.mapNotNull { it.existingId }.toSet()
        val removed = originalItems.filter { it.id !in keptIds }
        val originalById = originalItems.associateBy { it.id }

        return database.withTransaction {
            val id = if (templateId == 0L) {
                checklistDao.insertTemplate(ChecklistTemplate(name = name.trim(), createdAt = time, updatedAt = time))
            } else {
                val template = checklistDao.getTemplateById(templateId)
                    ?: ChecklistTemplate(id = templateId, name = name.trim(), createdAt = time)
                checklistDao.updateTemplate(template.copy(name = name.trim(), updatedAt = time))
                templateId
            }

            if (removed.isNotEmpty()) checklistDao.deleteTemplateItems(removed)

            val toInsert = mutableListOf<ChecklistTemplateItem>()
            val toUpdate = mutableListOf<ChecklistTemplateItem>()
            cleanItems.forEachIndexed { index, draft ->
                val original = draft.existingId?.let { originalById[it] }
                if (original == null) {
                    toInsert += ChecklistTemplateItem(
                        templateId = id,
                        text = draft.text.trim(),
                        requiresPhoto = draft.requiresPhoto,
                        perCat = draft.perCat,
                        sortOrder = index,
                        createdAt = time,
                        updatedAt = time,
                    )
                } else {
                    toUpdate += original.copy(
                        text = draft.text.trim(),
                        requiresPhoto = draft.requiresPhoto,
                        perCat = draft.perCat,
                        sortOrder = index,
                        updatedAt = time,
                    )
                }
            }
            if (toInsert.isNotEmpty()) checklistDao.insertTemplateItems(toInsert)
            if (toUpdate.isNotEmpty()) checklistDao.updateTemplateItems(toUpdate)
            id
        }
    }

    /** 删除模板（条目跟着删；把它设为默认模板的客户会变成"不设置"） */
    suspend fun deleteTemplate(templateId: Long) {
        val template = checklistDao.getTemplateById(templateId) ?: return
        checklistDao.deleteTemplate(template)
    }
}
