package com.ilcf.weilemao.ui.screen.photos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.util.GalleryHelper
import com.ilcf.weilemao.util.PhotoStorage
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一次上门的照片 */
data class PhotoGroup(
    val visitId: Long,
    /** 比如「12月28日 周日 · 张三 · 自己家」 */
    val title: String,
    val photos: List<Photo>,
)

data class PhotoManagerUiState(
    val loaded: Boolean = false,
    val groups: List<PhotoGroup> = emptyList(),
    val catNames: Map<Long, String> = emptyMap(),
    val totalCount: Int = 0,
    val totalSizeText: String = "",
) {
    val allPhotos: List<Photo> get() = groups.flatMap { it.photos }
}

/**
 * 照片管理：App 里所有的上门照片，按上门单分组。多选后批量保存到相册或删除。
 * 猫咪档案照不在这里（在猫咪编辑页管），免得批量删除时把头像删了。
 */
class PhotoManagerViewModel(
    photoDao: PhotoDao,
    private val catDao: CatDao,
    private val photoStorage: PhotoStorage,
    private val runRepository: VisitRunRepository,
) : ViewModel() {

    val uiState: StateFlow<PhotoManagerUiState> = photoDao.observeAllWithVisit()
        .map { rows ->
            val groups = rows.groupBy { it.photo.visitId }.map { (visitId, items) ->
                val first = items.first()
                PhotoGroup(
                    visitId = visitId,
                    title = "${TimeFormat.dateWithWeekday(TimeFormat.toLocalDate(first.plannedStart))} · " +
                        "${first.clientName} · ${first.addressLabel}",
                    photos = items.map { it.photo },
                )
            }
            val photos = rows.map { it.photo }
            val catIds = photos.mapNotNull { it.catId }.distinct()
            val catNames = if (catIds.isEmpty()) emptyMap() else catDao.getByIds(catIds).associate { it.id to it.name }
            PhotoManagerUiState(
                loaded = true,
                groups = groups,
                catNames = catNames,
                totalCount = photos.size,
                totalSizeText = PhotoStorage.formatSize(photoStorage.totalBytes(photos.map { it.filePath })),
            )
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoManagerUiState())

    /** 选中的照片 id；空 = 不在多选状态 */
    var selected by mutableStateOf<Set<Long>>(emptySet())
        private set
    val selecting: Boolean get() = selected.isNotEmpty()

    var busyText by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun dismissMessage() {
        message = null
    }

    fun toggle(photo: Photo) {
        selected = if (photo.id in selected) selected - photo.id else selected + photo.id
    }

    /** 一组全选；已经全选了就取消这一组 */
    fun toggleGroup(group: PhotoGroup) {
        val ids = group.photos.map { it.id }.toSet()
        selected = if (selected.containsAll(ids)) selected - ids else selected + ids
    }

    fun selectAll() {
        selected = uiState.value.allPhotos.map { it.id }.toSet()
    }

    fun clearSelection() {
        selected = emptySet()
    }

    private fun selectedPhotos(): List<Photo> = uiState.value.allPhotos.filter { it.id in selected }

    fun saveSelectedToGallery(context: Context) {
        val photos = selectedPhotos()
        if (photos.isEmpty() || busyText != null) return
        viewModelScope.launch {
            var ok = 0
            photos.forEachIndexed { index, photo ->
                busyText = "正在保存到相册 ${index + 1} / ${photos.size}"
                val name = "weilemao_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(photo.takenAt)) +
                    "_${photo.id}.jpg"
                if (GalleryHelper.saveImage(context, photoStorage.resolve(photo.filePath), name)) ok++
            }
            busyText = null
            clearSelection()
            message = if (ok == photos.size) {
                "已保存 $ok 张到相册「喂了猫」"
            } else {
                "保存了 $ok 张，${photos.size - ok} 张失败（可能文件找不到了）"
            }
        }
    }

    fun deleteSelected() {
        val photos = selectedPhotos()
        if (photos.isEmpty() || busyText != null) return
        viewModelScope.launch {
            busyText = "正在删除…"
            runRepository.deletePhotos(photos)
            busyText = null
            clearSelection()
            message = "已删除 ${photos.size} 张照片"
        }
    }
}
