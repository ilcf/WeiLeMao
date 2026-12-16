package com.ilcf.weilemao.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import com.ilcf.weilemao.data.entity.CatVisitStatus
import com.ilcf.weilemao.data.entity.SeenStatus
import com.ilcf.weilemao.data.entity.VisitChecklistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** 报告里的一只猫 */
data class ReportCat(
    val name: String,
    /** 头像照片的相对路径，没有就画名字首字 */
    val avatarPath: String?,
    val status: CatVisitStatus?,
)

/** 画报告需要的全部内容 */
data class ReportData(
    val visitId: Long,
    val clientName: String,
    val date: LocalDate,
    val arrivalMillis: Long?,
    val departureMillis: Long?,
    val cats: List<ReportCat>,
    val checklist: List<VisitChecklistItem>,
    /** 选入报告的照片相对路径（最多 9 张） */
    val photoPaths: List<String>,
    val note: String,
    val servicePerson: String,
)

/**
 * 画服务报告长图（竖版 PNG，宽 1080 像素，高度按内容自动算）。
 *
 * 做法：同一套"排版代码"跑两遍。第一遍 canvas = null，只算总高度；
 * 第二遍按算出的高度建一张图，真正画上去。这样不用手算每块多高。
 */
class ReportRenderer(
    private val context: Context,
    private val photoStorage: PhotoStorage,
) {

    suspend fun render(data: ReportData): File = withContext(Dispatchers.Default) {
        val photos = data.photoPaths.mapNotNull { photoStorage.decodeThumbnail(it, PHOTO_DECODE_EDGE) }
        val avatars = data.cats.map { cat -> cat.avatarPath?.let { photoStorage.decodeThumbnail(it, AVATAR_SIZE) } }

        val height = layout(null, data, photos, avatars)
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(COLOR_PAGE)
        layout(canvas, data, photos, avatars)

        photos.forEach { it.recycle() }
        avatars.forEach { it?.recycle() }

        // 每次生成新文件名：图片预览不会读到旧缓存；旧报告顺手清掉
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        dir.listFiles()?.filter { it.name.startsWith("report_${data.visitId}_") }?.forEach { it.delete() }
        val file = File(dir, "report_${data.visitId}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        file
    }

    /** 排版：canvas 为 null 时只量高度。返回总高度 */
    private fun layout(
        canvas: Canvas?,
        data: ReportData,
        photos: List<Bitmap>,
        avatars: List<Bitmap?>,
    ): Int {
        val contentWidth = WIDTH - MARGIN * 2
        var y = 0f

        // —— 顶部橘色标题区 ——
        val titleLayout = textLayout("${data.clientName} 的猫咪上门服务报告", titlePaint, contentWidth)
        val dateLayout = textLayout(TimeFormat.dateWithWeekday(data.date) + " · ${data.date.year}", subtitlePaint, contentWidth)
        val headerHeight = MARGIN + titleLayout.height + 12 + dateLayout.height + MARGIN
        canvas?.drawRect(0f, 0f, WIDTH.toFloat(), headerHeight.toFloat(), fillPaint(COLOR_HEADER))
        y += MARGIN
        canvas.drawLayout(titleLayout, MARGIN.toFloat(), y)
        y += titleLayout.height + 12
        canvas.drawLayout(dateLayout, MARGIN.toFloat(), y)
        y = headerHeight.toFloat() + SECTION_GAP

        // —— 时间 ——
        val arrival = data.arrivalMillis?.let { TimeFormat.time(it) } ?: "—"
        val departure = data.departureMillis?.let { TimeFormat.time(it) } ?: "—"
        val duration = if (data.arrivalMillis != null && data.departureMillis != null) {
            TimeFormat.duration(max(((data.departureMillis - data.arrivalMillis) / 60_000).toInt(), 1))
        } else {
            "—"
        }
        y = section(canvas, "服务时间", y)
        val timeLayout = textLayout("到达 $arrival　　离开 $departure　　共 $duration", bodyPaint, contentWidth)
        canvas.drawLayout(timeLayout, MARGIN.toFloat(), y)
        y += timeLayout.height + SECTION_GAP

        // —— 猫咪 ——
        if (data.cats.isNotEmpty()) {
            y = section(canvas, "猫咪状态", y)
            data.cats.forEachIndexed { index, cat ->
                val textX = MARGIN + AVATAR_SIZE + 28
                val textWidth = WIDTH - MARGIN - textX
                val nameLayout = textLayout(cat.name, catNamePaint, textWidth)
                val statusLayout = textLayout(statusText(cat.status), bodyPaint, textWidth)
                val noteLayout = cat.status?.note?.takeIf { it.isNotBlank() }?.let {
                    textLayout("备注：$it", smallPaint, textWidth)
                }
                val textHeight = nameLayout.height + 8 + statusLayout.height + (noteLayout?.height?.plus(8) ?: 0)
                drawAvatar(canvas, avatars.getOrNull(index), cat.name, MARGIN.toFloat(), y)
                var ty = y
                canvas.drawLayout(nameLayout, textX.toFloat(), ty)
                ty += nameLayout.height + 8
                canvas.drawLayout(statusLayout, textX.toFloat(), ty)
                ty += statusLayout.height + 8
                noteLayout?.let { canvas.drawLayout(it, textX.toFloat(), ty) }
                y += max(AVATAR_SIZE, textHeight) + 32
            }
            y += SECTION_GAP - 32
        }

        // —— 检查清单 ——
        if (data.checklist.isNotEmpty()) {
            val done = data.checklist.count { it.isDone }
            y = section(canvas, "服务项目（完成 $done / ${data.checklist.size}）", y)
            data.checklist.forEach { item ->
                val text = SpannableStringBuilder()
                if (item.isDone) {
                    text.append("✓ ${item.text}")
                } else {
                    val start = text.length
                    text.append("✗ ${item.text}")
                    if (item.undoneReason.isNotBlank()) text.append("（${item.undoneReason}）")
                    text.setSpan(ForegroundColorSpan(COLOR_ABNORMAL), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val itemLayout = textLayout(text, bodyPaint, contentWidth)
                canvas.drawLayout(itemLayout, MARGIN.toFloat(), y)
                y += itemLayout.height + 10
            }
            y += SECTION_GAP - 10
        }

        // —— 照片九宫格 ——
        if (photos.isNotEmpty()) {
            y = section(canvas, "现场照片", y)
            val cell = (contentWidth - PHOTO_GAP * 2) / 3
            photos.forEachIndexed { index, photo ->
                val col = index % 3
                val row = index / 3
                val left = MARGIN + col * (cell + PHOTO_GAP)
                val top = y + row * (cell + PHOTO_GAP)
                drawCenterCrop(canvas, photo, RectF(left.toFloat(), top, (left + cell).toFloat(), top + cell))
            }
            val rows = (photos.size + 2) / 3
            y += rows * cell + (rows - 1) * PHOTO_GAP + SECTION_GAP
        }

        // —— 总备注 ——
        if (data.note.isNotBlank()) {
            y = section(canvas, "备注", y)
            val noteLayout = textLayout(data.note, bodyPaint, contentWidth)
            canvas.drawLayout(noteLayout, MARGIN.toFloat(), y)
            y += noteLayout.height + SECTION_GAP
        }

        // —— 底部落款 ——
        val footer = buildString {
            if (data.servicePerson.isNotBlank()) append("服务人：${data.servicePerson}　·　")
            append("由「喂了猫」生成")
        }
        canvas?.drawLine(MARGIN.toFloat(), y, (WIDTH - MARGIN).toFloat(), y, fillPaint(COLOR_DIVIDER))
        y += 24
        val footerLayout = textLayout(footer, footerPaint, contentWidth, Layout.Alignment.ALIGN_CENTER)
        canvas.drawLayout(footerLayout, MARGIN.toFloat(), y)
        y += footerLayout.height + MARGIN

        return y.toInt()
    }

    /** 分节标题（橘色）+ 下面一条细线，返回下一块内容的起始 y */
    private fun section(canvas: Canvas?, title: String, top: Float): Float {
        val layout = textLayout(title, sectionPaint, WIDTH - MARGIN * 2)
        canvas.drawLayout(layout, MARGIN.toFloat(), top)
        val lineY = top + layout.height + 10
        canvas?.drawLine(MARGIN.toFloat(), lineY, (WIDTH - MARGIN).toFloat(), lineY, fillPaint(COLOR_DIVIDER))
        return lineY + 20
    }

    /** 猫的状态：每项一行"标签：值"，异常的值标红，没填的显示"未记录"（灰色） */
    private fun statusText(status: CatVisitStatus?): CharSequence {
        val builder = SpannableStringBuilder()
        fun addLine(label: String, value: String?, abnormal: Boolean) {
            if (builder.isNotEmpty()) builder.append("\n")
            builder.append("$label：")
            val start = builder.length
            builder.append(value ?: "未记录")
            val color = when {
                value == null -> COLOR_MUTED
                abnormal -> COLOR_ABNORMAL
                else -> COLOR_TEXT
            }
            builder.setSpan(ForegroundColorSpan(color), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        addLine("见到", status?.seen?.label, status?.seen == SeenStatus.NOT_FOUND)
        addLine("进食", status?.eating?.label, status?.eating?.isAbnormal == true)
        addLine("饮水", status?.drinking?.label, status?.drinking?.isAbnormal == true)
        addLine("排便", status?.toilet?.label, status?.toilet?.isAbnormal == true)
        addLine("呕吐", status?.vomit?.label, status?.vomit?.isAbnormal == true)
        addLine("精神", status?.spirit?.label, status?.spirit?.isAbnormal == true)
        return builder
    }

    /** 圆形头像：有照片画照片（居中裁成圆），没有画名字首字 */
    private fun drawAvatar(canvas: Canvas?, bitmap: Bitmap?, name: String, left: Float, top: Float) {
        if (canvas == null) return
        val radius = AVATAR_SIZE / 2f
        val cx = left + radius
        val cy = top + radius
        if (bitmap != null) {
            val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = AVATAR_SIZE.toFloat() / min(bitmap.width, bitmap.height)
            val matrix = android.graphics.Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    cx - bitmap.width * scale / 2f,
                    cy - bitmap.height * scale / 2f,
                )
            }
            shader.setLocalMatrix(matrix)
            canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        } else {
            canvas.drawCircle(cx, cy, radius, fillPaint(COLOR_AVATAR_BG))
            val initial = name.take(1)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_HEADER
                textSize = AVATAR_SIZE * 0.45f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val metrics = paint.fontMetrics
            canvas.drawText(initial, cx, cy - (metrics.ascent + metrics.descent) / 2f, paint)
        }
    }

    /** 把照片居中裁成正方形画进格子 */
    private fun drawCenterCrop(canvas: Canvas?, bitmap: Bitmap, dst: RectF) {
        if (canvas == null) return
        val side = min(bitmap.width, bitmap.height)
        val src = Rect(
            (bitmap.width - side) / 2,
            (bitmap.height - side) / 2,
            (bitmap.width + side) / 2,
            (bitmap.height + side) / 2,
        )
        canvas.drawBitmap(bitmap, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    private fun textLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(alignment)
            .setLineSpacing(0f, 1.2f)
            .build()

    private fun Canvas?.drawLayout(layout: StaticLayout, x: Float, y: Float) {
        val canvas = this ?: return
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = 2f
    }

    private fun textPaint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private val titlePaint = textPaint(56f, Color.WHITE, bold = true)
    private val subtitlePaint = textPaint(36f, Color.argb(230, 255, 255, 255))
    private val sectionPaint = textPaint(40f, COLOR_HEADER, bold = true)
    private val catNamePaint = textPaint(44f, COLOR_TEXT, bold = true)
    private val bodyPaint = textPaint(36f, COLOR_TEXT)
    private val smallPaint = textPaint(32f, COLOR_MUTED)
    private val footerPaint = textPaint(28f, COLOR_MUTED)

    companion object {
        private const val WIDTH = 1080
        private const val MARGIN = 56
        private const val SECTION_GAP = 48
        private const val AVATAR_SIZE = 132
        private const val PHOTO_GAP = 12
        private const val PHOTO_DECODE_EDGE = 640

        private val COLOR_PAGE = Color.rgb(255, 250, 246)
        private val COLOR_HEADER = Color.rgb(232, 119, 46)
        private val COLOR_TEXT = Color.rgb(51, 38, 30)
        private val COLOR_MUTED = Color.rgb(140, 128, 120)
        private val COLOR_ABNORMAL = Color.rgb(211, 47, 47)
        private val COLOR_DIVIDER = Color.rgb(238, 224, 214)
        private val COLOR_AVATAR_BG = Color.rgb(255, 219, 201)
    }
}
