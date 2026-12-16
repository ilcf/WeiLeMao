@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.camera

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.ui.components.MessageDialog
import java.util.concurrent.Executors

/**
 * 水印相机（基于 CameraX）。
 * 取景画面上方：关闭、标题、闪光灯；下方：选这张拍的是哪只猫、大快门、刚拍的缩略图。
 * 照片拍完马上加水印存好；从检查项进来的拍一张就自动返回。
 */
@Composable
fun WatermarkCameraScreen(
    visitId: Long,
    checklistItemId: Long,
    initialCatId: Long,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val viewModel: CameraViewModel = viewModel {
        CameraViewModel(
            visitId = visitId,
            checklistItemId = checklistItemId,
            initialCatId = initialCatId,
            visitDao = container.visitDao,
            clientDao = container.clientDao,
            addressDao = container.addressDao,
            catDao = container.catDao,
            statusDao = container.catVisitStatusDao,
            checklistDao = container.checklistDao,
            runRepository = container.visitRunRepository,
            photoStorage = container.photoStorage,
            locationHelper = container.locationHelper,
        )
    }

    // —— 权限：相机必须有；定位可选（只影响水印里有没有 GPS） ——
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        if (result[Manifest.permission.CAMERA] == true) cameraGranted = true
        if (container.locationHelper.hasPermission()) viewModel.refreshLocation()
    }
    val permissions = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    LaunchedEffect(Unit) {
        if (!cameraGranted || !container.locationHelper.hasPermission()) permissionLauncher.launch(permissions)
    }

    if (!cameraGranted) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("需要相机权限才能拍照", style = MaterialTheme.typography.titleMedium)
                Text(
                    "如果之前点了拒绝，要去 手机设置 → 应用 → 喂了猫 → 权限 里打开相机",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                Button(onClick = { permissionLauncher.launch(permissions) }, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text("授权相机")
                }
                TextButton(onClick = onBack) { Text("返回") }
            }
        }
        return
    }

    // —— 相机 ——
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            // 拍照分辨率要 2048×1536 左右就够了（反正要压到长边 2048），省内存、拍得快
            imageCaptureResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(Size(2048, 1536), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                )
                .build()
            imageCaptureFlashMode = ImageCapture.FLASH_MODE_AUTO
        }
    }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    // 处理照片放在后台线程，不卡界面
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    val flashLabel = when (flashMode) {
        ImageCapture.FLASH_MODE_ON -> "闪光：开"
        ImageCapture.FLASH_MODE_OFF -> "闪光：关"
        else -> "闪光：自动"
    }

    fun capture() {
        if (viewModel.capturing) return
        viewModel.startCapture()
        controller.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees
                    val bitmap = try {
                        image.toBitmap()
                    } finally {
                        image.close()
                    }
                    viewModel.onCaptured(bitmap, rotation, onSingleShotDone = onBack)
                }

                override fun onError(exception: ImageCaptureException) {
                    viewModel.onCaptureError()
                }
            },
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    this.controller = controller
                    // FIT_CENTER：取景框里看到的就是拍出来的范围
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // —— 顶部：关闭 / 标题 / 闪光灯 ——
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = "关闭", tint = Color.White)
            }
            Text(
                text = viewModel.itemText ?: "拍照",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                flashMode = when (flashMode) {
                    ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                    ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                    else -> ImageCapture.FLASH_MODE_AUTO
                }
                controller.imageCaptureFlashMode = flashMode
            }) {
                Text(flashLabel, color = Color.White)
            }
        }

        // —— 底部：选猫 / 快门 / 缩略图 ——
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(16.dp),
        ) {
            if (viewModel.cats.isNotEmpty()) {
                Text("这张拍的是：", color = Color.White, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        labelColor = Color.White,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    )
                    FilterChip(
                        selected = viewModel.selectedCatId == null,
                        onClick = { viewModel.selectCat(null) },
                        label = { Text("不标记") },
                        colors = chipColors,
                    )
                    viewModel.cats.forEach { cat ->
                        FilterChip(
                            selected = viewModel.selectedCatId == cat.id,
                            onClick = { viewModel.selectCat(cat.id) },
                            label = { Text(cat.name) },
                            colors = chipColors,
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                // 左：刚拍的那张
                Box(Modifier.weight(1f)) {
                    viewModel.lastPhotoPath?.let { path ->
                        AsyncImage(
                            model = container.photoStorage.resolve(path),
                            contentDescription = "刚拍的照片",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(8.dp)),
                        )
                    }
                }
                // 中：快门
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (viewModel.capturing) Color.Gray else Color.White)
                        .clickable(enabled = !viewModel.capturing) { capture() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (viewModel.capturing) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.White)
                    }
                }
                // 右：张数 / 完成
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (viewModel.shotCount > 0) {
                        TextButton(onClick = onBack) {
                            Text("完成（${viewModel.shotCount}）", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        Spacer(Modifier.size(56.dp))
                    }
                }
            }
        }
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}
