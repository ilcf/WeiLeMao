package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Photo
import kotlinx.coroutines.flow.Flow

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
}
