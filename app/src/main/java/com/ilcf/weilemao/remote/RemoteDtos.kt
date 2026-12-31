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
    /** 上门单状态：PENDING/IN_PROGRESS/COMPLETED/CANCELLED 和中文 */
    val visitStatuses: List<OptionDto>,
    /** 设置里的默认上门时长（分钟），新建上门单时用 */
    val defaultDurationMinutes: Int,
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

// ———————————————— 上门单（第二批） ————————————————
// 日期一律 "2027-01-28"，时间一律 "09:00"，时间点 "2027-01-28T09:00"（都是手机本地时间）

/** 日历和当天列表里的一张单 */
@Serializable
data class VisitItemDto(
    val id: Long,
    val clientId: Long,
    val clientName: String,
    val addressId: Long,
    val addressLabel: String,
    val date: String,
    val time: String,
    val endTime: String,
    val durationMinutes: Int,
    val status: String,
    val statusLabel: String,
    /** 这张单的猫，顿号分隔 */
    val catNames: String,
    val seriesId: String?,
    val note: String,
    /** 和别的单时间重叠（已取消的不算） */
    val conflict: Boolean,
)

/** 点开一张单看到的内容 */
@Serializable
data class VisitDetailDto(
    val visit: VisitItemDto,
    val catIds: List<Long>,
    val templateId: Long?,
    val templateName: String?,
    /** 实际到达、离开时间（"1月28日 09:05"），没有就是 null */
    val arrivedAt: String?,
    val departedAt: String?,
    /** 同一批里还没上门的张数（不是批量排期的单为 0） */
    val seriesPendingCount: Int,
    /** 同一批里还没上门的单用到的时间点，如 ["09:00","18:00"] */
    val seriesTimes: List<String>,
)

/** 网页提交的一张单。id = 0 是新建，否则是修改（只有待上门的能改） */
@Serializable
data class VisitInDto(
    val id: Long = 0,
    val clientId: Long,
    val addressId: Long,
    val catIds: List<Long> = emptyList(),
    val templateId: Long? = null,
    val date: String,
    val time: String,
    val durationMinutes: Int,
    val note: String = "",
)

/** 批量排期：先让手机算出有哪些时间点 */
@Serializable
data class ScheduleInDto(
    val startDate: String,
    val endDate: String,
    val everyNDays: Int = 1,
    val times: List<String>,
)

@Serializable
data class ScheduleDto(
    val starts: List<String>,
    /** 超过上限被截断了 */
    val limited: Boolean,
    val max: Int,
)

/** 批量排期：确认后提交（网页上去掉的时间点已经不在 starts 里了） */
@Serializable
data class BatchInDto(
    val clientId: Long,
    val addressId: Long,
    val catIds: List<Long> = emptyList(),
    val templateId: Long? = null,
    val durationMinutes: Int,
    val note: String = "",
    val starts: List<String>,
)

/** 检查这些时间点和已有的单冲不冲突。excludeId：改单时排除自己 */
@Serializable
data class ConflictCheckInDto(
    val starts: List<String>,
    val durationMinutes: Int,
    val excludeId: Long? = null,
)

/** 有冲突的时间点，和它撞上的单（"09:00–10:00 张三"） */
@Serializable
data class ConflictDto(
    val start: String,
    val with: List<String>,
)

/** 整批改时间。fromTime 为空 = 这一批全部改 */
@Serializable
data class SeriesTimeInDto(
    val fromTime: String? = null,
    val newTime: String,
)

@Serializable
data class CountDto(val count: Int)
