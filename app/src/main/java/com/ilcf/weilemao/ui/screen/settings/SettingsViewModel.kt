package com.ilcf.weilemao.ui.screen.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.util.CrashLogger
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 设置页的 ViewModel。
 * 阶段 2：数据库状态 + 闪退记录。具体设置项后续阶段加。
 */
class SettingsViewModel(
    checklistDao: ChecklistDao,
    private val crashLogger: CrashLogger,
) : ViewModel() {

    /** 模板数量。null 表示还没查完 */
    val templateCount: StateFlow<Int?> = checklistDao.observeTemplates()
        .map<_, Int?> { templates -> templates.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    /** 最近一次闪退的记录，null = 没闪退过 */
    var crashLog by mutableStateOf(crashLogger.read())
        private set

    fun clearCrashLog() {
        crashLogger.clear()
        crashLog = null
    }
}
