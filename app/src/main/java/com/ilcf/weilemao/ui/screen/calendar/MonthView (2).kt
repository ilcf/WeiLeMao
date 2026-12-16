package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.VisitStatus
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.VisitCard
import com.ilcf.weilemao.util.TimeFormat
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.daysOfWeek
import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * 月视图：上面是月历格子（左右滑动换月），每天显示有几单，有冲突的数字标红；
 * 下面列出选中那天的单。
 */
@Composable
fun MonthView(
    targetMonth: YearMonth,
    selectedDate: LocalDate,
    items: List<VisitListItem>,
    conflicts: Set<Long>,
    onSelectDate: (LocalDate) -> Unit,
    onVisibleMonthChanged: (YearMonth) -> Unit,
    onOpenVisit: (Long) -> Unit,
) {
    val firstDayOfWeek = firstDayOfWeekFromLocale()
    val state = rememberCalendarState(
        startMonth = YearMonth.now().minusMonths(12),
        endMonth = YearMonth.now().plusMonths(24),
        firstVisibleMonth = targetMonth,
        firstDayOfWeek = firstDayOfWeek,
    )

    // 用户左右滑动换月 → 告诉 ViewModel，去查新月份的数据
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleMonth.yearMonth }.collect { onVisibleMonthChanged(it) }
    }
    // 顶栏点了 ‹ › 或"今天" → 日历滚到那个月
    LaunchedEffect(targetMonth) {
        if (state.firstVisibleMonth.yearMonth != targetMonth) state.animateScrollToMonth(targetMonth)
    }

    val active = items.filter { it.visit.status != VisitStatus.CANCELLED }
    val countByDate = active.groupBy { TimeFormat.toLocalDate(it.visit.plannedStart) }.mapValues { it.value.size }
    val conflictDates = active.filter { it.visit.id in conflicts }
        .map { TimeFormat.toLocalDate(it.visit.plannedStart) }
        .toSet()
    val dayItems = items.filter { TimeFormat.toLocalDate(it.visit.plannedStart) == selectedDate }
    val today = LocalDate.now()

    Column(Modifier.fillMaxSize()) {
        HorizontalCalendar(
            state = state,
            monthHeader = { WeekdayHeader(daysOfWeek(firstDayOfWeek = firstDayOfWeek)) },
            dayContent = { day ->
                MonthDayCell(
                    day = day,
                    count = countByDate[day.date] ?: 0,
                    hasConflict = day.date in conflictDates,
                    selected = day.date == selectedDate,
                    isToday = day.date == today,
                    onClick = { onSelectDate(day.date) },
                )
            },
        )
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(TimeFormat.dateWithWeekday(selectedDate), style = MaterialTheme.typography.titleMedium)
            }
            if (dayItems.isEmpty()) {
                item { HintText("没有安排") }
            }
            items(dayItems, key = { it.visit.id }) { item ->
                VisitCard(
                    item = item,
                    conflict = item.visit.id in conflicts,
                    onClick = { onOpenVisit(item.visit.id) },
                )
            }
        }
    }
}

private val weekdayNames = mapOf(
    DayOfWeek.MONDAY to "一",
    DayOfWeek.TUESDAY to "二",
    DayOfWeek.WEDNESDAY to "三",
    DayOfWeek.THURSDAY to "四",
    DayOfWeek.FRIDAY to "五",
    DayOfWeek.SATURDAY to "六",
    DayOfWeek.SUNDAY to "日",
)

@Composable
private fun WeekdayHeader(days: List<DayOfWeek>) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        days.forEach { day ->
            Text(
                text = weekdayNames[day].orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthDayCell(
    day: CalendarDay,
    count: Int,
    hasConflict: Boolean,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    val inMonth = day.position == DayPosition.MonthDate
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(
                if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier,
            )
            .clickable(enabled = inMonth, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (inMonth) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
            )
            if (count > 0 && inMonth) {
                Text(
                    text = "${count}单",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
