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
