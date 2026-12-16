package com.ilcf.weilemao.ui.screen.visit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.VisitInput
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.util.TimeFormat
import com.ilcf.weilemao.util.VisitSchedule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

data class BatchForm(
    val clientId: Long? = null,
    val addressId: Long? = null,
    val catIds: List<Long> = emptyList(),
    val templateId: Long? = null,
    val startDate: LocalDate = LocalDate.now(),
    /** 默认 9 天：今天 + 8 */
    val endDate: LocalDate = LocalDate.now().plusDays(8),
    /** 1 = 每天，2 = 隔一天，3 = 每 3 天 */
    val everyNDays: Int = 1,
    val times: List<LocalTime> = listOf(LocalTime.of(9, 0)),
    val durationMinutes: Int = SettingsRepository.DEFAULT_VISIT_DURATION,
    val note: String = "",
)

/**
 * 批量排期：选好客户、地址、猫、日期范围、频率、每天的时间点，
 * 下面实时预览会生成哪些单，可以去掉个别日期，确认后一次性生成。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BatchScheduleViewModel(
    initialClientId: Long,
    private val visitRepository: VisitRepository,
    private val settingsRepository: SettingsRepository,
    private val clientDao: ClientDao,
    private val addressDao: AddressDao,
    private val catDao: CatDao,
    private val checklistDao: ChecklistDao,
    visitDao: VisitDao,
) : ViewModel() {

    var form by mutableStateOf(BatchForm())
        private set
    private var savedForm = BatchForm()

    /** 预览里被去掉的时间点 */
    var excluded by mutableStateOf<Set<LocalDateTime>>(emptySet())
        private set

    var clientName by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    val hasChanges: Boolean get() = loaded && (form != savedForm || excluded.isNotEmpty())

    val clients: StateFlow<List<Client>> = clientDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val templates: StateFlow<List<ChecklistTemplate>> = checklistDao.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val addresses: StateFlow<List<Address>> = snapshotFlow { form.clientId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else addressDao.observeByClient(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val catsAtAddress: StateFlow<List<Cat>> = snapshotFlow { form.clientId to form.addressId }
        .flatMapLatest { (clientId, addressId) ->
            if (clientId == null || addressId == null) {
                flowOf(emptyList())
            } else {
                catDao.observeByClient(clientId).map { cats -> cats.filter { it.addressId == addressId && it.isActive } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 日期范围内已有的单（预览里标冲突用） */
    val existingInRange: StateFlow<List<VisitListItem>> = snapshotFlow { form.startDate to form.endDate }
        .flatMapLatest { (start, end) ->
            visitDao.observeListBetween(TimeFormat.startOfDay(start), TimeFormat.startOfDay(end.plusDays(1)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 按当前设置会生成的所有时间点（含被去掉的） */
    val preview: List<LocalDateTime>
        get() = VisitSchedule.generate(form.startDate, form.endDate, form.everyNDays, form.times)

    /** 真正会生成的数量 */
    val effectiveCount: Int get() = preview.count { it !in excluded }

    init {
        viewModelScope.launch {
            form = BatchForm(durationMinutes = settingsRepository.defaultVisitDuration())
            if (initialClientId != 0L) applyClient(initialClientId)
            savedForm = form
            loaded = true
        }
    }

    private suspend fun applyClient(clientId: Long) {
        val client = clientDao.getById(clientId) ?: return
        val address = addressDao.getByClient(clientId).firstOrNull()
        val cats = if (address != null) catDao.getActiveByAddress(address.id) else emptyList()
        val templateId = client.defaultTemplateId ?: checklistDao.observeTemplates().first().firstOrNull()?.id
        clientName = client.name
        form = form.copy(clientId = clientId, addressId = address?.id, catIds = cats.map { it.id }, templateId = templateId)
    }

    fun selectClient(clientId: Long) {
        viewModelScope.launch { applyClient(clientId) }
    }

    fun selectAddress(addressId: Long) {
        viewModelScope.launch {
            val cats = catDao.getActiveByAddress(addressId)
            form = form.copy(addressId = addressId, catIds = cats.map { it.id })
        }
    }

    fun toggleCat(catId: Long) {
        form = form.copy(catIds = if (catId in form.catIds) form.catIds - catId else form.catIds + catId)
    }

    fun update(transform: BatchForm.() -> BatchForm) {
        form = form.transform()
    }

    fun setRange(start: LocalDate, end: LocalDate) {
        form = form.copy(startDate = start, endDate = if (end.isBefore(start)) start else end)
    }

    fun addTime(time: LocalTime) {
        if (time !in form.times) form = form.copy(times = (form.times + time).sorted())
    }

    /** 至少保留一个时间点 */
    fun removeTime(time: LocalTime) {
        if (form.times.size > 1) form = form.copy(times = form.times - time)
    }

    fun toggleExcluded(dateTime: LocalDateTime) {
        excluded = if (dateTime in excluded) excluded - dateTime else excluded + dateTime
    }

    fun dismissMessage() {
        message = null
    }

    fun generate(onDone: (count: Int) -> Unit) {
        if (saving) return
        val clientId = form.clientId
        val addressId = form.addressId
        if (clientId == null) {
            message = "请先选择客户"
            return
        }
        if (addressId == null) {
            message = "请选择地址"
            return
        }
        val starts = preview.filter { it !in excluded }.map { TimeFormat.toMillis(it) }
        if (starts.isEmpty()) {
            message = "没有要生成的单，检查一下日期范围和时间点"
            return
        }
        saving = true
        viewModelScope.launch {
            visitRepository.createVisits(
                input = VisitInput(
                    clientId = clientId,
                    addressId = addressId,
                    catIds = form.catIds,
                    templateId = form.templateId,
                    durationMinutes = form.durationMinutes,
                    note = form.note,
                ),
                starts = starts,
                seriesId = UUID.randomUUID().toString(),
            )
            savedForm = form
            excluded = emptySet()
            saving = false
            onDone(starts.size)
        }
    }
}
