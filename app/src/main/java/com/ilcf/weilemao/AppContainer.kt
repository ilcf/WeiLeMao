package com.ilcf.weilemao

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.ilcf.weilemao.data.AppDatabase
import com.ilcf.weilemao.data.ProfileRepository
import com.ilcf.weilemao.data.SettingsRepository
import com.ilcf.weilemao.data.TemplateRepository
import com.ilcf.weilemao.data.VisitRepository
import com.ilcf.weilemao.data.VisitRunRepository
import com.ilcf.weilemao.data.BackupManager
import com.ilcf.weilemao.data.CsvExporter
import com.ilcf.weilemao.reminder.CalendarSync
import com.ilcf.weilemao.reminder.NotificationHelper
import com.ilcf.weilemao.reminder.ReminderAlerter
import com.ilcf.weilemao.reminder.ReminderLog
import com.ilcf.weilemao.reminder.ReminderScheduler
import com.ilcf.weilemao.util.LocationHelper
import com.ilcf.weilemao.util.ReportRenderer
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.dao.SettingDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.util.CrashLogger
import com.ilcf.weilemao.util.PhotoStorage

/**
 * 手动依赖注入容器。
 *
 * "依赖注入"说白了就是：数据库这种重量级对象全 App 只建一个，
 * 谁要用就从这里拿，而不是各自 new 一个。
 * 提醒调度器、备份工具也都放在这里。
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** by lazy：第一次有人用到时才真正打开数据库 */
    val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    val clientDao: ClientDao get() = database.clientDao()
    val addressDao: AddressDao get() = database.addressDao()
    val catDao: CatDao get() = database.catDao()
    val visitDao: VisitDao get() = database.visitDao()
    val catVisitStatusDao: CatVisitStatusDao get() = database.catVisitStatusDao()
    val checklistDao: ChecklistDao get() = database.checklistDao()
    val photoDao: PhotoDao get() = database.photoDao()
    val settingDao: SettingDao get() = database.settingDao()

    val photoStorage: PhotoStorage = PhotoStorage(appContext)
    val crashLogger: CrashLogger = CrashLogger(appContext)

    val profileRepository: ProfileRepository by lazy { ProfileRepository(database, photoStorage) }
    val visitRepository: VisitRepository by lazy { VisitRepository(database, photoStorage) }
    val templateRepository: TemplateRepository by lazy { TemplateRepository(database) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(settingDao) }
    val visitRunRepository: VisitRunRepository by lazy { VisitRunRepository(database, photoStorage) }

    val locationHelper: LocationHelper = LocationHelper(appContext)
    val reportRenderer: ReportRenderer = ReportRenderer(appContext, photoStorage)

    // —— 阶段 5：提醒、备份 ——
    val notificationHelper: NotificationHelper = NotificationHelper(appContext)
    val reminderAlerter: ReminderAlerter = ReminderAlerter(appContext)
    val reminderLog: ReminderLog = ReminderLog(appContext)
    val calendarSync: CalendarSync = CalendarSync(appContext)
    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(appContext, visitDao, settingsRepository, reminderLog, addressDao, calendarSync)
    }
    val backupManager: BackupManager by lazy { BackupManager(appContext, database, photoStorage, settingsRepository) }
    val csvExporter: CsvExporter by lazy { CsvExporter(database) }
}

/**
 * 让任何一个 Compose 页面都能拿到 AppContainer：
 * `val container = LocalAppContainer.current`
 * 在 MainActivity 里通过 CompositionLocalProvider 提供。
 */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("没有提供 AppContainer：检查 MainActivity 里的 CompositionLocalProvider")
}
