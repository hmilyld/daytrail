package com.hmilyld.daytrail.location

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** 默认网络的传输方式。 */
enum class NetworkTransport {
    WIFI,
    CELLULAR,
    OTHER,
    NONE,
}

/**
 * 一次网络快照。
 *
 * 同时带「默认网络是什么」与「是否连着 WiFi」两个事实，因为它们是两个问题：
 * - 默认网络决定 [NetworkProbe] 要不要把「切走了」当成可能出发；
 * - 连着 WiFi 才决定要不要停放。公司内网没有外网时，系统可能把默认网络切到
 *   蜂窝，只看 [transport] 会把「连着 WiFi」判成「没连」。
 */
data class NetworkSnapshot(
    val transport: NetworkTransport,
    val wifi: Boolean,
)

/**
 * 默认网络变化监听。
 *
 * 只监听连接状态，**不扫 WiFi**：`registerDefaultNetworkCallback` 是纯被动的，
 * 系统本来就在维护连接，我们只是收个回调，几乎不耗电。而 `startScan()` 既耗电
 * 又被 Android 10+ 限制，绝不能用。
 *
 * 用途有两个：离开一栋楼时 WiFi 会掉（「可能出发了」的免费线索），
 * 以及连着 WiFi 时整体停放采样。
 *
 * 一个 collector 同时服务两者：调用方用 `shareIn` 共享 [snapshots]，再各取所需。
 * 分别 collect 两次会注册两套 `NetworkCallback`，每次网络事件各唤醒一次应用。
 *
 * 「连着 WiFi」用**第二个、只匹配 WiFi 传输的 callback** 维护一个活动网络集合，
 * 而不是 `allNetworks`——后者在 API 31 已弃用，而且它只看默认网络的思路会漏掉
 * 「WiFi 已连、默认网络仍是蜂窝」的情况。
 */
class NetworkWatcher(
    context: Context,
) {
    private val manager: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)

    /** 已连接、带 WiFi 传输的网络。只在 [snapshots] 被收集期间有效。 */
    private val wifiNetworks = mutableSetOf<Network>()

    /** 默认网络的传输方式。 */
    fun current(): NetworkTransport {
        val cm = manager ?: return NetworkTransport.NONE
        val network = cm.activeNetwork ?: return NetworkTransport.NONE
        val capabilities = cm.getNetworkCapabilities(network) ?: return NetworkTransport.NONE
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                NetworkTransport.CELLULAR
            }
            else -> NetworkTransport.OTHER
        }
    }

    /** 网络变化快照。会先去重，相邻的两份完全相同的快照只发一次。 */
    fun snapshots(): Flow<NetworkSnapshot> =
        callbackFlow {
            val cm = manager
            if (cm == null) {
                close()
                return@callbackFlow
            }

            val defaultCallback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        trySend(snapshot())
                    }

                    override fun onLost(network: Network) {
                        trySend(snapshot())
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities,
                    ) {
                        trySend(snapshot())
                    }
                }

            val wifiCallback =
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        synchronized(wifiNetworks) { wifiNetworks += network }
                        trySend(snapshot())
                    }

                    override fun onLost(network: Network) {
                        synchronized(wifiNetworks) { wifiNetworks -= network }
                        trySend(snapshot())
                    }
                }

            val wifiRequest =
                NetworkRequest
                    .Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build()

            runCatching { cm.registerDefaultNetworkCallback(defaultCallback) }
                .onFailure {
                    close()
                    return@callbackFlow
                }
            // 注册失败也继续工作：只是永远不会判定为「连着 WiFi」，停放退化成关闭。
            runCatching { cm.registerNetworkCallback(wifiRequest, wifiCallback) }

            trySend(snapshot())
            awaitClose {
                runCatching { cm.unregisterNetworkCallback(defaultCallback) }
                runCatching { cm.unregisterNetworkCallback(wifiCallback) }
                synchronized(wifiNetworks) { wifiNetworks.clear() }
            }
        }.distinctUntilChanged()

    private fun snapshot(): NetworkSnapshot =
        NetworkSnapshot(
            transport = current(),
            wifi = synchronized(wifiNetworks) { wifiNetworks.isNotEmpty() },
        )
}
