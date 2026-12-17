package com.ilcf.weilemao.ui.screen.visitrun

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import com.ilcf.weilemao.util.LocationHelper
import com.ilcf.weilemao.reminder.NotificationHelper
import com.ilcf.weilemao.util.PhotoStorage
import com.ilcf.weilemao.util.TimeFormat
import com.ilcf.weilemao.util.Watermark
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 这个地址上一次上门的记录（执行页"上次记录"卡片） */
data class LastRecord(
    val date: LocalDate,
    val statusByCat: Map<Long, CatVisitStatus>,
    val note: String,
)

data class VisitRunUiState(
    val loaded: Boolean = false,
    val visit: Visit? = null,
    val client: Client? = null,
    val address: Address? = null,
    val cats: List<Cat> = emptyList(),
    /** 猫 id → 头像相对路径 */
    val avatars: Map<Long, String> = emptyMap(),
    /** 猫 id → 本次状态 */
    val statuses: Map<Long, CatVisitStatus> = emptyMap(),
    val checklist: List<VisitChecklistItem> = emptyList(),
    val photos: List<Photo> = emptyList(),
)

/**
 * 上门执行页。所有操作立刻写库，页面只是把数据库里的内容显示出来。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VisitRunViewModel(
    private val visitId: Long,
    private val visitDao: VisitDao,
    clientDao: ClientDao,
    addressDao: AddressDao,
    private val catDao: CatDao,
    private val statusDao: CatVisitStatusDao,
    checklistDao: ChecklistDao,
    photoDao: PhotoDao,
    private val runRepository: VisitRunRepository,
    private val photoStorage: PhotoStorage,
    private val locationHelper: LocationHelper,
    private val notificationHelper: NotificationHelper,
    private val visitRepository: VisitRepository,
) : ViewModel() {

    val uiState: StateFlow<VisitRunUiState> = visitDao.observeById(visitId)
        .flatMapLatest { visit ->
            if (visit == null) {
                flowOf(VisitRunUiState(loaded = true))
            } else {
                combine(
                    clientDao.observeById(visit.clientId),
                    addressDao.observeById(visit.addressId),
                    statusDao.observeByVisit(visitId),
                    checklistDao.observeVisitItems(visitId),
                    photoDao.observeByVisit(visitId),
                ) { client, address, statuses, items, photos ->
                    val catIds = statuses.map { it.catId }
                    val catsById = catDao.getByIds(catIds).associateBy { it.id }
                    val avatars = catDao.getPhotosByClient(visit.clientId)
                        .sortedWith(compareBy({ it.sortOrder }, { it.id }))
                        .groupBy { it.catId }
                        .mapValues { (_, list) -> list.first().filePath }
                    VisitRunUiState(
                        loaded = true,
                        visit = visit,
                        client = client,
                        address = address,
                        cats = catIds.mapNotNull { catsById[it] },
                        avatars = avatars,
                        statuses = statuses.associateBy { it.catId },
                        checklist = items,
                        photos = photos,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisitRunUiState())

    var lastRecord by mutableStateOf<LastRecord?>(null)
        private set
    var locating by mutableStateOf(false)
        private set
    var importing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            // 进入执行页就算"进行中"（已完成的单回来修改时不变）
            runRepository.start(visitId)

            val visit = visitDao.getById(visitId) ?: return@launch
            val last = visitDao.getLastCompletedBefore(visit.addressId, visit.plannedStart)
            if (last != null && last.id != visitId) {
                lastRecord = LastRecord(
                    date = TimeFormat.toLocalDate(last.plannedStart),
                    statusByCat = statusDao.getByVisit(last.id).associateBy { it.catId },
                    note = last.note,
                )
            }
        }
    }

    fun dismissMessage() {
        message = null
    }

    /** 到达打卡：立刻记时间；然后后台取一次位置，拿到了再补上 */
    fun checkIn() {
        viewModelScope.launch {
            runRepository.checkIn(visitId)
            locating = true
            val location = locationHelper.currentLocation()
            locating = false
            if (location != null) {
                runRepository.saveArrivalLocation(visitId, location)
            } else {
                message = "已打卡。没取到位置（没给定位权限或信号不好），不影响使用。"
            }
        }
    }

    /*
     * 为什么要有下面两个"最新版本"表：
     * 写库是异步的，数据库的新值要过一小会儿才传回页面。如果刚打完备注马上点选项，
     * 用页面上的旧值去改，会把刚写的备注覆盖掉。所以每次修改都以"我自己最后写的那一版"为底。
     */
    // 检查项只缓存"原因"文字（会边打字边写库）；勾没勾以页面上看到的为准——
    // 因为相机那边拍完照也会自动勾选，缓存勾选状态反而会错
    private val latestReasons = mutableMapOf<Long, String>()
    private val latestStatuses = mutableMapOf<Long, CatVisitStatus>()

    fun toggleItem(item: VisitChecklistItem) {
        val base = item.copy(undoneReason = latestReasons[item.id] ?: item.undoneReason)
        viewModelScope.launch { runRepository.setItemDone(base, !item.isDone) }
    }

    fun setItemReason(item: VisitChecklistItem, reason: String) {
        latestReasons[item.id] = reason
        viewModelScope.launch { runRepository.setItemReason(item, reason) }
    }

    /** 改某只猫的状态，如 updateCatStatus(catId) { copy(eating = EatingStatus.ALL_EATEN) } */
    fun updateCatStatus(catId: Long, transform: CatVisitStatus.() -> CatVisitStatus) {
        val base = latestStatuses[catId]
            ?: uiState.value.statuses[catId]
            ?: CatVisitStatus(visitId = visitId, catId = catId)
        val updated = base.transform()
        latestStatuses[catId] = updated
        viewModelScope.launch { runRepository.saveCatStatus(updated) }
    }

    fun saveNote(note: String) {
        viewModelScope.launch { runRepository.saveNote(visitId, note) }
    }

    /** 从相册导入照片：水印标"相册导入"，时间用导入时间，不写 GPS */
    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val state = uiState.value
        val client = state.client ?: return
        val address = state.address ?: return
        viewModelScope.launch {
            importing = true
            var failed = 0
            uris.forEach { uri ->
                val time = System.currentTimeMillis()
                val lines = Watermark.buildLines(
                    timeMillis = time,
                    clientName = client.name,
                    addressLabel = address.label,
                    latitude = null,
                    longitude = null,
                    catName = null,
                    fromGallery = true,
                )
                val path = photoStorage.importVisitPhoto(uri, lines)
                if (path == null) {
                    failed++
                } else {
                    runRepository.addPhoto(
                        Photo(
                            visitId = visitId,
                            filePath = path,
                            takenAt = time,
                            watermarkText = lines.joinToString("\n"),
                            fromGallery = true,
                        ),
                    )
                }
            }
            importing = false
            if (failed > 0) message = "有 $failed 张照片导入失败"
        }
    }

    fun tagPhoto(photo: Photo, catId: Long?) {
        viewModelScope.launch { runRepository.updatePhoto(photo.copy(catId = catId)) }
    }

    fun setPhotoInReport(photo: Photo, include: Boolean) {
        viewModelScope.launch {
            if (!runRepository.setIncludeInReport(photo, include)) {
                message = "报告里最多放 ${VisitRunRepository.MAX_REPORT_PHOTOS} 张照片，先把别的照片设成「不进报告」"
            }
        }
    }

    fun deletePhoto(photo: Photo) {
        viewModelScope.launch { runRepository.deletePhoto(photo) }
    }

    fun revert(onReverted: () -> Unit) {
        viewModelScope.launch {
            if (runRepository.revertToPending(visitId)) {
                onReverted()
            } else {
                message = "已经有记录了，不能撤回。不打算上门的话，点 ⋮ 里的「取消这次上门」。"
            }
        }
    }

    /** 彻底删除。删完页面会自动返回（visit 变成 null） */
    fun delete() {
        viewModelScope.launch { visitRepository.deleteVisit(visitId) }
    }

    fun cancel(onCancelled: () -> Unit) {
        viewModelScope.launch {
            runRepository.cancel(visitId)
            onCancelled()
        }
    }

    fun finish(onFinished: () -> Unit) {
        viewModelScope.launch {
            runRepository.finish(visitId)?.let { hint ->
                notificationHelper.showKeyReturn(hint.addressId, hint.clientName, hint.addressLabel)
            }
            onFinished()
        }
    }
}
