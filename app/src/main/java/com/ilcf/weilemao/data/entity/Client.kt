package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 客户档案。
 * 老客户不删除，只归档（isArchived = true），客户列表默认隐藏归档客户。
 */
@Entity(
    tableName = "clients",
    foreignKeys = [
        ForeignKey(
            entity = ChecklistTemplate::class,
            parentColumns = ["id"],
            childColumns = ["defaultTemplateId"],
            onDelete = ForeignKey.SET_NULL, // 模板被删了，客户的默认模板变成"没设置"
        ),
    ],
    indices = [Index("defaultTemplateId")],
)
@Serializable
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val wechatNickname: String = "",
    val note: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val defaultTemplateId: Long? = null,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
