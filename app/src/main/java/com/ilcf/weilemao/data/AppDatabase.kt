package com.ilcf.weilemao.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.ilcf.weilemao.data.dao.AddressDao
import com.ilcf.weilemao.data.dao.CatDao
import com.ilcf.weilemao.data.dao.CatVisitStatusDao
import com.ilcf.weilemao.data.dao.ChecklistDao
import com.ilcf.weilemao.data.dao.ClientDao
import com.ilcf.weilemao.data.dao.PhotoDao
import com.ilcf.weilemao.data.dao.SettingDao
import com.ilcf.weilemao.data.dao.BackupDao
import com.ilcf.weilemao.data.dao.VisitDao
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.AppSetting
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.CatPhoto
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.ChecklistTemplate
import com.ilcf.weilemao.data.entity.ChecklistTemplateItem
import com.ilcf.weilemao.data.entity.Client
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.data.entity.Visit
import com.ilcf.weilemao.data.entity.VisitChecklistItem

/**
 * App 唯一的数据库。
 *
 * version：数据库结构版本号。改任何实体都要 +1 并写 Migration（见 DatabaseMigrations）。
 * exportSchema = true：把每个版本的表结构导出到 app/schemas，必须提交进 git。
 */
@Database(
    entities = [
        Client::class,
        Address::class,
        Cat::class,
        CatPhoto::class,
        ChecklistTemplate::class,
        ChecklistTemplateItem::class,
        Visit::class,
        VisitChecklistItem::class,
        Photo::class,
        CatVisitStatus::class,
        AppSetting::class,
    ],
    // 版本号定义在 DatabaseMigrations.kt 的 DATABASE_VERSION，版本历史也写在那里
    version = DATABASE_VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun clientDao(): ClientDao
    abstract fun addressDao(): AddressDao
    abstract fun catDao(): CatDao
    abstract fun visitDao(): VisitDao
    abstract fun catVisitStatusDao(): CatVisitStatusDao
    abstract fun checklistDao(): ChecklistDao
    abstract fun photoDao(): PhotoDao
    abstract fun settingDao(): SettingDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val DATABASE_NAME = "weilemao.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DATABASE_NAME)
                .addMigrations(*DatabaseMigrations.ALL)
                .addCallback(SeedDatabaseCallback)
                // 注意：这里故意没有 fallbackToDestructiveMigration()，原因见 DatabaseMigrations
                .build()
    }
}
