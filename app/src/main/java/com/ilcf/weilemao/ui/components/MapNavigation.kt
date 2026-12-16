package com.ilcf.weilemao.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ilcf.weilemao.data.entity.Address
import com.ilcf.weilemao.util.MapApp
import com.ilcf.weilemao.util.MapNavigator
import com.ilcf.weilemao.util.SystemActions

/**
 * 一键导航的状态：正在给哪个地址选地图。
 * 用法：页面里 `val mapState = rememberMapNavigationState()`，
 * 点"导航"时调 `startNavigation(context, mapState, address)`，
 * 页面最后放一个 `MapChooserDialog(mapState)`。
 */
class MapNavigationState {
    var choosingFor by mutableStateOf<Address?>(null)
    var apps by mutableStateOf<List<MapApp>>(emptyList())
}

@Composable
fun rememberMapNavigationState(): MapNavigationState = remember { MapNavigationState() }

/**
 * 只装了一个地图 → 直接跳；装了多个 → 弹窗选；一个都没装 → 用系统 geo:；
 * 还不行 → 把地址复制到剪贴板。
 */
fun startNavigation(context: Context, state: MapNavigationState, address: Address) {
    val apps = MapNavigator.installedApps(context)
    when {
        apps.size == 1 -> {
            if (!MapNavigator.navigate(context, apps.first(), address)) fallback(context, address)
        }
        apps.size > 1 -> {
            state.apps = apps
            state.choosingFor = address
        }
        else -> fallback(context, address)
    }
}

private fun fallback(context: Context, address: Address) {
    if (!MapNavigator.openWithGeo(context, address)) {
        SystemActions.copyText(context, "地址", SystemActions.addressText(address))
        SystemActions.toast(context, "没找到地图 App，地址已复制")
    }
}

@Composable
fun MapChooserDialog(state: MapNavigationState) {
    val address = state.choosingFor ?: return
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { state.choosingFor = null },
        title = { Text("用哪个地图导航？") },
        text = {
            Column {
                state.apps.forEach { app ->
                    TextButton(
                        onClick = {
                            state.choosingFor = null
                            if (!MapNavigator.navigate(context, app, address)) fallback(context, address)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { state.choosingFor = null }) { Text("取消") }
        },
    )
}
