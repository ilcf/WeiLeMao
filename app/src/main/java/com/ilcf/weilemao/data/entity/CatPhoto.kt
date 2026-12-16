package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 猫咪档案照片（认猫用），和上门拍的 Photo 分开存。
 * sortOrder 最小的那张当头像。
 */
@Entity(
    tableName = "cat_photos",
    foreignKeys = [
        ForeignKey(
            entity = Cat::class,
            parentColumns = ["id"],
            childColumns = ["catId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("catId")],
)
@Serializable
data class CatPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val catId: Long,
    /** 相对 App 私有目录（filesDir）的路径，如 cat_photos/xxx.jpg；用 PhotoStorage.resolve() 换成真实文件 */
    val filePath: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
