package com.ilcf.weilemao.util

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 把 App 私有目录里的照片另存一份到系统相册（「图片/喂了猫」文件夹）。
 *
 * 安卓 10 起用 MediaStore 写相册，不需要任何权限；
 * 安卓 8～9 要"存储"权限（调用前先用 [needsPermission] 判断、申请）。
 */
object GalleryHelper {

    private const val ALBUM = "喂了猫"

    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED

    /** 返回是否保存成功 */
    suspend fun saveImage(context: Context, source: File, displayName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            if (!source.exists()) return@withContext false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveWithMediaStore(context, source, displayName) else saveLegacy(context, source, displayName)
        } catch (e: Exception) {
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveWithMediaStore(context: Context, source: File, displayName: String): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeOf(source))
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            // 先标记"写入中"，写完再放开，相册里不会看到写了一半的图
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { out -> source.inputStream().use { it.copyTo(out) } } ?: error("打不开")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(context: Context, source: File, displayName: String): Boolean {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        if (!dir.exists() && !dir.mkdirs()) return false
        val target = File(dir, displayName)
        source.copyTo(target, overwrite = true)
        // 通知系统相册来扫描这个新文件，不然要重启手机才看得到
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mimeOf(source)), null)
        return true
    }

    fun mimeOf(file: File): String = if (file.extension.equals("png", ignoreCase = true)) "image/png" else "image/jpeg"
}
