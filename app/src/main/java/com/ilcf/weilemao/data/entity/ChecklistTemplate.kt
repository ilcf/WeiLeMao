package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** 检查清单模板，比如"标准""喂药"。 */
@Entity(tableName = "checklist_templates")
@Serializable
data class ChecklistTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/**
 * 模板里的一条。
 *
 * perCat = true 表示"按猫展开"：建上门单时，这一条会给每只猫各复制一份，
 * 文本变成"给 XX 添干粮"这样。
 */
@Entity(
    tableName = "checklist_template_items",
    foreignKeys = [
        ForeignKey(
            entity = ChecklistTemplate::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE, // 删模板时，它的条目一起删
        ),
    ],
    indices = [Index("templateId")],
)
@Serializable
data class ChecklistTemplateItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val text: String,
    val requiresPhoto: Boolean = false,
    val perCat: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
