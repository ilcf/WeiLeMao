@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.clients

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.dao.ClientListItem
import com.ilcf.weilemao.ui.components.HintText

/** 客户列表（底部"客户"tab） */
@Composable
fun ClientsScreen(
    onOpenClient: (Long) -> Unit,
    onCreateClient: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: ClientListViewModel = viewModel { ClientListViewModel(container.clientDao) }
    val clients by viewModel.clients.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("客户") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateClient,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("新建客户") },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            OutlinedTextField(
                value = viewModel.keyword,
                onValueChange = viewModel::updateKeyword,
                placeholder = { Text("搜姓名、手机号或猫名") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingIcon = if (viewModel.keyword.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.updateKeyword("") }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "清空")
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp)) {
                FilterChip(
                    selected = viewModel.showArchived,
                    onClick = viewModel::toggleShowArchived,
                    label = { Text("显示已归档") },
                )
            }

            val list = clients
            when {
                list == null -> Unit // 加载中，什么都不显示（通常一闪而过）
                list.isEmpty() -> HintText(
                    text = if (viewModel.keyword.isBlank()) {
                        "还没有客户，点右下角「新建客户」开始录入"
                    } else {
                        "没有找到匹配的客户"
                    },
                    center = true,
                    modifier = Modifier.padding(32.dp),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list, key = { it.client.id }) { item ->
                        ClientCard(item = item, onClick = { onOpenClient(item.client.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientCard(item: ClientListItem, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.client.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (item.client.isArchived) {
                    Text(
                        text = "已归档",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            val subtitle = listOf(item.client.phone, item.catNames.orEmpty())
                .filter { it.isNotBlank() }
                .joinToString("  ·  ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
