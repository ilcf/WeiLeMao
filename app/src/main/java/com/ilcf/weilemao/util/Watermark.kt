package com.ilcf.weilemao.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale
import kotlin.math.min

/**
 * 在照片左下角画水印：半透明深色底 + 白字，字号按图片大小自动调整。
 *
 * 水印直接画进像素里（不是叠加层），照片转发到哪里都带着，改不掉。
 */
object Watermark {

    /**
     * 水印每一行的内容。顺序：时间、客户和地址标签、完整地址、GPS、猫名。
     * fromGallery = true 时时间后面加"相册导入"，时间用导入时间。
     */
    fun buildLines(
        timeMillis: Long,
        clientName: String,
        addressLabel: String,
        fullAddress: String,
        latitude: Double?,
        longitude: Double?,
        catName: String?,
        fromGallery: Boolean,
    ): List<String> = buildList {
        add(TimeFormat.full(timeMillis) + if (fromGallery) "  相册导入" else "")
        add(listOf(clientName, addressLabel).filter { it.isNotBlank() }.joinToString(" · "))
        if (fullAddress.isNotBlank()) add(fullAddress)
        if (latitude != null && longitude != null) add(String.format(Locale.US, "GPS %.5f, %.5f", latitude, longitude))
        if (!catName.isNullOrBlank()) add("猫咪：$catName")
    }

    /** 把水印画到 bitmap 上（bitmap 必须是可修改的） */
    fun draw(bitmap: Bitmap, lines: List<String>) {
        if (lines.isEmpty()) return
        val canvas = Canvas(bitmap)
        val shortEdge = min(bitmap.width, bitmap.height).toFloat()

        // 字号约为短边的 3.2%：2048×1536 的照片上大约 49 像素，手机上看清楚又不挡画面
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = shortEdge * 0.032f
            typeface = Typeface.DEFAULT
        }
        val padding = textPaint.textSize * 0.6f
        val lineGap = textPaint.textSize * 0.35f
        val margin = shortEdge * 0.025f
        val maxTextWidth = bitmap.width * 0.9f - padding * 2

        // 太长的行（比如完整地址）按宽度自动折行
        val wrapped = lines.flatMap { wrap(it, textPaint, maxTextWidth) }
        val fontMetrics = textPaint.fontMetrics
        val lineHeight = fontMetrics.descent - fontMetrics.ascent
        val boxWidth = wrapped.maxOf { textPaint.measureText(it) } + padding * 2
        val boxHeight = wrapped.size * lineHeight + (wrapped.size - 1) * lineGap + padding * 2

        val box = RectF(
            margin,
            bitmap.height - margin - boxHeight,
            margin + boxWidth,
            bitmap.height - margin,
        )
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 0, 0, 0) }
        val corner = textPaint.textSize * 0.4f
        canvas.drawRoundRect(box, corner, corner, boxPaint)

        var baseline = box.top + padding - fontMetrics.ascent
        wrapped.forEach { line ->
            canvas.drawText(line, box.left + padding, baseline, textPaint)
            baseline += lineHeight + lineGap
        }
    }

    /** 按像素宽度把一行字折成几行（中文按字折，够用） */
    private fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val count = paint.breakText(text, start, text.length, true, maxWidth, null).coerceAtLeast(1)
            result += text.substring(start, start + count)
            start += count
        }
        return result
    }
}
