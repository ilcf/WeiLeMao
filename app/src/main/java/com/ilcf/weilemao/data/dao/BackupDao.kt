package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.AppSetting
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatPhoto
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitChecklistItem

/**
 * 备份与恢复专用：整表读出、整表清空、整表写入。
 * 平时的页面不要用这里的方法。
 */
@Dao
interface BackupDao {

    // —— 读：备份时把每张表全部读出来 ——

    @Query("SELECT * FROM clients") suspend fun allClients(): List<Client>
    @Query("SELECT * FROM addresses") suspend fun allAddresses(): List<Address>
    @Query("SELECT * FROM cats") suspend fun allCats(): List<Cat>
    @Query("SELECT * FROM cat_photos") suspend fun allCatPhotos(): List<CatPhoto>
    @Query("SELECT * FROM checklist_templates") suspend fun allTemplates(): List<ChecklistTemplate>
    @Query("SELECT * FROM checklist_template_items") suspend fun allTemplateItems(): List<ChecklistTemplateItem>
    @Query("SELECT * FROM visits") suspend fun allVisits(): List<Visit>
    @Query("SELECT * FROM visit_checklist_items") suspend fun allVisitChecklistItems(): List<VisitChecklistItem>
    @Query("SELECT * FROM photos") suspend fun allPhotos(): List<Photo>
    @Query("SELECT * FROM cat_visit_status") suspend fun allCatVisitStatuses(): List<CatVisitStatus>
    @Query("SELECT * FROM app_settings") suspend fun allSettings(): List<AppSetting>

    // —— 清空：恢复时先删光。顺序是"先删孩子、再删父母"，不然外键会拦住 ——

    @Query("DELETE FROM photos") suspend fun clearPhotos()
    @Query("DELETE FROM cat_visit_status") suspend fun clearCatVisitStatuses()
    @Query("DELETE FROM visit_checklist_items") suspend fun clearVisitChecklistItems()
    @Query("DELETE FROM visits") suspend fun clearVisits()
    @Query("DELETE FROM cat_photos") suspend fun clearCatPhotos()
    @Query("DELETE FROM cats") suspend fun clearCats()
    @Query("DELETE FROM addresses") suspend fun clearAddresses()
    @Query("DELETE FROM clients") suspend fun clearClients()
    @Query("DELETE FROM checklist_template_items") suspend fun clearTemplateItems()
    @Query("DELETE FROM checklist_templates") suspend fun clearTemplates()
    @Query("DELETE FROM app_settings") suspend fun clearSettings()

    // —— 写：恢复时按"先父母、再孩子"的顺序写回去（id 原样保留，关系不会乱） ——

    @Insert suspend fun insertSettings(items: List<AppSetting>)
    @Insert suspend fun insertTemplates(items: List<ChecklistTemplate>)
    @Insert suspend fun insertTemplateItems(items: List<ChecklistTemplateItem>)
    @Insert suspend fun insertClients(items: List<Client>)
    @Insert suspend fun insertAddresses(items: List<Address>)
    @Insert suspend fun insertCats(items: List<Cat>)
    @Insert suspend fun insertCatPhotos(items: List<CatPhoto>)
    @Insert suspend fun insertVisits(items: List<Visit>)
    @Insert suspend fun insertVisitChecklistItems(items: List<VisitChecklistItem>)
    @Insert suspend fun insertCatVisitStatuses(items: List<CatVisitStatus>)
    @Insert suspend fun insertPhotos(items: List<Photo>)
}
