package com.ilcf.weilemao.data

import com.ilcf.weilemao.data.dao.SettingDao
import com.ilcf.weilemao.data.entity.AppSetting
import com.ilcf.weilemao.data.entity.SettingKeys
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime

/**
 * 设置项的读写。数据库里存的都是字符串，这里负责转成数字、给默认值。
 * 以后的提醒时间也加在这里。
 */
class SettingsRepository(private val settingDao: SettingDao) {

    // —— 默认上门时长 ——

    fun observeDefaultVisitDuration(): Flow<Int> =
        settingDao.observeValue(SettingKeys.DEFAULT_VISIT_DURATION)
            .map { it?.toIntOrNull() ?: DEFAULT_VISIT_DURATION }

    suspend fun defaultVisitDuration(): Int =
        settingDao.getValue(SettingKeys.DEFAULT_VISIT_DURATION)?.toIntOrNull() ?: DEFAULT_VISIT_DURATION

    suspend fun setDefaultVisitDuration(minutes: Int) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.DEFAULT_VISIT_DURATION, value = minutes.toString()))
    }

    // —— 服务人称呼（报告落款） ——

    suspend fun servicePersonName(): String = settingDao.getValue(SettingKeys.SERVICE_PERSON_NAME).orEmpty()

    suspend fun setServicePersonName(name: String) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.SERVICE_PERSON_NAME, value = name.trim()))
    }

    // —— 提醒 ——

    fun observeRemindMinutesBefore(): Flow<Int> =
        settingDao.observeValue(SettingKeys.REMIND_MINUTES_BEFORE)
            .map { it?.toIntOrNull() ?: DEFAULT_REMIND_MINUTES }

    suspend fun remindMinutesBefore(): Int =
        settingDao.getValue(SettingKeys.REMIND_MINUTES_BEFORE)?.toIntOrNull() ?: DEFAULT_REMIND_MINUTES

    suspend fun setRemindMinutesBefore(minutes: Int) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.REMIND_MINUTES_BEFORE, value = minutes.toString()))
    }

    fun observeNightlySummaryTime(): Flow<LocalTime> =
        settingDao.observeValue(SettingKeys.NIGHTLY_SUMMARY_TIME).map { parseTime(it) }

    suspend fun nightlySummaryTime(): LocalTime = parseTime(settingDao.getValue(SettingKeys.NIGHTLY_SUMMARY_TIME))

    suspend fun setNightlySummaryTime(time: LocalTime) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.NIGHTLY_SUMMARY_TIME, value = TimeFormat.time(time)))
    }

    private fun parseTime(value: String?): LocalTime =
        value?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: DEFAULT_SUMMARY_TIME

    // —— 备份 ——

    /** 上次备份时间；从没备份过是 null */
    fun observeLastBackupAt(): Flow<Long?> =
        settingDao.observeValue(SettingKeys.LAST_BACKUP_AT).map { it?.toLongOrNull() }

    suspend fun setLastBackupAt(millis: Long) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.LAST_BACKUP_AT, value = millis.toString()))
    }

    companion object {
        const val DEFAULT_VISIT_DURATION = 60
        const val DEFAULT_REMIND_MINUTES = 60
        val DEFAULT_SUMMARY_TIME: LocalTime = LocalTime.of(21, 0)
    }
}
