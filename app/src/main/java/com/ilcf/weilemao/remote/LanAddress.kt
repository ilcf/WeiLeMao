package com.ilcf.weilemao.remote

import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 找手机在局域网（WiFi 或手机热点）里的 IP，比如 192.168.1.23。
 *
 * 手机有好几个"网卡"：wlan0 = WiFi，ap0 / swlan0 / wlan1 = 自己开的热点，rmnet / ccmni = 手机流量。
 * 只用 WiFi 和热点的；流量网卡的地址不用（外面的人连不进来，也不该让它对外）。
 */
object LanAddress {

    private val cellularPrefixes = listOf("rmnet", "ccmni", "pdp", "radio", "dummy", "tun", "ppp")

    fun find(): Inet4Address? = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .filter { nic -> cellularPrefixes.none { nic.name.startsWith(it) } }
            // WiFi 优先，其次热点
            .sortedBy { nic ->
                when {
                    nic.name.startsWith("wlan0") -> 0
                    nic.name.startsWith("wlan") -> 1
                    nic.name.startsWith("ap") || nic.name.startsWith("swlan") -> 2
                    else -> 3
                }
            }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
    } catch (e: Exception) {
        null
    }
}
