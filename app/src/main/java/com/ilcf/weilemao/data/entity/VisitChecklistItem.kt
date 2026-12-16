package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 上门单上的检查项。建单时从模板复制过来，之后可以单独改，不影响模板。
 */
@Entity(
    tableName = "visit_checklist_items",
    foreignKeys = [
        ForeignKey(
            entity = Visit::class,
            parentColumns = ["id"],
            childColumns = ["visitId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Cat::class,
            parentColumns = ["id"],
            childColumns = ["catId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("visitId"), Index("catId")],
)
@Serializable
data class VisitChecklistItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val visitId: Long,
    val text: String,
    /** 按猫展开的条目才有值 */
    val catId: Long? = null,
    val sortOrder: Int = 0,
    val isDone: Boolean = false,
    val doneAt: Long? = null,
    /** 未完成原因/备注 */
    val undoneReason: String = "",
    val requiresPhoto: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
