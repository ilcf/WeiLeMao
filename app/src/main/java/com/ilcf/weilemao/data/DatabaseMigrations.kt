package com.ilcf.weilemao.data

import androidx.room.migration.Migration

/**
 * 数据库升级脚本（Migration）。
 *
 * 规则（红线）：
 * 1. 只要改了任何实体（加字段、加表、改索引），就把 AppDatabase 的 version 加 1，
 *    并在这里写一个从旧版本到新版本的 Migration。
 * 2. 绝对不用 fallbackToDestructiveMigration —— 那是"升级失败就清空数据库"，
 *    朋友手机上的数据只此一份，清了就全没了。
 * 3. 写 Migration 时对照 app/schemas 里新旧两份 JSON，看具体多了什么列。
 *
 * 示例（以后真要用时照这个写）：
 *
 * val MIGRATION_1_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) {
 *         db.execSQL("ALTER TABLE visits ADD COLUMN displayOrder INTEGER NOT NULL DEFAULT 0")
 *     }
 * }
 */
object DatabaseMigrations {

    /** 当前版本 1，还没有任何升级脚本 */
    val ALL: Array<Migration> = arrayOf()
}
