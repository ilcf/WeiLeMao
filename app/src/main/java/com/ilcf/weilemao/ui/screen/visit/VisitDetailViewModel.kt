package com.ilcf.weilemao.ui.screen.visit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime

data class VisitDetailUiState(
    val loaded: Boolean = false,
    val visit: Visit? = null,
    val client: Client? = null,
    val address: Address? = null,
    val cats: List<Cat> = emptyList(),
    val checklist: List<VisitChecklistItem> = emptyList(),
    /** 上门时拍的照片（待上门的单没有） */
    val photos: List<Photo> = emptyList(),
    /** 同一批的所有单（没有批次时为空） */
    val series: List<Visit> = emptyList(),
) {
    val pendingInSeries: List<Visit> get() = series.filter { it.status == VisitStatus.PENDING }

    /** 这一批待上门的单里出现过的时间点（如 09:00、18:00） */
    val seriesTimeSlots: List<LocalTime>
        get() = pendingInSeries
            .map { TimeFormat.toLocalTime(it.plannedStart).withSecond(0).withNano(0) }
            .distinct()
            .sorted()
}

@OptIn(ExperimentalCoroutinesApi::class)
class VisitDetailViewModel(
    visitId: Long,
    visitDao: VisitDao,
    clientDao: ClientDao,
    addressDao: AddressDao,
    catDao: CatDao,
    statusDao: CatVisitStatusDao,
    checklistDao: ChecklistDao,
    photoDao: PhotoDao,
    private val visitRepository: VisitRepository,
) : ViewModel() {

    private val id = visitId

    /**
     * 先监听这张单；拿到单之后，再根据它的客户、地址、批次去监听相关数据。
     * flatMapLatest：单变了（比如改了地址），就换成新的一组监听。
     */
    val uiState: StateFlow<VisitDetailUiState> = visitDao.observeById(visitId)
        .flatMapLatest { visit ->
            if (visit == null) {
                flowOf(VisitDetailUiState(loaded = true))
            } else {
                combine(
                    clientDao.observeById(visit.clientId),
                    addressDao.observeById(visit.addressId),
                    statusDao.observeByVisit(visitId),
                    checklistDao.observeVisitItems(visitId),
                    visit.seriesId?.let { visitDao.observeBySeries(it) } ?: flowOf(emptyList()),
                ) { client, address, statuses, items, series ->
                    val catIds = statuses.map { it.catId }
                    val catsById = catDao.getByIds(catIds).associateBy { it.id }
                    VisitDetailUiState(
                        loaded = true,
                        visit = visit,
                        client = client,
                        address = address,
                        cats = catIds.mapNotNull { catsById[it] },
                        checklist = items,
                        series = series,
                    )
                }.combine(photoDao.observeByVisit(visitId)) { state, photos ->
                    // combine 一次最多方便地合 5 个，照片单独再合一次
                    state.copy(photos = photos)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisitDetailUiState())

    val templates: StateFlow<List<ChecklistTemplate>> = checklistDao.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var message by mutableStateOf<String?>(null)
        private set

    fun dismissMessage() {
        message = null
    }

    fun cancel() {
        viewModelScope.launch { visitRepository.cancelVisit(id) }
    }

    /** 彻底删除。删完 visit 变成 null，页面会自动返回 */
    fun delete() {
        viewModelScope.launch { visitRepository.deleteVisit(id) }
    }

    fun restore() {
        viewModelScope.launch { visitRepository.restoreVisit(id) }
    }

    fun cancelSeries() {
        val seriesId = uiState.value.visit?.seriesId ?: return
        viewModelScope.launch {
            val count = visitRepository.cancelSeries(seriesId)
            message = "已取消这一批里 $count 张待上门的单"
        }
    }

    fun changeSeriesTime(fromTime: LocalTime?, newTime: LocalTime) {
        val seriesId = uiState.value.visit?.seriesId ?: return
        viewModelScope.launch {
            val count = visitRepository.changeSeriesTime(seriesId, fromTime, newTime)
            message = "已把 $count 张单改到 ${TimeFormat.time(newTime)}"
        }
    }
}
