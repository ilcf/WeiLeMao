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
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.TimeFormat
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
import java.time.LocalTime

data class VisitForm(
    val clientId: Long? = null,
    val addressId: Long? = null,
    /** 勾选的猫，按勾选顺序 */
    val catIds: List<Long> = emptyList(),
    val templateId: Long? = null,
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.of(9, 0),
    val durationMinutes: Int = SettingsRepository.DEFAULT_VISIT_DURATION,
    val note: String = "",
)

/**
 * 新建 / 编辑 / 复制上门单。
 *
 * 选客户 → 自动选第一个地址、勾上这个地址下所有在册的猫、选上客户的默认模板；
 * 换地址 → 重新勾上新地址的猫。都可以手动改。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitEditViewModel(
    private val visitId: Long,
    copyFromId: Long,
    initialClientId: Long,
    initialEpochDay: Long,
    private val visitRepository: VisitRepository,
    private val settingsRepository: SettingsRepository,
    private val clientDao: ClientDao,
    private val addressDao: AddressDao,
    private val catDao: CatDao,
    private val checklistDao: ChecklistDao,
    private val visitDao: VisitDao,
    private val statusDao: CatVisitStatusDao,
) : ViewModel() {

    val isEdit = visitId != 0L
    val isCopy = !isEdit && copyFromId != 0L

    var form by mutableStateOf(VisitForm())
        private set
    private var savedForm = VisitForm()

    var clientName by mutableStateOf<String?>(null)
        private set

    /** 编辑模式下：只有"待上门"的单能改 */
    var editable by mutableStateOf(true)
        private set

    var loaded by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    val hasChanges: Boolean get() = loaded && form != savedForm

    val clients: StateFlow<List<Client>> = clientDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val templates: StateFlow<List<ChecklistTemplate>> = checklistDao.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 当前客户的地址 */
    val addresses: StateFlow<List<Address>> = snapshotFlow { form.clientId }
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else addressDao.observeByClient(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 当前地址下的猫：在册的，加上这张单原来勾过的（哪怕后来停用了） */
    val catsAtAddress: StateFlow<List<Cat>> = snapshotFlow { form.clientId to form.addressId }
        .flatMapLatest { (clientId, addressId) ->
            if (clientId == null || addressId == null) {
                flowOf(emptyList())
            } else {
                catDao.observeByClient(clientId).map { cats ->
                    cats.filter { it.addressId == addressId && (it.isActive || it.id in savedForm.catIds) }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 选中那天已有的单（检查时间冲突用） */
    val dayVisits: StateFlow<List<VisitListItem>> = snapshotFlow { form.date }
        .flatMapLatest { date ->
            visitDao.observeListBetween(TimeFormat.startOfDay(date), TimeFormat.startOfDay(date.plusDays(1)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val startMillis: Long get() = TimeFormat.toMillis(form.date.atTime(form.time))

    /** 编辑时排除自己，其他和当前时间段重叠的单 */
    val excludeIdForConflict: Long? get() = if (isEdit) visitId else null

    init {
        viewModelScope.launch {
            when {
                isEdit -> visitDao.getById(visitId)?.let { visit ->
                    form = formFromVisit(visit)
                    clientName = clientDao.getById(visit.clientId)?.name
                    editable = visit.status == VisitStatus.PENDING
                }
                isCopy -> visitDao.getById(copyFromId)?.let { source ->
                    // 复制：内容都照搬，日期默认往后一天
                    val base = formFromVisit(source)
                    form = base.copy(date = base.date.plusDays(1))
                    clientName = clientDao.getById(source.clientId)?.name
                }
                else -> {
                    form = VisitForm(
                        date = if (initialEpochDay != 0L) LocalDate.ofEpochDay(initialEpochDay) else LocalDate.now(),
                        durationMinutes = settingsRepository.defaultVisitDuration(),
                    )
                    if (initialClientId != 0L) applyClient(initialClientId)
                }
            }
            savedForm = form
            loaded = true
        }
    }

    private suspend fun formFromVisit(visit: Visit): VisitForm {
        val dateTime = TimeFormat.toLocalDateTime(visit.plannedStart)
        return VisitForm(
            clientId = visit.clientId,
            addressId = visit.addressId,
            catIds = statusDao.getByVisit(visit.id).map { it.catId },
            templateId = visit.templateId,
            date = dateTime.toLocalDate(),
            time = dateTime.toLocalTime().withSecond(0).withNano(0),
            durationMinutes = visit.durationMinutes,
            note = visit.note,
        )
    }

    private suspend fun applyClient(clientId: Long) {
        val client = clientDao.getById(clientId) ?: return
        val address = addressDao.getByClient(clientId).firstOrNull()
        val cats = if (address != null) catDao.getActiveByAddress(address.id) else emptyList()
        val templateId = client.defaultTemplateId ?: checklistDao.observeTemplates().first().firstOrNull()?.id
        clientName = client.name
        form = form.copy(
            clientId = clientId,
            addressId = address?.id,
            catIds = cats.map { it.id },
            templateId = templateId,
        )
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

    fun update(transform: VisitForm.() -> VisitForm) {
        form = form.transform()
    }

    fun dismissMessage() {
        message = null
    }

    fun save(onSaved: (visitId: Long, isNew: Boolean) -> Unit) {
        if (saving || !editable) return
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
        saving = true
        viewModelScope.launch {
            val input = VisitInput(
                clientId = clientId,
                addressId = addressId,
                catIds = form.catIds,
                templateId = form.templateId,
                durationMinutes = form.durationMinutes,
                note = form.note,
            )
            if (isEdit) {
                val ok = visitRepository.updatePendingVisit(visitId, input, startMillis)
                saving = false
                if (ok) {
                    savedForm = form
                    onSaved(visitId, false)
                } else {
                    message = "这张单已经开始或结束了，不能再改"
                }
            } else {
                val newId = visitRepository.createVisit(input, startMillis)
                savedForm = form
                saving = false
                onSaved(newId, true)
            }
        }
    }
}
