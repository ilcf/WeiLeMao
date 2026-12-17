package com.ilcf.weilemao.ui.screen.backup

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SectionTitle
import com.ilcf.weilemao.util.AppRestarter
import com.ilcf.weilemao.util.ShareHelper
import com.ilcf.weilemao.util.TimeFormat

/** 备份与恢复、导出 CSV */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val viewModel: BackupViewModel = viewModel {
        BackupViewModel(
            appContext = context.applicationContext,
            backupManager = container.backupManager,
            csvExporter = container.csvExporter,
            crashLogger = container.crashLogger,
            settingsRepository = container.settingsRepository,
            photoDao = container.photoDao,
            photoStorage = container.photoStorage,
        )
    }
    val visitPhotoStats by viewModel.visitPhotoStats.collectAsStateWithLifecycle()
    val lastBackupAt by viewModel.lastBackupAt.collectAsStateWithLifecycle()
    var confirmRestoreUri by remember { mutableStateOf<Uri?>(null) }

    // 系统的"保存到…"界面：用户选位置和文件名，我们拿到一个可写的地址
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(viewModel::backupTo)
    }
    val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsvTo)
    }
    // 系统的"选择文件"界面。从微信存下来的 zip 类型可能不标准，所以什么类型都让选，选完我们自己校验
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmRestoreUri = uri
    }

    // 干活时不让返回（恢复做到一半退出页面也不会中断，但用户容易以为没做完）
    BackHandler(enabled = viewModel.busy) {}

    Scaffold(topBar = { BackTopBar(title = "备份与恢复", onBack = { if (!viewModel.busy) onBack() }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            viewModel.busyText?.let { text ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            // —— 备份 ——
            SectionTitle("备份")
            Text(
                text = lastBackupAt?.let { "上次备份：${TimeFormat.full(it)}" } ?: "还没备份过",
                style = MaterialTheme.typography.bodyLarge,
            )
            HintText("备份是一个 zip，里面有全部客户、地址、猫、上门记录和照片。换手机或重装 App 后用它恢复。")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = !viewModel.busy) { viewModel.includeVisitPhotos = !viewModel.includeVisitPhotos },
            ) {
                Checkbox(
                    checked = viewModel.includeVisitPhotos,
                    onCheckedChange = { viewModel.includeVisitPhotos = it },
                    enabled = !viewModel.busy,
                )
                Text(
                    text = if (visitPhotoStats.isBlank()) "包含上门照片" else "包含上门照片（$visitPhotoStats）",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (!viewModel.includeVisitPhotos) {
                HintText(
                    "不带照片的备份很快、文件很小，但换手机恢复后上门照片会没有。春节结束一定要勾上做一次完整备份。",
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Button(
                onClick = { createBackup.launch(viewModel.backupFileName()) },
                enabled = !viewModel.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text("备份到手机文件夹") }
            OutlinedButton(
                onClick = {
                    viewModel.backupForShare { file -> ShareHelper.shareFile(context, file, "application/zip", "发送备份") }
                },
                enabled = !viewModel.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text("备份并发送（微信文件传输助手等）") }
            HintText(
                "⚠ 备份里有门锁密码等全部资料，没有加密。只发给自己（比如微信「文件传输助手」）或存到自己的网盘，不要转给别人。",
                color = MaterialTheme.colorScheme.error,
            )

            // —— 恢复 ——
            SectionTitle("恢复")
            HintText("选一个之前备份的 zip。恢复会用备份里的内容替换掉手机上现在的全部数据（替换前会自动把现在的数据备份一份）。")
            OutlinedButton(
                onClick = { openBackup.launch(arrayOf("*/*")) },
                enabled = !viewModel.busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) { Text("从备份文件恢复") }
            viewModel.latestAutoBackup()?.let { auto ->
                TextButton(
                    onClick = { ShareHelper.shareFile(context, auto, "application/zip", "发送恢复前的自动备份") },
                    enabled = !viewModel.busy,
                ) { Text("恢复错了？发送恢复前的自动备份（${TimeFormat.full(auto.lastModified())}）") }
            }

            // —— 导出 ——
            SectionTitle("导出客户档案（CSV）")
            HintText("一张表，一行一只猫，带客户和地址信息，电脑上用 Excel 打开。不包含门锁密码。")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { createCsv.launch(viewModel.csvFileName()) },
                    enabled = !viewModel.busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp),
                ) { Text("存到手机") }
                OutlinedButton(
                    onClick = { viewModel.exportCsvForShare { file -> ShareHelper.shareFile(context, file, "text/csv", "发送客户档案") } },
                    enabled = !viewModel.busy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp),
                ) { Text("发送") }
            }
        }
    }

    confirmRestoreUri?.let { uri ->
        ConfirmDialog(
            title = "用这个备份恢复？",
            text = "手机上现在的全部数据会被备份里的内容替换掉。\n\n替换前会自动把现在的数据备份一份，万一选错了还能找回来。",
            confirmText = "恢复",
            onConfirm = {
                confirmRestoreUri = null
                viewModel.restoreFrom(uri)
            },
            onDismiss = { confirmRestoreUri = null },
        )
    }

    viewModel.restoreDoneText?.let { text ->
        // 不能点外面关掉：必须点按钮重启
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text("恢复完成") },
            text = { Text(text) },
            confirmButton = { Button(onClick = { AppRestarter.restart(context) }) { Text("重新启动") } },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
