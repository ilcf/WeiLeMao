package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.KeyStatus
import kotlinx.coroutines.flow.Flow

/** 今日页「记得归还钥匙」：钥匙还在手上、这个地址已经没有要去的单了 */
data class KeyReturnItem(
    val addressId: Long,
    val clientName: String,
    val addressLabel: String,
)

@Dao
interface AddressDao {

    @Insert
    suspend fun insert(address: Address): Long

    @Update
    suspend fun update(address: Address)

    /** 地址下还有猫或上门记录时删不掉（外键限制），界面要给提示 */
    @Delete
    suspend fun delete(address: Address)

    @Query("SELECT * FROM addresses WHERE id = :id")
    suspend fun getById(id: Long): Address?

    @Query("SELECT * FROM addresses WHERE id = :id")
    fun observeById(id: Long): Flow<Address?>

    @Query("SELECT * FROM addresses WHERE clientId = :clientId ORDER BY createdAt")
    fun observeByClient(clientId: Long): Flow<List<Address>>

    @Query("SELECT * FROM addresses WHERE clientId = :clientId ORDER BY createdAt")
    suspend fun getByClient(clientId: Long): List<Address>

    /**
     * 钥匙状态是"已收取"、上过门（有已完成的单）、而且没有待上门/进行中的单 = 该还钥匙了。
     */
    @Query(
        """
        SELECT a.id AS addressId, c.name AS clientName,
            CASE WHEN a.label = '' THEN a.fullAddress ELSE a.label END AS addressLabel
        FROM addresses a
        INNER JOIN clients c ON c.id = a.clientId
        WHERE a.keyStatus = 'RECEIVED'
            AND EXISTS (SELECT 1 FROM visits v WHERE v.addressId = a.id AND v.status = 'COMPLETED')
            AND NOT EXISTS (SELECT 1 FROM visits v WHERE v.addressId = a.id AND v.status IN ('PENDING', 'IN_PROGRESS'))
        ORDER BY c.name
        """,
    )
    fun observeKeysToReturn(): Flow<List<KeyReturnItem>>

    @Query("UPDATE addresses SET keyStatus = :status, updatedAt = :now WHERE id = :addressId")
    suspend fun setKeyStatus(addressId: Long, status: KeyStatus, now: Long)
}
