package com.ilcf.weilemao.ui.screen.cat

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.CatPhotoDraft
import com.ilcf.weilemao.data.DeleteResult
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatGender
import com.ilcf.weilemao.data.entity.CatPhoto
import com.ilcf.weilemao.data.entity.PersonalityTag
import com.ilcf.weilemao.util.PhotoStorage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CatForm(
    val name: String = "",
    val addressId: Long? = null,
    val breed: String = "",
    val coatAndMarks: String = "",
    val gender: CatGender = CatGender.UNKNOWN,
    val ageText: String = "",
    val isNeutered: Boolean? = null,
    val personalityTags: Set<PersonalityTag> = emptySet(),
    val personalityNote: String = "",
    val foodType: String = "",
    val foodAmount: String = "",
    val mealsPerDay: String = "",
    val wetFoodNote: String = "",
    val medicineName: String = "",
    val medicineDose: String = "",
    val medicineMethod: String = "",
    val medicineTime: String = "",
    val vetName: String = "",
    val vetPhone: String = "",
    val note: String = "",
    val isActive: Boolean = true,
)

private fun Cat.toForm() = CatForm(
    name = name,
    addressId = addressId,
    breed = breed,
    coatAndMarks = coatAndMarks,
    gender = gender,
    ageText = ageText,
    isNeutered = isNeutered,
    personalityTags = personalityTags,
    personalityNote = personalityNote,
    foodType = foodType,
    foodAmount = foodAmount,
    mealsPerDay = mealsPerDay,
    wetFoodNote = wetFoodNote,
    medicineName = medicineName,
    medicineDose = medicineDose,
    medicineMethod = medicineMethod,
    medicineTime = medicineTime,
    vetName = vetName,
    vetPhone = vetPhone,
    note = note,
    isActive = isActive,
)

/**
 * 猫咪新建/编辑。catId = 0 是新建。
 *
 * 照片的处理方式：从相册选中后，马上压缩拷贝进 App 私有目录（这时候还没写数据库）；
 * 点"保存"才把照片记录写进数据库。如果没保存就离开，这些新拷进来的文件会被删掉（见 onCleared）。
 * 这样"保存/放弃"对照片也一样生效，不会出现"没保存但照片已经加上了"的情况。
 */
class CatEditViewModel(
    private val clientId: Long,
    private val catId: Long,
    initialAddressId: Long,
    private val repository: ProfileRepository,
    private val photoStorage: PhotoStorage,
    catDao: CatDao,
    addressDao: AddressDao,
) : ViewModel() {

    val isNew = catId == 0L

    val addresses: StateFlow<List<Address>> = addressDao.observeByClient(clientId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var form by mutableStateOf(CatForm())
        private set
    private var savedForm = CatForm()
    private var original: Cat? = null

    /** 当前照片，第一张是头像 */
    var photos by mutableStateOf<List<CatPhotoDraft>>(emptyList())
        private set
    private var savedPhotos: List<CatPhotoDraft> = emptyList()
    private var originalPhotos: List<CatPhoto> = emptyList()

    /** 这次新拷进来、还没保存的照片文件 */
    private val pendingNewFiles = mutableSetOf<String>()
    private var saved = false

    var loaded by mutableStateOf(false)
        private set
    var importing by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var nameError by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    val hasChanges: Boolean get() = form != savedForm || photos != savedPhotos

    init {
        viewModelScope.launch {
            if (isNew) {
                // 新建：默认选中传进来的地址，没有就选这个客户的第一个地址
                val defaultAddressId = initialAddressId.takeIf { it != 0L }
                    ?: addressDao.getByClient(clientId).firstOrNull()?.id
                form = CatForm(addressId = defaultAddressId)
            } else {
                catDao.getById(catId)?.let { cat ->
                    original = cat
                    form = cat.toForm()
                }
                originalPhotos = catDao.getPhotos(catId)
                photos = originalPhotos.map { CatPhotoDraft(existingId = it.id, relativePath = it.filePath) }
            }
            savedForm = form
            savedPhotos = photos
            loaded = true
        }
    }

    fun update(transform: CatForm.() -> CatForm) {
        form = form.transform()
        if (form.name.isNotBlank()) nameError = false
    }

    fun togglePersonality(tag: PersonalityTag) {
        update {
            copy(personalityTags = if (tag in personalityTags) personalityTags - tag else personalityTags + tag)
        }
    }

    /** 从相册选回来的图片：逐张压缩导入 */
    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            var failed = 0
            for (uri in uris) {
                val path = photoStorage.importCatPhoto(uri)
                if (path != null) {
                    pendingNewFiles += path
                    photos = photos + CatPhotoDraft(existingId = null, relativePath = path)
                } else {
                    failed++
                }
            }
            importing = false
            if (failed > 0) message = "有 $failed 张照片导入失败，换一张试试"
        }
    }

    fun removePhoto(photo: CatPhotoDraft) {
        photos = photos - photo
        // 新拷进来还没保存的，直接删文件；已保存的等点"保存"时再删
        if (photo.existingId == null) {
            pendingNewFiles -= photo.relativePath
            photoStorage.delete(photo.relativePath)
        }
    }

    fun makeAvatar(photo: CatPhotoDraft) {
        photos = listOf(photo) + (photos - photo)
    }

    fun save(onSaved: () -> Unit) {
        if (saving || importing) return
        val addressId = form.addressId
        if (form.name.isBlank()) {
            nameError = true
            return
        }
        if (addressId == null) {
            message = "请选择这只猫住在哪个地址"
            return
        }
        saving = true
        viewModelScope.launch {
            val base = original ?: Cat(clientId = clientId, addressId = addressId, name = "")
            repository.saveCat(
                cat = base.copy(
                    addressId = addressId,
                    name = form.name.trim(),
                    breed = form.breed.trim(),
                    coatAndMarks = form.coatAndMarks.trim(),
                    gender = form.gender,
                    ageText = form.ageText.trim(),
                    isNeutered = form.isNeutered,
                    personalityTags = form.personalityTags,
                    personalityNote = form.personalityNote.trim(),
                    foodType = form.foodType.trim(),
                    foodAmount = form.foodAmount.trim(),
                    mealsPerDay = form.mealsPerDay.trim(),
                    wetFoodNote = form.wetFoodNote.trim(),
                    medicineName = form.medicineName.trim(),
                    medicineDose = form.medicineDose.trim(),
                    medicineMethod = form.medicineMethod.trim(),
                    medicineTime = form.medicineTime.trim(),
                    vetName = form.vetName.trim(),
                    vetPhone = form.vetPhone.trim(),
                    note = form.note.trim(),
                    isActive = form.isActive,
                ),
                photos = photos,
                originalPhotos = originalPhotos,
            )
            saved = true
            pendingNewFiles.clear()
            savedForm = form
            savedPhotos = photos
            saving = false
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            when (val result = repository.deleteCat(catId)) {
                DeleteResult.Deleted -> onDeleted()
                is DeleteResult.Blocked -> message = result.reason
            }
        }
    }

    fun dismissMessage() {
        message = null
    }

    /** 页面关闭时调用：没保存就离开，把新拷进来的照片文件删掉，不留垃圾 */
    override fun onCleared() {
        if (!saved) pendingNewFiles.forEach(photoStorage::delete)
        super.onCleared()
    }
}
