package com.ilcf.weilemao.ui.screen.clients

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.DeleteResult
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Visit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 客户详情页上的一只猫：猫本身 + 头像照片 + 所在地址的标签 */
data class CatRow(
    val cat: Cat,
    val avatarPath: String?,
    val addressLabel: String,
)

data class ClientDetailUiState(
    /** false = 数据库还没返回第一批数据 */
    val loaded: Boolean = false,
    val client: Client? = null,
    val addresses: List<Address> = emptyList(),
    val cats: List<CatRow> = emptyList(),
    val visits: List<Visit> = emptyList(),
)

class ClientDetailViewModel(
    private val clientId: Long,
    clientDao: ClientDao,
    addressDao: AddressDao,
    catDao: CatDao,
    visitDao: VisitDao,
    checklistDao: ChecklistDao,
    private val repository: ProfileRepository,
) : ViewModel() {

    /**
     * combine：把 5 个数据库 Flow 合成一个页面状态。
     * 任何一个变了（比如刚改了猫的名字），整个页面状态自动重新算一遍。
     */
    val uiState: StateFlow<ClientDetailUiState> = combine(
        clientDao.observeById(clientId),
        addressDao.observeByClient(clientId),
        catDao.observeByClient(clientId),
        catDao.observePhotosByClient(clientId),
        visitDao.observeByClient(clientId),
    ) { client, addresses, cats, photos, visits ->
        // 照片已经按 sortOrder 排好，每只猫取第一张当头像
        val avatars = photos.groupBy { it.catId }.mapValues { (_, list) -> list.first().filePath }
        val labels = addresses.associate { it.id to it.label.ifBlank { it.fullAddress } }
        ClientDetailUiState(
            loaded = true,
            client = client,
            addresses = addresses,
            cats = cats.map { cat ->
                CatRow(cat = cat, avatarPath = avatars[cat.id], addressLabel = labels[cat.addressId].orEmpty())
            },
            visits = visits,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClientDetailUiState())

    val templates: StateFlow<List<ChecklistTemplate>> = checklistDao.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 要弹给用户看的提示（比如"不能删除"的原因），null = 不弹 */
    var message by mutableStateOf<String?>(null)
        private set

    fun dismissMessage() {
        message = null
    }

    fun setArchived(archived: Boolean) {
        viewModelScope.launch { repository.setClientArchived(clientId, archived) }
    }

    /**
     * 删除成功后不用手动返回：客户没了，uiState 里 client 变成 null，
     * 页面看到就会自己退出。
     */
    fun delete() {
        viewModelScope.launch {
            val result = repository.deleteClient(clientId)
            if (result is DeleteResult.Blocked) message = result.reason
        }
    }
}
