package com.ilcf.weilemao.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * 上门单（核心表，类似工单）。
 *
 * 这张单关联了哪些猫，不在这里存列表，而是看 cat_visit_status 表：
 * 建单时给每只猫插一条空状态记录，现场再填。
 *
 * 时间字段全部是"毫秒时间戳"（System.currentTimeMillis() 那种），
 * 显示时再按手机本地时区转成"几月几号几点"。
 *
 * 外键对客户和地址都是默认的 NO_ACTION：有上门记录的客户/地址删不掉，只能归档。
 * 历史记录比什么都重要。
 */
@Entity(
    tableName = "visits",
    foreignKeys = [
        ForeignKey(
            entity = Client::class,
            parentColumns = ["id"],
            childColumns = ["clientId"],
        ),
        ForeignKey(
            entity = Address::class,
            parentColumns = ["id"],
            childColumns = ["addressId"],
        ),
    ],
    indices = [
        Index("clientId"),
        Index("addressId"),
        Index("plannedStart"),
        Index("seriesId"),
        Index("status"),
    ],
)
@Serializable
data class Visit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val clientId: Long,
    val addressId: Long,
    /** 计划开始时间 */
    val plannedStart: Long,
    /** 预计时长（分钟） */
    val durationMinutes: Int,
    val status: VisitStatus = VisitStatus.PENDING,
    val actualArrivalAt: Long? = null,
    val arrivalLatitude: Double? = null,
    val arrivalLongitude: Double? = null,
    val actualDepartureAt: Long? = null,
    /** 本次备注（报告里的"总备注"也用它） */
    val note: String = "",
    /** 批量排期生成的同一批单共享一个 seriesId（UUID 字符串）；单独建的为 null */
    val seriesId: String? = null,
    val reportGeneratedAt: Long? = null,
    /**
     * 建单时用的检查清单模板；null = 没用模板。
     * 数据库版本 2 新增（见 DatabaseMigrations.MIGRATION_1_2）。
     * 用途：待上门的单改了猫，按这个模板重新生成检查项。
     */
    val templateId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
