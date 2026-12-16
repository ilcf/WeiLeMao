package com.ilcf.weilemao.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** 调起系统分享面板（用户自己选微信好友） */
object ShareHelper {

    fun shareImage(context: Context, file: File, title: String = "分享报告") {
        // FileProvider 把私有文件变成一个临时授权的 content:// 地址，微信才能读到
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            // clipData 让分享面板能显示图片预览，同时把读权限一起带过去
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            SystemActions.toast(context, "没有能分享图片的 App")
        }
    }
}
