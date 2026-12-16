package com.ilcf.weilemao.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 取一次当前位置。只用 Android 自带的 LocationManager，不依赖谷歌服务（很多国产手机没有）。
 *
 * 做法：GPS、网络定位（安卓 12+ 还有融合定位）同时开始，谁先拿到用谁；
 * 10 秒都拿不到，就用最近 10 分钟内系统缓存的位置；再没有就返回 null。
 * 调用方拿到 null 要能正常继续——定位只是锦上添花，不能卡住上门流程。
 */
class LocationHelper(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun currentLocation(timeoutMillis: Long = 10_000): Location? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        }.filter { provider -> runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false) }

        if (providers.isEmpty()) return lastKnown(manager)

        // 几个定位源同时开始，第一个返回的就用；其余的自动取消
        val fresh = withTimeoutOrNull(timeoutMillis) {
            channelFlow {
                providers.forEach { provider ->
                    launch { singleUpdate(manager, provider)?.let { send(it) } }
                }
            }.firstOrNull()
        }
        return fresh ?: lastKnown(manager)
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(manager: LocationManager): Location? {
        val maxAge = 10 * 60 * 1000L
        val now = System.currentTimeMillis()
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { now - it.time <= maxAge }
            .maxByOrNull { it.time }
    }

    /** 向某个定位源要一次位置。拿到了发出来；被取消时注销监听 */
    @SuppressLint("MissingPermission")
    private suspend fun singleUpdate(manager: LocationManager, provider: String): Location? =
        callbackFlow<Location?> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = CancellationSignal()
                manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { location ->
                    trySend(location)
                    close()
                }
                awaitClose { signal.cancel() }
            } else {
                // 安卓 10 及以下：老接口。注意这几个方法在老系统上是"必须实现"的，漏了会崩
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        trySend(location)
                        close()
                    }

                    @Deprecated("老系统需要")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                    override fun onProviderEnabled(provider: String) = Unit

                    override fun onProviderDisabled(provider: String) {
                        trySend(null)
                        close()
                    }
                }
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                awaitClose { manager.removeUpdates(listener) }
            }
        }.firstOrNull()
}
