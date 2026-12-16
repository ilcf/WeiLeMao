package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.ilcf.weilemao.data.entity.AppSetting
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingDao {

    @Upsert
    suspend fun upsert(setting: AppSetting)

    @Query("SELECT value FROM app_settings WHERE settingKey = :key")
    suspend fun getValue(key: String): String?

    @Query("SELECT value FROM app_settings WHERE settingKey = :key")
    fun observeValue(key: String): Flow<String?>

    @Query("SELECT * FROM app_settings")
    fun observeAll(): Flow<List<AppSetting>>
}
