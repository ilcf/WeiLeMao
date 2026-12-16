package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Client
import kotlinx.coroutines.flow.Flow

/**
 * 客户列表的一行：客户本身 + 名下在册猫的名字（用"、"连起来）。
 * 不是一张表，只是查询结果的形状。@Embedded 表示把 Client 的所有字段平铺进来。
 */
data class ClientListItem(
    @Embedded val client: Client,
    val catNames: String?,
)

/*
 * DAO（Data Access Object）= 数据库操作的接口。
 * 你只写方法签名和 SQL，Room 在编译时自动生成实现代码。
 *
 * suspend fun：一次性操作（插入、读一条），要在协程里调用，不会卡界面。
 * 返回 Flow 的：持续监听。数据一变，Flow 自动发出新结果，界面跟着刷新。
 *
 * 改 DAO（加查询方法）不会改变表结构，不需要升级数据库版本；改实体（@Entity）才需要。
 */
@Dao
interface ClientDao {

    @Insert
    suspend fun insert(client: Client): Long

    @Update
    suspend fun update(client: Client)

    /** 有上门记录的客户删不掉（会抛 SQLiteConstraintException），由 ProfileRepository 处理 */
    @Delete
    suspend fun delete(client: Client)

    @Query("SELECT * FROM clients WHERE id = :id")
    suspend fun getById(id: Long): Client?

    @Query("SELECT * FROM clients WHERE id = :id")
    fun observeById(id: Long): Flow<Client?>

    /** 未归档的客户，按姓名排序 */
    @Query("SELECT * FROM clients WHERE isArchived = 0 ORDER BY name")
    fun observeActive(): Flow<List<Client>>

    /**
     * 客户列表 + 搜索。keyword 为空字符串时不过滤。
     * 按姓名 / 手机号 / 猫名搜索；归档客户排在最后。
     */
    @Query(
        """
        SELECT c.*,
            (SELECT GROUP_CONCAT(k.name, '、') FROM cats k
             WHERE k.clientId = c.id AND k.isActive = 1) AS catNames
        FROM clients c
        WHERE (:includeArchived = 1 OR c.isArchived = 0)
          AND (
            :keyword = ''
            OR c.name LIKE '%' || :keyword || '%'
            OR c.phone LIKE '%' || :keyword || '%'
            OR EXISTS (
                SELECT 1 FROM cats k2
                WHERE k2.clientId = c.id AND k2.name LIKE '%' || :keyword || '%'
            )
          )
        ORDER BY c.isArchived, c.name
        """,
    )
    fun observeListItems(keyword: String, includeArchived: Boolean): Flow<List<ClientListItem>>

    /** 一共几个客户（今日页判断"有没有数据需要备份"） */
    @Query("SELECT COUNT(*) FROM clients")
    fun observeCount(): Flow<Int>
}
