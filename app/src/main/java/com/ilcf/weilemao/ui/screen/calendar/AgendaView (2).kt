package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.ui.components.VisitCard
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalDate

/** 日程列表里的一行：日期标题 / 当天没安排 / 一张单 */
private sealed interface AgendaRow {
    val key: String

    data class Header(val date: LocalDate) : AgendaRow {
        override val key = "h-$date"
    }

    data class Empty(val date: LocalDate) : AgendaRow {
        override val key = "e-$date"
    }

    data class Item(val item: VisitListItem) : AgendaRow {
        override val key = "v-${item.visit.id}"
    }
}

/**
 * 日程视图：按天往下排，每天一个日期标题，没安排的天显示"没有安排"。
 * 打开时自动滚到选中的那天。
 */
@Composable
fun AgendaView(
    start: LocalDate,
    end: LocalDate,
    selectedDate: LocalDate,
    items: List<VisitListItem>,
    conflicts: Set<Long>,
    onOpenVisit: (Long) -> Unit,
) {
    val byDate = items.groupBy { TimeFormat.toLocalDate(it.visit.plannedStart) }
    val rows = remember(items, start, end) {
        buildList {
            var date = start
            while (!date.isAfter(end)) {
                add(AgendaRow.Header(date))
                val dayItems = byDate[date]
                if (dayItems.isNullOrEmpty()) {
                    add(AgendaRow.Empty(date))
                } else {
                    dayItems.forEach { add(AgendaRow.Item(it)) }
                }
                date = date.plusDays(1)
            }
        }
    }
    val listState = rememberLazyListState()
    var scrolledTo by remember { mutableStateOf<LocalDate?>(null) }

    // 选中日期变了（点"今天"、选了别的日期）→ 滚到那天的标题
    LaunchedEffect(selectedDate, rows) {
        if (scrolledTo != selectedDate) {
            val index = rows.indexOfFirst { it is AgendaRow.Header && it.date == selectedDate }
            if (index >= 0) {
                listState.scrollToItem(index)
                scrolledTo = selectedDate
            }
        }
    }

    val today = LocalDate.now()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(rows, key = { it.key }) { row ->
            when (row) {
                is AgendaRow.Header -> Text(
                    text = buildString {
                        append(TimeFormat.dateWithWeekday(row.date))
                        if (row.date == today) append(" · 今天")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (row.date == today) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(top = 16.dp, bottom = 4.dp),
                )
                is AgendaRow.Empty -> Text(
                    text = "没有安排",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                )
                is AgendaRow.Item -> VisitCard(
                    item = row.item,
                    conflict = row.item.visit.id in conflicts,
                    onClick = { onOpenVisit(row.item.visit.id) },
                )
            }
        }
    }
}
