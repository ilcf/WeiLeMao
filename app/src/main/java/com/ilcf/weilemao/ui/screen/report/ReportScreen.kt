package com.ilcf.weilemao.ui.screen.report

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.util.ShareHelper

/**
 * 服务报告：只预览和分享。
 * 内容（照片、猫咪状态、清单、备注）都在「修改上门记录」里改，改完回来自动是最新的。
 */
@Composable
fun ReportScreen(
    visitId: Long,
    onBack: () -> Unit,
    onEditRecord: () -> Unit,
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val viewModel: ReportViewModel = viewModel {
        ReportViewModel(
            visitId = visitId,
            visitDao = container.visitDao,
            clientDao = container.clientDao,
            catDao = container.catDao,
            statusDao = container.catVisitStatusDao,
            checklistDao = container.checklistDao,
            photoDao = container.photoDao,
            settingsRepository = container.settingsRepository,
            runRepository = container.visitRunRepository,
            renderer = container.reportRenderer,
        )
    }

    Scaffold(
        topBar = { BackTopBar(title = "服务报告", onBack = onBack) },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onEditRecord,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("修改上门记录") }
                    Button(
                        onClick = { viewModel.prepareShare { file -> ShareHelper.shareImage(context, file) } },
                        enabled = !viewModel.generating && viewModel.reportFile != null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("分享给客户") }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            HintText("要换照片、改猫咪状态或备注，点「修改上门记录」，改完再回到这里就是最新的")
            val file = viewModel.reportFile
            when {
                viewModel.generating -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                file != null -> AsyncImage(
                    model = file,
                    contentDescription = "报告预览",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp)),
                )
            }
        }
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
