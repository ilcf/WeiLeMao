package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import kotlinx.coroutines.flow.Flow

/** 模板列表的一行：模板 + 条目数 */
data class TemplateListItem(
    @Embedded val template: ChecklistTemplate,
    val itemCount: Int,
)

/** 检查清单：模板 + 上门单上的检查项 */
@Dao
interface ChecklistDao {

    // —— 模板 ——

    @Insert
    suspend fun insertTemplate(template: ChecklistTemplate): Long

    @Update
    suspend fun updateTemplate(template: ChecklistTemplate)

    @Delete
    suspend fun deleteTemplate(template: ChecklistTemplate)

    @Query("SELECT * FROM checklist_templates ORDER BY id")
    fun observeTemplates(): Flow<List<ChecklistTemplate>>

    @Query(
        """
        SELECT t.*,
            (SELECT COUNT(*) FROM checklist_template_items i WHERE i.templateId = t.id) AS itemCount
        FROM checklist_templates t
        ORDER BY t.id
        """,
    )
    fun observeTemplateList(): Flow<List<TemplateListItem>>

    @Query("SELECT * FROM checklist_templates WHERE id = :id")
    suspend fun getTemplateById(id: Long): ChecklistTemplate?

    // —— 模板条目 ——

    @Insert
    suspend fun insertTemplateItems(items: List<ChecklistTemplateItem>)

    @Update
    suspend fun updateTemplateItems(items: List<ChecklistTemplateItem>)

    @Delete
    suspend fun deleteTemplateItem(item: ChecklistTemplateItem)

    @Delete
    suspend fun deleteTemplateItems(items: List<ChecklistTemplateItem>)

    @Query("SELECT * FROM checklist_template_items WHERE templateId = :templateId ORDER BY sortOrder, id")
    fun observeTemplateItems(templateId: Long): Flow<List<ChecklistTemplateItem>>

    @Query("SELECT * FROM checklist_template_items WHERE templateId = :templateId ORDER BY sortOrder, id")
    suspend fun getTemplateItems(templateId: Long): List<ChecklistTemplateItem>

    // —— 上门单检查项 ——

    @Insert
    suspend fun insertVisitItems(items: List<VisitChecklistItem>)

    @Update
    suspend fun updateVisitItem(item: VisitChecklistItem)

    @Query("DELETE FROM visit_checklist_items WHERE visitId = :visitId")
    suspend fun deleteVisitItems(visitId: Long)

    @Query("SELECT * FROM visit_checklist_items WHERE visitId = :visitId ORDER BY sortOrder, id")
    fun observeVisitItems(visitId: Long): Flow<List<VisitChecklistItem>>

    @Query("SELECT * FROM visit_checklist_items WHERE visitId = :visitId ORDER BY sortOrder, id")
    suspend fun getVisitItems(visitId: Long): List<VisitChecklistItem>
}
