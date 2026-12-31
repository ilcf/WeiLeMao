package com.ilcf.weilemao.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 照片文件的存取。
 *
 * 所有照片都存在 App 私有目录（filesDir）里，别的 App 看不到，卸载时一起删除。
 * 数据库里只存"相对路径"（比如 cat_photos/xxx.jpg），用的时候再拼上 filesDir。
 * 这样以后备份恢复到别的手机，路径也不会失效。
 *
 * 统一规格：长边不超过 2048 像素，JPEG 质量 85。
 */
class PhotoStorage(private val context: Context) {

    private val root: File get() = context.filesDir

    /** 相对路径 → 真实文件 */
    fun resolve(relativePath: String): File = File(root, relativePath)

    fun delete(relativePath: String) {
        runCatching { resolve(relativePath).delete() }
    }

    /** 一批照片文件一共占多少字节（找不到的文件算 0） */
    fun totalBytes(relativePaths: Collection<String>): Long =
        relativePaths.sumOf { runCatching { resolve(it).length() }.getOrDefault(0L) }

    // —— 猫咪档案照 ——

    /** 相册选的图 → 猫咪档案照（不加水印）。成功返回相对路径 */
    suspend fun importCatPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        val bitmap = decodeFromUri(uri) ?: return@withContext null
        saveJpeg(bitmap, CAT_PHOTO_DIR)
    }

    /**
     * 电脑网页上传的猫咪照片（原始字节）→ 先写成临时文件，再走和手机相册导入一样的流程
     * （按 EXIF 转正、缩小、压缩）。返回相对路径；不是图片就返回 null。
     */
    suspend fun importCatPhotoBytes(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "upload_${System.nanoTime()}.img")
        try {
            temp.writeBytes(bytes)
            importCatPhoto(Uri.fromFile(temp))
        } finally {
            temp.delete()
        }
    }

    // —— 上门照片（带水印） ——

    /**
     * 相机拍的照片 → 转正、压缩、加水印、保存。
     * rotationDegrees：相机告诉我们这张图要转多少度才是正的。
     */
    suspend fun saveCameraPhoto(source: Bitmap, rotationDegrees: Int, watermarkLines: List<String>): String? =
        withContext(Dispatchers.Default) {
            try {
                val rotated = rotate(source, rotationDegrees.toFloat())
                val scaled = scaleDown(rotated)
                val mutable = ensureMutable(scaled)
                Watermark.draw(mutable, watermarkLines)
                saveJpeg(mutable, VISIT_PHOTO_DIR)
            } catch (e: Exception) {
                Log.w(TAG, "保存相机照片失败", e)
                null
            }
        }

    /** 相册选的图 → 上门照片（水印里会标"相册导入"，由调用方放进 watermarkLines） */
    suspend fun importVisitPhoto(uri: Uri, watermarkLines: List<String>): String? = withContext(Dispatchers.IO) {
        val bitmap = decodeFromUri(uri) ?: return@withContext null
        val mutable = ensureMutable(bitmap)
        Watermark.draw(mutable, watermarkLines)
        saveJpeg(mutable, VISIT_PHOTO_DIR)
    }

    /** 读一张本地照片的缩小版（报告长图里拼九宫格用），长边约 targetEdge 像素 */
    fun decodeThumbnail(relativePath: String, targetEdge: Int): Bitmap? = try {
        val file = resolve(relativePath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetEdge) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Exception) {
        null
    }

    // —— 内部工具 ——

    /** 从相册 Uri 读图：先读尺寸、按比例缩小读取、按 EXIF 方向转正、精确缩到长边 2048 */
    private fun decodeFromUri(uri: Uri): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
            }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null

            // 手机拍的照片常常是"横着存、靠方向标记转正"的，这里真正转过来
            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            scaleDown(rotate(decoded, degrees))
        } catch (e: Exception) {
            Log.w(TAG, "读取照片失败：$uri", e)
            null
        }
    }

    private fun saveJpeg(bitmap: Bitmap, dirName: String): String? = try {
        val dir = File(root, dirName).apply { mkdirs() }
        val fileName = "${UUID.randomUUID()}.jpg"
        FileOutputStream(File(dir, fileName)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
        bitmap.recycle()
        "$dirName/$fileName"
    } catch (e: Exception) {
        Log.w(TAG, "保存照片失败", e)
        null
    }

    private fun calculateInSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= MAX_EDGE) sample *= 2
        return sample
    }

    private fun rotate(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        val longEdge = max(source.width, source.height)
        if (longEdge <= MAX_EDGE) return source
        val ratio = MAX_EDGE.toFloat() / longEdge
        val scaled = Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).roundToInt(),
            (source.height * ratio).roundToInt(),
            true,
        )
        if (scaled !== source) source.recycle()
        return scaled
    }

    /** 画水印要"可修改"的图；解码出来的有时是只读的，复制一份 */
    private fun ensureMutable(source: Bitmap): Bitmap {
        if (source.isMutable) return source
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)
        source.recycle()
        return copy
    }

    companion object {
        /** 字节数 → "123 MB" 这种给人看的文字 */
        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(java.util.Locale.US, bytes / (1024.0 * 1024 * 1024))
            bytes >= 1024L * 1024 -> "${bytes / (1024 * 1024)} MB"
            bytes >= 1024L -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }

        private const val TAG = "PhotoStorage"
        private const val MAX_EDGE = 2048
        private const val JPEG_QUALITY = 85
        private const val CAT_PHOTO_DIR = "cat_photos"
        private const val VISIT_PHOTO_DIR = "visit_photos"
    }
}
