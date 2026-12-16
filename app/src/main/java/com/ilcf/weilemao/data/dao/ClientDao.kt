package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Client
import kotlinx.coroutines.flow.Flow

/*
 * DAO（Data Access Object）= 数据库操作的接口。
 * 你只写方法签名和 SQL，Room 在编译时自动生成实现代码。
 *
 * suspend fun：一次性操作（插入、读一条），要在协程里调用，不会卡界面。
 * 返回 Flow 的：持续监听。数据一变，Flow 自动发出新结果，界面跟着刷新。
 */
@Dao
interface ClientDao {

    @Insert
    suspend fun insert(client: Client): Long

    @Update
    suspend fun update(client: Client)

    /** 有上门记录的客户删不掉（会抛 SQLiteConstraintException），界面上要提示改为归档 */
    @Delete
    suspend fun delete(client: Client)

    @Query("SELECT * FROM clients WHERE id = :id")
    suspend fun getById(id: Long): Client?

    @Query("SELECT * FROM clients WHERE id = :id")
    fun observeById(id: Long): Flow<Client?>

    /** 未归档的客户，按姓名排序 */
    @Query("SELECT * FROM clients WHERE isArchived = 0 ORDER BY name")
    fun observeActive(): Flow<List<Client>>

    /** 按姓名 / 手机号 / 猫名搜索 */
    @Query(
        """
        SELECT DISTINCT c.* FROM clients c
        LEFT JOIN cats k ON k.clientId = c.id
        WHERE (:includeArchived = 1 OR c.isArchived = 0)
          AND (
            c.name LIKE '%' || :keyword || '%'
            OR c.phone LIKE '%' || :keyword || '%'
            OR k.name LIKE '%' || :keyword || '%'
          )
        ORDER BY c.name
        """,
    )
    fun search(keyword: String, includeArchived: Boolean): Flow<List<Client>>
}
