@file:OptIn(ExperimentalFoundationApi::class)

package com.ilcf.weilemao.ui.screen.photos

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.PhotoViewer
import com.ilcf.weilemao.util.GalleryHelper
import com.ilcf.weilemao.util.SystemActions

/**
 * 照片管理：App 里所有上门照片，按上门单分组。
 * 点照片看大图；长按进入多选；多选后底部「保存到相册」「删除」。
 */
@Composable
fun PhotoManagerScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val viewModel: PhotoManagerViewModel = viewModel {
        PhotoManagerViewModel(
            photoDao = container.photoDao,
            catDao = container.catDao,
            photoStorage = container.photoStorage,
            runRepository = container.visitRunRepository,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    // 看大图：哪一组、第几张
    var viewer by remember { mutableStateOf<Pair<List<Photo>, Int>?>(null) }

    // 安卓 9 及以下存相册要存储权限；安卓 10 起用不着
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.saveSelectedToGallery(context)
        } else {
            SystemActions.toast(context, "没有存储权限，存不了相册")
        }
    }

    // 多选时按返回 = 退出多选，不是离开页面
    BackHandler(enabled = viewModel.selecting && viewModel.busyText == null) { viewModel.clearSelection() }

    Scaffold(
        topBar = {
            if (viewModel.selecting) {
                BackTopBar(
                    title = "已选 ${viewModel.selected.size} 张",
                    onBack = { viewModel.clearSelection() },
                    actions = {
                        TextButton(onClick = { viewModel.selectAll() }) { Text("全选") }
                    },
                )
            } else {
                BackTopBar(title = "照片管理", onBack = onBack)
            }
        },
        bottomBar = {
            if (viewModel.selecting) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (GalleryHelper.needsPermission(context)) {
                                    storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                } else {
                                    viewModel.saveSelectedToGallery(context)
                                }
                            },
                            enabled = viewModel.busyText == null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp),
                        ) { Text("保存到相册") }
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            enabled = viewModel.busyText == null,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp),
                        ) { Text("删除") }
                    }
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 100.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 8.dp)) {
                    viewModel.busyText?.let { text ->
                        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(24.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    if (state.loaded) {
                        Text(
                            text = if (state.totalCount == 0) "还没有上门照片" else "共 ${state.totalCount} 张，约 ${state.totalSizeText}",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (state.totalCount > 0) {
                            HintText("点照片看大图，长按开始多选。删除只删 App 里的，已经存到手机相册的不受影响。")
                        }
                    }
                }
            }

            state.groups.forEach { group ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "header-${group.visitId}") {
                    val ids = group.photos.map { it.id }
                    val allSelected = viewModel.selected.containsAll(ids)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text(
                            text = "${group.title}（${group.photos.size}）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { viewModel.toggleGroup(group) },
                            enabled = viewModel.busyText == null,
                        ) { Text(if (allSelected) "取消这组" else "选这组") }
                    }
                }
                items(group.photos, key = { it.id }) { photo ->
                    PhotoCell(
                        photo = photo,
                        catName = photo.catId?.let { state.catNames[it] },
                        selected = photo.id in viewModel.selected,
                        onClick = {
                            if (viewModel.selecting) {
                                viewModel.toggle(photo)
                            } else {
                                viewer = group.photos to group.photos.indexOf(photo)
                            }
                        },
                        onLongClick = { viewModel.toggle(photo) },
                    )
                }
            }
        }
    }

    viewer?.let { (photos, index) ->
        PhotoViewer(
            photos = photos,
            initialIndex = index,
            catNames = state.catNames,
            onDismiss = { viewer = null },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除选中的 ${viewModel.selected.size} 张照片？",
            text = "这些照片会从对应的上门记录里去掉，服务报告重新生成时也不会有它们。删除后不能恢复。\n\n已经存到手机相册的不受影响。",
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.deleteSelected()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}

/** 一格照片：选中时加边框和对勾；左下角标猫名 */
@Composable
private fun PhotoCell(
    photo: Photo,
    catName: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val photoStorage = LocalAppContainer.current.photoStorage
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .then(
                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        AsyncImage(
            model = photoStorage.resolve(photo.filePath),
            contentDescription = "照片",
            contentScale = ContentScale.Crop,
            alpha = if (selected) 0.7f else 1f,
            modifier = Modifier.fillMaxSize(),
        )
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            ) { Text("✓", color = Color.White, style = MaterialTheme.typography.labelLarge) }
        }
        if (catName != null) {
            Text(
                text = catName,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color(0x99000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}
