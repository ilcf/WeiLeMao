@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.visitrun

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.screen.visit.cancelConfirmText
import com.ilcf.weilemao.ui.screen.visit.deleteConfirmText
import com.ilcf.weilemao.ui.components.PhotoViewer
import com.ilcf.weilemao.ui.components.ViewerButton
import com.ilcf.weilemao.ui.components.VisitPhotoThumb
import com.ilcf.weilemao.ui.components.MapChooserDialog
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SectionHeader
import com.ilcf.weilemao.ui.components.rememberMapNavigationState
import com.ilcf.weilemao.ui.components.startNavigation
import com.ilcf.weilemao.util.StatusText
import com.ilcf.weilemao.util.TimeFormat

/**
 * 上门执行页（核心）。自上而下：打卡 → 须知 → 猫咪说明 → 上次记录 → 检查清单 → 猫咪状态 → 照片 → 备注。
 * 每一步操作立刻写库；App 被杀后重新打开会自动回到这里。
 */
@Composable
fun VisitRunScreen(
    visitId: Long,
    onBack: () -> Unit,
    onOpenCamera: (checklistItemId: Long, catId: Long) -> Unit,
    onFinished: () -> Unit,
    onOpenReport: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: VisitRunViewModel = viewModel {
        VisitRunViewModel(
            visitId = visitId,
            visitDao = container.visitDao,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            statusDao = container.catVisitStatusDao,
            checklistDao = container.checklistDao,
            photoDao = container.photoDao,
            runRepository = container.visitRunRepository,
            photoStorage = container.photoStorage,
            locationHelper = container.locationHelper,
            notificationHelper = container.notificationHelper,
            visitRepository = container.visitRepository,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mapState = rememberMapNavigationState()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // 全屏看图：当前看第几张（null = 没打开）；标记猫的小弹窗
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var tagFor by remember { mutableStateOf<Photo?>(null) }
    var deleteFor by remember { mutableStateOf<Photo?>(null) }

    // 打卡前申请定位权限；不管给不给都照常打卡
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.checkIn() }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris -> viewModel.importPhotos(uris) }

    LaunchedEffect(state.loaded, state.visit) {
        if (state.loaded && state.visit == null) onBack()
    }

    val visit = state.visit
    val inProgress = visit?.status == VisitStatus.IN_PROGRESS
    val catNames = state.cats.associate { it.id to it.name }

    Scaffold(
        topBar = {
            BackTopBar(
                title = state.client?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    if (visit != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "更多")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (inProgress) {
                                    DropdownMenuItem(
                                        text = { Text("撤回为待上门") },
                                        onClick = {
                                            menuOpen = false
                                            viewModel.revert(onReverted = onBack)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("取消这次上门") },
                                        onClick = {
                                            menuOpen = false
                                            confirmCancel = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("删除这张单", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        confirmDelete = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            when (visit?.status) {
                VisitStatus.IN_PROGRESS -> BottomActionBar(text = "结束上门", onClick = { confirmFinish = true })
                VisitStatus.COMPLETED -> BottomActionBar(text = "改好了，去生成报告", onClick = onOpenReport)
                else -> Unit
            }
        },
    ) { padding ->
        if (visit == null) return@Scaffold
        val address = state.address

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // —— 地址 + 打卡 ——
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        if (address != null) {
                            Text(address.label.ifBlank { "地址" }, style = MaterialTheme.typography.titleMedium)
                            Text(address.fullAddress, style = MaterialTheme.typography.bodyLarge)
                            if (address.unitDetail.isNotBlank()) {
                                Text(address.unitDetail, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        val arrival = visit.actualArrivalAt
                        if (arrival == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (container.locationHelper.hasPermission()) {
                                            viewModel.checkIn()
                                        } else {
                                            locationPermission.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                                ),
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp),
                                ) { Text("到达打卡", style = MaterialTheme.typography.titleMedium) }
                                if (address != null) {
                                    OutlinedButton(
                                        onClick = { startNavigation(context, mapState, address) },
                                        modifier = Modifier.heightIn(min = 56.dp),
                                    ) { Text("导航") }
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "✓ 已打卡 ${TimeFormat.time(arrival)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(12.dp))
                                when {
                                    viewModel.locating -> {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text(" 正在定位…", style = MaterialTheme.typography.bodySmall)
                                    }
                                    visit.arrivalLatitude != null -> Text("已记录位置", style = MaterialTheme.typography.bodySmall)
                                    else -> Text("未记录位置", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }

            // —— 须知（打卡前默认展开，方便在门口看门禁、密码） ——
            if (address != null) {
                item {
                    CollapsibleCard(title = "入户须知 / 钥匙 / 家中须知", initiallyExpanded = visit.actualArrivalAt == null) {
                        HouseInfoContent(address)
                    }
                }
            }
            if (state.cats.isNotEmpty()) {
                item {
                    CollapsibleCard(title = "猫咪说明（喂食 / 喂药 / 性格）", initiallyExpanded = false) {
                        CatCareContent(state.cats, state.avatars)
                    }
                }
            }
            viewModel.lastRecord?.let { record ->
                item { LastRecordCard(record, state.cats) }
            }

            // —— 检查清单 ——
            val doneCount = state.checklist.count { it.isDone }
            item { SectionHeader(title = "检查清单（$doneCount / ${state.checklist.size}）") }
            if (state.checklist.isEmpty()) {
                item { HintText("这张单没有检查项") }
            }
            items(state.checklist, key = { "item-${it.id}" }) { item ->
                ChecklistRow(
                    item = item,
                    onToggle = {
                        if (item.requiresPhoto && !item.isDone) {
                            onOpenCamera(item.id, item.catId ?: 0L)
                        } else {
                            viewModel.toggleItem(item)
                        }
                    },
                    onReasonChange = { reason -> viewModel.setItemReason(item, reason) },
                )
            }

            // —— 猫咪状态 ——
            if (state.cats.isNotEmpty()) {
                item { SectionHeader(title = "猫咪状态") }
                items(state.cats, key = { "cat-${it.id}" }) { cat ->
                    CatStatusBlock(
                        cat = cat,
                        avatarPath = state.avatars[cat.id],
                        status = state.statuses[cat.id],
                        onChange = { transform -> viewModel.updateCatStatus(cat.id, transform) },
                    )
                }
            }

            // —— 照片 ——
            item {
                val inReport = state.photos.count { it.includeInReport }
                SectionHeader(
                    title = if (state.photos.isEmpty()) {
                        "照片"
                    } else {
                        "照片（${state.photos.size} 张，$inReport 张进报告）"
                    },
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onOpenCamera(0L, 0L) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("拍照") }
                    OutlinedButton(
                        onClick = {
                            pickPhotos.launch(
                                PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !viewModel.importing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text(if (viewModel.importing) "导入中…" else "从相册导入") }
                }
            }
            if (state.photos.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(state.photos, key = { _, photo -> photo.id }) { index, photo ->
                            VisitPhotoThumb(
                                photo = photo,
                                catName = photo.catId?.let { catNames[it] },
                                onClick = { viewerIndex = index },
                            )
                        }
                    }
                }
                item { HintText("点照片看大图，可以标记是哪只猫、设置进不进报告（最多 ${VisitRunRepository.MAX_REPORT_PHOTOS} 张）、删除；长按大图可以保存到相册或发微信") }
            }

            // —— 本次备注 ——
            item { SectionHeader(title = "本次备注（会写进报告）") }
            item {
                var note by remember(visit.id) { mutableStateOf(visit.note) }
                OutlinedTextField(
                    value = note,
                    onValueChange = {
                        note = it
                        viewModel.saveNote(it)
                    },
                    placeholder = { Text("想跟客户说的话，如：花花今天特别亲人") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    MapChooserDialog(mapState)

    // 结束上门：有没勾的项或没填的猫，提醒一下，但允许强制结束
    val visitForDelete = state.visit
    if (confirmDelete && visitForDelete != null) {
        ConfirmDialog(
            title = "删除这张单？",
            text = deleteConfirmText(visitForDelete.status),
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmCancel) {
        ConfirmDialog(
            title = "取消这次上门？",
            text = cancelConfirmText(inProgress = true),
            confirmText = "取消这次上门",
            onConfirm = {
                confirmCancel = false
                viewModel.cancel(onCancelled = onBack)
            },
            onDismiss = { confirmCancel = false },
        )
    }

    if (confirmFinish) {
        val unfinished = state.checklist.filter { !it.isDone }
        val unfilledCats = state.cats.filter { !StatusText.isFilled(state.statuses[it.id]) }
        if (unfinished.isEmpty() && unfilledCats.isEmpty()) {
            LaunchedEffect(Unit) {
                confirmFinish = false
                viewModel.finish(onFinished)
            }
        } else {
            ConfirmDialog(
                title = "还有没完成的",
                text = buildString {
                    if (unfinished.isNotEmpty()) {
                        append("${unfinished.size} 项没勾：")
                        append(unfinished.take(4).joinToString("、") { it.text })
                        if (unfinished.size > 4) append(" 等")
                        append("\n")
                    }
                    if (unfilledCats.isNotEmpty()) {
                        append("${unfilledCats.size} 只猫没填状态：")
                        append(unfilledCats.joinToString("、") { it.name })
                    }
                    append("\n\n确定要结束吗？")
                },
                confirmText = "仍然结束",
                onConfirm = {
                    confirmFinish = false
                    viewModel.finish(onFinished)
                },
                onDismiss = { confirmFinish = false },
            )
        }
    }

    // 全屏看图 + 底部操作
    viewerIndex?.let { index ->
        PhotoViewer(
            photos = state.photos,
            initialIndex = index,
            catNames = catNames,
            onDismiss = { viewerIndex = null },
            actions = { photo ->
                if (state.cats.isNotEmpty()) {
                    ViewerButton(text = "标记猫", onClick = { tagFor = photo })
                }
                ViewerButton(
                    text = if (photo.includeInReport) "✓ 进报告" else "不进报告",
                    onClick = { viewModel.setPhotoInReport(photo, !photo.includeInReport) },
                )
                ViewerButton(text = "删除", onClick = { deleteFor = photo }, danger = true)
            },
        )
    }

    // 标记是哪只猫
    tagFor?.let { photo ->
        AlertDialog(
            onDismissRequest = { tagFor = null },
            title = { Text("拍的是哪只猫") },
            text = {
                ChoiceChips(
                    options = listOf<Long?>(null) + state.cats.map { it.id },
                    selected = photo.catId,
                    label = { id -> if (id == null) "不标记" else catNames[id].orEmpty() },
                    onSelect = { id ->
                        viewModel.tagPhoto(photo, id)
                        tagFor = null
                    },
                )
            },
            confirmButton = { TextButton(onClick = { tagFor = null }) { Text("关闭") } },
        )
    }

    deleteFor?.let { photo ->
        ConfirmDialog(
            title = "删除这张照片？",
            text = "删除后不能恢复。",
            confirmText = "删除",
            onConfirm = {
                viewModel.deletePhoto(photo)
                deleteFor = null
            },
            onDismiss = { deleteFor = null },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
