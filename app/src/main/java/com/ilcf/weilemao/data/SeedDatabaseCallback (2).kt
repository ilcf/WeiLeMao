package com.ilcf.weilemao.data

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 首次创建数据库时预置两个检查清单模板："标准"和"喂药"。
 *
 * 只在数据库第一次创建时执行一次；以后升级 App 不会再跑。
 * 这里直接写 SQL，因为数据库还在创建过程中，DAO 还不能用。
 */
internal object SeedDatabaseCallback : RoomDatabase.Callback() {

    private data class SeedItem(
        val text: String,
        val requiresPhoto: Boolean = false,
        val perCat: Boolean = false,
    )

    private val standardItems = listOf(
        SeedItem("开门检查环境"),
        SeedItem("添干粮", perCat = true),
        SeedItem("换水"),
        SeedItem("铲猫砂"),
        SeedItem("补猫砂"),
        SeedItem("清理呕吐物/毛球（如有）"),
        SeedItem("陪玩 10 分钟"),
        SeedItem("关窗关门检查"),
        SeedItem("拍猫咪照片", requiresPhoto = true, perCat = true),
    )

    /** 喂药模板 = 标准模板 + 在"添干粮"后面插一条"按说明喂药"（需拍照） */
    private val medicineItems = standardItems.toMutableList().apply {
        add(2, SeedItem("按说明喂药", requiresPhoto = true, perCat = true))
    }

    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        val now = System.currentTimeMillis()
        insertTemplate(db, id = 1, name = "标准", items = standardItems, now = now)
        insertTemplate(db, id = 2, name = "喂药", items = medicineItems, now = now)
    }

    private fun insertTemplate(
        db: SupportSQLiteDatabase,
        id: Long,
        name: String,
        items: List<SeedItem>,
        now: Long,
    ) {
        db.execSQL(
            "INSERT INTO checklist_templates (id, name, createdAt, updatedAt) VALUES (?, ?, ?, ?)",
            arrayOf<Any>(id, name, now, now),
        )
        items.forEachIndexed { index, item ->
            db.execSQL(
                """
                INSERT INTO checklist_template_items
                    (templateId, text, requiresPhoto, perCat, sortOrder, createdAt, updatedAt)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf<Any>(
                    id,
                    item.text,
                    if (item.requiresPhoto) 1 else 0,
                    if (item.perCat) 1 else 0,
                    index,
                    now,
                    now,
                ),
            )
        }
    }
}
