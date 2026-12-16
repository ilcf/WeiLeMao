package com.ilcf.weilemao

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ilcf.weilemao.ui.navigation.AppRoot
import com.ilcf.weilemao.ui.theme.WeiLeMaoTheme

/** 唯一的 Activity。所有页面都是 Compose，在 AppRoot 里用 Navigation 切换。 */
class MainActivity : ComponentActivity() {

    /** 点上门提醒通知进来时，要打开的上门单 id；AppRoot 跳转后清掉 */
    private var openVisitId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 内容延伸到状态栏和导航栏下面，由 Scaffold 自动留出安全距离
        enableEdgeToEdge()

        val container = (application as WeiLeMaoApplication).container
        // savedInstanceState != null 是转屏等重建，通知已经处理过了，不再跳
        if (savedInstanceState == null) readIntent(intent)

        setContent {
            WeiLeMaoTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    AppRoot(
                        openVisitId = openVisitId,
                        onOpenVisitHandled = { openVisitId = null },
                    )
                }
            }
        }
    }

    /** App 已经开着时点通知（launchMode = singleTop），走这里而不是 onCreate */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_OPEN_VISIT_ID, -1L) ?: -1L
        if (id > 0) openVisitId = id
    }

    companion object {
        const val EXTRA_OPEN_VISIT_ID = "open_visit_id"
    }
}
