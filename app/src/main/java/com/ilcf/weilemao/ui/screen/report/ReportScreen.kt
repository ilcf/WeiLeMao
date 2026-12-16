@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SectionTitle
import com.ilcf.weilemao.util.ShareHelper

/** 服务报告：选照片、改备注、预览长图、分享到微信 */
@Composable
fun ReportScreen(
    visitId: Long,
    onBack: () -> Unit,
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
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val selectedCount = photos.count { it.includeInReport }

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
                        onClick = { viewModel.generate() },
                        enabled = viewModel.loaded && !viewModel.generating,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("重新生成") }
                    Button(
                        onClick = { viewModel.prepareShare { file -> ShareHelper.shareImage(context, file) } },
                        enabled = viewModel.loaded && !viewModel.generating,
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
            // —— 选照片 ——
            SectionTitle("放进报告的照片（已选 $selectedCount / ${ReportViewModel.MAX_PHOTOS}）")
            if (photos.isEmpty()) {
                HintText("这次没有拍照片")
            } else {
                HintText("点照片选中 / 取消")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    photos.forEach { photo ->
                        val selected = photo.includeInReport
                        Box(
                            Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { viewModel.togglePhoto(photo) },
                        ) {
                            AsyncImage(
                                model = container.photoStorage.resolve(photo.filePath),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(96.dp),
                                alpha = if (selected) 1f else 0.45f,
                            )
                            if (selected) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("✓", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // —— 总备注 ——
            SectionTitle("总备注")
            OutlinedTextField(
                value = viewModel.note,
                onValueChange = viewModel::updateNote,
                placeholder = { Text("想跟客户说的话") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            // —— 预览 ——
            SectionTitle("预览")
            if (viewModel.stale && !viewModel.generating) {
                HintText("内容改过了，点「重新生成」看最新效果（直接分享也会自动重新生成）")
            }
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
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp)),
                )
            }
        }
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
