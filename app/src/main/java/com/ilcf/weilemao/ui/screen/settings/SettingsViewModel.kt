package com.ilcf.weilemao.ui.screen.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.util.CrashLogger
import com.ilcf.weilemao.util.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * 设置页的 ViewModel。
 * 提醒权限、提醒时间、服务人称呼、默认上门时长、模板、备份入口、闪退记录。
 */
class SettingsViewModel(
    checklistDao: ChecklistDao,
    private val settingsRepository: SettingsRepository,
    private val crashLogger: CrashLogger,
    photoDao: PhotoDao,
    photoStorage: PhotoStorage,
) : ViewModel() {

    /** 照片管理入口的副标题：「123 张，约 80 MB」 */
    val photoStats: StateFlow<String> = photoDao.observeAllPaths()
        .map { paths ->
            if (paths.isEmpty()) "还没有上门照片" else "${paths.size} 张，约 ${PhotoStorage.formatSize(photoStorage.totalBytes(paths))}"
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    /** 模板数量。null 表示还没查完 */
    val templateCount: StateFlow<Int?> = checklistDao.observeTemplates()
        .map<_, Int?> { templates -> templates.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val defaultDuration: StateFlow<Int> = settingsRepository.observeDefaultVisitDuration()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_VISIT_DURATION)

    val remindMinutes: StateFlow<Int> = settingsRepository.observeRemindMinutesBefore()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_REMIND_MINUTES)

    val summaryTime: StateFlow<LocalTime> = settingsRepository.observeNightlySummaryTime()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_SUMMARY_TIME)

    val lastBackupAt: StateFlow<Long?> = settingsRepository.observeLastBackupAt()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 最近一次闪退的记录，null = 没闪退过 */
    var crashLog by mutableStateOf(crashLogger.read())
        private set

    /** 服务人称呼：输入框直接绑这个，每次改动写库 */
    var servicePerson by mutableStateOf("")
        private set

    init {
        viewModelScope.launch { servicePerson = settingsRepository.servicePersonName() }
    }

    fun updateServicePerson(value: String) {
        servicePerson = value
        viewModelScope.launch { settingsRepository.setServicePersonName(value) }
    }

    fun setDefaultDuration(minutes: Int) {
        viewModelScope.launch { settingsRepository.setDefaultVisitDuration(minutes) }
    }

    // 改了提前量、汇总时间，提醒调度器会自动发现并重排，这里只管写库
    fun setRemindMinutes(minutes: Int) {
        viewModelScope.launch { settingsRepository.setRemindMinutesBefore(minutes) }
    }

    fun setSummaryTime(time: LocalTime) {
        viewModelScope.launch { settingsRepository.setNightlySummaryTime(time) }
    }

    fun clearCrashLog() {
        crashLogger.clear()
        crashLog = null
    }
}
