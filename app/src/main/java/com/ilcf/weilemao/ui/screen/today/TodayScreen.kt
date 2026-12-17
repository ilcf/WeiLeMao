@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MapChooserDialog
import com.ilcf.weilemao.ui.components.NoticeBanner
import com.ilcf.weilemao.ui.components.VisitCard
import com.ilcf.weilemao.ui.components.rememberMapNavigationState
import com.ilcf.weilemao.ui.components.startNavigation
import com.ilcf.weilemao.ui.screen.visit.cancelConfirmText
import com.ilcf.weilemao.ui.screen.visit.deleteConfirmText
import com.ilcf.weilemao.util.ConflictDetector
import com.ilcf.weilemao.util.PermissionStatus
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.launch

/** 今日（App 首页）：打开就能看到今天要去哪几家，两下点击开始导航 */
@Composable
fun TodayScreen(
    onOpenVisit: (Long) -> Unit,
    onStartVisit: (Long) -> Unit,
    onNewVisit: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackup: () -> Unit,
    onCopyVisit: (visitId: Long) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: TodayViewModel = viewModel {
        TodayViewModel(
            container.visitDao,
            container.addressDao,
            container.clientDao,
            container.settingsRepository,
            container.visitRepository,
        )
    }
    val items by viewModel.items.collectAsStateWithLifecycle()
    val keysToReturn by viewModel.keysToReturn.collectAsStateWithLifecycle()
    val backupHint by viewModel.backupHint.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mapState = rememberMapNavigationState()

    // 长按了哪张单（弹出复制 / 取消菜单）；确认取消哪张
    var menuFor by remember { mutableStateOf<VisitListItem?>(null) }
    var confirmCancelFor by remember { mutableStateOf<VisitListItem?>(null) }
    var confirmDeleteFor by remember { mutableStateOf<VisitListItem?>(null) }

    // 每次回到这个页面（比如从系统设置里改完权限回来）都重新查一下权限
    var permissions by remember { mutableStateOf(PermissionStatus.check(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissions = PermissionStatus.check(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("今日")
                        Text(
                            TimeFormat.dateWithWeekday(viewModel.today),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewVisit,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("新建上门单") },
            )
        },
    ) { padding ->
        val list = items ?: return@Scaffold
        val active = list.filter { it.visit.status != VisitStatus.CANCELLED }
        val done = active.count { it.visit.status == VisitStatus.COMPLETED }
        val conflicts = ConflictDetector.conflictingIds(list.map { it.visit })

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // —— 顶部提示条 ——
            if (!permissions.remindersReady) {
                item {
                    NoticeBanner(
                        text = when {
                            !permissions.notifications -> "通知没打开，上门提醒弹不出来"
                            !permissions.visitChannel -> "上门提醒被系统设成了静默，不响也不弹"
                            !permissions.fullScreen -> "锁屏弹出提醒没打开，锁屏时提醒不会亮屏"
                            else -> "精确闹钟没打开，提醒可能会晚"
                        },
                        actionText = "去设置",
                        onAction = onOpenSettings,
                        warning = true,
                    )
                }
            }
            items(keysToReturn, key = { "key-${it.addressId}" }) { key ->
                NoticeBanner(
                    text = "记得归还 ${key.clientName}（${key.addressLabel}）的钥匙",
                    actionText = "已归还",
                    onAction = { viewModel.markKeyReturned(key.addressId) },
                )
            }
            backupHint?.let { hint ->
                item {
                    NoticeBanner(text = "$hint，该备份了", actionText = "去备份", onAction = onOpenBackup)
                }
            }

            item {
                Column(Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = if (active.isEmpty()) "今天没有上门安排" else "已完成 $done / 共 ${active.size} 单",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (active.isNotEmpty()) {
                        LinearProgressIndicator(
                            progress = { done.toFloat() / active.size },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                    }
                }
            }
            if (list.isEmpty()) {
                item { HintText("点右下角「新建上门单」，或去客户页批量排期", center = true) }
            } else {
                item { HintText("长按单子可以复制、取消、删除") }
            }
            items(list, key = { it.visit.id }) { item ->
                val canAct = item.visit.status == VisitStatus.PENDING || item.visit.status == VisitStatus.IN_PROGRESS
                VisitCard(
                    item = item,
                    conflict = item.visit.id in conflicts,
                    onClick = { onOpenVisit(item.visit.id) },
                    onLongClick = { menuFor = item },
                    actions = if (canAct) {
                        {
                            Button(
                                onClick = {
                                    scope.launch {
                                        viewModel.address(item.visit.addressId)?.let {
                                            startNavigation(context, mapState, it)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp),
                            ) {
                                Icon(painterResource(R.drawable.ic_navigation), contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("导航")
                            }
                            OutlinedButton(
                                onClick = { onStartVisit(item.visit.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp),
                            ) {
                                Text(if (item.visit.status == VisitStatus.IN_PROGRESS) "继续上门" else "开始上门")
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }

    MapChooserDialog(mapState)

    // 长按菜单：和详情页右上角 ⋮ 里的一样
    menuFor?.let { item ->
        val status = item.visit.status
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text("${TimeFormat.time(item.visit.plannedStart)} ${item.clientName}") },
            text = {
                Column {
                    MenuOption("复制这张单") {
                        menuFor = null
                        onCopyVisit(item.visit.id)
                    }
                    if (status == VisitStatus.PENDING || status == VisitStatus.IN_PROGRESS) {
                        MenuOption("取消这张单") {
                            menuFor = null
                            confirmCancelFor = item
                        }
                    }
                    if (status == VisitStatus.CANCELLED) {
                        MenuOption("恢复为待上门") {
                            menuFor = null
                            viewModel.restoreVisit(item.visit.id)
                        }
                    }
                    MenuOption("删除这张单", danger = true) {
                        menuFor = null
                        confirmDeleteFor = item
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("关闭") } },
        )
    }

    confirmDeleteFor?.let { item ->
        ConfirmDialog(
            title = "删除这张单？",
            text = deleteConfirmText(item.visit.status),
            confirmText = "删除",
            onConfirm = {
                confirmDeleteFor = null
                viewModel.deleteVisit(item.visit.id)
            },
            onDismiss = { confirmDeleteFor = null },
        )
    }

    confirmCancelFor?.let { item ->
        ConfirmDialog(
            title = "取消这张单？",
            text = cancelConfirmText(inProgress = item.visit.status == VisitStatus.IN_PROGRESS),
            confirmText = "取消这张单",
            onConfirm = {
                confirmCancelFor = null
                viewModel.cancelVisit(item.visit.id)
            },
            onDismiss = { confirmCancelFor = null },
        )
    }
}

/** 长按菜单里的一行（整行可点，够大，单手好按） */
@Composable
private fun MenuOption(text: String, danger: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified,
        )
    }
}
