package com.ilcf.weilemao.data

import android.content.Context
import androidx.room.withTransaction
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
import com.ilcf.weilemao.util.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** data.json 的内容：所有表 */
@Serializable
data class BackupData(
    /** 导出时的数据库版本（和 version.txt 一致） */
    val databaseVersion: Int,
    val exportedAt: Long,
    /**
     * 这份备份带没带上门照片的文件。没带时，照片的记录（photos 表）还在，只是没有文件。
     * 阶段 5.4 之前的备份没有这个字段，读出来是默认值 true（那时都带照片）。
     */
    val includesVisitPhotos: Boolean = true,
    val settings: List<AppSetting> = emptyList(),
    val templates: List<ChecklistTemplate> = emptyList(),
    val templateItems: List<ChecklistTemplateItem> = emptyList(),
    val clients: List<Client> = emptyList(),
    val addresses: List<Address> = emptyList(),
    val cats: List<Cat> = emptyList(),
    val catPhotos: List<CatPhoto> = emptyList(),
    val visits: List<Visit> = emptyList(),
    val visitChecklistItems: List<VisitChecklistItem> = emptyList(),
    val catVisitStatuses: List<CatVisitStatus> = emptyList(),
    val photos: List<Photo> = emptyList(),
)

data class BackupSummary(
    val clients: Int,
    val visits: Int,
    /** 备份 / 恢复了几张照片文件 */
    val photos: Int,
    /** 有记录但找不到文件的照片（跳过了） */
    val missingPhotos: Int,
    /** 这次带没带上门照片 */
    val visitPhotosIncluded: Boolean = true,
)

/** 恢复出错时抛这个，message 直接给用户看 */
class RestoreException(message: String) : Exception(message)

/**
 * 完整备份与恢复。
 *
 * 备份 zip 的结构：
 * ```
 * version.txt          数据库版本号，比如 2
 * data.json            所有表
 * photos/cat_photos/   猫咪档案照
 * photos/visit_photos/ 上门照片
 * ```
 *
 * 旧版本的备份怎么恢复：data.json 里缺的字段（新版本才加的）会自动用默认值，
 * 所以只是"加字段"的升级不用写额外代码。以后真改了字段含义，就在 [restore] 里按 databaseVersion 做转换。
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val photoStorage: PhotoStorage,
    private val settingsRepository: SettingsRepository,
) {
    private val backupDao = database.backupDao()

    private val json = Json {
        ignoreUnknownKeys = true // 新版本备份多出来的字段，旧版本 App 读的时候忽略（但我们会先按版本号拒绝）
        encodeDefaults = true    // 默认值也写进去，以后改了默认值也不会影响老备份的含义
    }

    fun suggestedFileName(prefix: String = "喂了猫备份"): String =
        "${prefix}_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.zip"

    // ———————————————— 备份 ————————————————

    /**
     * 把所有数据写成 zip 到 [out]（调用方负责打开/关闭流）。
     * @param includeVisitPhotos 带不带上门照片的文件（猫咪档案照总是带）
     * @param onProgress 打包照片的进度（第几张 / 共几张）
     * @param markAsBackedUp 是否更新"上次备份时间"（恢复前的自动备份不算）
     */
    suspend fun writeBackup(
        out: OutputStream,
        includeVisitPhotos: Boolean = true,
        markAsBackedUp: Boolean = true,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): BackupSummary = withContext(Dispatchers.IO) {
        // 在一个事务里读，保证读到的是同一时刻的完整数据
        val data = database.withTransaction {
            BackupData(
                databaseVersion = DATABASE_VERSION,
                exportedAt = System.currentTimeMillis(),
                includesVisitPhotos = includeVisitPhotos,
                settings = backupDao.allSettings(),
                templates = backupDao.allTemplates(),
                templateItems = backupDao.allTemplateItems(),
                clients = backupDao.allClients(),
                addresses = backupDao.allAddresses(),
                cats = backupDao.allCats(),
                catPhotos = backupDao.allCatPhotos(),
                visits = backupDao.allVisits(),
                visitChecklistItems = backupDao.allVisitChecklistItems(),
                catVisitStatuses = backupDao.allCatVisitStatuses(),
                photos = backupDao.allPhotos(),
            )
        }
        // 数据库里登记过的全部照片（清理没人用的文件时，按这个判断，跟带不带照片无关）
        val referencedPaths = (data.catPhotos.map { it.filePath } + data.photos.map { it.filePath }).toSet()
        // 这次要打包进去的照片
        val photoPaths = if (includeVisitPhotos) {
            referencedPaths.toList()
        } else {
            data.catPhotos.map { it.filePath }.distinct()
        }
        var missing = 0

        val zip = ZipOutputStream(BufferedOutputStream(out))
        zip.setLevel(Deflater.BEST_SPEED)
        zip.putNextEntry(ZipEntry(VERSION_FILE))
        zip.write(DATABASE_VERSION.toString().toByteArray())
        zip.closeEntry()

        zip.putNextEntry(ZipEntry(DATA_FILE))
        zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray(Charsets.UTF_8))
        zip.closeEntry()

        // JPEG 本身已经压缩过，再压一遍几乎不变小、还慢，所以照片不压缩
        zip.setLevel(Deflater.NO_COMPRESSION)
        photoPaths.forEachIndexed { index, path ->
            onProgress(index + 1, photoPaths.size)
            val file = photoStorage.resolve(path)
            if (!file.exists()) {
                missing++
                return@forEachIndexed
            }
            zip.putNextEntry(ZipEntry("$PHOTO_PREFIX$path"))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()

        if (markAsBackedUp) {
            settingsRepository.setLastBackupAt(System.currentTimeMillis())
            cleanOrphanPhotos(referencedPaths)
        }
        BackupSummary(data.clients.size, data.visits.size, photoPaths.size - missing, missing, includeVisitPhotos)
    }

    /** 备份到缓存目录（用来分享给微信）。返回文件 */
    suspend fun writeBackupToCache(
        includeVisitPhotos: Boolean,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Pair<File, BackupSummary> =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, EXPORT_DIR).apply { mkdirs() }
            // 上次分享留下的旧备份删掉，免得缓存越积越大
            dir.listFiles()?.filter { it.extension == "zip" }?.forEach { it.delete() }
            val file = File(dir, suggestedFileName())
            val summary = file.outputStream().use {
                writeBackup(it, includeVisitPhotos = includeVisitPhotos, onProgress = onProgress)
            }
            file to summary
        }

    /**
     * 删掉没人用的照片文件（比如拍照存盘时退出了页面，文件存了但没写进数据库）。
     * 只删一天前的，免得误删正在拍、还没来得及写库的照片。
     */
    private fun cleanOrphanPhotos(referenced: Set<String>) {
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        PHOTO_DIRS.forEach { dirName ->
            File(context.filesDir, dirName).listFiles()?.forEach { file ->
                val relative = "$dirName/${file.name}"
                if (relative !in referenced && file.lastModified() < cutoff) file.delete()
            }
        }
    }

    // ———————————————— 恢复 ————————————————

    /**
     * 从 zip 恢复：校验 → 先自动备份当前数据 → 数据库整体替换 → 照片整体替换。
     * 出错抛 [RestoreException]（message 可以直接给用户看）。
     * 恢复成功后调用方要重启 App。
     */
    suspend fun restore(input: InputStream): BackupSummary = withContext(Dispatchers.IO) {
        // 解压到和照片同一个磁盘分区的临时目录（这样最后"换目录"只是改个名字，又快又不会只换一半）
        val tmp = File(context.filesDir, RESTORE_TMP)
        tmp.deleteRecursively()
        tmp.mkdirs()
        try {
            unzip(input, tmp)

            val versionText = File(tmp, VERSION_FILE).takeIf { it.exists() }?.readText()?.trim()
                ?: throw RestoreException("这不是喂了猫的备份文件（里面没有 version.txt）")
            val version = versionText.toIntOrNull() ?: throw RestoreException("备份文件的版本号看不懂：$versionText")
            if (version > DATABASE_VERSION) {
                throw RestoreException("这个备份来自更新版本的喂了猫（版本 $version），请先把 App 升级到最新再恢复")
            }
            val dataFile = File(tmp, DATA_FILE).takeIf { it.exists() }
                ?: throw RestoreException("备份文件不完整（里面没有 data.json）")
            val data = try {
                json.decodeFromString(BackupData.serializer(), dataFile.readText(Charsets.UTF_8))
            } catch (e: Exception) {
                throw RestoreException("data.json 读取失败，备份文件可能损坏了：${e.message}")
            }

            // 先把当前数据自动备份一份；失败就不恢复（宁可不恢复，也不能把现有数据弄丢）
            try {
                autoBackupBeforeRestore()
            } catch (e: Exception) {
                throw RestoreException("恢复前自动备份当前数据失败，为了安全没有恢复：${e.message}")
            }

            // 备份没带上门照片：手机上现有的上门照片文件不动；
            // 照片记录只留下"这台手机上找得到文件"的（同一台手机恢复，照片都还在；换新手机就没有了）
            val photosToRestore = if (data.includesVisitPhotos) {
                data.photos
            } else {
                data.photos.filter { photoStorage.resolve(it.filePath).exists() }
            }

            // 数据库：一个事务里先删光再写入，中途出错会整体回滚，等于什么都没发生
            database.withTransaction {
                backupDao.clearPhotos()
                backupDao.clearCatVisitStatuses()
                backupDao.clearVisitChecklistItems()
                backupDao.clearVisits()
                backupDao.clearCatPhotos()
                backupDao.clearCats()
                backupDao.clearAddresses()
                backupDao.clearClients()
                backupDao.clearTemplateItems()
                backupDao.clearTemplates()
                backupDao.clearSettings()

                backupDao.insertSettings(data.settings)
                backupDao.insertTemplates(data.templates)
                backupDao.insertTemplateItems(data.templateItems)
                backupDao.insertClients(data.clients)
                backupDao.insertAddresses(data.addresses)
                backupDao.insertCats(data.cats)
                backupDao.insertCatPhotos(data.catPhotos)
                backupDao.insertVisits(data.visits)
                backupDao.insertVisitChecklistItems(data.visitChecklistItems)
                backupDao.insertCatVisitStatuses(data.catVisitStatuses)
                backupDao.insertPhotos(photosToRestore)
            }

            // 照片：旧目录改名 → 新目录挪进来 → 删旧目录
            PHOTO_DIRS.forEach { dirName ->
                // 没带上门照片的备份：上门照片目录保持原样
                if (dirName == VISIT_PHOTO_DIR && !data.includesVisitPhotos) return@forEach
                val current = File(context.filesDir, dirName)
                val old = File(context.filesDir, "$dirName.old")
                val incoming = File(tmp, "$PHOTO_PREFIX$dirName")
                old.deleteRecursively()
                if (current.exists()) moveDir(current, old)
                if (incoming.exists()) moveDir(incoming, current) else current.mkdirs()
                old.deleteRecursively()
            }

            val photoCount = data.catPhotos.size + data.photos.size
            val missing = (data.catPhotos.map { it.filePath } + data.photos.map { it.filePath })
                .count { !photoStorage.resolve(it).exists() }
            BackupSummary(data.clients.size, data.visits.size, photoCount - missing, missing, data.includesVisitPhotos)
        } finally {
            tmp.deleteRecursively()
        }
    }

    /** 恢复前的自动备份，放在 App 私有目录，只留最近 3 份（卸载 App 会一起删掉） */
    private suspend fun autoBackupBeforeRestore() {
        val dir = File(context.filesDir, AUTO_BACKUP_DIR).apply { mkdirs() }
        val file = File(dir, suggestedFileName("恢复前自动备份"))
        file.outputStream().use { writeBackup(it, markAsBackedUp = false) }
        dir.listFiles()
            ?.filter { it.extension == "zip" }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP_AUTO_BACKUPS)
            ?.forEach { it.delete() }
    }

    /** 最近一份恢复前自动备份（设置页可以分享出去，万一恢复错了还能找回来） */
    fun latestAutoBackup(): File? =
        File(context.filesDir, AUTO_BACKUP_DIR).listFiles()
            ?.filter { it.extension == "zip" }
            ?.maxByOrNull { it.lastModified() }

    /** 挪目录：同一分区改名就行；改名失败（极少见）就复制再删 */
    private fun moveDir(from: File, to: File) {
        if (from.renameTo(to)) return
        from.copyRecursively(to, overwrite = true)
        from.deleteRecursively()
    }

    private fun unzip(input: InputStream, targetDir: File) {
        val rootPath = targetDir.canonicalPath + File.separator
        var count = 0
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val target = File(targetDir, entry.name)
                // 防"路径穿越"：恶意 zip 里的 ../../ 文件名会写到别的目录去
                if (!target.canonicalPath.startsWith(rootPath)) throw RestoreException("备份文件里有不安全的路径：${entry.name}")
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                    count++
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (count == 0) throw RestoreException("选的文件不是 zip，或者是空的")
    }

    companion object {
        private const val VERSION_FILE = "version.txt"
        private const val DATA_FILE = "data.json"
        private const val PHOTO_PREFIX = "photos/"
        private const val VISIT_PHOTO_DIR = "visit_photos"
        private val PHOTO_DIRS = listOf("cat_photos", VISIT_PHOTO_DIR)
        private const val RESTORE_TMP = "restore_tmp"
        private const val AUTO_BACKUP_DIR = "auto_backups"
        private const val KEEP_AUTO_BACKUPS = 3
        /** 和 res/xml/file_paths.xml 里的 exports 对应 */
        const val EXPORT_DIR = "exports"
    }
}
