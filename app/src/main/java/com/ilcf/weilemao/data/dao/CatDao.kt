package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatPhoto
import kotlinx.coroutines.flow.Flow

@Dao
interface CatDao {

    // —— 猫 ——

    @Insert
    suspend fun insert(cat: Cat): Long

    @Update
    suspend fun update(cat: Cat)

    /** 有上门记录的猫删不掉，由 ProfileRepository 处理 */
    @Delete
    suspend fun delete(cat: Cat)

    @Query("SELECT * FROM cats WHERE id = :id")
    suspend fun getById(id: Long): Cat?

    @Query("SELECT * FROM cats WHERE id = :id")
    fun observeById(id: Long): Flow<Cat?>

    /** 客户名下所有猫：在册的排前面 */
    @Query("SELECT * FROM cats WHERE clientId = :clientId ORDER BY isActive DESC, name")
    fun observeByClient(clientId: Long): Flow<List<Cat>>

    /** 某地址下在册的猫，新建上门单时自动带出 */
    @Query("SELECT * FROM cats WHERE addressId = :addressId AND isActive = 1 ORDER BY name")
    suspend fun getActiveByAddress(addressId: Long): List<Cat>

    @Query("SELECT * FROM cats WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<Cat>

    // —— 猫咪档案照片 ——

    @Insert
    suspend fun insertPhoto(photo: CatPhoto): Long

    @Update
    suspend fun updatePhoto(photo: CatPhoto)

    @Update
    suspend fun updatePhotos(photos: List<CatPhoto>)

    @Delete
    suspend fun deletePhoto(photo: CatPhoto)

    @Query("SELECT * FROM cat_photos WHERE catId = :catId ORDER BY sortOrder, id")
    fun observePhotos(catId: Long): Flow<List<CatPhoto>>

    @Query("SELECT * FROM cat_photos WHERE catId = :catId ORDER BY sortOrder, id")
    suspend fun getPhotos(catId: Long): List<CatPhoto>

    @Query("SELECT * FROM cat_photos WHERE id = :id")
    suspend fun getPhotoById(id: Long): CatPhoto?

    /** 某客户名下所有猫的照片（客户详情页取头像用） */
    @Query(
        """
        SELECT p.* FROM cat_photos p
        INNER JOIN cats c ON c.id = p.catId
        WHERE c.clientId = :clientId
        ORDER BY p.sortOrder, p.id
        """,
    )
    fun observePhotosByClient(clientId: Long): Flow<List<CatPhoto>>

    @Query(
        """
        SELECT p.* FROM cat_photos p
        INNER JOIN cats c ON c.id = p.catId
        WHERE c.clientId = :clientId
        """,
    )
    suspend fun getPhotosByClient(clientId: Long): List<CatPhoto>
}
