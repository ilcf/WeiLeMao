package com.ilcf.weilemao.ui.navigation

import kotlinx.serialization.Serializable

/*
 * 页面路由。用 @Serializable 的对象/类当路由，叫"类型安全导航"：
 * 跳转时写 navController.navigate(ClientDetailRoute(clientId = 3))，
 * 参数类型写错了编译就报错，不会像字符串路由那样拼错了运行才崩。
 *
 * 约定：id = 0 表示"新建"。
 */

// —— 底部四个 tab ——

@Serializable
data object TodayRoute

@Serializable
data object CalendarRoute

@Serializable
data object ClientsRoute

@Serializable
data object SettingsRoute

// —— 客户档案 ——

@Serializable
data class ClientDetailRoute(val clientId: Long)

/** clientId = 0 → 新建客户 */
@Serializable
data class ClientEditRoute(val clientId: Long = 0L)

/** addressId = 0 → 给 clientId 新建地址 */
@Serializable
data class AddressEditRoute(val clientId: Long, val addressId: Long = 0L)

/** catId = 0 → 新建猫；addressId 是新建时默认选中的地址（0 = 自动选第一个） */
@Serializable
data class CatEditRoute(val clientId: Long, val catId: Long = 0L, val addressId: Long = 0L)

// —— 上门单 ——

@Serializable
data class VisitDetailRoute(val visitId: Long)

/**
 * 新建 / 编辑 / 复制上门单，三选一：
 * - visitId ≠ 0：编辑这张单
 * - copyFromId ≠ 0：以这张单为底稿新建一张
 * - 都是 0：新建。clientId ≠ 0 时预选客户；epochDay ≠ 0 时预选日期（LocalDate.toEpochDay()）
 */
@Serializable
data class VisitEditRoute(
    val visitId: Long = 0L,
    val copyFromId: Long = 0L,
    val clientId: Long = 0L,
    val epochDay: Long = 0L,
)

/** 批量排期。clientId = 0 时在页面里选客户 */
@Serializable
data class BatchScheduleRoute(val clientId: Long = 0L)

/** 上门执行页 */
@Serializable
data class VisitRunRoute(val visitId: Long)

/**
 * 水印相机。
 * checklistItemId ≠ 0：从"需拍照"的检查项进来，拍一张就自动勾上并返回；
 * catId ≠ 0：默认标记为这只猫。
 */
@Serializable
data class CameraRoute(val visitId: Long, val checklistItemId: Long = 0L, val catId: Long = 0L)

/** 服务报告预览与分享 */
@Serializable
data class ReportRoute(val visitId: Long)

// —— 检查清单模板 ——

@Serializable
data object TemplateListRoute

/** templateId = 0 → 新建模板 */
@Serializable
data class TemplateEditRoute(val templateId: Long = 0L)

// —— 阶段 5 ——

/** 备份与恢复、导出 CSV */
@Serializable
data object BackupRoute

/** 照片管理：App 里所有上门照片，批量存相册 / 删除 */
@Serializable
data object PhotoManagerRoute

// —— 阶段 6：电脑管理 ——

/** 电脑管理：手机开小网页服务，电脑浏览器访问 */
@Serializable
data object RemoteAdminRoute
