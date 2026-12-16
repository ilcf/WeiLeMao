package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 设置项，键值对形式存在数据库里。
 * 好处：阶段 5 做备份时，设置会跟着 data.json 一起导出，不用单独处理。
 * 值统一存成字符串，读出来再转成数字/时间。
 */
@Entity(tableName = "app_settings")
@Serializable
data class AppSetting(
    @PrimaryKey val settingKey: String,
    val value: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

/** 所有设置项的键名集中在这里，避免到处手写字符串写错。 */
object SettingKeys {
    /** 服务人称呼（报告落款） */
    const val SERVICE_PERSON_NAME = "service_person_name"

    /** 上门前提前多少分钟提醒，默认 60 */
    const val REMIND_MINUTES_BEFORE = "remind_minutes_before"

    /** 每晚汇总提醒时间，格式 "21:00" */
    const val NIGHTLY_SUMMARY_TIME = "nightly_summary_time"

    /** 默认上门时长（分钟） */
    const val DEFAULT_VISIT_DURATION = "default_visit_duration"

    /** 上次备份时间（毫秒时间戳） */
    const val LAST_BACKUP_AT = "last_backup_at"
}
