@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.screen.address.AddressEditScreen
import com.ilcf.weilemao.ui.screen.calendar.CalendarScreen
import com.ilcf.weilemao.ui.screen.cat.CatEditScreen
import com.ilcf.weilemao.ui.screen.clients.ClientDetailScreen
import com.ilcf.weilemao.ui.screen.clients.ClientEditScreen
import com.ilcf.weilemao.ui.screen.clients.ClientsScreen
import com.ilcf.weilemao.ui.screen.settings.SettingsScreen
import com.ilcf.weilemao.ui.screen.today.TodayScreen

/** 底部导航栏的一个 tab */
private data class TopLevelDestination(
    val route: Any,
    val label: String,
    @param:DrawableRes val iconRes: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(TodayRoute, "今日", R.drawable.ic_nav_today),
    TopLevelDestination(CalendarRoute, "日历", R.drawable.ic_nav_calendar),
    TopLevelDestination(ClientsRoute, "客户", R.drawable.ic_nav_clients),
    TopLevelDestination(SettingsRoute, "设置", R.drawable.ic_nav_settings),
)

/** App 的根界面：底部导航栏 + 页面容器（NavHost） */
@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // 只在四个 tab 页显示底部导航栏；进入详情页、编辑页时隐藏，留出更多空间
    val showBottomBar = currentDestination == null ||
        topLevelDestinations.any { currentDestination.hasRoute(it.route::class) }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        val selected = currentDestination?.hierarchy
                            ?.any { it.hasRoute(destination.route::class) } == true

                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    // 切 tab 时不无限叠加页面：回到起始页那一层，
                                    // 并保存/恢复每个 tab 自己的状态（比如滚动位置）
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(destination.iconRes),
                                    contentDescription = null,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            // consumeWindowInsets：告诉里面的页面"状态栏、导航栏的空间已经留过了"，
            // 免得每个页面自己的顶栏再留一遍，出现双倍空白
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<TodayRoute> { TodayScreen() }
            composable<CalendarRoute> { CalendarScreen() }
            composable<SettingsRoute> { SettingsScreen() }

            composable<ClientsRoute> {
                ClientsScreen(
                    onOpenClient = { id -> navController.navigate(ClientDetailRoute(id)) },
                    onCreateClient = { navController.navigate(ClientEditRoute()) },
                )
            }

            composable<ClientDetailRoute> { entry ->
                val route = entry.toRoute<ClientDetailRoute>()
                ClientDetailScreen(
                    clientId = route.clientId,
                    onBack = { navController.popBackStack() },
                    onEditClient = { navController.navigate(ClientEditRoute(route.clientId)) },
                    onAddAddress = { navController.navigate(AddressEditRoute(route.clientId)) },
                    onEditAddress = { addressId ->
                        navController.navigate(AddressEditRoute(route.clientId, addressId))
                    },
                    onAddCat = { addressId ->
                        navController.navigate(CatEditRoute(route.clientId, addressId = addressId))
                    },
                    onEditCat = { catId ->
                        navController.navigate(CatEditRoute(route.clientId, catId = catId))
                    },
                )
            }

            composable<ClientEditRoute> { entry ->
                val route = entry.toRoute<ClientEditRoute>()
                ClientEditScreen(
                    clientId = route.clientId,
                    onBack = { navController.popBackStack() },
                    onSaved = { savedId, isNew ->
                        if (isNew) {
                            // 新建的客户：保存后直接进详情页，编辑页从返回栈里去掉
                            navController.navigate(ClientDetailRoute(savedId)) {
                                popUpTo<ClientEditRoute> { inclusive = true }
                            }
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable<AddressEditRoute> { entry ->
                val route = entry.toRoute<AddressEditRoute>()
                AddressEditScreen(
                    clientId = route.clientId,
                    addressId = route.addressId,
                    onBack = { navController.popBackStack() },
                )
            }

            composable<CatEditRoute> { entry ->
                val route = entry.toRoute<CatEditRoute>()
                CatEditScreen(
                    clientId = route.clientId,
                    catId = route.catId,
                    initialAddressId = route.addressId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
