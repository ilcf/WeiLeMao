package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 地址。一个客户可以有多个地址（自己家、爸妈家），猫挂在具体地址下。
 *
 * doorCode（门锁密码）是敏感字段：界面默认遮挡，报告和 CSV 导出里不能出现。
 */
@Entity(
    tableName = "addresses",
    foreignKeys = [
        ForeignKey(
            entity = Client::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("clientId")],
)
@Serializable
data class Address(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    /** 标签，如"自己家""爸妈家" */
    val label: String = "",
    /** 完整地址文本，用于导航和报告 */
    val fullAddress: String = "",
    /** 楼栋/门牌补充说明 */
    val unitDetail: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** 入户须知：门禁、停车、电梯、楼层 */
    val entryNotes: String = "",
    val keyStatus: KeyStatus = KeyStatus.NOT_HANDED_OVER,
    /** 钥匙存放说明 */
    val keyStorageNote: String = "",
    /** 门锁密码（敏感） */
    val doorCode: String = "",
    /** 家中须知：猫粮猫砂位置、禁入房间、灯/空调/窗户 */
    val homeNotes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
