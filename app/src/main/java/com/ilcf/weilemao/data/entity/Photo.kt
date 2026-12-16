package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** 上门时拍的照片（已经画好水印）。 */
@Entity(
    tableName = "photos",
    foreignKeys = [
        ForeignKey(
            entity = Visit::class,
            parentColumns = ["id"],
            childColumns = ["visitId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = VisitChecklistItem::class,
            parentColumns = ["id"],
            childColumns = ["checklistItemId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = Cat::class,
            parentColumns = ["id"],
            childColumns = ["catId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("visitId"), Index("checklistItemId"), Index("catId")],
)
@Serializable
data class Photo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val visitId: Long,
    val checklistItemId: Long? = null,
    val catId: Long? = null,
    /** 相对 App 私有目录（filesDir）的路径；用 PhotoStorage.resolve() 换成真实文件 */
    val filePath: String,
    /** 拍摄时间；相册导入的用导入时间 */
    val takenAt: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** 画在图上的水印文字，留一份文本方便以后查 */
    val watermarkText: String = "",
    /** 是否从相册导入 */
    val fromGallery: Boolean = false,
    /** 是否放进服务报告 */
    val includeInReport: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
