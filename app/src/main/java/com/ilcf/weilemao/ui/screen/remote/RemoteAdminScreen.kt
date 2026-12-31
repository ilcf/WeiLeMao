package com.ilcf.weilemao.ui.screen.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.remote.RemoteApi
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.util.SystemActions

/**
 * 电脑管理：手机开一个小网页服务，电脑浏览器打开地址就能管理客户、地址、猫和上门单。
 * 只在这个页面开着时运行，屏幕保持常亮；离开页面或 10 分钟没操作自动关闭。
 */
@Composable
fun RemoteAdminScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val viewModel: RemoteAdminViewModel = viewModel {
        RemoteAdminViewModel(
            api = RemoteApi(
                context = context.applicationContext,
                profileRepository = container.profileRepository,
                clientDao = container.clientDao,
                addressDao = container.addressDao,
                catDao = container.catDao,
                checklistDao = container.checklistDao,
                photoStorage = container.photoStorage,
                settingsRepository = container.settingsRepository,
                visitRepository = container.visitRepository,
                visitDao = container.visitDao,
                statusDao = container.catVisitStatusDao,
            ),
            crashLogger = container.crashLogger,
        )
    }

    // 服务开着时屏幕常亮：一加等手机熄屏后会把 App 冻住，电脑那边就打不开了
    val view = LocalView.current
    DisposableEffect(viewModel.running) {
        view.keepScreenOn = viewModel.running
        onDispose { view.keepScreenOn = false }
    }
    // 离开这个页面就关掉服务
    DisposableEffect(Unit) {
        onDispose { viewModel.stop() }
    }

    Scaffold(topBar = { BackTopBar(title = "电脑管理", onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HintText("在电脑浏览器里管理客户、地址、猫咪资料（包括上传猫咪照片）和上门单（月历、新建、批量排期）。电脑上改完，手机上马上就能看到，提醒也会自动跟着变。")

            val url = viewModel.url
            if (viewModel.running && url != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("在电脑浏览器地址栏输入：", style = MaterialTheme.typography.bodyMedium)
                        SelectionContainer {
                            Text(url, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { SystemActions.copyText(context, "电脑管理地址", url) }) {
                            Text("复制地址")
                        }
                        Text(
                            text = viewModel.lastAccess?.let { "电脑已连接：$it" } ?: "等待电脑连接…",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Button(
                    onClick = { viewModel.stop() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) { Text("关闭") }
                HintText(
                    "使用时请停在这个页面，屏幕会保持常亮。离开这个页面、或者 10 分钟没操作，会自动关闭。",
                )
            } else {
                Button(
                    onClick = { viewModel.start() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) { Text("开启电脑管理") }
            }

            viewModel.notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Text("怎么用", style = MaterialTheme.typography.titleMedium)
            HintText(
                "1. 手机和电脑连同一个 WiFi（或者电脑连手机开的热点）\n" +
                    "2. 点「开启电脑管理」\n" +
                    "3. 电脑浏览器（Edge、Chrome 都行）输入上面显示的地址\n" +
                    "4. 用完点「关闭」",
            )
            HintText(
                "安全：只有同一个 WiFi 里的设备能打开；门锁密码在电脑上只能改、不能看；" +
                    "备份恢复只能在手机上做。别在咖啡馆、商场这类公共 WiFi 下开。",
            )
        }
    }
}
