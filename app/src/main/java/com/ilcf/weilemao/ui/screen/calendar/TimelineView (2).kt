package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalDate
import kotlin.math.max

/** 每小时多高。64dp 时，1 小时的单能放下 3 行字 */
private val HOUR_HEIGHT = 64.dp
private val LABEL_WIDTH = 44.dp

/** 块里每行字的基准行高（labelMedium 的行高 16sp），实际高度还要乘上系统字体缩放 */
private const val LINE_HEIGHT_SP = 16f

/** 时间轴上画在网格里的一块：哪张单、排第几列、这一簇一共几列 */
private data class PlacedVisit(val item: VisitListItem, val lane: Int, val laneCount: Int)

/**
 * 天 / 3 天视图：竖着的 24 小时时间轴，每张单按时间画成一块。
 * 时间重叠的单并排显示，并标红。打开时自动滚到早上 7 点。
 * 已取消的单不画在时间轴上（在日程、月视图里能看到）。
 *
 * 多天时顶部有日期表头，点某一天的表头 → onDayHeaderClick（切到那天的单日视图）。
 * 单天时不显示表头（上面的周日期条已经标了是哪天）。
 */
@Composable
fun TimelineView(
    days: List<LocalDate>,
    items: List<VisitListItem>,
    conflicts: Set<Long>,
    onOpenVisit: (Long) -> Unit,
    onDayHeaderClick: (LocalDate) -> Unit = {},
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        scrollState.scrollTo(with(density) { (HOUR_HEIGHT * 7).roundToPx() })
    }
    val today = LocalDate.now()
    val byDate = items
        .filter { it.visit.status != VisitStatus.CANCELLED }
        .groupBy { TimeFormat.toLocalDate(it.visit.plannedStart) }

    Column(Modifier.fillMaxSize()) {
        // 日期表头（只在多天时显示）
        if (days.size > 1) Row(Modifier.padding(vertical = 8.dp)) {
            Spacer(Modifier.width(LABEL_WIDTH))
            days.forEach { date ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onDayHeaderClick(date) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(TimeFormat.weekday(date), style = MaterialTheme.typography.labelMedium)
                    val isToday = date == today
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        HorizontalDivider()

        // 时间轴（可上下滚动）
        Row(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) {
            Column(Modifier.width(LABEL_WIDTH)) {
                (0 until 24).forEach { hour ->
                    Box(Modifier.height(HOUR_HEIGHT).fillMaxWidth()) {
                        Text(
                            text = "%02d:00".format(hour),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 4.dp),
                        )
                    }
                }
            }
            days.forEach { date ->
                DayColumn(
                    date = date,
                    isToday = date == today,
                    items = byDate[date].orEmpty(),
                    conflicts = conflicts,
                    onOpenVisit = onOpenVisit,
                    modifier = Modifier
                        .weight(1f)
                        .height(HOUR_HEIGHT * 24),
                )
            }
        }
    }
}

@Composable
private fun DayColumn(
    date: LocalDate,
    isToday: Boolean,
    items: List<VisitListItem>,
    conflicts: Set<Long>,
    onOpenVisit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val normalColor = MaterialTheme.colorScheme.primaryContainer
    val normalText = MaterialTheme.colorScheme.onPrimaryContainer
    val conflictColor = MaterialTheme.colorScheme.errorContainer
    val conflictText = MaterialTheme.colorScheme.onErrorContainer
    val doneColor = MaterialTheme.colorScheme.tertiaryContainer
    val doneText = MaterialTheme.colorScheme.onTertiaryContainer
    val nowColor = MaterialTheme.colorScheme.error
    // 一行字实际占多高：跟着系统字体大小走，字体调大了行就更高
    val lineHeight = (LINE_HEIGHT_SP * LocalDensity.current.fontScale + 2f).dp

    BoxWithConstraints(
        modifier = modifier.drawBehind {
            // 每小时一条横线，左边一条竖线
            val hourPx = HOUR_HEIGHT.toPx()
            for (hour in 0..24) {
                val y = hour * hourPx
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            drawLine(lineColor, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1f)
        },
    ) {
        val columnWidth = maxWidth
        layoutLanes(items).forEach { placed ->
            val visit = placed.item.visit
            val startMin = TimeFormat.minutesOfDay(visit.plannedStart)
            // 太短的单至少画 20 分钟高，不然点不到；跨过午夜的截到当天结束
            val durationMin = max(visit.durationMinutes, 20).coerceAtMost(24 * 60 - startMin)
            val laneWidth: Dp = columnWidth / placed.laneCount
            val conflict = visit.id in conflicts
            val done = visit.status == VisitStatus.COMPLETED
            val (bg, fg) = when {
                conflict -> conflictColor to conflictText
                done -> doneColor to doneText
                else -> normalColor to normalText
            }
            val blockHeight = HOUR_HEIGHT * (durationMin / 60f)
            // 这块能放下几整行字（减掉上下内边距），放不下的行干脆不显示，不出现半截字
            val lineCount = ((blockHeight - 6.dp) / lineHeight).toInt().coerceAtLeast(1)
            val lines = listOf(
                placed.item.clientName,
                TimeFormat.timeRange(visit.plannedStart, visit.durationMinutes),
                placed.item.addressLabel,
                "${placed.item.catCount} 只猫",
            ).filter { it.isNotBlank() }.take(lineCount)

            Column(
                modifier = Modifier
                    .offset(x = laneWidth * placed.lane, y = HOUR_HEIGHT * (startMin / 60f))
                    .width(laneWidth)
                    .height(blockHeight)
                    .padding(1.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .clickable { onOpenVisit(visit.id) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                lines.forEachIndexed { index, line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 今天：画一条红线表示现在几点
        if (isToday) {
            val nowMin = TimeFormat.minutesOfDay(System.currentTimeMillis())
            Box(
                Modifier
                    .offset(y = HOUR_HEIGHT * (nowMin / 60f))
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(nowColor),
            )
        }
    }
}

/**
 * 给时间重叠的单分列。
 * 按开始时间排，一簇互相重叠的单里，每张放进第一个"已经空出来"的列；
 * 这一簇有几列，每张就占 1/几 的宽度。
 */
private fun layoutLanes(items: List<VisitListItem>): List<PlacedVisit> {
    val sorted = items.sortedBy { it.visit.plannedStart }
    val result = mutableListOf<PlacedVisit>()
    val cluster = mutableListOf<Pair<VisitListItem, Int>>()
    val laneEnds = mutableListOf<Long>()
    var clusterEnd = Long.MIN_VALUE

    fun flush() {
        val count = max(laneEnds.size, 1)
        cluster.forEach { (item, lane) -> result += PlacedVisit(item, lane, count) }
        cluster.clear()
        laneEnds.clear()
        clusterEnd = Long.MIN_VALUE
    }

    for (item in sorted) {
        val start = item.visit.plannedStart
        val end = start + max(item.visit.durationMinutes, 20) * 60_000L
        if (cluster.isNotEmpty() && start >= clusterEnd) flush()
        var lane = laneEnds.indexOfFirst { it <= start }
        if (lane == -1) {
            laneEnds += end
            lane = laneEnds.lastIndex
        } else {
            laneEnds[lane] = end
        }
        cluster += item to lane
        clusterEnd = max(clusterEnd, end)
    }
    flush()
    return result
}
