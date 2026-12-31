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
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.screen.address.AddressEditScreen
import com.ilcf.weilemao.ui.screen.backup.BackupScreen
import com.ilcf.weilemao.ui.screen.photos.PhotoManagerScreen
import com.ilcf.weilemao.ui.screen.remote.RemoteAdminScreen
import com.ilcf.weilemao.util.PermissionStatus
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.ui.screen.camera.WatermarkCameraScreen
import com.ilcf.weilemao.ui.screen.report.ReportScreen
import com.ilcf.weilemao.ui.screen.visitrun.VisitRunScreen
import com.ilcf.weilemao.ui.screen.calendar.CalendarScreen
import com.ilcf.weilemao.ui.screen.cat.CatEditScreen
import com.ilcf.weilemao.ui.screen.clients.ClientDetailScreen
import com.ilcf.weilemao.ui.screen.clients.ClientEditScreen
import com.ilcf.weilemao.ui.screen.clients.ClientsScreen
import com.ilcf.weilemao.ui.screen.settings.SettingsScreen
import com.ilcf.weilemao.ui.screen.templates.TemplateEditScreen
import com.ilcf.weilemao.ui.screen.templates.TemplateListScreen
import com.ilcf.weilemao.ui.screen.today.TodayScreen
import com.ilcf.weilemao.ui.screen.visit.BatchScheduleScreen
import com.ilcf.weilemao.ui.screen.visit.VisitDetailScreen
import com.ilcf.weilemao.ui.screen.visit.VisitEditScreen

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
fun AppRoot(
    openVisitId: Long? = null,
    onOpenVisitHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // App 被系统杀掉后重新打开：如果有进行中的上门单，直接回到执行页，已填的内容都在。
    // rememberSaveable：转屏等情况不会重复跳转，只在冷启动时检查一次
    val container = LocalAppContainer.current
    var resumeChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!resumeChecked) {
            resumeChecked = true
            // 从提醒通知点进来的，优先去通知那张单，不自动跳执行页
            if (openVisitId == null) {
                container.visitDao.getInProgress()?.let { navController.navigate(VisitRunRoute(it.id)) }
            }
        }
    }

    // 第一次打开 App：如果提醒相关的设置没开好，弹一次引导（只弹一次，之后在设置页和今日页提示条里看）
    val context = LocalContext.current
    var showPermissionGuide by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_GUIDE_SHOWN, false)) {
            prefs.edit().putBoolean(KEY_GUIDE_SHOWN, true).apply()
            if (!PermissionStatus.check(context).allGood) showPermissionGuide = true
        }
    }
    if (showPermissionGuide) {
        AlertDialog(
            onDismissRequest = { showPermissionGuide = false },
            title = { Text("先把提醒设置好") },
            text = {
                Text(
                    "喂了猫会在每次上门前、每天晚上提醒你。\n\n" +
                        "要让提醒在锁屏时也准时弹出，需要打开通知、允许后台运行。花一分钟设置一下？",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionGuide = false
                    navController.navigateToTab(SettingsRoute)
                }) { Text("去设置") }
            },
            dismissButton = { TextButton(onClick = { showPermissionGuide = false }) { Text("以后再说") } },
        )
    }

    // 点了上门提醒通知：打开那张单的详情
    LaunchedEffect(openVisitId) {
        val id = openVisitId ?: return@LaunchedEffect
        navController.navigate(VisitDetailRoute(id)) { launchSingleTop = true }
        onOpenVisitHandled()
    }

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
                            onClick = { navController.navigateToTab(destination.route) },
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
            composable<TodayRoute> {
                TodayScreen(
                    onOpenVisit = { id -> navController.navigate(VisitDetailRoute(id)) },
                    onStartVisit = { id -> navController.navigate(VisitRunRoute(id)) },
                    onNewVisit = { navController.navigate(VisitEditRoute()) },
                    onOpenSettings = { navController.navigateToTab(SettingsRoute) },
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onCopyVisit = { id -> navController.navigate(VisitEditRoute(copyFromId = id)) },
                )
            }
            composable<CalendarRoute> {
                CalendarScreen(
                    onOpenVisit = { id -> navController.navigate(VisitDetailRoute(id)) },
                    onNewVisit = { date -> navController.navigate(VisitEditRoute(epochDay = date.toEpochDay())) },
                    onBatchSchedule = { navController.navigate(BatchScheduleRoute()) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenTemplates = { navController.navigate(TemplateListRoute) },
                    onOpenBackup = { navController.navigate(BackupRoute) },
                    onOpenPhotos = { navController.navigate(PhotoManagerRoute) },
                    onOpenRemote = { navController.navigate(RemoteAdminRoute) },
                )
            }

            composable<RemoteAdminRoute> {
                RemoteAdminScreen(onBack = { navController.popBackStack() })
            }

            composable<PhotoManagerRoute> {
                PhotoManagerScreen(onBack = { navController.popBackStack() })
            }

            composable<BackupRoute> {
                BackupScreen(onBack = { navController.popBackStack() })
            }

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
                    onOpenVisit = { visitId -> navController.navigate(VisitDetailRoute(visitId)) },
                    onNewVisit = { navController.navigate(VisitEditRoute(clientId = route.clientId)) },
                    onBatchSchedule = { navController.navigate(BatchScheduleRoute(route.clientId)) },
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

            // —— 上门单 ——

            composable<VisitDetailRoute> { entry ->
                val route = entry.toRoute<VisitDetailRoute>()
                VisitDetailScreen(
                    visitId = route.visitId,
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(VisitEditRoute(visitId = route.visitId)) },
                    onCopy = { navController.navigate(VisitEditRoute(copyFromId = route.visitId)) },
                    onStartVisit = { navController.navigate(VisitRunRoute(route.visitId)) },
                    onOpenReport = { navController.navigate(ReportRoute(route.visitId)) },
                )
            }

            // —— 上门执行 ——

            composable<VisitRunRoute> { entry ->
                val route = entry.toRoute<VisitRunRoute>()
                VisitRunScreen(
                    visitId = route.visitId,
                    onBack = { navController.popBackStack() },
                    onOpenCamera = { itemId, catId ->
                        navController.navigate(CameraRoute(route.visitId, checklistItemId = itemId, catId = catId))
                    },
                    onFinished = {
                        // 结束上门 → 直接去报告页；执行页从返回栈去掉，报告页按返回回到之前的页面
                        navController.navigate(ReportRoute(route.visitId)) {
                            popUpTo<VisitRunRoute> { inclusive = true }
                        }
                    },
                    onOpenReport = {
                        navController.navigate(ReportRoute(route.visitId)) {
                            popUpTo<VisitRunRoute> { inclusive = true }
                        }
                    },
                )
            }

            composable<CameraRoute> { entry ->
                val route = entry.toRoute<CameraRoute>()
                WatermarkCameraScreen(
                    visitId = route.visitId,
                    checklistItemId = route.checklistItemId,
                    initialCatId = route.catId,
                    onBack = { navController.popBackStack() },
                )
            }

            composable<ReportRoute> { entry ->
                val route = entry.toRoute<ReportRoute>()
                ReportScreen(
                    visitId = route.visitId,
                    onBack = { navController.popBackStack() },
                    onEditRecord = {
                        // 报告页换成执行页；改完点「结束上门」又会回到一个新的报告页
                        navController.navigate(VisitRunRoute(route.visitId)) {
                            popUpTo<ReportRoute> { inclusive = true }
                        }
                    },
                )
            }

            composable<VisitEditRoute> { entry ->
                val route = entry.toRoute<VisitEditRoute>()
                VisitEditScreen(
                    visitId = route.visitId,
                    copyFromId = route.copyFromId,
                    initialClientId = route.clientId,
                    initialEpochDay = route.epochDay,
                    onBack = { navController.popBackStack() },
                    onSaved = { _, isNew ->
                        // 保存后都回到进来之前的页面（从今日页新建就回今日页）。
                        // 以前新建完会停在详情页，底部就是「开始上门」，很容易误触
                        if (isNew) SystemActions.toast(context, "已保存")
                        navController.popBackStack()
                    },
                )
            }

            composable<BatchScheduleRoute> { entry ->
                val route = entry.toRoute<BatchScheduleRoute>()
                BatchScheduleScreen(
                    initialClientId = route.clientId,
                    onBack = { navController.popBackStack() },
                )
            }

            // —— 模板 ——

            composable<TemplateListRoute> {
                TemplateListScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTemplate = { id -> navController.navigate(TemplateEditRoute(id)) },
                    onCreateTemplate = { navController.navigate(TemplateEditRoute()) },
                )
            }

            composable<TemplateEditRoute> { entry ->
                val route = entry.toRoute<TemplateEditRoute>()
                TemplateEditScreen(
                    templateId = route.templateId,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

/**
 * 切到底部的某个 tab：不无限叠加页面，回到起始页那一层，
 * 并保存/恢复每个 tab 自己的状态（比如滚动位置）。
 */
private fun NavController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private const val UI_PREFS = "ui"
private const val KEY_GUIDE_SHOWN = "permission_guide_shown"
