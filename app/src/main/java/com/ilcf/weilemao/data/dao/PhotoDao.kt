package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Photo
import kotlinx.coroutines.flow.Flow

/** 照片管理页：照片 + 它属于哪次上门 */
data class PhotoWithVisit(
    @Embedded val photo: Photo,
    val plannedStart: Long,
    val clientName: String,
    val addressLabel: String,
)

@Dao
interface PhotoDao {

    @Insert
    suspend fun insert(photo: Photo): Long

    @Update
    suspend fun update(photo: Photo)

    /** 只删数据库记录；图片文件要调用方自己删 */
    @Delete
    suspend fun delete(photo: Photo)

    @Query("SELECT * FROM photos WHERE visitId = :visitId ORDER BY takenAt")
    fun observeByVisit(visitId: Long): Flow<List<Photo>>

    @Query("SELECT * FROM photos WHERE visitId = :visitId ORDER BY takenAt")
    suspend fun getByVisit(visitId: Long): List<Photo>

    /** 所有上门照片，按上门时间从新到旧（照片管理页） */
    @Query(
        """
        SELECT p.*, v.plannedStart AS plannedStart, c.name AS clientName,
            CASE WHEN a.label = '' THEN a.fullAddress ELSE a.label END AS addressLabel
        FROM photos p
        INNER JOIN visits v ON v.id = p.visitId
        INNER JOIN clients c ON c.id = v.clientId
        INNER JOIN addresses a ON a.id = v.addressId
        ORDER BY v.plannedStart DESC, v.id DESC, p.takenAt
        """,
    )
    fun observeAllWithVisit(): Flow<List<PhotoWithVisit>>

    /** 所有上门照片的文件路径（设置页算张数和占用空间） */
    @Query("SELECT filePath FROM photos")
    fun observeAllPaths(): Flow<List<String>>

    /** 批量删除数据库记录；图片文件要调用方自己删 */
    @Query("DELETE FROM photos WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}
