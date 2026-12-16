package com.ilcf.weilemao.ui.screen.templates

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.DiscardChangesDialog
import com.ilcf.weilemao.ui.components.FormTextField
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.SectionTitle

/** 模板编辑：改名字、增删条目、上下调顺序 */
@Composable
fun TemplateEditScreen(
    templateId: Long,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: TemplateEditViewModel = viewModel {
        TemplateEditViewModel(templateId, container.templateRepository, container.checklistDao)
    }
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val requestBack: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    Scaffold(
        topBar = {
            BackTopBar(
                title = if (viewModel.isNew) "新建模板" else "编辑模板",
                onBack = requestBack,
                actions = {
                    if (!viewModel.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "删除模板")
                        }
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar(
                text = "保存",
                enabled = viewModel.loaded && !viewModel.saving,
                onClick = { viewModel.save(onSaved = onBack) },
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
                label = "模板名称 *",
                value = viewModel.name,
                onValueChange = viewModel::updateName,
                placeholder = "如：标准、多猫+喂药",
                isError = viewModel.nameError,
                errorText = "请填写模板名称",
            )

            SectionTitle("条目（${viewModel.items.size}）")
            HintText("「按猫展开」：建单时每只猫各生成一条，如「花花：添干粮」。空白的条目保存时会自动去掉。")

            viewModel.items.forEachIndexed { index, item ->
                // key：调顺序时让 Compose 知道"哪一行是哪一行"，输入框的焦点和光标不会串
                key(item.key) {
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            OutlinedTextField(
                                value = item.text,
                                onValueChange = { v -> viewModel.updateItem(item.key) { copy(text = v) } },
                                label = { Text("第 ${index + 1} 项") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = item.requiresPhoto,
                                    onClick = { viewModel.updateItem(item.key) { copy(requiresPhoto = !requiresPhoto) } },
                                    label = { Text("需拍照") },
                                )
                                FilterChip(
                                    selected = item.perCat,
                                    onClick = { viewModel.updateItem(item.key) { copy(perCat = !perCat) } },
                                    label = { Text("按猫展开") },
                                )
                            }
                            // 操作按钮单独一行：字体调大时也不会挤出屏幕
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { viewModel.moveUp(item.key) }, enabled = index > 0) {
                                    Icon(painterResource(R.drawable.ic_arrow_up), contentDescription = "上移")
                                }
                                IconButton(
                                    onClick = { viewModel.moveDown(item.key) },
                                    enabled = index < viewModel.items.lastIndex,
                                ) {
                                    Icon(painterResource(R.drawable.ic_arrow_down), contentDescription = "下移")
                                }
                                IconButton(onClick = { viewModel.removeItem(item.key) }) {
                                    Icon(painterResource(R.drawable.ic_delete), contentDescription = "删除这项")
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = viewModel::addItem,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(top = 8.dp),
            ) {
                Text("＋ 添加条目")
            }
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

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除这个模板？",
            text = "已经建好的上门单不受影响。把它设为默认模板的客户，会变成「不设置」。",
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onDeleted = onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
