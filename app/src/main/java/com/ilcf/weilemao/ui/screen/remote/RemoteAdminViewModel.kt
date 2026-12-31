package com.ilcf.weilemao.ui.screen.remote

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ilcf.weilemao.remote.LanAddress
import com.ilcf.weilemao.remote.MiniHttpServer
import com.ilcf.weilemao.remote.RemoteApi
import com.ilcf.weilemao.util.CrashLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 电脑管理页：开 / 关手机上的小网页服务器。
 *
 * 规矩：
 * - 只在这个页面开着时运行；离开页面就关（页面里 DisposableEffect 调 [stop]）
 * - 10 分钟没人访问自动关
 * - 显示最近是哪台电脑、几点访问的
 */
class RemoteAdminViewModel(
    private val api: RemoteApi,
    private val crashLogger: CrashLogger,
) : ViewModel() {

    var running by mutableStateOf(false)
        private set
    /** 电脑浏览器要打开的地址，比如 http://192.168.1.23:8080 */
    var url by mutableStateOf<String?>(null)
        private set
    /** 出错 / 自动关闭的原因 */
    var notice by mutableStateOf<String?>(null)
        private set
    /** 最近一次访问：「192.168.1.5 · 10:31:02」 */
    var lastAccess by mutableStateOf<String?>(null)
        private set

    private var server: MiniHttpServer? = null
    @Volatile
    private var expectedHost = ""
    @Volatile
    private var lastActivityAt = 0L
    private var idleJob: Job? = null
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun start() {
        if (running) return
        notice = null
        lastAccess = null
        val address = LanAddress.find()
        if (address == null) {
            notice = "手机没连 WiFi（或没开热点）。电脑和手机要连同一个 WiFi 才能用。"
            return
        }
        val newServer = MiniHttpServer(
            handler = { request ->
                lastActivityAt = System.currentTimeMillis()
                lastAccess = "${request.remoteAddress} · ${clock.format(Date(lastActivityAt))}"
                api.handle(request, expectedHost)
            },
            onError = { crashLogger.log("电脑管理服务出错", it) },
        )
        try {
            val port = newServer.start(address, PORTS)
            val ip = address.hostAddress.orEmpty()
            expectedHost = "$ip:$port"
            url = "http://$ip:$port"
            server = newServer
            running = true
            lastActivityAt = System.currentTimeMillis()
            watchIdle()
        } catch (e: Exception) {
            newServer.stop()
            notice = "开启失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun stop(reason: String? = null) {
        idleJob?.cancel()
        idleJob = null
        server?.stop()
        server = null
        running = false
        url = null
        if (reason != null) notice = reason
    }

    /** 每 30 秒看一眼：10 分钟没人访问就自动关 */
    private fun watchIdle() {
        idleJob?.cancel()
        idleJob = viewModelScope.launch {
            while (isActive) {
                delay(30_000)
                if (running && System.currentTimeMillis() - lastActivityAt > IDLE_LIMIT_MS) {
                    stop("10 分钟没操作，已自动关闭。要用再点「开启」。")
                }
            }
        }
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    private companion object {
        /** 先试 8080，被占用就往后找 */
        val PORTS = 8080..8090
        const val IDLE_LIMIT_MS = 10 * 60 * 1000L
    }
}
