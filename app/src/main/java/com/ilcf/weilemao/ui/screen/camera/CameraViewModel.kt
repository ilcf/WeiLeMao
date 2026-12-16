package com.ilcf.weilemao.ui.screen.camera

import android.graphics.Bitmap
import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.util.LocationHelper
import com.ilcf.weilemao.util.PhotoStorage
import com.ilcf.weilemao.util.Watermark
import kotlinx.coroutines.launch

/**
 * 水印相机。拍到的图交给这里：拼水印文字 → 存文件 → 写数据库。
 * 进入时后台取一次位置给水印用；拿不到就不写 GPS。
 */
class CameraViewModel(
    private val visitId: Long,
    private val checklistItemId: Long,
    initialCatId: Long,
    private val visitDao: VisitDao,
    private val clientDao: ClientDao,
    private val addressDao: AddressDao,
    private val catDao: CatDao,
    private val statusDao: CatVisitStatusDao,
    private val checklistDao: ChecklistDao,
    private val runRepository: VisitRunRepository,
    private val photoStorage: PhotoStorage,
    private val locationHelper: LocationHelper,
) : ViewModel() {

    /** 从检查项进来的：拍一张就自动返回 */
    val singleShot = checklistItemId != 0L

    var cats by mutableStateOf<List<Cat>>(emptyList())
        private set
    var selectedCatId by mutableStateOf(initialCatId.takeIf { it != 0L })
        private set
    var itemText by mutableStateOf<String?>(null)
        private set
    var capturing by mutableStateOf(false)
        private set
    var shotCount by mutableIntStateOf(0)
        private set
    var lastPhotoPath by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var clientName = ""
    private var addressLabel = ""
    private var fullAddress = ""
    private var location: Location? = null

    init {
        viewModelScope.launch {
            val visit = visitDao.getById(visitId) ?: return@launch
            clientName = clientDao.getById(visit.clientId)?.name.orEmpty()
            addressDao.getById(visit.addressId)?.let {
                addressLabel = it.label
                fullAddress = it.fullAddress
            }
            val catIds = statusDao.getByVisit(visitId).map { it.catId }
            val byId = catDao.getByIds(catIds).associateBy { it.id }
            cats = catIds.mapNotNull { byId[it] }
            if (singleShot) {
                itemText = checklistDao.getVisitItems(visitId).firstOrNull { it.id == checklistItemId }?.text
            }
        }
        refreshLocation()
    }

    /** 拿到定位权限后再调一次 */
    fun refreshLocation() {
        viewModelScope.launch { locationHelper.currentLocation()?.let { location = it } }
    }

    fun selectCat(catId: Long?) {
        selectedCatId = catId
    }

    fun startCapture() {
        capturing = true
    }

    fun onCaptureError() {
        capturing = false
        message = "拍照失败，再试一次"
    }

    /**
     * 相机拍到图了（这个函数可能在后台线程被调用，里面只启动协程，安全）。
     * onSingleShotDone：从检查项进来的，存好后调用它返回执行页。
     */
    fun onCaptured(bitmap: Bitmap, rotationDegrees: Int, onSingleShotDone: () -> Unit) {
        viewModelScope.launch {
            val time = System.currentTimeMillis()
            val loc = location
            val catName = cats.firstOrNull { it.id == selectedCatId }?.name
            val lines = Watermark.buildLines(
                timeMillis = time,
                clientName = clientName,
                addressLabel = addressLabel,
                fullAddress = fullAddress,
                latitude = loc?.latitude,
                longitude = loc?.longitude,
                catName = catName,
                fromGallery = false,
            )
            val path = photoStorage.saveCameraPhoto(bitmap, rotationDegrees, lines)
            if (path == null) {
                capturing = false
                message = "照片保存失败，再试一次"
                return@launch
            }
            runRepository.addPhoto(
                Photo(
                    visitId = visitId,
                    checklistItemId = checklistItemId.takeIf { it != 0L },
                    catId = selectedCatId,
                    filePath = path,
                    takenAt = time,
                    latitude = loc?.latitude,
                    longitude = loc?.longitude,
                    watermarkText = lines.joinToString("\n"),
                    fromGallery = false,
                ),
            )
            shotCount++
            lastPhotoPath = path
            capturing = false
            if (singleShot) onSingleShotDone()
        }
    }

    fun dismissMessage() {
        message = null
    }
}
