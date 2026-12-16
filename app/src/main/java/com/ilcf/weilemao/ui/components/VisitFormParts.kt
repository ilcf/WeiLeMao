package com.ilcf.weilemao.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.Client

/*
 * 新建上门单、批量排期两个页面共用的表单零件。
 */

/** 选客户：显示当前客户，点了弹出客户列表。enabled = false 时只显示不能改 */
@Composable
fun ClientField(
    clientName: String?,
    clients: List<Client>,
    onPick: (Client) -> Unit,
    enabled: Boolean = true,
) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = { showPicker = true },
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Text(clientName ?: "点这里选择客户", style = MaterialTheme.typography.titleMedium)
    }
    if (showPicker) {
        ClientPickerDialog(
            clients = clients,
            onPick = {
                onPick(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/** 客户选择弹窗，带搜索 */
@Composable
fun ClientPickerDialog(
    clients: List<Client>,
    onPick: (Client) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember { mutableStateOf("") }
    val filtered = clients.filter {
        keyword.isBlank() || it.name.contains(keyword.trim()) || it.phone.contains(keyword.trim())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择客户") },
        text = {
            Column {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    placeholder = { Text("搜姓名或手机号") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (filtered.isEmpty()) {
                        HintText("没有匹配的客户", modifier = Modifier.padding(top = 8.dp))
                    }
                    filtered.forEach { client ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(client) }
                                .heightIn(min = 56.dp)
                                .padding(vertical = 10.dp),
                        ) {
                            Text(client.name, style = MaterialTheme.typography.bodyLarge)
                            if (client.phone.isNotBlank()) {
                                Text(
                                    client.phone,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 勾选这次要照顾的猫。每行整行可点，大勾选框 */
@Composable
fun CatCheckList(
    cats: List<Cat>,
    selectedIds: Set<Long>,
    onToggle: (Long) -> Unit,
) {
    if (cats.isEmpty()) {
        HintText("这个地址下没有在册的猫")
        return
    }
    cats.forEach { cat ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { onToggle(cat.id) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = cat.id in selectedIds, onCheckedChange = { onToggle(cat.id) })
            Spacer(Modifier.width(8.dp))
            Column {
                Text(cat.name, style = MaterialTheme.typography.bodyLarge)
                if (cat.coatAndMarks.isNotBlank()) {
                    Text(
                        cat.coatAndMarks,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
