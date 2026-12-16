@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.visit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.components.AppDateRangePickerDialog
import com.ilcf.weilemao.ui.components.AppTimePickerDialog
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.CatCheckList
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.ClientField
import com.ilcf.weilemao.ui.components.DiscardChangesDialog
import com.ilcf.weilemao.ui.components.DurationChoice
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.FormTextField
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SectionTitle
import com.ilcf.weilemao.util.ConflictDetector
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.util.TimeFormat
import com.ilcf.weilemao.util.VisitSchedule
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** 批量排期 */
@Composable
fun BatchScheduleScreen(
    initialClientId: Long,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: BatchScheduleViewModel = viewModel {
        BatchScheduleViewModel(
            initialClientId = initialClientId,
            visitRepository = container.visitRepository,
            settingsRepository = container.settingsRepository,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            checklistDao = container.checklistDao,
            visitDao = container.visitDao,
        )
    }
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val addresses by viewModel.addresses.collectAsStateWithLifecycle()
    val cats by viewModel.catsAtAddress.collectAsStateWithLifecycle()
    val existing by viewModel.existingInRange.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDiscard by remember { mutableStateOf(false) }
    var showRangePicker by remember { mutableStateOf(false) }
    var showAddTime by remember { mutableStateOf(false) }

    val requestBack: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    val form = viewModel.form
    val preview = viewModel.preview
    val count = viewModel.effectiveCount

    Scaffold(
        topBar = { BackTopBar(title = "批量排期", onBack = requestBack) },
        bottomBar = {
            BottomActionBar(
                text = if (count > 0) "生成 $count 张上门单" else "没有要生成的单",
                enabled = viewModel.loaded && !viewModel.saving && count > 0,
                onClick = {
                    viewModel.generate { generated ->
                        SystemActions.toast(context, "已生成 $generated 张上门单")
                        onBack()
                    }
                },
            )
        },
    ) { padding ->
        if (!viewModel.loaded) return@Scaffold

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            SectionTitle("客户")
            ClientField(
                clientName = viewModel.clientName,
                clients = clients,
                onPick = { viewModel.selectClient(it.id) },
            )

            if (form.clientId != null) {
                SectionTitle("地址")
                if (addresses.isEmpty()) {
                    HintText("这个客户还没有地址，先去客户页添加")
                } else {
                    ChoiceChips(
                        options = addresses.map { it.id },
                        selected = form.addressId,
                        label = { id ->
                            addresses.firstOrNull { it.id == id }?.let { it.label.ifBlank { it.fullAddress } }.orEmpty()
                        },
                        onSelect = viewModel::selectAddress,
                    )
                }
            }

            if (form.addressId != null) {
                SectionTitle("照顾哪几只猫")
                CatCheckList(cats = cats, selectedIds = form.catIds.toSet(), onToggle = viewModel::toggleCat)
            }

            SectionTitle("检查清单模板")
            ChoiceChips(
                options = listOf<Long?>(null) + templates.map { it.id },
                selected = form.templateId,
                label = { id -> if (id == null) "不用模板" else templates.firstOrNull { it.id == id }?.name.orEmpty() },
                onSelect = { id -> viewModel.update { copy(templateId = id) } },
            )

            SectionTitle("日期范围")
            val days = ChronoUnit.DAYS.between(form.startDate, form.endDate) + 1
            OutlinedButton(
                onClick = { showRangePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(
                    "${TimeFormat.dateWithWeekday(form.startDate)} – ${TimeFormat.dateWithWeekday(form.endDate)}（$days 天）",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            FieldLabel("频率")
            ChoiceChips(
                options = listOf(1, 2, 3),
                selected = form.everyNDays,
                label = { n ->
                    when (n) {
                        1 -> "每天"
                        2 -> "隔一天"
                        else -> "每 $n 天"
                    }
                },
                onSelect = { n -> viewModel.update { copy(everyNDays = n) } },
            )
            FieldLabel("每天的时间点（可以加多个，如早晚各一次）")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                form.times.forEach { time ->
                    InputChip(
                        selected = true,
                        onClick = { viewModel.removeTime(time) },
                        label = { Text(TimeFormat.time(time)) },
                        trailingIcon = if (form.times.size > 1) {
                            {
                                Icon(
                                    painterResource(R.drawable.ic_close),
                                    contentDescription = "去掉这个时间",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
                AssistChip(
                    onClick = { showAddTime = true },
                    label = { Text("＋ 加时间点") },
                )
            }
            FieldLabel("每次时长")
            DurationChoice(
                selected = form.durationMinutes,
                onSelect = { m -> viewModel.update { copy(durationMinutes = m) } },
            )
            FormTextField(
                label = "备注（每张单都会带上）",
                value = form.note,
                onValueChange = { v -> viewModel.update { copy(note = v) } },
                singleLine = false,
                minLines = 2,
            )

            // —— 预览 ——
            SectionTitle("预览：将生成 $count 张")
            if (preview.size >= VisitSchedule.MAX_VISITS) {
                HintText("一次最多生成 ${VisitSchedule.MAX_VISITS} 张，范围太大了，缩短一点")
            }
            val existingVisits = existing.map { it.visit }
            preview.forEach { dateTime ->
                val isExcluded = dateTime in viewModel.excluded
                val startMillis = TimeFormat.toMillis(dateTime)
                val conflicts = ConflictDetector.overlapping(startMillis, form.durationMinutes, existingVisits)
                val conflictNames = existing.filter { item -> conflicts.any { it.id == item.visit.id } }
                    .joinToString("、") { it.clientName }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "${TimeFormat.dateWithWeekday(dateTime.toLocalDate())}  ${TimeFormat.time(dateTime.toLocalTime())}",
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (isExcluded) TextDecoration.LineThrough else null,
                            color = if (isExcluded) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                        )
                        if (conflicts.isNotEmpty() && !isExcluded) {
                            Text(
                                text = "和 $conflictNames 时间重叠",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    TextButton(onClick = { viewModel.toggleExcluded(dateTime) }) {
                        Text(if (isExcluded) "恢复" else "去掉")
                    }
                }
                HorizontalDivider()
            }
        }
    }

    if (showRangePicker) {
        AppDateRangePickerDialog(
            initialStart = form.startDate,
            initialEnd = form.endDate,
            onConfirm = { start, end ->
                viewModel.setRange(start, end)
                showRangePicker = false
            },
            onDismiss = { showRangePicker = false },
        )
    }

    if (showAddTime) {
        AppTimePickerDialog(
            initial = LocalTime.of(18, 0),
            onConfirm = {
                viewModel.addTime(it)
                showAddTime = false
            },
            onDismiss = { showAddTime = false },
        )
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onDiscard = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
