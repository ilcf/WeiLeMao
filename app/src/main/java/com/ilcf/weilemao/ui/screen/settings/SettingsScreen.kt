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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.util.SystemActions

/** 设置页 */
@Composable
fun SettingsScreen() {
    val container = LocalAppContainer.current
    val viewModel: SettingsViewModel = viewModel {
        SettingsViewModel(container.checklistDao, container.crashLogger)
    }
    val templateCount by viewModel.templateCount.collectAsStateWithLifecycle()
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
                    Text("数据库", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = when (val count = templateCount) {
                            null -> "正在读取…"
                            else -> "已就绪，预置检查清单模板 $count 个"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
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
                text = "服务人称呼、提醒时间、备份与恢复等设置会在后续阶段加入。",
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
