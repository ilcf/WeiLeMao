package com.ilcf.weilemao.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatPhoto
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.util.PhotoStorage

/** 删除的结果：删掉了，或者被挡住了（附带给用户看的原因） */
sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data class Blocked(val reason: String) : DeleteResult
}

/**
 * 猫咪编辑页里的一张照片草稿。
 * existingId 不为 null = 数据库里已有的照片；为 null = 这次新加、还没保存的。
 */
data class CatPhotoDraft(
    val existingId: Long?,
    val relativePath: String,
)

/**
 * 客户 / 地址 / 猫的"写操作"统一走这里。
 *
 * 为什么要有这一层，而不是页面直接调 DAO：
 * 1. updatedAt 自动更新，不用每个页面自己记得改。
 * 2. 删除被外键挡住时，把数据库异常翻译成人话，App 不会崩。
 * 3. 删猫、删客户时顺手把照片文件也删掉，不留垃圾。
 *
 * 读数据（列表、详情）页面的 ViewModel 直接用 DAO 的 Flow，不经过这里。
 */
class ProfileRepository(
    private val database: AppDatabase,
    private val photoStorage: PhotoStorage,
) {
    private val clientDao = database.clientDao()
    private val addressDao = database.addressDao()
    private val catDao = database.catDao()

    private fun now() = System.currentTimeMillis()

    // —— 客户 ——

    /** 新建（id = 0）或更新客户，返回客户 id */
    suspend fun saveClient(client: Client): Long {
        val time = now()
        return if (client.id == 0L) {
            clientDao.insert(client.copy(createdAt = time, updatedAt = time))
        } else {
            clientDao.update(client.copy(updatedAt = time))
            client.id
        }
    }

    suspend fun setClientArchived(clientId: Long, archived: Boolean) {
        val client = clientDao.getById(clientId) ?: return
        clientDao.update(client.copy(isArchived = archived, updatedAt = now()))
    }

    /** 删除客户：会连带删掉他的地址、猫和猫的照片。有上门记录时删不掉 */
    suspend fun deleteClient(clientId: Long): DeleteResult {
        val client = clientDao.getById(clientId) ?: return DeleteResult.Deleted
        val photoPaths = catDao.getPhotosByClient(clientId).map { it.filePath }
        return try {
            clientDao.delete(client)
            photoPaths.forEach(photoStorage::delete)
            DeleteResult.Deleted
        } catch (e: SQLiteConstraintException) {
            DeleteResult.Blocked(
                "「${client.name}」已经有上门记录，不能删除。\n可以改为「归档」：列表里隐藏，所有记录都还在。",
            )
        }
    }

    // —— 地址 ——

    suspend fun saveAddress(address: Address): Long {
        val time = now()
        return if (address.id == 0L) {
            addressDao.insert(address.copy(createdAt = time, updatedAt = time))
        } else {
            addressDao.update(address.copy(updatedAt = time))
            address.id
        }
    }

    /** 用当前位置校准地址坐标（GPS 原始坐标，导航时再转成各家地图的坐标系） */
    suspend fun setAddressCoordinates(addressId: Long, latitude: Double?, longitude: Double?) {
        val address = addressDao.getById(addressId) ?: return
        addressDao.update(address.copy(latitude = latitude, longitude = longitude, updatedAt = now()))
    }

    suspend fun deleteAddress(addressId: Long): DeleteResult {
        val address = addressDao.getById(addressId) ?: return DeleteResult.Deleted
        return try {
            addressDao.delete(address)
            DeleteResult.Deleted
        } catch (e: SQLiteConstraintException) {
            DeleteResult.Blocked(
                "这个地址下还有猫或上门记录，不能删除。\n如果是猫搬家了，先在猫咪资料里把它改到别的地址。",
            )
        }
    }

    // —— 猫 ——

    /**
     * 保存猫和它的照片（在一个事务里：要么全成功，要么全不变）。
     *
     * photos：编辑页上现在的照片顺序（第一张是头像）
     * originalPhotos：打开编辑页时数据库里的照片，用来算出哪些被删了
     */
    suspend fun saveCat(cat: Cat, photos: List<CatPhotoDraft>, originalPhotos: List<CatPhoto>): Long {
        val time = now()
        val keptIds = photos.mapNotNull { it.existingId }.toSet()
        val removed = originalPhotos.filter { it.id !in keptIds }

        val catId = database.withTransaction {
            val id = if (cat.id == 0L) {
                catDao.insert(cat.copy(createdAt = time, updatedAt = time))
            } else {
                catDao.update(cat.copy(updatedAt = time))
                cat.id
            }
            removed.forEach { catDao.deletePhoto(it) }
            photos.forEachIndexed { index, draft ->
                if (draft.existingId == null) {
                    catDao.insertPhoto(
                        CatPhoto(
                            catId = id,
                            filePath = draft.relativePath,
                            sortOrder = index,
                            createdAt = time,
                            updatedAt = time,
                        ),
                    )
                } else {
                    val original = originalPhotos.firstOrNull { it.id == draft.existingId }
                    if (original != null && original.sortOrder != index) {
                        catDao.updatePhoto(original.copy(sortOrder = index, updatedAt = time))
                    }
                }
            }
            id
        }
        // 数据库改完了再删文件：万一上面失败了，文件还在
        removed.forEach { photoStorage.delete(it.filePath) }
        return catId
    }

    // —— 猫咪照片（电脑管理页用：一张一张加、删、设头像） ——

    /** 给猫加一张照片，排在最后。返回照片 id */
    suspend fun addCatPhoto(catId: Long, relativePath: String): Long {
        val time = now()
        val nextOrder = (catDao.getPhotos(catId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        return catDao.insertPhoto(
            CatPhoto(catId = catId, filePath = relativePath, sortOrder = nextOrder, createdAt = time, updatedAt = time),
        )
    }

    suspend fun deleteCatPhoto(photoId: Long) {
        val photo = catDao.getPhotoById(photoId) ?: return
        catDao.deletePhoto(photo)
        photoStorage.delete(photo.filePath)
    }

    /** 设为头像 = 排到第一张，其他的顺序往后挪 */
    suspend fun makeCatPhotoPrimary(photoId: Long) {
        val photo = catDao.getPhotoById(photoId) ?: return
        val time = now()
        val ordered = listOf(photo) + catDao.getPhotos(photo.catId).filter { it.id != photoId }
        catDao.updatePhotos(ordered.mapIndexed { index, p -> p.copy(sortOrder = index, updatedAt = time) })
    }

    suspend fun deleteCat(catId: Long): DeleteResult {
        val cat = catDao.getById(catId) ?: return DeleteResult.Deleted
        val photos = catDao.getPhotos(catId)
        return try {
            catDao.delete(cat)
            photos.forEach { photoStorage.delete(it.filePath) }
            DeleteResult.Deleted
        } catch (e: SQLiteConstraintException) {
            DeleteResult.Blocked(
                "「${cat.name}」已经有上门记录，不能删除。\n可以把「在册」关掉，以后新建上门单就不会再带出它。",
            )
        }
    }
}
