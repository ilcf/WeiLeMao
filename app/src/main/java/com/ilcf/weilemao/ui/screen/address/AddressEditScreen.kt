@file:OptIn(ExperimentalLayoutApi::class)

package com.ilcf.weilemao.ui.screen.address

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ilcf.weilemao.LocalAppContainer
import com.ilcf.weilemao.R
import com.ilcf.weilemao.data.entity.KeyStatus
import com.ilcf.weilemao.ui.components.BackTopBar
import com.ilcf.weilemao.ui.components.BottomActionBar
import com.ilcf.weilemao.ui.components.ChoiceChips
import com.ilcf.weilemao.ui.components.ConfirmDialog
import com.ilcf.weilemao.ui.components.DiscardChangesDialog
import com.ilcf.weilemao.ui.components.FieldLabel
import com.ilcf.weilemao.ui.components.FormTextField
import com.ilcf.weilemao.ui.components.MapChooserDialog
import com.ilcf.weilemao.ui.components.MessageDialog
import com.ilcf.weilemao.ui.components.SecretTextField
import com.ilcf.weilemao.ui.components.SectionTitle
import com.ilcf.weilemao.ui.components.rememberMapNavigationState
import com.ilcf.weilemao.ui.components.startNavigation
import com.ilcf.weilemao.util.SystemActions

private val labelSuggestions = listOf("自己家", "爸妈家", "朋友家")

/** 地址新建 / 编辑（也是地址详情：顶部有导航和复制） */
@Composable
fun AddressEditScreen(
    clientId: Long,
    addressId: Long,
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: AddressEditViewModel = viewModel {
        AddressEditViewModel(clientId, addressId, container.profileRepository, container.addressDao, container.locationHelper)
    }
    // 校准坐标前要定位权限；给不给都继续（不给的话会提示没取到位置）
    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { viewModel.calibrateWithCurrentLocation() }
    val context = LocalContext.current
    val mapState = rememberMapNavigationState()
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                title = if (viewModel.isNew) "新建地址" else "编辑地址",
                onBack = requestBack,
                actions = {
                    if (!viewModel.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "删除地址")
                        }
                    }
                },
            )
        },
        bottomBar = {
            BottomActionBar(
                text = "保存",
                enabled = viewModel.loaded && !viewModel.saving,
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
            // 填了地址就能直接导航/复制，不用先保存
            if (form.fullAddress.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { startNavigation(context, mapState, viewModel.currentAddress()) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_navigation), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("导航")
                    }
                    OutlinedButton(
                        onClick = { SystemActions.copyAddress(context, viewModel.currentAddress()) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_copy), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("复制地址")
                    }
                }
            }

            SectionTitle("地址")
            FormTextField(
                label = "标签",
                value = form.label,
                onValueChange = { v -> viewModel.update { copy(label = v) } },
                placeholder = "如：自己家",
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labelSuggestions.forEach { suggestion ->
                    SuggestionChip(
                        onClick = { viewModel.update { copy(label = suggestion) } },
                        label = { Text(suggestion) },
                    )
                }
            }
            FormTextField(
                label = "完整地址 *",
                value = form.fullAddress,
                onValueChange = { v -> viewModel.update { copy(fullAddress = v) } },
                placeholder = "如：上海市松江区某某路 100 弄",
                singleLine = false,
                minLines = 2,
                isError = viewModel.addressError,
                errorText = "请填写地址，导航要用",
            )
            FormTextField(
                label = "楼栋 / 门牌",
                value = form.unitDetail,
                onValueChange = { v -> viewModel.update { copy(unitDetail = v) } },
                placeholder = "如：12 号楼 1203",
            )
            // —— 坐标：在客户家门口点一下，以后导航直接到门口，不用靠地址文字搜索 ——
            val lat = form.latitude
            val lng = form.longitude
            FieldLabel(
                if (lat != null && lng != null) {
                    "已记录坐标 %.5f, %.5f（导航会优先用坐标）".format(Locale.US, lat, lng)
                } else {
                    "还没有坐标（导航时按地址文字搜索）"
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (container.locationHelper.hasPermission()) {
                            viewModel.calibrateWithCurrentLocation()
                        } else {
                            locationPermission.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                    },
                    enabled = !viewModel.locating,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text(if (viewModel.locating) "正在定位…" else "用当前位置校准坐标") }
                if (lat != null) {
                    OutlinedButton(
                        onClick = viewModel::clearCoordinates,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("清除") }
                }
            }

            SectionTitle("入户须知")
            FormTextField(
                label = "门禁、停车、电梯、楼层",
                value = form.entryNotes,
                onValueChange = { v -> viewModel.update { copy(entryNotes = v) } },
                singleLine = false,
            )

            SectionTitle("钥匙")
            ChoiceChips(
                options = KeyStatus.entries,
                selected = form.keyStatus,
                label = { it.label },
                onSelect = { status -> viewModel.update { copy(keyStatus = status) } },
            )
            FormTextField(
                label = "钥匙存放说明",
                value = form.keyStorageNote,
                onValueChange = { v -> viewModel.update { copy(keyStorageNote = v) } },
                placeholder = "如：放门口地垫下 / 物业代收",
            )
            SecretTextField(
                label = "门锁密码",
                value = form.doorCode,
                onValueChange = { v -> viewModel.update { copy(doorCode = v) } },
            )

            SectionTitle("家中须知")
            FormTextField(
                label = "猫粮猫砂放哪、哪些房间不能进、灯/空调/窗户",
                value = form.homeNotes,
                onValueChange = { v -> viewModel.update { copy(homeNotes = v) } },
                singleLine = false,
                minLines = 4,
            )
        }
    }

    MapChooserDialog(mapState)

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
            title = "删除这个地址？",
            text = "地址下还有猫或上门记录时不能删除。",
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
