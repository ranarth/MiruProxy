package com.ranarth.miruproxy.core

import java.net.Inet4Address
import java.net.NetworkInterface

enum class BindMode { LOCAL, LAN }

const val DEFAULT_PORT = 8787
private const val LOOPBACK = "127.0.0.1"

data class Endpoint(
    val bindHost: String,
    val displayUrl: String,
    val shareableWithOtherDevices: Boolean,
    /** true bila mode LAN tetapi IP Wi-Fi tidak terdeteksi. */
    val lanIpMissing: Boolean = false,
)

fun isValidPort(port: Int) = port in 1024..65535

fun resolveEndpoint(mode: BindMode, port: Int, lanIp: String? = null): Endpoint {
    require(isValidPort(port)) { "Port must be 1024-65535" }
    val lan = mode == BindMode.LAN
    val host = when {
        !lan -> LOOPBACK
        lanIp != null -> lanIp
        else -> "localhost"
    }
    return Endpoint(if (lan) "0.0.0.0" else LOOPBACK, "http://$host:$port/v1", lan, lan && lanIp == null)
}

/**
 * Hanya antarmuka Wi-Fi, hotspot, atau ethernet. Data seluler (rmnet) dan VPN (tun)
 * juga bisa beralamat privat, tetapi tidak bisa dijangkau perangkat di Wi-Fi yang sama.
 */
fun pickLanIp(candidates: List<Pair<String, String>>): String? {
    val order = listOf("wlan", "swlan", "ap", "eth", "rndis")
    return candidates
        .mapNotNull { (name, ip) -> order.indexOfFirst { name.startsWith(it) }.takeIf { it >= 0 }?.let { it to ip } }
        .minByOrNull { it.first }?.second
}

fun detectLanIp(): String? = runCatching {
    pickLanIp(NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { nic ->
        nic.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }.map { nic.name to it.hostAddress!! }
    })
}.getOrNull()
