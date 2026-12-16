package com.ilcf.weilemao.ui.screen.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.util.CrashLogger
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 设置页的 ViewModel。
 * 阶段 3：默认上门时长、模板管理入口、数据库状态、闪退记录。
 */
class SettingsViewModel(
    checklistDao: ChecklistDao,
    private val settingsRepository: SettingsRepository,
    private val crashLogger: CrashLogger,
) : ViewModel() {

    /** 模板数量。null 表示还没查完 */
    val templateCount: StateFlow<Int?> = checklistDao.observeTemplates()
        .map<_, Int?> { templates -> templates.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val defaultDuration: StateFlow<Int> = settingsRepository.observeDefaultVisitDuration()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsRepository.DEFAULT_VISIT_DURATION)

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

    fun clearCrashLog() {
        crashLogger.clear()
        crashLog = null
    }
}
