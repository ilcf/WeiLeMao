@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.settings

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.ilcf.weilemao.ui.components.DurationChoice
import com.ilcf.weilemao.util.SystemActions

/** 设置页 */
@Composable
fun SettingsScreen(onOpenTemplates: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: SettingsViewModel = viewModel {
        SettingsViewModel(container.checklistDao, container.settingsRepository, container.crashLogger)
    }
    val templateCount by viewModel.templateCount.collectAsStateWithLifecycle()
    val defaultDuration by viewModel.defaultDuration.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCrashLog by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("设置") }) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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

            Text(
                text = "提醒、备份与恢复等设置会在阶段 5 加入。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
