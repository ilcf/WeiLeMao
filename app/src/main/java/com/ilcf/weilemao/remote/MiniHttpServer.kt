package com.ilcf.weilemao.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** 电脑浏览器发来的一次请求 */
class HttpRequest(
    val method: String,
    /** 路径，不含 ? 后面的部分，比如 /api/clients/3 */
    val path: String,
    val query: Map<String, String>,
    /** 头部，名字统一小写 */
    val headers: Map<String, String>,
    val body: ByteArray,
    /** 对方的 IP（显示在手机上"谁连上来了"） */
    val remoteAddress: String,
) {
    fun header(name: String): String? = headers[name.lowercase(Locale.US)]
    fun bodyText(): String = String(body, Charsets.UTF_8)
}

/** 回给浏览器的结果 */
class HttpResponse(
    val status: Int,
    val contentType: String,
    val body: ByteArray,
) {
    companion object {
        fun json(text: String, status: Int = 200) =
            HttpResponse(status, "application/json; charset=utf-8", text.toByteArray(Charsets.UTF_8))

        fun text(text: String, status: Int) =
            HttpResponse(status, "text/plain; charset=utf-8", text.toByteArray(Charsets.UTF_8))
    }
}

/**
 * 一个很小的网页服务器（HTTP/1.1，只支持这个 App 自己的网页要用到的那一点点）。
 *
 * 为什么不用现成的库：这里只需要"收请求、回数据"，自己写两百行，不引入任何依赖，
 * 编译出错、打包冲突的可能都最小。
 *
 * 工作方式：一个线程专门等连接（accept），每来一个连接交给线程池里的线程处理：
 * 读请求行 → 读头部 → 按 Content-Length 读正文 → 调 [handler] → 写回结果 → 关连接。
 * 每次都关连接（Connection: close），不做长连接，简单可靠。
 */
class MiniHttpServer(
    private val handler: suspend (HttpRequest) -> HttpResponse,
    private val onError: (Throwable) -> Unit = {},
) {
    @Volatile
    private var serverSocket: ServerSocket? = null
    private var pool: ExecutorService? = null

    val isRunning: Boolean get() = serverSocket?.isClosed == false

    /**
     * 在 [bindAddress] 上开始服务。端口从 [ports] 里挑第一个能用的。
     * 返回实际用的端口；一个都用不了就抛异常。
     */
    fun start(bindAddress: InetAddress, ports: IntRange): Int {
        stop()
        var lastError: Exception? = null
        for (port in ports) {
            try {
                val socket = ServerSocket(port, 16, bindAddress)
                serverSocket = socket
                val workers = Executors.newFixedThreadPool(WORKERS)
                pool = workers
                Thread({ acceptLoop(socket, workers) }, "weilemao-http-accept").apply { isDaemon = true }.start()
                return port
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("没有可用的端口")
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        pool?.shutdownNow()
        pool = null
    }

    private fun acceptLoop(socket: ServerSocket, workers: ExecutorService) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (e: SocketException) {
                break // stop() 关掉了 ServerSocket
            } catch (e: Exception) {
                onError(e)
                continue
            }
            try {
                workers.execute { serve(client) }
            } catch (e: Exception) {
                runCatching { client.close() }
            }
        }
    }

    private fun serve(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = READ_TIMEOUT_MS
                val input = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()
                val request = readRequest(input, s.inetAddress?.hostAddress.orEmpty())
                if (request == null) {
                    write(output, HttpResponse.text("请求格式不对", 400))
                    return
                }
                val response = try {
                    runBlocking(Dispatchers.IO) { handler(request) }
                } catch (e: Exception) {
                    onError(e)
                    HttpResponse.text("手机这边出错了：${e.javaClass.simpleName}", 500)
                }
                write(output, response)
            } catch (e: Exception) {
                // 浏览器中途断开之类，不用管
            }
        }
    }

    private fun readRequest(input: InputStream, remote: String): HttpRequest? {
        val requestLine = readLine(input) ?: return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase(Locale.US)
        val target = parts[1]

        val headers = HashMap<String, String>()
        var headerBytes = 0
        while (true) {
            val line = readLine(input) ?: return null
            if (line.isEmpty()) break
            headerBytes += line.length
            if (headerBytes > MAX_HEADER_BYTES) return null
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase(Locale.US)] = line.substring(colon + 1).trim()
            }
        }

        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length < 0 || length > MAX_BODY_BYTES) return null
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) return null
            read += n
        }

        val questionMark = target.indexOf('?')
        val rawPath = if (questionMark >= 0) target.substring(0, questionMark) else target
        val query = if (questionMark >= 0) parseQuery(target.substring(questionMark + 1)) else emptyMap()
        val path = URLDecoder.decode(rawPath, "UTF-8")
        return HttpRequest(method, path, query, headers, body, remote)
    }

    /** 读一行（以 \r\n 结尾），头部按 ISO-8859-1 读（HTTP 规定），太长就放弃 */
    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
            if (buffer.size() > MAX_LINE_BYTES) return null
        }
        return buffer.toString("ISO-8859-1")
    }

    private fun parseQuery(text: String): Map<String, String> =
        text.split("&").filter { it.isNotEmpty() }.associate { pair ->
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val value = if (eq >= 0) pair.substring(eq + 1) else ""
            URLDecoder.decode(key, "UTF-8") to URLDecoder.decode(value, "UTF-8")
        }

    private fun write(output: OutputStream, response: HttpResponse) {
        val head = buildString {
            append("HTTP/1.1 ").append(response.status).append(' ').append(reason(response.status)).append("\r\n")
            append("Content-Type: ").append(response.contentType).append("\r\n")
            append("Content-Length: ").append(response.body.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        output.write(head.toByteArray(Charsets.ISO_8859_1))
        output.write(response.body)
        output.flush()
    }

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        409 -> "Conflict"
        413 -> "Payload Too Large"
        else -> if (status >= 500) "Internal Server Error" else "OK"
    }

    private companion object {
        const val WORKERS = 4
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_LINE_BYTES = 8 * 1024
        const val MAX_HEADER_BYTES = 32 * 1024
        /** 上传猫咪照片：一张手机原图一般 3～10MB，留足余量 */
        const val MAX_BODY_BYTES = 30 * 1024 * 1024
    }
}
