package com.ilcf.weilemao.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.entity.Photo
import com.ilcf.weilemao.util.GalleryHelper
import com.ilcf.weilemao.util.ShareHelper
import com.ilcf.weilemao.util.SystemActions
import com.ilcf.weilemao.util.TimeFormat
import kotlinx.coroutines.launch

/** 上门照片缩略图：左下角标猫名；不放进报告的变暗，右上角标「不进报告」 */
@Composable
fun VisitPhotoThumb(
    photo: Photo,
    catName: String?,
    onClick: () -> Unit,
    size: Dp = 104.dp,
) {
    val photoStorage = LocalAppContainer.current.photoStorage
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = photoStorage.resolve(photo.filePath),
            contentDescription = "照片",
            contentScale = ContentScale.Crop,
            alpha = if (photo.includeInReport) 1f else 0.5f,
            modifier = Modifier.size(size),
        )
        if (!photo.includeInReport) {
            ThumbLabel(
                text = "不进报告",
                background = Color(0xCC000000),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
            )
        }
        if (catName != null) {
            ThumbLabel(
                text = catName,
                background = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp),
            )
        }
    }
}

@Composable
private fun ThumbLabel(text: String, background: Color, modifier: Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = modifier
            .background(background, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * 全屏看原图：左右滑切换，双击放大 / 还原，双指缩放，放大后单指拖动；长按弹出「保存到相册 / 分享到微信」。
 * 原图就是画好水印的那张，在这里能看清水印。
 *
 * @param actions 底部操作按钮（执行页传「标记猫 / 进不进报告 / 删除」；详情页不传 = 只能看）
 */
@Composable
fun PhotoViewer(
    photos: List<Photo>,
    initialIndex: Int,
    catNames: Map<Long, String>,
    onDismiss: () -> Unit,
    actions: (@Composable RowScope.(Photo) -> Unit)? = null,
) {
    // 照片被删光了（比如删了最后一张）就关掉
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val pagerState = rememberPagerState(
            initialPage = initialIndex.coerceIn(0, photos.lastIndex),
            pageCount = { photos.size },
        )
        // 当前页放大时，禁止左右滑翻页（不然拖动图片会翻到下一张）
        var zoomed by remember { mutableStateOf(false) }
        // 长按了哪张（弹出保存 / 分享菜单）
        var menuFor by remember { mutableStateOf<Photo?>(null) }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !zoomed,
                key = { index -> photos.getOrNull(index)?.id ?: index },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val photo = photos.getOrNull(page) ?: return@HorizontalPager
                ZoomableImage(
                    photo = photo,
                    isCurrent = pagerState.currentPage == page,
                    onZoomChange = { if (pagerState.currentPage == page) zoomed = it },
                    onLongPress = { menuFor = photo },
                )
            }

            val current = photos.getOrNull(pagerState.currentPage) ?: photos.last()

            // 顶部：关闭 + 第几张 + 拍摄时间、猫名
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0x88000000))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = "关闭", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "${pagerState.currentPage + 1} / ${photos.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = buildString {
                            append(TimeFormat.time(current.takenAt))
                            current.catId?.let { catNames[it] }?.let { append(" · ").append(it) }
                            if (current.fromGallery) append(" · 相册导入")
                            if (!current.includeInReport) append(" · 不进报告")
                        },
                        color = Color(0xFFDDDDDD),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // 底部操作
            if (actions != null) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0x88000000))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { actions(this, current) }
            }
        }

        menuFor?.let { photo ->
            PhotoSaveShareDialog(photo = photo, onDismiss = { menuFor = null })
        }
    }
}

/** 长按菜单：保存到相册 / 分享到微信 */
@Composable
private fun PhotoSaveShareDialog(photo: Photo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val photoStorage = LocalAppContainer.current.photoStorage
    val scope = rememberCoroutineScope()
    val file = photoStorage.resolve(photo.filePath)

    fun save() {
        scope.launch {
            val name = "weilemao_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date(photo.takenAt)) + "_${photo.id}.jpg"
            val ok = GalleryHelper.saveImage(context, file, name)
            SystemActions.toast(context, if (ok) "已保存到相册「喂了猫」" else "保存失败")
            onDismiss()
        }
    }

    // 安卓 9 及以下要先要存储权限；安卓 10 起用不着
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            save()
        } else {
            SystemActions.toast(context, "没有存储权限，存不了相册")
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("这张照片") },
        text = {
            Column {
                TextButton(
                    onClick = {
                        if (GalleryHelper.needsPermission(context)) {
                            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            save()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) { Text("保存到相册", style = MaterialTheme.typography.titleMedium) }
                TextButton(
                    onClick = {
                        ShareHelper.shareImageToWeChat(context, file)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) { Text("分享到微信", style = MaterialTheme.typography.titleMedium) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 看图页底部的按钮（深色背景上用白字描边按钮） */
@Composable
fun RowScope.ViewerButton(text: String, onClick: () -> Unit, danger: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (danger) Color(0xFFFF8A80) else Color.White,
        ),
        border = BorderStroke(1.dp, if (danger) Color(0xFFFF8A80) else Color(0xAAFFFFFF)),
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp),
    ) { Text(text, maxLines = 1) }
}

/** 一张可缩放的图。不放大时不吃单指拖动，让外面的翻页能用。 */
@Composable
private fun ZoomableImage(
    photo: Photo,
    isCurrent: Boolean,
    onZoomChange: (Boolean) -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val photoStorage = LocalAppContainer.current.photoStorage
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var resetKey by remember { mutableIntStateOf(0) }

    fun clamp(value: Offset, s: Float): Offset {
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    fun update(newScale: Float, newOffset: Offset) {
        scale = newScale.coerceIn(1f, 5f)
        offset = if (scale <= 1f) Offset.Zero else clamp(newOffset, scale)
        onZoomChange(scale > 1f)
    }

    // 翻到别的页时，这一页还原
    LaunchedEffect(isCurrent) {
        if (!isCurrent && scale != 1f) {
            scale = 1f
            offset = Offset.Zero
            resetKey++
        }
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        update(scale * zoomChange, offset + panChange)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(resetKey) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            update(1f, Offset.Zero)
                        } else {
                            // 以点的位置为中心放大 2.5 倍
                            val target = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            update(target, (center - tap) * (target - 1f))
                        }
                    },
                )
            }
            .transformable(state = transformState, canPan = { scale > 1f }),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            // 按原尺寸解码（最大 2048 像素），放大看水印也清楚
            model = ImageRequest.Builder(context)
                .data(photoStorage.resolve(photo.filePath))
                .size(Size.ORIGINAL)
                .build(),
            contentDescription = "原图",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
