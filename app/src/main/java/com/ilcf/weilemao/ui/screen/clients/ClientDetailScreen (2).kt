@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.clients

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.CatAvatar
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MapChooserDialog
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SectionHeader
import com.ilcf.weilemao.ui.components.StatusTag
import androidx.compose.foundation.clickable
import com.ilcf.weilemao.ui.components.rememberMapNavigationState
import com.ilcf.weilemao.ui.components.startNavigation
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.util.TimeFormat

/** 客户详情：基本信息、地址簿、名下的猫、上门记录 */
@Composable
fun ClientDetailScreen(
    clientId: Long,
    onBack: () -> Unit,
    onEditClient: () -> Unit,
    onAddAddress: () -> Unit,
    onEditAddress: (Long) -> Unit,
    onAddCat: (addressId: Long) -> Unit,
    onEditCat: (Long) -> Unit,
    onOpenVisit: (Long) -> Unit,
    onNewVisit: () -> Unit,
    onBatchSchedule: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: ClientDetailViewModel = viewModel {
        ClientDetailViewModel(
            clientId = clientId,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            visitDao = container.visitDao,
            checklistDao = container.checklistDao,
            repository = container.profileRepository,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mapState = rememberMapNavigationState()
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // 客户被删了（或者根本不存在）→ 自动返回
    LaunchedEffect(state.loaded, state.client) {
        if (state.loaded && state.client == null) onBack()
    }

    val client = state.client

    Scaffold(
        topBar = {
            BackTopBar(
                title = client?.name.orEmpty(),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEditClient) {
                        Icon(painterResource(R.drawable.ic_edit), contentDescription = "编辑客户")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = "更多")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (client?.isArchived == true) "取消归档" else "归档") },
                                onClick = {
                                    menuOpen = false
                                    client?.let { viewModel.setArchived(!it.isArchived) }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("删除客户") },
                                onClick = {
                                    menuOpen = false
                                    confirmDelete = true
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (client == null) return@Scaffold

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                ClientInfoCard(
                    client = client,
                    templateName = templates.firstOrNull { it.id == client.defaultTemplateId }?.name,
                    onDial = { phone -> SystemActions.dial(context, phone) },
                )
            }

            // —— 地址 ——
            item { SectionHeader(title = "地址", actionText = "添加地址", onAction = onAddAddress) }
            if (state.addresses.isEmpty()) {
                item { HintText("还没有地址。先添加地址，才能添加猫。") }
            }
            items(state.addresses, key = { "address-${it.id}" }) { address ->
                AddressCard(
                    address = address,
                    onClick = { onEditAddress(address.id) },
                    onNavigate = { startNavigation(context, mapState, address) },
                    onCopy = { SystemActions.copyAddress(context, address) },
                )
            }

            // —— 猫咪 ——
            item {
                SectionHeader(
                    title = "猫咪",
                    actionText = "添加猫咪",
                    actionEnabled = state.addresses.isNotEmpty(),
                    onAction = { onAddCat(state.addresses.firstOrNull()?.id ?: 0L) },
                )
            }
            if (state.cats.isEmpty()) {
                item { HintText(if (state.addresses.isEmpty()) "先添加地址" else "还没有猫") }
            }
            items(state.cats, key = { "cat-${it.cat.id}" }) { row ->
                Card(onClick = { onEditCat(row.cat.id) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CatAvatar(photoPath = row.avatarPath, name = row.cat.name)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (row.cat.isActive) row.cat.name else "${row.cat.name}（已停用）",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (row.cat.isActive) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            )
                            val detail = listOf(row.addressLabel, row.cat.coatAndMarks)
                                .filter { it.isNotBlank() }
                                .joinToString("  ·  ")
                            if (detail.isNotEmpty()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // —— 上门单 ——
            item { SectionHeader(title = "上门单") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onNewVisit,
                        enabled = state.addresses.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("新建上门单") }
                    OutlinedButton(
                        onClick = onBatchSchedule,
                        enabled = state.addresses.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) { Text("批量排期") }
                }
            }
            if (state.visits.isEmpty()) {
                item { HintText("还没有上门单") }
            }
            items(state.visits, key = { "visit-${it.id}" }) { visit ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenVisit(visit.id) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        TimeFormat.dateWithWeekday(TimeFormat.toLocalDate(visit.plannedStart)) +
                            "  " + TimeFormat.time(visit.plannedStart),
                        modifier = Modifier.weight(1f),
                    )
                    StatusTag(visit.status)
                }
            }
        }
    }

    MapChooserDialog(mapState)

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除客户？",
            text = "会同时删除「${client?.name.orEmpty()}」的所有地址、猫咪资料和照片，不能恢复。\n\n" +
                "已经有上门记录的客户不能删除，只能归档。",
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.delete()
            },
            onDismiss = { confirmDelete = false },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun ClientInfoCard(client: Client, templateName: String?, onDial: (String) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (client.isArchived) {
                Text(
                    text = "已归档",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            InfoRow(label = "手机号", value = client.phone, onDial = { onDial(client.phone) })
            InfoRow(label = "微信昵称", value = client.wechatNickname)
            val emergency = listOf(client.emergencyContactName, client.emergencyContactPhone)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            InfoRow(
                label = "紧急联系人",
                value = emergency,
                onDial = if (client.emergencyContactPhone.isNotBlank()) {
                    { onDial(client.emergencyContactPhone) }
                } else {
                    null
                },
            )
            InfoRow(label = "默认清单", value = templateName.orEmpty())
            InfoRow(label = "备注", value = client.note)
            if (client.phone.isBlank() && client.wechatNickname.isBlank() && client.note.isBlank() && emergency.isBlank()) {
                HintText("还没填联系方式，点右上角铅笔编辑")
            }
        }
    }
}

/** 一行"标签：内容"，内容为空就不显示；带 onDial 时右边有拨号按钮 */
@Composable
private fun InfoRow(label: String, value: String, onDial: (() -> Unit)? = null) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(88.dp),
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (onDial != null) {
            IconButton(onClick = onDial) {
                Icon(painterResource(R.drawable.ic_phone), contentDescription = "拨打 $label")
            }
        }
    }
}

@Composable
private fun AddressCard(
    address: Address,
    onClick: () -> Unit,
    onNavigate: () -> Unit,
    onCopy: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = address.label.ifBlank { "地址" },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "钥匙：${address.keyStatus.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (address.keyStatus == KeyStatus.RECEIVED) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(address.fullAddress, style = MaterialTheme.typography.bodyLarge)
            if (address.unitDetail.isNotBlank()) {
                Text(
                    text = address.unitDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.size(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onNavigate,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_navigation), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("导航")
                }
                OutlinedButton(
                    onClick = onCopy,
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
