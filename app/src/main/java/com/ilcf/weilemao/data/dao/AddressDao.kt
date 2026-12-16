package com.ilcf.weilemao.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.ilcf.weilemao.data.entity.Address
import kotlinx.coroutines.flow.Flow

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
}
