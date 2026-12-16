package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Visit
import kotlinx.coroutines.flow.Flow

/*
 * 上门单不提供删除方法：取消的单只改状态为 CANCELLED，记录保留。
 */
@Dao
interface VisitDao {

    @Insert
    suspend fun insert(visit: Visit): Long

    @Insert
    suspend fun insertAll(visits: List<Visit>): List<Long>

    @Update
    suspend fun update(visit: Visit)

    @Update
    suspend fun updateAll(visits: List<Visit>)

    @Query("SELECT * FROM visits WHERE id = :id")
    suspend fun getById(id: Long): Visit?

    @Query("SELECT * FROM visits WHERE id = :id")
    fun observeById(id: Long): Flow<Visit?>

    /** 某个时间段内的上门单（今日页、日历用）。start 含，end 不含 */
    @Query("SELECT * FROM visits WHERE plannedStart >= :start AND plannedStart < :end ORDER BY plannedStart")
    fun observeBetween(start: Long, end: Long): Flow<List<Visit>>

    /** 同一批排期生成的单 */
    @Query("SELECT * FROM visits WHERE seriesId = :seriesId ORDER BY plannedStart")
    suspend fun getBySeries(seriesId: String): List<Visit>

    /** 客户的历史上门记录，新的在前 */
    @Query("SELECT * FROM visits WHERE clientId = :clientId ORDER BY plannedStart DESC")
    fun observeByClient(clientId: Long): Flow<List<Visit>>

    /** 进行中的单（App 被杀后重新打开，用它回到执行页） */
    @Query("SELECT * FROM visits WHERE status = 'IN_PROGRESS' ORDER BY actualArrivalAt DESC LIMIT 1")
    suspend fun getInProgress(): Visit?

    /** 这个地址在某时间之前最近一次已完成的上门（执行页"上次记录"） */
    @Query(
        """
        SELECT * FROM visits
        WHERE addressId = :addressId AND status = 'COMPLETED' AND plannedStart < :before
        ORDER BY plannedStart DESC
        LIMIT 1
        """,
    )
    suspend fun getLastCompletedBefore(addressId: Long, before: Long): Visit?
}
