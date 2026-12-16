package com.ilcf.weilemao.ui.navigation

import kotlinx.serialization.Serializable

/*
 * 页面路由。用 @Serializable 的对象/类当路由，叫"类型安全导航"：
 * 跳转时写 navController.navigate(ClientsRoute)，写错了编译就报错，
 * 不会像字符串路由 "clients" 那样拼错了运行才崩。
 *
 * 以后带参数的页面这样写：
 * @Serializable data class ClientDetailRoute(val clientId: Long)
 */

@Serializable
data object TodayRoute

@Serializable
data object CalendarRoute

@Serializable
data object ClientsRoute

@Serializable
data object SettingsRoute
