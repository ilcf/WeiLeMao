package com.ilcf.weilemao.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库升级脚本（Migration）。
 *
 * 规则（红线）：
 * 1. 只要改了任何实体（加字段、加表、改索引），就把 AppDatabase 的 version 加 1，
 *    并在这里写一个从旧版本到新版本的 Migration，再加进 ALL。
 * 2. 绝对不用 fallbackToDestructiveMigration —— 那是"升级失败就清空数据库"，
 *    朋友手机上的数据只此一份，清了就全没了。
 * 3. 写 Migration 时对照 app/schemas 里新旧两份 JSON，看具体多了什么列。
 *
 * 升级是怎么发生的：用户装了新版 App，第一次打开数据库时，Room 发现手机上是版本 1、
 * 代码里是版本 2，就按顺序执行 MIGRATION_1_2。执行完 Room 还会检查一遍表结构
 * 是否和实体完全一致，不一致直接报错——所以 SQL 要和实体字段严格对应。
 */
/**
 * 当前数据库结构版本。改实体时把它 +1（AppDatabase 和备份文件的 version.txt 都用它）。
 * 版本历史：1 = 阶段 1 初版；2 = 阶段 3，visits 加 templateId
 */
const val DATABASE_VERSION = 2

object DatabaseMigrations {

    /**
     * 版本 1 → 2：上门单加 templateId 列（建单用的模板）。
     * 可空、没有默认值，对应实体里的 `val templateId: Long? = null`。
     * 老数据这一列都是 NULL，不影响使用。
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE visits ADD COLUMN templateId INTEGER")
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
    )
}
