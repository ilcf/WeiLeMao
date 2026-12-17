@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.ilcf.weilemao.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.TimeFormat

/**
 * 一张上门单的卡片（今日页、日程、月视图下方列表共用）。
 * 冲突：红底；已取消：灰色加删除线。actions 可以在卡片底部放按钮（今日页的"导航""开始上门"）。
 */
@Composable
fun VisitCard(
    item: VisitListItem,
    conflict: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 长按（今日页弹出复制 / 取消）；不传就没有长按 */
    onLongClick: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val visit = item.visit
    val cancelled = visit.status == VisitStatus.CANCELLED
    val colors = when {
        cancelled -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        conflict -> CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        else -> CardDefaults.cardColors()
    }
    val mainColor = if (cancelled) MaterialTheme.colorScheme.outline else Color.Unspecified

    // Card 自带的 onClick 不支持长按，所以改用 combinedClickable（点击 + 长按）
    Card(
        colors = colors,
        modifier = modifier
            .fillMaxWidth()
            .clip(CardDefaults.shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = TimeFormat.timeRange(visit.plannedStart, visit.durationMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    color = mainColor,
                    textDecoration = if (cancelled) TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f),
                )
                StatusTag(visit.status)
            }
            Text(
                text = "${item.clientName} · ${item.addressLabel}",
                style = MaterialTheme.typography.bodyLarge,
                color = mainColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val extra = buildString {
                append("${item.catCount} 只猫")
                if (conflict && !cancelled) append(" · 时间冲突")
            }
            Text(
                text = extra,
                style = MaterialTheme.typography.bodyMedium,
                color = if (conflict && !cancelled) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (actions != null && !cancelled) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
            }
        }
    }
}

/** 状态小标签：待上门 / 进行中 / 已完成 / 已取消 */
@Composable
fun StatusTag(status: VisitStatus, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (background, foreground) = when (status) {
        VisitStatus.PENDING -> scheme.secondaryContainer to scheme.onSecondaryContainer
        VisitStatus.IN_PROGRESS -> scheme.primaryContainer to scheme.onPrimaryContainer
        VisitStatus.COMPLETED -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        VisitStatus.CANCELLED -> scheme.surfaceVariant to scheme.outline
    }
    Text(
        text = status.label,
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
        modifier = modifier
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
