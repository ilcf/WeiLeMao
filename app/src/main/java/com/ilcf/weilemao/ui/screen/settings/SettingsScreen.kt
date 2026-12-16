package com.ilcf.weilemao.ui.screen.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.PlaceholderScreen

/** 设置页。阶段 1 只显示数据库状态，具体设置项后续阶段加。 */
@Composable
fun SettingsScreen() {
    val container = LocalAppContainer.current
    // viewModel { ... }：第一次进入时创建，之后复用同一个实例
    val viewModel: SettingsViewModel = viewModel { SettingsViewModel(container.checklistDao) }
    val templateCount by viewModel.templateCount.collectAsStateWithLifecycle()

    PlaceholderScreen(
        title = "设置",
        description = "服务人称呼、提醒时间、备份与恢复等设置项会在后续阶段加入。",
    ) {
        Spacer(Modifier.height(24.dp))
        Card {
            Text(
                text = when (val count = templateCount) {
                    null -> "正在读取数据库…"
                    else -> "数据库已就绪，预置检查清单模板 $count 个"
                },
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
