package com.ilcf.weilemao.ui.screen.clients

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.DiscardChangesDialog
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.FormTextField
import com.ilcf.weilemao.ui.components.SectionTitle

/** 客户新建 / 编辑 */
@Composable
fun ClientEditScreen(
    clientId: Long,
    onBack: () -> Unit,
    onSaved: (savedId: Long, isNew: Boolean) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: ClientEditViewModel = viewModel {
        ClientEditViewModel(clientId, container.profileRepository, container.clientDao, container.checklistDao)
    }
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }

    val requestBack: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    // 手机自带的返回键/返回手势：有没保存的修改时先拦下来问一下
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    val form = viewModel.form

    Scaffold(
        topBar = { BackTopBar(title = if (viewModel.isNew) "新建客户" else "编辑客户", onBack = requestBack) },
        bottomBar = {
            BottomActionBar(
                text = "保存",
                enabled = viewModel.loaded && !viewModel.saving,
                onClick = { viewModel.save { id -> onSaved(id, viewModel.isNew) } },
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
            FormTextField(
                label = "姓名 / 称呼 *",
                value = form.name,
                onValueChange = { v -> viewModel.update { copy(name = v) } },
                placeholder = "如：王姐、302 李先生",
                isError = viewModel.nameError,
                errorText = "请填写姓名或称呼",
            )
            FormTextField(
                label = "手机号",
                value = form.phone,
                onValueChange = { v -> viewModel.update { copy(phone = v) } },
                keyboardType = KeyboardType.Phone,
            )
            FormTextField(
                label = "微信昵称",
                value = form.wechatNickname,
                onValueChange = { v -> viewModel.update { copy(wechatNickname = v) } },
            )

            SectionTitle("紧急联系人（可选）")
            FormTextField(
                label = "姓名",
                value = form.emergencyContactName,
                onValueChange = { v -> viewModel.update { copy(emergencyContactName = v) } },
            )
            FormTextField(
                label = "电话",
                value = form.emergencyContactPhone,
                onValueChange = { v -> viewModel.update { copy(emergencyContactPhone = v) } },
                keyboardType = KeyboardType.Phone,
            )

            SectionTitle("其他")
            FieldLabel("默认检查清单模板（新建上门单时自动选它）")
            ChoiceChips(
                options = listOf<Long?>(null) + templates.map { it.id },
                selected = form.defaultTemplateId,
                label = { id ->
                    if (id == null) "不设置" else templates.firstOrNull { it.id == id }?.name.orEmpty()
                },
                onSelect = { id -> viewModel.update { copy(defaultTemplateId = id) } },
            )
            FormTextField(
                label = "备注",
                value = form.note,
                onValueChange = { v -> viewModel.update { copy(note = v) } },
                singleLine = false,
            )
        }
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
}
