package com.ilcf.weilemao.ui.screen.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** 今日页：今天的所有上门单 */
class TodayViewModel(
    visitDao: VisitDao,
    private val addressDao: AddressDao,
) : ViewModel() {

    val today: LocalDate = LocalDate.now()

    /** null = 还在加载 */
    val items: StateFlow<List<VisitListItem>?> = visitDao
        .observeListBetween(TimeFormat.startOfDay(today), TimeFormat.startOfDay(today.plusDays(1)))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 点"导航"时才去查完整地址（要坐标） */
    suspend fun address(addressId: Long): Address? = addressDao.getById(addressId)
}
