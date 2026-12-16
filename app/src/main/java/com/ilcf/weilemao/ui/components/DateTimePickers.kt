@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.util.TimeFormat
import java.time.LocalDate
import java.time.LocalTime

/*
 * 日期、时间选择。包装了 Material 3 自带的选择器，统一处理"UTC 毫秒 ↔ 本地日期"的坑，
 * 页面里只跟 LocalDate / LocalTime 打交道。
 */

/** 选一天 */
@Composable
fun AppDatePickerDialog(
    initial: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = TimeFormat.localDateToUtcMillis(initial))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) onConfirm(TimeFormat.utcMillisToLocalDate(millis)) else onDismiss()
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        DatePicker(state = state)
    }
}

/** 选一段日期（批量排期用） */
@Composable
fun AppDateRangePickerDialog(
    initialStart: LocalDate,
    initialEnd: LocalDate,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = TimeFormat.localDateToUtcMillis(initialStart),
        initialSelectedEndDateMillis = TimeFormat.localDateToUtcMillis(initialEnd),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis
                    val end = state.selectedEndDateMillis ?: start
                    if (start != null && end != null) {
                        onConfirm(TimeFormat.utcMillisToLocalDate(start), TimeFormat.utcMillisToLocalDate(end))
                    } else {
                        onDismiss()
                    }
                },
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f))
    }
}

/** 选一个时间（24 小时制表盘） */
@Composable
fun AppTimePickerDialog(
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTimePickerState(initialHour = initial.hour, initialMinute = initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        text = { TimePicker(state = state) },
    )
}

/** 常用时间点，点一下就选上；不在里面的点"其他时间"用表盘选 */
private val quickTimes = listOf(
    LocalTime.of(8, 0),
    LocalTime.of(9, 0),
    LocalTime.of(10, 0),
    LocalTime.of(14, 0),
    LocalTime.of(17, 0),
    LocalTime.of(19, 0),
)

@Composable
fun TimeChoice(
    selected: LocalTime,
    onSelect: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    FlowRow(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        quickTimes.forEach { time ->
            FilterChip(
                selected = time == selected,
                onClick = { onSelect(time) },
                label = { Text(TimeFormat.time(time)) },
            )
        }
        val custom = selected !in quickTimes
        FilterChip(
            selected = custom,
            onClick = { showPicker = true },
            label = { Text(if (custom) TimeFormat.time(selected) else "其他时间…") },
        )
    }
    if (showPicker) {
        AppTimePickerDialog(
            initial = selected,
            onConfirm = {
                onSelect(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

/** 时长选择：常用几档；设置里的默认值不在其中时也会显示出来 */
@Composable
fun DurationChoice(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = (listOf(30, 45, 60, 90, 120) + selected).distinct().sorted()
    ChoiceChips(
        options = options,
        selected = selected,
        label = { TimeFormat.duration(it) },
        onSelect = onSelect,
        modifier = modifier,
    )
}
