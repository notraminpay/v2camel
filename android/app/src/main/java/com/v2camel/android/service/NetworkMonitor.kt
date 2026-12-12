package com.v2camel.android.service

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import com.v2camel.android.AppConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Watches the physical upstream network (Wi-Fi <-> Cellular) on Android P+ and triggers
 * a debounced in-place core reload so connections never stall after a handover.
 */
class NetworkMonitor(
    private val connectivity: ConnectivityManager,
    private val scope: CoroutineScope,
    private val onUnderlyingNetworksChanged: (Array<Network>?, String) -> Unit,
    private val onHandover: () -> Unit,
) {
    private var upstream: Network? = null
    private var handoverJob: Job? = null
    private var registered = false

    private val request: NetworkRequest by lazy {
        NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
            .build()
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val previous = upstream
            upstream = network
            val label = describeNetwork(connectivity.getNetworkCapabilities(network))
            onUnderlyingNetworksChanged(arrayOf(network), label)
            if (previous != null && previous != network) {
                scheduleHandover(network)
            }
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            onUnderlyingNetworksChanged(arrayOf(network), describeNetwork(caps))
        }

        override fun onLost(network: Network) {
            if (upstream == network) {
                onUnderlyingNetworksChanged(null, "No Network")
            }
        }
    }

    fun register() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || registered) return
        runCatching {
            connectivity.requestNetwork(request, callback)
            registered = true
        }.onFailure {
            Log.e(AppConfig.TAG, "NetworkMonitor: failed to register", it)
        }
    }

    fun unregister() {
        handoverJob?.cancel()
        handoverJob = null
        upstream = null
        if (!registered) return
        registered = false
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    private fun scheduleHandover(network: Network) {
        Log.i(AppConfig.TAG, "NetworkMonitor: handover detected -> $network")
        handoverJob?.cancel()
        handoverJob = scope.launch(Dispatchers.IO) {
            try {
                delay(1000L)
                onHandover()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AppConfig.TAG, "NetworkMonitor: handover reload failed", e)
            }
        }
    }

    companion object {
        fun describeNetwork(caps: NetworkCapabilities?): String = when {
            caps == null -> "Unknown"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Network"
        }
    }
}
