package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 可以左右翻的周数：前后各约 9 年，够用了 */
private const val PAGE_COUNT = 1000
private const val CENTER_PAGE = PAGE_COUNT / 2

/**
 * 天 / 3 天视图顶部的一周日期条（仿 Outlook）。
 * - 点某一天 → 跳到那天
 * - 左右滑 → 换一周，并选中新一周里"同一个星期几"
 * - 有上门单的日子下面有个小圆点
 * - highlighted：当前时间轴正在显示的几天，浅色底标出来
 *
 * 用 HorizontalPager（翻页容器）实现：每一页是一周，第 CENTER_PAGE 页是本周。
 */
@Composable
fun WeekStrip(
    selectedDate: LocalDate,
    datesWithVisits: Set<LocalDate>,
    highlighted: Set<LocalDate>,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseWeekStart = remember { TimeFormat.weekStart(LocalDate.now()) }
    fun weekStartOf(page: Int): LocalDate = baseWeekStart.plusWeeks((page - CENTER_PAGE).toLong())
    fun pageOf(date: LocalDate): Int =
        CENTER_PAGE + ChronoUnit.WEEKS.between(baseWeekStart, TimeFormat.weekStart(date)).toInt()

    val pagerState = rememberPagerState(initialPage = pageOf(selectedDate), pageCount = { PAGE_COUNT })

    // rememberUpdatedState：下面的 LaunchedEffect 只启动一次，用它才能读到最新的选中日期和回调
    val currentSelected by rememberUpdatedState(selectedDate)
    val currentOnSelect by rememberUpdatedState(onSelect)

    // 外面换了日期（点了 ‹ ›、"今天"、选了日期）→ 日期条翻到那一周
    LaunchedEffect(selectedDate) {
        val target = pageOf(selectedDate)
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }

    // 用户滑到了别的周 → 选中新一周里同一个星期几
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val weekStart = weekStartOf(page)
            val selected = currentSelected
            val inThisWeek = !selected.isBefore(weekStart) && selected.isBefore(weekStart.plusDays(7))
            if (!inThisWeek) {
                val offset = ChronoUnit.DAYS.between(TimeFormat.weekStart(selected), selected)
                currentOnSelect(weekStart.plusDays(offset))
            }
        }
    }

    val today = LocalDate.now()
    HorizontalPager(state = pagerState, modifier = modifier.fillMaxWidth()) { page ->
        val weekStart = weekStartOf(page)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            (0 until 7).forEach { offset ->
                val date = weekStart.plusDays(offset.toLong())
                DayChip(
                    date = date,
                    selected = date == selectedDate,
                    isToday = date == today,
                    inView = date in highlighted,
                    hasVisits = date in datesWithVisits,
                    onClick = { onSelect(date) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DayChip(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    inView: Boolean,
    hasVisits: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (inView && !selected) scheme.surfaceVariant else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = TimeFormat.weekday(date).removePrefix("周"),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(34.dp)
                .clip(CircleShape)
                .background(if (selected) scheme.primary else Color.Transparent)
                .then(
                    if (isToday && !selected) Modifier.border(1.5.dp, scheme.primary, CircleShape) else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = when {
                    selected -> scheme.onPrimary
                    isToday -> scheme.primary
                    else -> scheme.onSurface
                },
            )
        }
        // 有单的日子画个小圆点；没有就留同样高度的空白，免得上下跳
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(if (hasVisits) scheme.primary else Color.Transparent),
        )
        Box(Modifier.height(1.dp))
    }
}
