@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.settings

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.components.AppTimePickerDialog
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.DurationChoice
import com.ilcf.weilemao.ui.components.PermissionCard
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.launch

/** 设置页 */
@Composable
fun SettingsScreen(
    onOpenTemplates: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenRemote: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: SettingsViewModel = viewModel {
        SettingsViewModel(
            container.checklistDao,
            container.settingsRepository,
            container.crashLogger,
            container.photoDao,
            container.photoStorage,
        )
    }
    val photoStats by viewModel.photoStats.collectAsStateWithLifecycle()
    val templateCount by viewModel.templateCount.collectAsStateWithLifecycle()
    val defaultDuration by viewModel.defaultDuration.collectAsStateWithLifecycle()
    val remindMinutes by viewModel.remindMinutes.collectAsStateWithLifecycle()
    val summaryTime by viewModel.summaryTime.collectAsStateWithLifecycle()
    val lastBackupAt by viewModel.lastBackupAt.collectAsStateWithLifecycle()
    var showSummaryPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keeperEnabled by remember { mutableStateOf(container.reminderScheduler.isKeeperEnabled()) }
    var calendarEnabled by remember { mutableStateOf(container.calendarSync.isEnabled()) }
    // 打开日历提醒时要日历权限；不给的话开关退回去
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (container.calendarSync.hasPermission()) {
            container.calendarSync.setEnabled(true)
            calendarEnabled = true
            scope.launch { container.reminderScheduler.rescheduleAll() }
        } else {
            container.calendarSync.setEnabled(false)
            calendarEnabled = false
            SystemActions.toast(context, "没有日历权限，用不了日历提醒")
        }
    }
    var showCrashLog by remember { mutableStateOf(false) }

    // 版本号：右上角显示，反馈问题时一眼就知道装的是哪一版
    val versionText = remember { appVersionText(context) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                actions = {
                    Text(
                        text = versionText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PermissionCard(calendarEnabled = calendarEnabled)

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("上门前提醒", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "每张单开始前多久弹提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ChoiceChips(
                        options = (listOf(15, 30, 60, 90, 120) + remindMinutes).distinct().sorted(),
                        selected = remindMinutes,
                        label = { "提前 ${TimeFormat.duration(it)}" },
                        onSelect = viewModel::setRemindMinutes,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    Text(
                        "每晚汇总",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "每天 ${TimeFormat.time(summaryTime)} 告诉你明天有几单（没安排也会说）",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showSummaryPicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("修改")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("用系统日历提醒", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "一加、OPPO 等手机锁屏时，只有系统自带的日历能准时提醒。打开后，待上门的单和每晚汇总会写进手机日历里一个叫「喂了猫上门」的本地日历（不上传），由日历来提醒；关掉就删掉这个日历。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = calendarEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !container.calendarSync.hasPermission()) {
                                    calendarPermission.launch(
                                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
                                    )
                                } else {
                                    calendarEnabled = enabled
                                    container.calendarSync.setEnabled(enabled)
                                    scope.launch { container.reminderScheduler.rescheduleAll() }
                                }
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("提醒守护（常驻通知）", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "通知栏常驻一条安静的「下一次上门」，让 App 在后台保持醒着。一般用不着；用了日历提醒的手机不需要开。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = keeperEnabled,
                            onCheckedChange = { enabled ->
                                keeperEnabled = enabled
                                container.reminderScheduler.setKeeperEnabled(enabled)
                                // 立刻重排一次：开了就马上启动服务（App 在前台，允许启动），关了就马上停掉
                                scope.launch { container.reminderScheduler.rescheduleAll() }
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }

            Card(onClick = onOpenBackup, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("备份与恢复", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = lastBackupAt?.let { "上次备份：${TimeFormat.full(it)}" } ?: "还没备份过",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            }

            Card(onClick = onOpenRemote, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("电脑管理", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "在电脑浏览器里管理客户、地址和猫咪（手机电脑连同一个 WiFi）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            }

            Card(onClick = onOpenPhotos, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("照片管理", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = photoStats.ifBlank { "App 里的上门照片" } + "，可批量存相册、删除",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("服务人称呼", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "显示在服务报告底部，如「小林」「喵管家 林姐」。不填就不显示",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = viewModel.servicePerson,
                        onValueChange = viewModel::updateServicePerson,
                        singleLine = true,
                        placeholder = { Text("你的称呼") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("默认上门时长", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "新建上门单、批量排期时默认选这个",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DurationChoice(
                        selected = defaultDuration,
                        onSelect = viewModel::setDefaultDuration,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            Card(onClick = onOpenTemplates, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("检查清单模板", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = when (val count = templateCount) {
                                null -> "正在读取…"
                                else -> "共 $count 个模板"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("闪退记录", style = MaterialTheme.typography.titleMedium)
                    val log = viewModel.crashLog
                    if (log == null) {
                        Text("没有闪退记录", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(
                            text = "App 闪退过。" + log.lineSequence().firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "点「复制」后发给开发者，就能查到原因。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(onClick = { showCrashLog = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("查看")
                            }
                            TextButton(
                                onClick = { SystemActions.copyText(context, "闪退记录", log) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("复制")
                            }
                            TextButton(onClick = viewModel::clearCrashLog, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("清除")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSummaryPicker) {
        AppTimePickerDialog(
            initial = summaryTime,
            onConfirm = {
                viewModel.setSummaryTime(it)
                showSummaryPicker = false
            },
            onDismiss = { showSummaryPicker = false },
        )
    }

    val log = viewModel.crashLog
    if (showCrashLog && log != null) {
        AlertDialog(
            onDismissRequest = { showCrashLog = false },
            title = { Text("闪退记录") },
            text = {
                SelectionContainer {
                    Text(
                        text = log,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SystemActions.copyText(context, "闪退记录", log)
                    showCrashLog = false
                }) { Text("复制") }
            },
            dismissButton = { TextButton(onClick = { showCrashLog = false }) { Text("关闭") } },
        )
    }
}

/** 「v0.1.16 · build 16」 */
private fun appVersionText(context: Context): String = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
    "v${info.versionName} · build $code"
}.getOrDefault("")
