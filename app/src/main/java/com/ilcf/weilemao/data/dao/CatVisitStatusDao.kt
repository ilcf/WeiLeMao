package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.ilcf.weilemao.data.entity.CatVisitStatus
import kotlinx.coroutines.flow.Flow

/** 一张单里的一只猫（电脑网页列表显示"花花、大头"用） */
data class VisitCatName(
    val visitId: Long,
    val catId: Long,
    val name: String,
)

@Dao
interface CatVisitStatusDao {

    /** 建上门单时，给每只猫插一条空状态 */
    @Insert
    suspend fun insertAll(statuses: List<CatVisitStatus>)

    /** Upsert = 有就更新、没有就插入。现场每点一个按钮就调用一次，立即写库 */
    @Upsert
    suspend fun upsert(status: CatVisitStatus)

    @Query("DELETE FROM cat_visit_status WHERE visitId = :visitId AND catId = :catId")
    suspend fun delete(visitId: Long, catId: Long)

    @Query("SELECT * FROM cat_visit_status WHERE visitId = :visitId")
    fun observeByVisit(visitId: Long): Flow<List<CatVisitStatus>>

    @Query("SELECT * FROM cat_visit_status WHERE visitId = :visitId")
    suspend fun getByVisit(visitId: Long): List<CatVisitStatus>

    /** 某只猫最近 N 次的状态（猫咪详情的历史一览） */
    @Query(
        """
        SELECT s.* FROM cat_visit_status s
        INNER JOIN visits v ON v.id = s.visitId
        WHERE s.catId = :catId AND v.status = 'COMPLETED'
        ORDER BY v.plannedStart DESC
        LIMIT :limit
        """,
    )
    fun observeRecentByCat(catId: Long, limit: Int): Flow<List<CatVisitStatus>>

    /** 一批单各有哪几只猫（带猫名）。visitIds 别超过 900 个（SQLite 参数个数有上限），调用方要分段 */
    @Query(
        """
        SELECT s.visitId AS visitId, c.id AS catId, c.name AS name
        FROM cat_visit_status s
        INNER JOIN cats c ON c.id = s.catId
        WHERE s.visitId IN (:visitIds)
        ORDER BY s.visitId, c.name
        """,
    )
    suspend fun getCatNames(visitIds: List<Long>): List<VisitCatName>
}
