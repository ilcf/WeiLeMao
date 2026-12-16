package com.ilcf.weilemao.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.dao.ChecklistDao
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * 设置页的 ViewModel。
 *
 * ViewModel 负责"准备页面要显示的数据"，页面（Composable）只管画。
 * 它在屏幕旋转、切深色模式时不会被销毁，数据不用重新查。
 *
 * 阶段 1 只用它验证数据库能正常打开、预置模板已写入。
 */
class SettingsViewModel(checklistDao: ChecklistDao) : ViewModel() {

    /**
     * 模板数量。null 表示还没查完。
     *
     * stateIn 把数据库的 Flow 变成 StateFlow：永远有一个"当前值"，页面随时能读。
     * WhileSubscribed(5_000)：页面不看了 5 秒后停止监听，省电。
     */
    val templateCount: StateFlow<Int?> = checklistDao.observeTemplates()
        .map<_, Int?> { templates -> templates.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )
}
