package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 猫咪档案。不再服务的猫把 isActive 设为 false（停用），不删除。
 *
 * 外键说明：
 * - clientId：删客户时连带删猫（CASCADE）。
 * - addressId：没写 onDelete，默认是 NO_ACTION，
 *   意思是"地址下面还有猫，就不让删这个地址"，防止误删。
 */
@Entity(
    tableName = "cats",
    foreignKeys = [
        ForeignKey(
            entity = Client::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Address::class,
            parentColumns = ["id"],
            childColumns = ["addressId"],
        ),
    ],
    indices = [Index("clientId"), Index("addressId")],
)
@Serializable
data class Cat(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val addressId: Long,
    val name: String,
    val breed: String = "",
    /** 花色与认猫特征，多猫家庭用来区分长得像的猫 */
    val coatAndMarks: String = "",
    val gender: CatGender = CatGender.UNKNOWN,
    /** 年龄用文字记，比如"约 3 岁""2023 年春天生" */
    val ageText: String = "",
    /** 是否绝育；null = 不清楚 */
    val isNeutered: Boolean? = null,
    val personalityTags: Set<PersonalityTag> = emptySet(),
    val personalityNote: String = "",

    // —— 喂食说明 ——
    val foodType: String = "",
    val foodAmount: String = "",
    val mealsPerDay: String = "",
    /** 罐头/冻干怎么给 */
    val wetFoodNote: String = "",

    // —— 喂药说明（可选） ——
    val medicineName: String = "",
    val medicineDose: String = "",
    val medicineMethod: String = "",
    val medicineTime: String = "",

    // —— 常去宠物医院 ——
    val vetName: String = "",
    val vetPhone: String = "",

    val note: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
