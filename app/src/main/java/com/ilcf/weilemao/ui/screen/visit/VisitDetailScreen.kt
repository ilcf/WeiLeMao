@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.visit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.CatAvatar
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MapChooserDialog
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.PhotoViewer
import com.ilcf.weilemao.ui.components.SectionTitle
import com.ilcf.weilemao.ui.components.StatusTag
import com.ilcf.weilemao.ui.components.TimeChoice
import com.ilcf.weilemao.ui.components.VisitPhotoThumb
import com.ilcf.weilemao.ui.components.rememberMapNavigationState
import com.ilcf.weilemao.ui.components.startNavigation
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalTime

/** 上门单详情 */
@Composable
fun VisitDetailScreen(
    visitId: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onStartVisit: () -> Unit,
    onOpenReport: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: VisitDetailViewModel = viewModel {
        VisitDetailViewModel(
            visitId = visitId,
            visitDao = container.visitDao,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            statusDao = container.catVisitStatusDao,
            checklistDao = container.checklistDao,
            photoDao = container.photoDao,
            visitRepository = container.visitRepository,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mapState = rememberMapNavigationState()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmCancelSeries by remember { mutableStateOf(false) }
    var showChangeSeriesTime by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.loaded, state.visit) {
        if (state.loaded && state.visit == null) onBack()
    }

    val visit = state.visit
    val catNames = state.cats.associate { it.id to it.name }
    val pending = visit?.status == VisitStatus.PENDING
    val inProgress = visit?.status == VisitStatus.IN_PROGRESS
    val hasSeriesActions = visit?.seriesId != null && state.pendingInSeries.isNotEmpty()

    Scaffold(
        topBar = {
            BackTopBar(
                title = state.client?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    if (pending) {
                        IconButton(onClick = onEdit) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = "编辑")
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "更多")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("复制这张单") },
                                onClick = {
                                    menuOpen = false
                                    onCopy()
                                },
                            )
                            if (pending || inProgress) {
                                DropdownMenuItem(
                                    text = { Text("取消这张单") },
                                    onClick = {
                                        menuOpen = false
                                        confirmCancel = true
                                    },
                                )
                            }
                            if (visit?.status == VisitStatus.CANCELLED) {
                                DropdownMenuItem(
                                    text = { Text("恢复为待上门") },
                                    onClick = {
                                        menuOpen = false
                                        viewModel.restore()
                                    },
                                )
                            }
                            if (visit != null) {
                                DropdownMenuItem(
                                    text = { Text("删除这张单", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        confirmDelete = true
                                    },
                                )
                            }
                            if (hasSeriesActions) {
                                DropdownMenuItem(
                                    text = { Text("整批改时间") },
                                    onClick = {
                                        menuOpen = false
                                        showChangeSeriesTime = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("整批取消") },
                                    onClick = {
                                        menuOpen = false
                                        confirmCancelSeries = true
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
                VisitStatus.PENDING -> BottomActionBar(text = "开始上门", onClick = onStartVisit)
                VisitStatus.IN_PROGRESS -> BottomActionBar(text = "继续上门", onClick = onStartVisit)
                VisitStatus.COMPLETED -> Surface(tonalElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onStartVisit,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp),
                        ) { Text("修改上门记录") }
                        Button(
                            onClick = onOpenReport,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp),
                        ) { Text("服务报告") }
                    }
                }
                else -> Unit
            }
        },
    ) { padding ->
        if (visit == null) return@Scaffold

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // —— 时间 ——
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusTag(visit.status)
                Spacer(Modifier.width(8.dp))
                Text(
                    TimeFormat.dateWithWeekday(TimeFormat.toLocalDate(visit.plannedStart)),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = "${TimeFormat.timeRange(visit.plannedStart, visit.durationMinutes)}（${TimeFormat.duration(visit.durationMinutes)}）",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = 4.dp),
            )

            // —— 地址 ——
            val address = state.address
            if (address != null) {
                SectionTitle("地址")
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(address.label.ifBlank { "地址" }, style = MaterialTheme.typography.titleMedium)
                        Text(address.fullAddress, style = MaterialTheme.typography.bodyLarge)
                        if (address.unitDetail.isNotBlank()) {
                            Text(
                                address.unitDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Button(
                                onClick = { startNavigation(context, mapState, address) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_navigation), contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("导航")
                            }
                            OutlinedButton(
                                onClick = { SystemActions.copyAddress(context, address) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_copy), contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("复制地址")
                            }
                        }
                    }
                }
            }

            // —— 猫 ——
            SectionTitle("猫咪（${state.cats.size}）")
            if (state.cats.isEmpty()) HintText("这张单没有关联猫")
            state.cats.forEach { cat ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatAvatar(photoPath = null, name = cat.name, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                        if (cat.coatAndMarks.isNotBlank()) {
                            Text(
                                cat.coatAndMarks,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // —— 检查清单 ——
            val templateName = templates.firstOrNull { it.id == visit.templateId }?.name
            SectionTitle(
                if (templateName != null) {
                    "检查清单（$templateName · ${state.checklist.size} 项）"
                } else {
                    "检查清单（${state.checklist.size} 项）"
                },
            )
            if (state.checklist.isEmpty()) HintText("没有检查项")
            state.checklist.forEach { item ->
                Text(
                    text = buildString {
                        append(if (item.isDone) "✓ " else "· ")
                        append(item.text)
                        if (item.requiresPhoto) append("（需拍照）")
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            if (visit.note.isNotBlank()) {
                SectionTitle("备注")
                Text(visit.note, style = MaterialTheme.typography.bodyLarge)
            }

            // —— 照片 ——（点开看原图和水印）
            if (state.photos.isNotEmpty()) {
                val inReport = state.photos.count { it.includeInReport }
                SectionTitle("照片（${state.photos.size} 张，$inReport 张进报告）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.photos.forEachIndexed { index, photo ->
                        VisitPhotoThumb(
                            photo = photo,
                            catName = photo.catId?.let { catNames[it] },
                            onClick = { viewerIndex = index },
                            size = 96.dp,
                        )
                    }
                }
                HintText("点照片看大图，长按大图可以保存到相册或发微信。要删照片、换进报告的照片，点下面「修改上门记录」")
            }

            if (state.series.isNotEmpty()) {
                SectionTitle("批量排期")
                val done = state.series.count { it.status == VisitStatus.COMPLETED }
                val cancelled = state.series.count { it.status == VisitStatus.CANCELLED }
                Text(
                    "这一批共 ${state.series.size} 张：待上门 ${state.pendingInSeries.size}，" +
                        "已完成 $done，已取消 $cancelled",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    MapChooserDialog(mapState)

    viewerIndex?.let { index ->
        PhotoViewer(
            photos = state.photos,
            initialIndex = index,
            catNames = catNames,
            onDismiss = { viewerIndex = null },
        )
    }

    if (confirmCancel) {
        ConfirmDialog(
            title = "取消这张单？",
            text = cancelConfirmText(inProgress),
            confirmText = "取消这张单",
            onConfirm = {
                confirmCancel = false
                viewModel.cancel()
            },
            onDismiss = { confirmCancel = false },
        )
    }

    if (confirmDelete && visit != null) {
        ConfirmDialog(
            title = "删除这张单？",
            text = deleteConfirmText(visit.status),
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (confirmCancelSeries) {
        ConfirmDialog(
            title = "整批取消？",
            text = "这一批里还没上门的 ${state.pendingInSeries.size} 张单会全部取消。已完成的不受影响。",
            confirmText = "全部取消",
            onConfirm = {
                confirmCancelSeries = false
                viewModel.cancelSeries()
            },
            onDismiss = { confirmCancelSeries = false },
        )
    }

    if (showChangeSeriesTime) {
        ChangeSeriesTimeDialog(
            slots = state.seriesTimeSlots,
            pendingCount = { slot ->
                if (slot == null) {
                    state.pendingInSeries.size
                } else {
                    state.pendingInSeries.count {
                        TimeFormat.toLocalTime(it.plannedStart).withSecond(0).withNano(0) == slot
                    }
                }
            },
            onConfirm = { from, to ->
                showChangeSeriesTime = false
                viewModel.changeSeriesTime(from, to)
            },
            onDismiss = { showChangeSeriesTime = false },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}

/**
 * 整批改时间。一天只有一个时间点时直接选新时间；
 * 一天有好几档（如 09:00 和 18:00）时，先选改哪一档，免得全挤到同一个时间。
 */
@Composable
private fun ChangeSeriesTimeDialog(
    slots: List<LocalTime>,
    pendingCount: (LocalTime?) -> Int,
    onConfirm: (from: LocalTime?, to: LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val multiple = slots.size > 1
    var from by remember { mutableStateOf(if (multiple) slots.first() else null) }
    var to by remember { mutableStateOf(slots.firstOrNull() ?: LocalTime.of(9, 0)) }
    val count = pendingCount(from)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("整批改时间") },
        text = {
            Column {
                Text("只改这一批里还没上门的单，日期不变。", style = MaterialTheme.typography.bodyMedium)
                if (multiple) {
                    FieldLabel("改哪一档")
                    ChoiceChips(
                        options = slots,
                        selected = from,
                        label = { TimeFormat.time(it) },
                        onSelect = { from = it },
                    )
                }
                FieldLabel("改成")
                TimeChoice(selected = to, onSelect = { to = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(from, to) }, enabled = count > 0) { Text("改 $count 张") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 取消确认的文字：进行中的单多一句"记录会保留"（今日页长按取消也用） */
fun cancelConfirmText(inProgress: Boolean): String =
    if (inProgress) {
        "这张单已经开始了。取消后，已经记录的打卡、勾选、照片都会保留，单显示为「已取消」，之后可以恢复。"
    } else {
        "单会保留，显示为「已取消」，之后可以恢复。"
    }

/** 删除确认的文字：按状态说清楚会丢掉什么（详情页、执行页、今日页长按共用） */
fun deleteConfirmText(status: VisitStatus): String = when (status) {
    VisitStatus.COMPLETED ->
        "这张单已经完成。删除后，上门记录、照片、服务报告都会一起删掉，不能恢复；" +
            "以后这个地址的「上次上门」对比也会少这一次。\n\n已经存到手机相册的照片不受影响。"
    VisitStatus.IN_PROGRESS ->
        "这张单正在进行中。删除后，已经记录的打卡、勾选、猫咪状态、照片都会一起删掉，不能恢复。"
    else ->
        "删除后不能恢复。\n\n只是不去了的话，用「取消」更好：单会保留，之后还能恢复。"
}
