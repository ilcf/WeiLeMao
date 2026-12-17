package com.ilcf.weilemao.ui.screen.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.KeyReturnItem
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.dao.VisitListItem
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** 今日页：今天的所有上门单 + 顶部提示（还钥匙、该备份了） */
class TodayViewModel(
    visitDao: VisitDao,
    private val addressDao: AddressDao,
    clientDao: ClientDao,
    settingsRepository: SettingsRepository,
    private val visitRepository: VisitRepository,
) : ViewModel() {

    val today: LocalDate = LocalDate.now()

    /** null = 还在加载 */
    val items: StateFlow<List<VisitListItem>?> = visitDao
        .observeListBetween(TimeFormat.startOfDay(today), TimeFormat.startOfDay(today.plusDays(1)))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 该还钥匙的地址 */
    val keysToReturn: StateFlow<List<KeyReturnItem>> = addressDao.observeKeysToReturn()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * 备份提示文字；null = 不用提示。
     * 有客户数据、并且从没备份过或者距上次超过 3 天，才提示。
     */
    val backupHint: StateFlow<String?> = combine(
        clientDao.observeCount(),
        settingsRepository.observeLastBackupAt(),
    ) { clientCount, lastBackupAt ->
        val now = System.currentTimeMillis()
        when {
            clientCount == 0 -> null
            lastBackupAt == null -> "还没备份过数据，手机丢了或坏了就全没了"
            now - lastBackupAt > BACKUP_REMIND_AFTER -> {
                val days = (now - lastBackupAt) / DAY_MILLIS
                "已经 $days 天没备份了"
            }
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 点"导航"时才去查完整地址（要坐标） */
    suspend fun address(addressId: Long): Address? = addressDao.getById(addressId)

    // 长按卡片的操作（和详情页一样：取消 / 恢复）
    fun cancelVisit(visitId: Long) {
        viewModelScope.launch { visitRepository.cancelVisit(visitId) }
    }

    fun deleteVisit(visitId: Long) {
        viewModelScope.launch { visitRepository.deleteVisit(visitId) }
    }

    fun restoreVisit(visitId: Long) {
        viewModelScope.launch { visitRepository.restoreVisit(visitId) }
    }

    fun markKeyReturned(addressId: Long) {
        viewModelScope.launch { addressDao.setKeyStatus(addressId, KeyStatus.RETURNED, System.currentTimeMillis()) }
    }

    private companion object {
        const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val BACKUP_REMIND_AFTER = 3 * DAY_MILLIS
    }
}
