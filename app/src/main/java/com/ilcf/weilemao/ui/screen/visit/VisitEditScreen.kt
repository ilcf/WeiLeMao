package com.ilcf.weilemao.ui.screen.visit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.AppDatePickerDialog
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
import com.ilcf.weilemao.ui.components.TimeChoice
import com.ilcf.weilemao.util.ConflictDetector
import com.ilcf.weilemao.util.TimeFormat

/** 新建 / 编辑 / 复制上门单 */
@Composable
fun VisitEditScreen(
    visitId: Long,
    copyFromId: Long,
    initialClientId: Long,
    initialEpochDay: Long,
    onBack: () -> Unit,
    onSaved: (visitId: Long, isNew: Boolean) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: VisitEditViewModel = viewModel {
        VisitEditViewModel(
            visitId = visitId,
            copyFromId = copyFromId,
            initialClientId = initialClientId,
            initialEpochDay = initialEpochDay,
            visitRepository = container.visitRepository,
            settingsRepository = container.settingsRepository,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            checklistDao = container.checklistDao,
            visitDao = container.visitDao,
            statusDao = container.catVisitStatusDao,
        )
    }
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val addresses by viewModel.addresses.collectAsStateWithLifecycle()
    val cats by viewModel.catsAtAddress.collectAsStateWithLifecycle()
    val dayVisits by viewModel.dayVisits.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val requestBack: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    val form = viewModel.form
    val title = when {
        viewModel.isEdit -> "编辑上门单"
        viewModel.isCopy -> "复制上门单"
        else -> "新建上门单"
    }

    Scaffold(
        topBar = { BackTopBar(title = title, onBack = requestBack) },
        bottomBar = {
            BottomActionBar(
                text = "保存",
                enabled = viewModel.loaded && viewModel.editable && !viewModel.saving,
                onClick = { viewModel.save(onSaved) },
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
            if (!viewModel.editable) {
                HintText("这张单已经开始或结束，只能查看，不能修改。")
            }

            SectionTitle("客户")
            ClientField(
                clientName = viewModel.clientName,
                clients = clients,
                onPick = { viewModel.selectClient(it.id) },
                enabled = !viewModel.isEdit,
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
                SectionTitle("这次照顾哪几只猫")
                CatCheckList(cats = cats, selectedIds = form.catIds.toSet(), onToggle = viewModel::toggleCat)
            }

            SectionTitle("检查清单模板")
            ChoiceChips(
                options = listOf<Long?>(null) + templates.map { it.id },
                selected = form.templateId,
                label = { id -> if (id == null) "不用模板" else templates.firstOrNull { it.id == id }?.name.orEmpty() },
                onSelect = { id -> viewModel.update { copy(templateId = id) } },
            )

            SectionTitle("时间")
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(TimeFormat.dateWithWeekday(form.date), style = MaterialTheme.typography.titleMedium)
            }
            FieldLabel("开始时间")
            TimeChoice(selected = form.time, onSelect = { t -> viewModel.update { copy(time = t) } })
            FieldLabel("预计时长")
            DurationChoice(
                selected = form.durationMinutes,
                onSelect = { m -> viewModel.update { copy(durationMinutes = m) } },
            )

            // 时间冲突提醒（只提醒，不拦着）
            val overlaps = ConflictDetector.overlapping(
                startMillis = viewModel.startMillis,
                durationMinutes = form.durationMinutes,
                others = dayVisits.map { it.visit },
                excludeId = viewModel.excludeIdForConflict,
            )
            if (overlaps.isNotEmpty()) {
                val names = dayVisits.filter { item -> overlaps.any { it.id == item.visit.id } }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "和这些单时间重叠：",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        names.forEach { item ->
                            Text(
                                "${TimeFormat.timeRange(item.visit.plannedStart, item.visit.durationMinutes)}  ${item.clientName}",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            SectionTitle("备注")
            FormTextField(
                label = "这次的特别说明",
                value = form.note,
                onValueChange = { v -> viewModel.update { copy(note = v) } },
                singleLine = false,
                minLines = 2,
            )
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initial = form.date,
            onConfirm = { date ->
                viewModel.update { copy(date = date) }
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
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
