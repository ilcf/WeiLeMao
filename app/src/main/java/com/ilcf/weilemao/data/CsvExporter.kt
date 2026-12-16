package com.ilcf.weilemao.data

import android.content.Context
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.data.entity.Cat
import com.ilcf.weilemao.data.entity.Client
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 客户档案导出成 CSV（一张表，Excel 直接打开）。
 *
 * 一行 = 一只猫，带上它的客户和地址信息；没有猫的地址、没有地址的客户也各占一行。
 * 门锁密码不导出。
 *
 * 文件开头写一个 BOM（3 个看不见的字节），Excel 才知道这是 UTF-8，中文不会乱码。
 */
class CsvExporter(private val database: AppDatabase) {

    private val backupDao = database.backupDao()

    fun suggestedFileName(): String =
        "喂了猫客户档案_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.csv"

    /** 写到 [out]，返回数据行数（不含表头） */
    suspend fun write(out: OutputStream): Int = withContext(Dispatchers.IO) {
        val clients = backupDao.allClients().sortedWith(compareBy({ it.isArchived }, { it.name }))
        val addressesByClient = backupDao.allAddresses().groupBy { it.clientId }
        val catsByAddress = backupDao.allCats().groupBy { it.addressId }

        val rows = mutableListOf<List<String>>()
        clients.forEach { client ->
            val addresses = addressesByClient[client.id].orEmpty().sortedBy { it.createdAt }
            if (addresses.isEmpty()) rows += row(client, null, null)
            addresses.forEach { address ->
                val cats = catsByAddress[address.id].orEmpty().sortedBy { it.createdAt }
                if (cats.isEmpty()) rows += row(client, address, null)
                cats.forEach { cat -> rows += row(client, address, cat) }
            }
        }

        val writer = out.bufferedWriter(Charsets.UTF_8)
        writer.write("﻿")
        writer.write(HEADER.joinToString(",") { escape(it) })
        writer.write("\r\n")
        rows.forEach { cells ->
            writer.write(cells.joinToString(",") { escape(it) })
            writer.write("\r\n")
        }
        writer.flush()
        rows.size
    }

    /** 写到缓存目录（用来分享） */
    suspend fun writeToCache(context: Context): Pair<File, Int> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, BackupManager.EXPORT_DIR).apply { mkdirs() }
        dir.listFiles()?.filter { it.extension == "csv" }?.forEach { it.delete() }
        val file = File(dir, suggestedFileName())
        val count = file.outputStream().use { write(it) }
        file to count
    }

    private fun row(client: Client, address: Address?, cat: Cat?): List<String> = listOf(
        client.name,
        client.phone,
        client.wechatNickname,
        joinNonBlank(" ", client.emergencyContactName, client.emergencyContactPhone),
        client.note,
        if (client.isArchived) "是" else "",
        address?.label.orEmpty(),
        address?.fullAddress.orEmpty(),
        address?.unitDetail.orEmpty(),
        address?.keyStatus?.label.orEmpty(),
        address?.keyStorageNote.orEmpty(),
        address?.entryNotes.orEmpty(),
        address?.homeNotes.orEmpty(),
        cat?.name.orEmpty(),
        cat?.breed.orEmpty(),
        cat?.coatAndMarks.orEmpty(),
        cat?.gender?.label.orEmpty(),
        cat?.ageText.orEmpty(),
        when (cat?.isNeutered) {
            true -> "是"
            false -> "否"
            null -> ""
        },
        cat?.let { c -> joinNonBlank("；", c.personalityTags.joinToString("、") { it.label }, c.personalityNote) }.orEmpty(),
        cat?.let { c ->
            joinNonBlank(
                "；",
                labeled("粮", c.foodType),
                labeled("份量", c.foodAmount),
                labeled("每天", c.mealsPerDay),
                labeled("罐头/冻干", c.wetFoodNote),
            )
        }.orEmpty(),
        cat?.let { c ->
            joinNonBlank(
                "；",
                labeled("药", c.medicineName),
                labeled("剂量", c.medicineDose),
                labeled("喂法", c.medicineMethod),
                labeled("时间", c.medicineTime),
            )
        }.orEmpty(),
        cat?.let { joinNonBlank(" ", it.vetName, it.vetPhone) }.orEmpty(),
        cat?.note.orEmpty(),
        when (cat?.isActive) {
            true -> "是"
            false -> "否（已停用）"
            null -> ""
        },
    )

    private fun labeled(label: String, value: String) = if (value.isBlank()) "" else "$label：$value"

    private fun joinNonBlank(separator: String, vararg parts: String) =
        parts.filter { it.isNotBlank() }.joinToString(separator)

    /** CSV 转义：有逗号、引号、换行的格子用双引号包起来，里面的双引号写两遍 */
    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }

    private companion object {
        val HEADER = listOf(
            "客户", "手机号", "微信昵称", "紧急联系人", "客户备注", "已归档",
            "地址标签", "完整地址", "楼栋门牌", "钥匙状态", "钥匙存放", "入户须知", "家中须知",
            "猫名", "品种", "花色/认猫特征", "性别", "年龄", "绝育", "性格",
            "喂食说明", "喂药说明", "宠物医院", "猫咪备注", "在册",
        )
    }
}
