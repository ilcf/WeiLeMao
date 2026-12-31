package com.ilcf.weilemao.remote

import kotlinx.serialization.Serializable

/*
 * 手机和电脑网页之间传的数据格式（JSON）。
 * 和数据库实体分开写：这样能决定哪些字段给网页看（门锁密码就不给），网页改了哪些字段也一清二楚。
 */

@Serializable
data class OptionDto(val value: String, val label: String)

@Serializable
data class TemplateOptionDto(val id: Long, val name: String)

/** 网页一打开先拿这个：下拉框、多选框的选项 */
@Serializable
data class MetaDto(
    val appName: String,
    val keyStatuses: List<OptionDto>,
    val genders: List<OptionDto>,
    val personalityTags: List<OptionDto>,
    val templates: List<TemplateOptionDto>,
)

@Serializable
data class ClientListItemDto(
    val id: Long,
    val name: String,
    val phone: String,
    val wechatNickname: String,
    val isArchived: Boolean,
    /** 名下的猫，逗号分隔 */
    val catNames: String,
)

@Serializable
data class ClientDto(
    val id: Long = 0,
    val name: String = "",
    val phone: String = "",
    val wechatNickname: String = "",
    val note: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val defaultTemplateId: Long? = null,
    val isArchived: Boolean = false,
)

/** 发给网页的地址：门锁密码只告诉"有没有"，不给内容 */
@Serializable
data class AddressDto(
    val id: Long,
    val clientId: Long,
    val label: String,
    val fullAddress: String,
    val unitDetail: String,
    val entryNotes: String,
    val keyStatus: String,
    val keyStorageNote: String,
    val hasDoorCode: Boolean,
    val homeNotes: String,
    val hasCoordinates: Boolean,
)

/**
 * 网页提交的地址。
 * doorCode：null = 不改（保持手机上原来的）；"" = 清除；其他 = 改成这个。
 */
@Serializable
data class AddressInDto(
    val id: Long = 0,
    val clientId: Long,
    val label: String = "",
    val fullAddress: String = "",
    val unitDetail: String = "",
    val entryNotes: String = "",
    val keyStatus: String = "NOT_HANDED_OVER",
    val keyStorageNote: String = "",
    val doorCode: String? = null,
    val homeNotes: String = "",
)

@Serializable
data class CatDto(
    val id: Long = 0,
    val clientId: Long = 0,
    val addressId: Long = 0,
    val name: String = "",
    val breed: String = "",
    val coatAndMarks: String = "",
    val gender: String = "UNKNOWN",
    val ageText: String = "",
    /** null = 不知道 */
    val isNeutered: Boolean? = null,
    val personalityTags: List<String> = emptyList(),
    val personalityNote: String = "",
    val foodType: String = "",
    val foodAmount: String = "",
    val mealsPerDay: String = "",
    val wetFoodNote: String = "",
    val medicineName: String = "",
    val medicineDose: String = "",
    val medicineMethod: String = "",
    val medicineTime: String = "",
    val vetName: String = "",
    val vetPhone: String = "",
    val note: String = "",
    val isActive: Boolean = true,
    /** 照片 id，第一张是头像（只出不进：照片用单独的接口上传、删除） */
    val photoIds: List<Long> = emptyList(),
)

@Serializable
data class ClientDetailDto(
    val client: ClientDto,
    val addresses: List<AddressDto>,
    val cats: List<CatDto>,
)

@Serializable
data class IdDto(val id: Long)

@Serializable
data class ArchiveDto(val archived: Boolean)

@Serializable
data class ErrorDto(val error: String)
