package com.ilcf.weilemao.data

import com.ilcf.weilemao.data.dao.SettingDao
import com.ilcf.weilemao.data.entity.AppSetting
import com.ilcf.weilemao.data.entity.SettingKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 设置项的读写。数据库里存的都是字符串，这里负责转成数字、给默认值。
 * 以后的提醒时间、服务人称呼也加在这里。
 */
class SettingsRepository(private val settingDao: SettingDao) {

    fun observeDefaultVisitDuration(): Flow<Int> =
        settingDao.observeValue(SettingKeys.DEFAULT_VISIT_DURATION)
            .map { it?.toIntOrNull() ?: DEFAULT_VISIT_DURATION }

    suspend fun defaultVisitDuration(): Int =
        settingDao.getValue(SettingKeys.DEFAULT_VISIT_DURATION)?.toIntOrNull() ?: DEFAULT_VISIT_DURATION

    suspend fun setDefaultVisitDuration(minutes: Int) {
        settingDao.upsert(AppSetting(settingKey = SettingKeys.DEFAULT_VISIT_DURATION, value = minutes.toString()))
    }

    companion object {
        const val DEFAULT_VISIT_DURATION = 60
    }
}
