package com.ilcf.weilemao.ui.navigation

import androidx.annotation.DrawableRes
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
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.screen.calendar.CalendarScreen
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

    Scaffold(
        bottomBar = {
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
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<TodayRoute> { TodayScreen() }
            composable<CalendarRoute> { CalendarScreen() }
            composable<ClientsRoute> { ClientsScreen() }
            composable<SettingsRoute> { SettingsScreen() }
        }
    }
}
