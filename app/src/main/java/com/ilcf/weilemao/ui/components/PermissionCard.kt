package com.ilcf.weilemao.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.util.PermissionStatus
import com.ilcf.weilemao.util.SystemActions
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/**
 * 设置页顶部：提醒能不能准时弹出，一项项检查，没开的给按钮直接跳过去开。
 * 从系统设置改完回来（页面重新可见）会自动重新检查。
 */
@Composable
fun PermissionCard(
    /** 设置页「用系统日历提醒」开关的状态（开着才检查日历权限） */
    calendarEnabled: Boolean,
) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    var status by remember { mutableStateOf(PermissionStatus.check(context)) }
    var showVendorHelp by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var logCount by remember { mutableStateOf(container.reminderLog.count()) }
    // 日历提醒开着（一加默认）时要日历权限
    val scope = rememberCoroutineScope()
    var calendarOk by remember { mutableStateOf(container.calendarSync.hasPermission()) }
    val calendarNeeded = calendarEnabled
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        calendarOk = container.calendarSync.hasPermission()
        if (calendarOk) {
            scope.launch { container.reminderScheduler.rescheduleAll() }
        } else {
            PermissionStatus.openAppDetails(context)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        status = PermissionStatus.check(context)
        logCount = container.reminderLog.count()
        val nowOk = container.calendarSync.hasPermission()
        // 去系统设置里给了日历权限再回来：马上同步一次
        if (nowOk && !calendarOk && calendarNeeded) scope.launch { container.reminderScheduler.rescheduleAll() }
        calendarOk = nowOk
    }
    val allGood = status.allGood && (!calendarNeeded || calendarOk)

    // 安卓 13 起先弹系统的"允许发送通知吗"；用户拒绝过的，系统不再弹，就直接去设置页
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        status = PermissionStatus.check(context)
        if (!granted) PermissionStatus.openNotificationSettings(context)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (allGood) {
            CardDefaults.cardColors()
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (allGood) "提醒设置 ✓ 都开好了" else "提醒设置：还有没开的",
                style = MaterialTheme.typography.titleMedium,
            )
            if (calendarNeeded) {
                PermissionRow(
                    title = "日历（用系统日历提醒）",
                    ok = calendarOk,
                    explain = "一加等手机锁屏时只有系统日历能准时提醒，要允许读写日历",
                    actionText = "允许",
                    onAction = {
                        calendarPermission.launch(
                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
                        )
                    },
                )
            }
            PermissionRow(
                title = "通知",
                ok = status.notifications,
                explain = "不开的话上门提醒、每晚汇总都弹不出来",
                actionText = "开启",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionStatus.openNotificationSettings(context)
                    }
                },
            )
            PermissionRow(
                title = "精确闹钟",
                ok = status.exactAlarm,
                explain = "不开的话提醒可能晚十几分钟",
                actionText = "开启",
                onAction = { PermissionStatus.openExactAlarmSettings(context) },
            )
            PermissionRow(
                title = "上门提醒：弹出 + 响铃",
                ok = status.visitChannel,
                explain = "「上门提醒」这类通知被系统设成了静默，只会躺在通知栏里，不响不弹",
                actionText = "去改",
                onAction = { PermissionStatus.openVisitChannelSettings(context) },
            )
            PermissionRow(
                title = "锁屏弹出提醒",
                ok = status.fullScreen,
                explain = "不开的话锁屏时提醒不会亮屏弹出",
                actionText = "开启",
                onAction = { PermissionStatus.openFullScreenSettings(context) },
            )
            PermissionRow(
                title = "电池优化：不限制",
                ok = status.batteryUnrestricted,
                explain = "不设的话手机省电时会把 App 关掉，提醒可能不响",
                actionText = "设置",
                onAction = { PermissionStatus.requestIgnoreBatteryOptimization(context) },
            )

            Text(
                "国产手机还有自己的「锁屏通知」「自启动」「后台运行」开关，App 没法替你打开，需要手动设一次。",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showVendorHelp = true },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("怎么设？") }
                OutlinedButton(
                    onClick = {
                        container.reminderScheduler.scheduleTest()
                        SystemActions.toast(
                            context,
                            if (container.reminderScheduler.usingCalendar()) {
                                "1～2 分钟后系统日历会弹出测试提醒，现在可以锁屏等着"
                            } else {
                                "1 分钟后会弹一条测试提醒，现在可以锁屏等着"
                            },
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("测试提醒") }
            }
            TextButton(onClick = { showLog = true }) { Text("提醒记录（$logCount 条，查提醒准不准时）") }
        }
    }

    if (showLog) {
        var lines by remember { mutableStateOf(container.reminderLog.readable()) }
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("最近的提醒记录") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (lines.isEmpty()) {
                        Text("还没有提醒响过。点「测试提醒」试一次。", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        Text(
                            "最新的在最上面。「收到」比计划晚很多，说明系统把提醒拖住了；只有「登记」没有「收到」，说明根本没送到。截图发给开发者就行。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showLog = false
                    logCount = container.reminderLog.count()
                }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(onClick = {
                    container.reminderLog.clear()
                    lines = emptyList()
                    logCount = 0
                }) { Text("清空") }
            },
        )
    }

    if (showVendorHelp) {
        AlertDialog(
            onDismissRequest = { showVendorHelp = false },
            title = { Text("手动打开锁屏和后台权限") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("点下面「打开应用详情」，然后按手机品牌找（菜单名字不同系统版本可能略有差别）：", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "一加 / OPPO（ColorOS）：\n" +
                            "· 通知管理 → 打开「锁屏通知」「横幅通知」「铃声」「振动」；点进「上门提醒」类别也确认一遍\n" +
                            "· 耗电管理 → 打开「允许完全后台行为」「允许自启动」「允许关联启动」",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "小米 / 红米（HyperOS / MIUI）：\n" +
                            "· 点下面「打开通知设置」→ 打开「悬浮通知」「锁屏通知」「响铃」「振动」\n" +
                            "· 同一页往下，点进「上门提醒」类别，里面的开关也全部打开\n" +
                            "· 应用详情 → 其他权限 → 「锁屏显示」「后台弹出界面」设为允许\n" +
                            "· 应用详情 → 省电策略 → 无限制；自启动 → 打开",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "另外在最近任务里把喂了猫「锁定」（下拉或长按卡片，出现小锁），一键清理时就不会被关掉。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "设完点「测试提醒」，锁屏等 1 分钟，能弹出来就说明好了。",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = { PermissionStatus.openNotificationSettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) { Text("打开通知设置") }
                    OutlinedButton(
                        onClick = { PermissionStatus.openAppDetails(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) { Text("打开应用详情") }
                }
            },
            confirmButton = { TextButton(onClick = { showVendorHelp = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    ok: Boolean,
    explain: String,
    actionText: String,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = (if (ok) "✓ " else "✗ ") + title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            if (!ok) Text(explain, style = MaterialTheme.typography.bodySmall)
        }
        if (!ok) {
            FilledTonalButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionText) }
        }
    }
}
