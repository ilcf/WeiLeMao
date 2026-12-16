package com.ilcf.weilemao.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.ilcf.weilemao.data.entity.Address

/** 调用系统功能的小工具：拨号、复制到剪贴板、提示。 */
object SystemActions {

    /**
     * 打开系统拨号盘并填好号码（ACTION_DIAL 不直接拨出，所以不需要电话权限）。
     */
    fun dial(context: Context, phone: String) {
        if (phone.isBlank()) return
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone.trim(), null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(context, "这台手机打不开拨号盘")
        }
    }

    /** 复制文字。安卓 13 起系统自己会弹"已复制"，就不重复提示了 */
    fun copyText(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            toast(context, "已复制")
        }
    }

    /** 复制地址：完整地址 + 楼栋门牌 */
    fun copyAddress(context: Context, address: Address) {
        copyText(context, "地址", addressText(address))
    }

    fun addressText(address: Address): String =
        listOf(address.fullAddress, address.unitDetail)
            .filter { it.isNotBlank() }
            .joinToString(" ")

    fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
