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
 */
class PhotoStorage(private val context: Context) {

    private val root: File get() = context.filesDir

    /** 相对路径 → 真实文件 */
    fun resolve(relativePath: String): File = File(root, relativePath)

    /**
     * 把相册里选的图片导入成猫咪档案照。
     * 会按长边 2048、JPEG 质量 85 压缩，并按照片自带的方向信息转正。
     * 成功返回相对路径，失败返回 null。
     */
    suspend fun importCatPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        importImage(uri, CAT_PHOTO_DIR)
    }

    fun delete(relativePath: String) {
        runCatching { resolve(relativePath).delete() }
    }

    private fun importImage(uri: Uri, dirName: String): String? {
        return try {
            val resolver = context.contentResolver

            // 1. 先只读尺寸，不把整张大图读进内存
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            // 2. 按比例缩小读取（inSampleSize 是 2 的倍数，读出来的图仍不小于目标尺寸）
            val options = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
            }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return null

            // 3. 手机拍的照片常常是"横着存、靠方向标记转正"的，这里真正转过来
            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val rotated = applyOrientation(decoded, orientation)

            // 4. 精确缩到长边不超过 2048
            val scaled = scaleDown(rotated)

            // 5. 存成 JPEG
            val dir = File(root, dirName).apply { mkdirs() }
            val fileName = "${UUID.randomUUID()}.jpg"
            FileOutputStream(File(dir, fileName)).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            scaled.recycle()
            "$dirName/$fileName"
        } catch (e: Exception) {
            Log.w(TAG, "导入照片失败：$uri", e)
            null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= MAX_EDGE) {
            sample *= 2
        }
        return sample
    }

    private fun applyOrientation(source: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return source
        }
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

    companion object {
        private const val TAG = "PhotoStorage"
        private const val MAX_EDGE = 2048
        private const val JPEG_QUALITY = 85
        private const val CAT_PHOTO_DIR = "cat_photos"
    }
}
