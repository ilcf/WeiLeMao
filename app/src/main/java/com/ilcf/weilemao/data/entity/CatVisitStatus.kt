package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import kotlinx.serialization.Serializable

/**
 * 某只猫在某次上门时的状态。
 *
 * 这张表同时承担"上门单关联了哪些猫"的作用：
 * 建单时每只猫插一条，所有状态字段都是 null（还没填），现场再逐项填。
 *
 * 主键是 (visitId, catId) 组合：同一张单里同一只猫只会有一条。
 * catId 外键是 NO_ACTION：有上门记录的猫删不掉，只能停用。
 */
@Entity(
    tableName = "cat_visit_status",
    primaryKeys = ["visitId", "catId"],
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
        ),
    ],
    indices = [Index("catId")],
)
@Serializable
data class CatVisitStatus(
    val visitId: Long,
    val catId: Long,
    val seen: SeenStatus? = null,
    val eating: EatingStatus? = null,
    val drinking: DrinkingStatus? = null,
    val toilet: ToiletStatus? = null,
    val vomit: VomitStatus? = null,
    val spirit: SpiritStatus? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
