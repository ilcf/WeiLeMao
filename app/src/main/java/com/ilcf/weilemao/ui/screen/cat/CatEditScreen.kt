package com.ilcf.weilemao.ui.screen.cat

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.CatPhotoDraft
import com.ilcf.weilemao.data.entity.CatGender
import com.ilcf.weilemao.data.entity.PersonalityTag
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.DiscardChangesDialog
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.FormTextField
import com.ilcf.weilemao.ui.components.HintText
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.MultiChoiceChips
import com.ilcf.weilemao.ui.components.SectionTitle

/** 最多一次选几张 */
private const val MAX_PICK = 6

/** 猫咪新建 / 编辑 */
@Composable
fun CatEditScreen(
    clientId: Long,
    catId: Long,
    initialAddressId: Long,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: CatEditViewModel = viewModel {
        CatEditViewModel(
            clientId = clientId,
            catId = catId,
            initialAddressId = initialAddressId,
            repository = container.profileRepository,
            photoStorage = container.photoStorage,
            catDao = container.catDao,
            addressDao = container.addressDao,
        )
    }
    val addresses by viewModel.addresses.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var photoMenuFor by remember { mutableStateOf<CatPhotoDraft?>(null) }

    // 系统图片选择器：不需要任何存储权限，用户选哪张我们才能读哪张
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PICK),
    ) { uris -> viewModel.addPhotos(uris) }

    val requestBack: () -> Unit = {
        if (viewModel.hasChanges) {
            confirmDiscard = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = viewModel.hasChanges) { confirmDiscard = true }

    val form = viewModel.form

    Scaffold(
        topBar = {
            BackTopBar(
                title = if (viewModel.isNew) "新建猫咪" else form.name.ifBlank { "编辑猫咪" },
                onBack = requestBack,
                actions = {
                    if (!viewModel.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "删除猫咪")
                        }
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar(
                text = if (viewModel.importing) "照片处理中…" else "保存",
                enabled = viewModel.loaded && !viewModel.saving && !viewModel.importing,
                onClick = { viewModel.save(onSaved = onBack) },
            )
        },
    ) { padding ->
        if (!viewModel.loaded) return@Scaffold

        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // —— 照片 ——
            FieldLabel("照片（第一张是头像，点照片可以设为头像或删除）")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(viewModel.photos, key = { it.relativePath }) { photo ->
                    PhotoThumbnail(
                        photo = photo,
                        isAvatar = photo == viewModel.photos.firstOrNull(),
                        onClick = { photoMenuFor = photo },
                    )
                }
                item {
                    AddPhotoTile(
                        loading = viewModel.importing,
                        onClick = {
                            pickPhotos.launch(
                                PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )
                }
            }

            // —— 基本信息 ——
            SectionTitle("基本信息")
            FormTextField(
                label = "名字 *",
                value = form.name,
                onValueChange = { v -> viewModel.update { copy(name = v) } },
                isError = viewModel.nameError,
                errorText = "请填写猫的名字",
            )
            FieldLabel("住在哪个地址 *")
            if (addresses.isEmpty()) {
                HintText("这个客户还没有地址")
            } else {
                ChoiceChips(
                    options = addresses.map { it.id },
                    selected = form.addressId,
                    label = { id ->
                        addresses.firstOrNull { it.id == id }?.let { it.label.ifBlank { it.fullAddress } }.orEmpty()
                    },
                    onSelect = { id -> viewModel.update { copy(addressId = id) } },
                )
            }
            FormTextField(
                label = "花色与认猫特征",
                value = form.coatAndMarks,
                onValueChange = { v -> viewModel.update { copy(coatAndMarks = v) } },
                placeholder = "如：橘白，左耳缺一角，尾巴短",
                singleLine = false,
                minLines = 2,
            )
            FormTextField(
                label = "品种",
                value = form.breed,
                onValueChange = { v -> viewModel.update { copy(breed = v) } },
            )
            FieldLabel("性别")
            ChoiceChips(
                options = CatGender.entries,
                selected = form.gender,
                label = { it.label },
                onSelect = { g -> viewModel.update { copy(gender = g) } },
            )
            FormTextField(
                label = "年龄",
                value = form.ageText,
                onValueChange = { v -> viewModel.update { copy(ageText = v) } },
                placeholder = "如：约 3 岁",
            )
            FieldLabel("是否绝育")
            ChoiceChips(
                options = listOf(true, false, null),
                selected = form.isNeutered,
                label = { value ->
                    when (value) {
                        true -> "已绝育"
                        false -> "未绝育"
                        null -> "不清楚"
                    }
                },
                onSelect = { value -> viewModel.update { copy(isNeutered = value) } },
            )

            // —— 性格 ——
            SectionTitle("性格")
            MultiChoiceChips(
                options = PersonalityTag.entries,
                selected = form.personalityTags,
                label = { it.label },
                onToggle = viewModel::togglePersonality,
            )
            FormTextField(
                label = "补充说明",
                value = form.personalityNote,
                onValueChange = { v -> viewModel.update { copy(personalityNote = v) } },
                placeholder = "如：喜欢躲床底，开门要小心它往外冲",
                singleLine = false,
                minLines = 2,
            )

            // —— 喂食 ——
            SectionTitle("喂食说明")
            FormTextField(
                label = "粮的种类",
                value = form.foodType,
                onValueChange = { v -> viewModel.update { copy(foodType = v) } },
            )
            FormTextField(
                label = "每次份量",
                value = form.foodAmount,
                onValueChange = { v -> viewModel.update { copy(foodAmount = v) } },
                placeholder = "如：半碗 / 30 克",
            )
            FormTextField(
                label = "每天几次",
                value = form.mealsPerDay,
                onValueChange = { v -> viewModel.update { copy(mealsPerDay = v) } },
            )
            FormTextField(
                label = "罐头 / 冻干怎么给",
                value = form.wetFoodNote,
                onValueChange = { v -> viewModel.update { copy(wetFoodNote = v) } },
                singleLine = false,
                minLines = 2,
            )

            // —— 喂药 ——
            SectionTitle("喂药说明（没有就不填）")
            FormTextField(
                label = "药名",
                value = form.medicineName,
                onValueChange = { v -> viewModel.update { copy(medicineName = v) } },
            )
            FormTextField(
                label = "剂量",
                value = form.medicineDose,
                onValueChange = { v -> viewModel.update { copy(medicineDose = v) } },
            )
            FormTextField(
                label = "喂法",
                value = form.medicineMethod,
                onValueChange = { v -> viewModel.update { copy(medicineMethod = v) } },
                placeholder = "如：拌在罐头里",
            )
            FormTextField(
                label = "时间",
                value = form.medicineTime,
                onValueChange = { v -> viewModel.update { copy(medicineTime = v) } },
                placeholder = "如：每天早上一次",
            )

            // —— 医院 ——
            SectionTitle("常去宠物医院")
            FormTextField(
                label = "医院名称",
                value = form.vetName,
                onValueChange = { v -> viewModel.update { copy(vetName = v) } },
            )
            FormTextField(
                label = "医院电话",
                value = form.vetPhone,
                onValueChange = { v -> viewModel.update { copy(vetPhone = v) } },
                keyboardType = KeyboardType.Phone,
            )

            SectionTitle("其他")
            FormTextField(
                label = "备注",
                value = form.note,
                onValueChange = { v -> viewModel.update { copy(note = v) } },
                singleLine = false,
            )
            if (!viewModel.isNew) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("在册", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "关掉后，新建上门单不会再自动带出这只猫",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = form.isActive,
                        onCheckedChange = { checked -> viewModel.update { copy(isActive = checked) } },
                    )
                }
            }
        }
    }

    // 点了某张照片：设为头像 / 删除
    photoMenuFor?.let { photo ->
        val isAvatar = photo == viewModel.photos.firstOrNull()
        AlertDialog(
            onDismissRequest = { photoMenuFor = null },
            title = { Text("这张照片") },
            text = {
                Column {
                    if (!isAvatar) {
                        TextButton(
                            onClick = {
                                viewModel.makeAvatar(photo)
                                photoMenuFor = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                        ) { Text("设为头像") }
                    }
                    TextButton(
                        onClick = {
                            viewModel.removePhoto(photo)
                            photoMenuFor = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) { Text("删除", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { photoMenuFor = null }) { Text("取消") } },
        )
    }

    if (confirmDiscard) {
        DiscardChangesDialog(
            onDiscard = {
                confirmDiscard = false
                onBack()
            },
            onDismiss = { confirmDiscard = false },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除「${form.name}」？",
            text = "猫咪资料和照片都会删除，不能恢复。\n已经有上门记录的猫不能删除，只能关掉「在册」。",
            confirmText = "删除",
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onDeleted = onBack)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    viewModel.message?.let { MessageDialog(message = it, onDismiss = viewModel::dismissMessage) }
}

@Composable
private fun PhotoThumbnail(photo: CatPhotoDraft, isAvatar: Boolean, onClick: () -> Unit) {
    val photoStorage = LocalAppContainer.current.photoStorage
    val shape = RoundedCornerShape(12.dp)
    Box {
        AsyncImage(
            model = photoStorage.resolve(photo.relativePath),
            contentDescription = if (isAvatar) "头像" else "照片",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(96.dp)
                .clip(shape)
                .then(
                    if (isAvatar) {
                        Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shape)
                    } else {
                        Modifier
                    },
                )
                .clickable(onClick = onClick),
        )
        if (isAvatar) {
            Text(
                text = "头像",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun AddPhotoTile(loading: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        modifier = Modifier
            .size(96.dp)
            .clickable(enabled = !loading, onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Text("添加照片", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
