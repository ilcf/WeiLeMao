package com.ilcf.weilemao.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** 把图片或文件交给别的 App（微信等） */
object ShareHelper {

    private const val WECHAT = "com.tencent.mm"

    /** 调起系统分享面板（用户自己选微信好友） */
    fun shareImage(context: Context, file: File, title: String = "分享报告") {
        startShare(context, buildSend(context, file, GalleryHelper.mimeOf(file)), title)
    }

    /**
     * 直接分享到微信：面板里只剩微信的几个入口（发送给朋友 / 收藏 / 朋友圈）。
     * 没装微信就退回到普通分享面板。
     */
    fun shareImageToWeChat(context: Context, file: File) {
        val send = buildSend(context, file, GalleryHelper.mimeOf(file))
        val hasWeChat = context.packageManager.getLaunchIntentForPackage(WECHAT) != null
        if (hasWeChat) send.setPackage(WECHAT)
        startShare(context, send, "分享到微信")
    }

    /** 分享任意文件（备份 zip、CSV） */
    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        startShare(context, buildSend(context, file, mimeType), title)
    }

    private fun buildSend(context: Context, file: File, mimeType: String): Intent {
        // FileProvider 把私有文件变成一个临时授权的 content:// 地址，微信才能读到
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            // clipData 让分享面板能显示预览，同时把读权限一起带过去
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun startShare(context: Context, send: Intent, title: String) {
        val chooser = Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            SystemActions.toast(context, "没有能接收的 App")
        }
    }
}
