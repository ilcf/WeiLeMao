package com.ilcf.weilemao.ui.screen.address

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.DeleteResult
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.util.LocationHelper
import kotlinx.coroutines.launch

data class AddressForm(
    val label: String = "",
    val fullAddress: String = "",
    val unitDetail: String = "",
    val entryNotes: String = "",
    val keyStatus: KeyStatus = KeyStatus.NOT_HANDED_OVER,
    val keyStorageNote: String = "",
    val doorCode: String = "",
    val homeNotes: String = "",
    /** GPS 原始坐标（WGS-84），现场"用当前位置校准"得到 */
    val latitude: Double? = null,
    val longitude: Double? = null,
)

private fun Address.toForm() = AddressForm(
    label = label,
    fullAddress = fullAddress,
    unitDetail = unitDetail,
    entryNotes = entryNotes,
    keyStatus = keyStatus,
    keyStorageNote = keyStorageNote,
    doorCode = doorCode,
    homeNotes = homeNotes,
    latitude = latitude,
    longitude = longitude,
)

/** 地址新建/编辑。addressId = 0 是新建 */
class AddressEditViewModel(
    private val clientId: Long,
    private val addressId: Long,
    private val repository: ProfileRepository,
    addressDao: AddressDao,
    private val locationHelper: LocationHelper,
) : ViewModel() {

    var locating by mutableStateOf(false)
        private set

    val isNew = addressId == 0L

    var form by mutableStateOf(AddressForm())
        private set

    private var savedForm = AddressForm()
    private var original: Address? = null

    var loaded by mutableStateOf(isNew)
        private set

    var addressError by mutableStateOf(false)
        private set

    var saving by mutableStateOf(false)
        private set

    var message by mutableStateOf<String?>(null)
        private set

    val hasChanges: Boolean get() = form != savedForm

    init {
        if (!isNew) {
            viewModelScope.launch {
                addressDao.getById(addressId)?.let { address ->
                    original = address
                    form = address.toForm()
                    savedForm = form
                }
                loaded = true
            }
        }
    }

    fun update(transform: AddressForm.() -> AddressForm) {
        form = form.transform()
        if (form.fullAddress.isNotBlank()) addressError = false
    }

    /** 用表单当前内容拼出一个 Address（导航、复制时用，不用先保存） */
    fun currentAddress(): Address {
        val base = original ?: Address(clientId = clientId)
        return base.copy(
            label = form.label.trim(),
            fullAddress = form.fullAddress.trim(),
            unitDetail = form.unitDetail.trim(),
            entryNotes = form.entryNotes.trim(),
            keyStatus = form.keyStatus,
            keyStorageNote = form.keyStorageNote.trim(),
            doorCode = form.doorCode.trim(),
            homeNotes = form.homeNotes.trim(),
            latitude = form.latitude,
            longitude = form.longitude,
        )
    }

    fun save(onSaved: () -> Unit) {
        if (saving) return
        if (form.fullAddress.isBlank()) {
            addressError = true
            return
        }
        saving = true
        viewModelScope.launch {
            repository.saveAddress(currentAddress())
            savedForm = form
            saving = false
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            when (val result = repository.deleteAddress(addressId)) {
                DeleteResult.Deleted -> onDeleted()
                is DeleteResult.Blocked -> message = result.reason
            }
        }
    }

    /** 用当前位置校准坐标：站在客户家门口时用。拿到后填进表单，点保存才生效 */
    fun calibrateWithCurrentLocation() {
        if (locating) return
        viewModelScope.launch {
            locating = true
            val location = locationHelper.currentLocation()
            locating = false
            if (location != null) {
                form = form.copy(latitude = location.latitude, longitude = location.longitude)
                message = "已取到当前位置，记得点「保存」"
            } else {
                message = "没取到位置。检查一下定位开没开、有没有给 App 定位权限，到窗边或楼下再试试。"
            }
        }
    }

    fun clearCoordinates() {
        form = form.copy(latitude = null, longitude = null)
    }

    fun dismissMessage() {
        message = null
    }
}
