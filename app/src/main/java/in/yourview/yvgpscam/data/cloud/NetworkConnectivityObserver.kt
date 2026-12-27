package `in`.yourview.yvgpscam.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    OTHER,
    OFFLINE
}

class NetworkConnectivityObserver(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(false)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _activeTransport = MutableStateFlow(NetworkTransport.OFFLINE)
    val activeTransport: StateFlow<NetworkTransport> = _activeTransport.asStateFlow()

    private val _isMetered = MutableStateFlow(false)
    val isMetered: StateFlow<Boolean> = _isMetered.asStateFlow()

    /**
     * Increments whenever connectivity transitions from offline -> online
     * or switches transport (e.g., Cellular -> Wi-Fi), letting ads, map tiles,
     * and cloud sync retry immediately without waiting for timers.
     */
    private val _connectionGeneration = MutableStateFlow(0)
    val connectionGeneration: StateFlow<Int> = _connectionGeneration.asStateFlow()

    private val registered = AtomicBoolean(false)

    @Volatile
    private var lastNetworkHandle: Long = 0L

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshState(triggerHandle = network.networkHandle)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            refreshState(triggerHandle = network.networkHandle, knownCaps = networkCapabilities)
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            refreshState(triggerHandle = network.networkHandle)
        }

        override fun onLost(network: Network) {
            refreshState()
        }

        override fun onUnavailable() {
            // Re-evaluate all available networks rather than blindly marking offline
            refreshState()
        }
    }

    init {
        refreshState(bumpGenerationOnInitial = false)
    }

    fun startObserving() {
        val cm = connectivityManager ?: return
        if (!registered.compareAndSet(false, true)) {
            refreshState()
            return
        }
        val success = runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
        }.isSuccess
        if (!success) {
            registered.set(false)
        }
        refreshState()
    }

    fun stopObserving() {
        if (!registered.compareAndSet(true, false)) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.unregisterNetworkCallback(callback)
        }
    }

    fun refreshNow(): Boolean {
        refreshState()
        return _isOnline.value
    }

    private data class Snapshot(
        val online: Boolean,
        val transport: NetworkTransport,
        val metered: Boolean,
        val networkHandle: Long
    )

    private fun refreshState(
        triggerHandle: Long = 0L,
        knownCaps: NetworkCapabilities? = null,
        bumpGenerationOnInitial: Boolean = true
    ) {
        val snapshot = readSnapshot(triggerHandle, knownCaps)
        val wasOnline = _isOnline.value
        val prevTransport = _activeTransport.value
        val prevHandle = lastNetworkHandle

        _isOnline.value = snapshot.online
        _activeTransport.value = snapshot.transport
        _isMetered.value = snapshot.metered
        lastNetworkHandle = snapshot.networkHandle

        val cameOnline = !wasOnline && snapshot.online
        val switchedNetwork = wasOnline && snapshot.online && (
            prevTransport != snapshot.transport ||
                (prevHandle != 0L && snapshot.networkHandle != 0L && prevHandle != snapshot.networkHandle)
            )
        if (bumpGenerationOnInitial && (cameOnline || switchedNetwork)) {
            _connectionGeneration.value += 1
        }
    }

    private fun readSnapshot(
        triggerHandle: Long,
        knownCaps: NetworkCapabilities?
    ): Snapshot {
        val cm = connectivityManager ?: return Snapshot(false, NetworkTransport.OFFLINE, false, 0L)
        return runCatching {
            // 1. Check active default network first
            val active = cm.activeNetwork
            val activeCaps = if (active != null) cm.getNetworkCapabilities(active) else null
            if (active != null && activeCaps != null && isUsableInternet(activeCaps)) {
                return@runCatching Snapshot(
                    online = true,
                    transport = resolveTransport(activeCaps),
                    metered = !activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                    networkHandle = active.networkHandle
                )
            }

            // 2. Check the network from the callback if it's validated (covers fast Wi-Fi<->Cellular handovers)
            if (knownCaps != null && isUsableInternet(knownCaps)) {
                return@runCatching Snapshot(
                    online = true,
                    transport = resolveTransport(knownCaps),
                    metered = !knownCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                    networkHandle = triggerHandle
                )
            }

            // 3. Scan all available networks for any validated internet-capable link
            @Suppress("DEPRECATION")
            val allNetworks = cm.allNetworks
            var bestFallback: Snapshot? = null
            for (net in allNetworks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (isUsableInternet(caps)) {
                    val candidate = Snapshot(
                        online = true,
                        transport = resolveTransport(caps),
                        metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                        networkHandle = net.networkHandle
                    )
                    // Prefer unmetered Wi-Fi/Ethernet when multiple networks are validated
                    if (!candidate.metered) return@runCatching candidate
                    if (bestFallback == null) bestFallback = candidate
                }
            }
            if (bestFallback != null) return@runCatching bestFallback

            Snapshot(false, NetworkTransport.OFFLINE, false, 0L)
        }.getOrDefault(Snapshot(false, NetworkTransport.OFFLINE, false, 0L))
    }

    companion object {
        internal fun isUsableInternet(caps: NetworkCapabilities): Boolean {
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val notCaptive = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
            return hasInternet && isValidated && notCaptive
        }

        private fun resolveTransport(caps: NetworkCapabilities): NetworkTransport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
            else -> NetworkTransport.OTHER
        }

        fun isNetworkConnected(context: Context): Boolean {
            val cm = context.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            return runCatching {
                val active = cm.activeNetwork
                if (active != null) {
                    val caps = cm.getNetworkCapabilities(active)
                    if (caps != null && isUsableInternet(caps)) return@runCatching true
                }
                @Suppress("DEPRECATION")
                cm.allNetworks.any { net ->
                    val caps = cm.getNetworkCapabilities(net) ?: return@any false
                    isUsableInternet(caps)
                }
            }.getOrDefault(false)
        }
    }
}
