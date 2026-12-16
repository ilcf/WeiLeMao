@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.templates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.TemplateListItem
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.HintText
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class TemplateListViewModel(checklistDao: ChecklistDao) : ViewModel() {
    val templates: StateFlow<List<TemplateListItem>> = checklistDao.observeTemplateList()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** 检查清单模板列表（从设置页进入） */
@Composable
fun TemplateListScreen(
    onBack: () -> Unit,
    onOpenTemplate: (Long) -> Unit,
    onCreateTemplate: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: TemplateListViewModel = viewModel { TemplateListViewModel(container.checklistDao) }
    val templates by viewModel.templates.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { BackTopBar(title = "检查清单模板", onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateTemplate,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("新建模板") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                HintText("改模板只影响以后新建的上门单，已经建好的单不会变。")
            }
            items(templates, key = { it.template.id }) { item ->
                Card(onClick = { onOpenTemplate(item.template.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(item.template.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${item.itemCount} 项",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
