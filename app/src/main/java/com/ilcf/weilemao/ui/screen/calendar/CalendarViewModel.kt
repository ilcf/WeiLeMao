package com.ilcf.weilemao.ui.screen.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/** 日历的四种视图，仿 Outlook 手机版 */
enum class CalendarMode(val label: String) {
    AGENDA("日程"),
    DAY("天"),
    THREE_DAY("3天"),
    MONTH("月"),
}

/**
 * 日历页。
 * 根据"当前视图 + 选中日期 + 月视图正在看的月份"算出要查的日期范围，只查这一段的单。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(visitDao: VisitDao) : ViewModel() {

    var mode by mutableStateOf(CalendarMode.AGENDA)
        private set

    var selectedDate by mutableStateOf(LocalDate.now())
        private set

    /** 月视图正在显示的月份（左右滑动时更新） */
    var visibleMonth by mutableStateOf(YearMonth.now())
        private set

    /** 日程视图显示的范围：选中日期前 14 天到后 90 天 */
    val agendaStart: LocalDate get() = selectedDate.minusDays(AGENDA_DAYS_BEFORE)
    val agendaEnd: LocalDate get() = selectedDate.plusDays(AGENDA_DAYS_AFTER)

    /** 当前视图要查的范围 [start, end) */
    private fun currentRange(): Pair<LocalDate, LocalDate> = when (mode) {
        CalendarMode.AGENDA -> agendaStart to agendaEnd.plusDays(1)
        // 天 / 3 天视图：顶部日期条显示一整周，要知道这周哪天有单（画小圆点），所以查整周
        CalendarMode.DAY, CalendarMode.THREE_DAY -> {
            val weekStart = TimeFormat.weekStart(selectedDate)
            val weekEnd = weekStart.plusDays(7)
            val viewEnd = selectedDate.plusDays(if (mode == CalendarMode.THREE_DAY) 3 else 1)
            weekStart to maxOf(weekEnd, viewEnd)
        }
        // 月视图前后各多查一周，格子里显示的上月末/下月初几天也有数据
        CalendarMode.MONTH -> visibleMonth.atDay(1).minusDays(7) to visibleMonth.atEndOfMonth().plusDays(8)
    }

    /** null = 还在加载 */
    val items: StateFlow<List<VisitListItem>?> = snapshotFlow { currentRange() }
        .distinctUntilChanged()
        .flatMapLatest { (start, end) ->
            visitDao.observeListBetween(TimeFormat.startOfDay(start), TimeFormat.startOfDay(end))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun changeMode(newMode: CalendarMode) {
        mode = newMode
        if (newMode == CalendarMode.MONTH) visibleMonth = YearMonth.from(selectedDate)
    }

    fun select(date: LocalDate) {
        selectedDate = date
    }

    fun onVisibleMonthChanged(month: YearMonth) {
        visibleMonth = month
    }

    /** 顶栏的 ‹ › ：天视图挪 1 天，3 天视图挪 3 天，月视图挪 1 个月 */
    fun shift(forward: Boolean) {
        when (mode) {
            CalendarMode.MONTH -> {
                visibleMonth = if (forward) visibleMonth.plusMonths(1) else visibleMonth.minusMonths(1)
            }
            else -> {
                val step = if (mode == CalendarMode.THREE_DAY) 3L else 1L
                selectedDate = if (forward) selectedDate.plusDays(step) else selectedDate.minusDays(step)
            }
        }
    }

    fun goToday() {
        selectedDate = LocalDate.now()
        visibleMonth = YearMonth.now()
    }

    companion object {
        const val AGENDA_DAYS_BEFORE = 14L
        const val AGENDA_DAYS_AFTER = 90L
    }
}
