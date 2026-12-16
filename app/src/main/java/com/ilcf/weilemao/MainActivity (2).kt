package com.ilcf.weilemao

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.ilcf.weilemao.ui.navigation.AppRoot
import com.ilcf.weilemao.ui.theme.WeiLeMaoTheme

/** 唯一的 Activity。所有页面都是 Compose，在 AppRoot 里用 Navigation 切换。 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 内容延伸到状态栏和导航栏下面，由 Scaffold 自动留出安全距离
        enableEdgeToEdge()

        val container = (application as WeiLeMaoApplication).container

        setContent {
            WeiLeMaoTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    AppRoot()
                }
            }
        }
    }
}
