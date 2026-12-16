@file:OptIn(ExperimentalMaterial3Api::class)

package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import com.ilcf.weilemao.data.entity.VisitStatus
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.components.AppDatePickerDialog
import com.ilcf.weilemao.util.ConflictDetector
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalDate

/** 日历：日程 / 天 / 3天 / 月 四种视图 */
@Composable
fun CalendarScreen(
    onOpenVisit: (Long) -> Unit,
    onNewVisit: (LocalDate) -> Unit,
    onBatchSchedule: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: CalendarViewModel = viewModel { CalendarViewModel(container.visitDao) }
    val items by viewModel.items.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }

    val mode = viewModel.mode
    val selected = viewModel.selectedDate
    val title = when (mode) {
        CalendarMode.AGENDA -> "日程"
        CalendarMode.DAY -> TimeFormat.dateWithWeekday(selected)
        CalendarMode.THREE_DAY -> "${TimeFormat.date(selected)} – ${TimeFormat.date(selected.plusDays(2))}"
        CalendarMode.MONTH -> "${viewModel.visibleMonth.year}年${viewModel.visibleMonth.monthValue}月"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // 点标题可以直接跳到某一天
                title = {
                    Text(
                        text = "$title ▾",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { showDatePicker = true },
                    )
                },
                actions = {
                    if (mode != CalendarMode.AGENDA) {
                        IconButton(onClick = { viewModel.shift(forward = false) }) {
                            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = "上一段")
                        }
                        IconButton(onClick = { viewModel.shift(forward = true) }) {
                            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = "下一段")
                        }
                    }
                    TextButton(onClick = viewModel::goToday) { Text("今天") }
                    TextButton(onClick = onBatchSchedule) { Text("批量") }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onNewVisit(selected) },
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text("新建") },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                CalendarMode.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = mode == option,
                        onClick = { viewModel.changeMode(option) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = CalendarMode.entries.size),
                    ) {
                        Text(option.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            val list = items
            if (list == null) {
                Box(Modifier.fillMaxSize())
            } else {
                val conflicts = ConflictDetector.conflictingIds(list.map { it.visit })
                when (mode) {
                    CalendarMode.AGENDA -> AgendaView(
                        start = viewModel.agendaStart,
                        end = viewModel.agendaEnd,
                        selectedDate = selected,
                        items = list,
                        conflicts = conflicts,
                        onOpenVisit = onOpenVisit,
                    )
                    CalendarMode.DAY, CalendarMode.THREE_DAY -> {
                        val days = if (mode == CalendarMode.DAY) {
                            listOf(selected)
                        } else {
                            listOf(selected, selected.plusDays(1), selected.plusDays(2))
                        }
                        val datesWithVisits = list
                            .filter { it.visit.status != VisitStatus.CANCELLED }
                            .map { TimeFormat.toLocalDate(it.visit.plannedStart) }
                            .toSet()
                        WeekStrip(
                            selectedDate = selected,
                            datesWithVisits = datesWithVisits,
                            highlighted = days.toSet(),
                            onSelect = viewModel::select,
                        )
                        HorizontalDivider()
                        TimelineView(
                            days = days,
                            items = list,
                            conflicts = conflicts,
                            onOpenVisit = onOpenVisit,
                            onDayHeaderClick = { date ->
                                // 3 天视图里点某天的表头 → 切到那天的单日视图（和 Outlook 一样）
                                viewModel.select(date)
                                viewModel.changeMode(CalendarMode.DAY)
                            },
                        )
                    }
                    CalendarMode.MONTH -> MonthView(
                        targetMonth = viewModel.visibleMonth,
                        selectedDate = selected,
                        items = list,
                        conflicts = conflicts,
                        onSelectDate = viewModel::select,
                        onVisibleMonthChanged = viewModel::onVisibleMonthChanged,
                        onOpenVisit = onOpenVisit,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initial = selected,
            onConfirm = { date ->
                viewModel.select(date)
                if (mode == CalendarMode.MONTH) viewModel.changeMode(CalendarMode.MONTH)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}
