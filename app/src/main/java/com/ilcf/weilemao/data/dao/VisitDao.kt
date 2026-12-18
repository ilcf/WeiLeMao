package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Visit
import kotlinx.coroutines.flow.Flow

/**
 * 列表里显示的一张上门单：单本身 + 客户名 + 地址标签 + 猫数量。
 * 今日页、日历都用它，免得每张卡片再去查一次客户和地址。
 */
data class VisitListItem(
    @Embedded val visit: Visit,
    val clientName: String,
    val addressLabel: String,
    val catCount: Int,
)

/*
 * 「取消」只改状态为 CANCELLED，记录保留；「删除」（deleteById）才是彻底删掉，界面上要先确认。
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

    /** 某个时间段内的上门单（只有单本身）。start 含，end 不含 */
    @Query("SELECT * FROM visits WHERE plannedStart >= :start AND plannedStart < :end ORDER BY plannedStart")
    fun observeBetween(start: Long, end: Long): Flow<List<Visit>>

    /** 某个时间段内的上门单，带客户名、地址标签、猫数量。start 含，end 不含 */
    @Query(
        """
        SELECT v.*,
            c.name AS clientName,
            CASE WHEN a.label = '' THEN a.fullAddress ELSE a.label END AS addressLabel,
            (SELECT COUNT(*) FROM cat_visit_status s WHERE s.visitId = v.id) AS catCount
        FROM visits v
        INNER JOIN clients c ON c.id = v.clientId
        INNER JOIN addresses a ON a.id = v.addressId
        WHERE v.plannedStart >= :start AND v.plannedStart < :end
        ORDER BY v.plannedStart, v.id
        """,
    )
    fun observeListBetween(start: Long, end: Long): Flow<List<VisitListItem>>

    /** 同一批排期生成的单 */
    @Query("SELECT * FROM visits WHERE seriesId = :seriesId ORDER BY plannedStart")
    suspend fun getBySeries(seriesId: String): List<Visit>

    @Query("SELECT * FROM visits WHERE seriesId = :seriesId ORDER BY plannedStart")
    fun observeBySeries(seriesId: String): Flow<List<Visit>>

    /** 同一批里还没上门的（整批改时间、整批取消只动这些） */
    @Query("SELECT * FROM visits WHERE seriesId = :seriesId AND status = 'PENDING' ORDER BY plannedStart")
    suspend fun getPendingBySeries(seriesId: String): List<Visit>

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

    /** 提醒调度用：某时间之后、还没上门的单（时间变了、取消了、开始了，这个列表都会变） */
    @Query("SELECT * FROM visits WHERE status = 'PENDING' AND plannedStart >= :from ORDER BY plannedStart")
    fun observePendingFrom(from: Long): Flow<List<Visit>>

    @Query("SELECT * FROM visits WHERE status = 'PENDING' AND plannedStart >= :from ORDER BY plannedStart")
    suspend fun getPendingFrom(from: Long): List<Visit>

    /** 某个时间段内待上门的单（每晚汇总"明天共几单"），带客户名 */
    @Query(
        """
        SELECT v.*,
            c.name AS clientName,
            CASE WHEN a.label = '' THEN a.fullAddress ELSE a.label END AS addressLabel,
            (SELECT COUNT(*) FROM cat_visit_status s WHERE s.visitId = v.id) AS catCount
        FROM visits v
        INNER JOIN clients c ON c.id = v.clientId
        INNER JOIN addresses a ON a.id = v.addressId
        WHERE v.status = 'PENDING' AND v.plannedStart >= :start AND v.plannedStart < :end
        ORDER BY v.plannedStart, v.id
        """,
    )
    suspend fun getPendingListBetween(start: Long, end: Long): List<VisitListItem>

    /** 一张单的列表信息（提醒通知里显示客户名、地址标签） */
    @Query(
        """
        SELECT v.*,
            c.name AS clientName,
            CASE WHEN a.label = '' THEN a.fullAddress ELSE a.label END AS addressLabel,
            (SELECT COUNT(*) FROM cat_visit_status s WHERE s.visitId = v.id) AS catCount
        FROM visits v
        INNER JOIN clients c ON c.id = v.clientId
        INNER JOIN addresses a ON a.id = v.addressId
        WHERE v.id = :id
        """,
    )
    suspend fun getListItem(id: Long): VisitListItem?

    /** 这个地址还有几张待上门/进行中的单（判断是不是"最后一张"） */
    @Query("SELECT COUNT(*) FROM visits WHERE addressId = :addressId AND status IN ('PENDING', 'IN_PROGRESS')")
    suspend fun countActiveByAddress(addressId: Long): Int

    /** 彻底删除一张单。检查项、猫咪状态、照片记录会被外键一起删掉（CASCADE）；照片文件要调用方自己删 */
    @Query("DELETE FROM visits WHERE id = :id")
    suspend fun deleteById(id: Long)
}
