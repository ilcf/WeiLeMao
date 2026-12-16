package com.ilcf.weilemao.ui.screen.clients

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.ClientListItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * 客户列表。
 *
 * 搜索框的文字用 mutableStateOf 存（输入框绑 Compose 状态最稳，不会丢字），
 * 再用 snapshotFlow 把它变成 Flow 去查数据库。
 * flatMapLatest：关键字一变，就丢掉旧的查询、换成新的查询。
 */
class ClientListViewModel(clientDao: ClientDao) : ViewModel() {

    var keyword by mutableStateOf("")
        private set

    var showArchived by mutableStateOf(false)
        private set

    /** null = 还在加载 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val clients: StateFlow<List<ClientListItem>?> =
        snapshotFlow { keyword.trim() to showArchived }
            .flatMapLatest { (key, archived) -> clientDao.observeListItems(key, archived) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun updateKeyword(value: String) {
        keyword = value
    }

    fun toggleShowArchived() {
        showArchived = !showArchived
    }
}
