package ru.afe.lifequest

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.net.Inet4Address
import java.util.concurrent.Executor

internal const val ROOM_PORT = 42719
private const val ROOM_TYPE = "_lifequest._tcp."
private val roomName = Regex("LQ-([0-9A-F]{8})")

// Only announce the room identifier. Profile details stay out of multicast DNS.
@Composable
internal fun rememberRooms(advertiseId: String?, scanning: Boolean): Map<String, String> {
    if (!scanning && advertiseId == null) return emptyMap()
    val app = LocalContext.current.applicationContext
    val nsd = remember(app) { runCatching { app.getSystemService(NsdManager::class.java) }.getOrNull() }
        ?: return emptyMap()
    if (advertiseId != null && roomName.matches("LQ-$advertiseId")) {
        DisposableEffect(nsd, advertiseId) {
            val host = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) = Unit
                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = Unit
                override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
            }
            runCatching {
                val room = NsdServiceInfo().apply {
                    serviceName = "LQ-$advertiseId"
                    serviceType = ROOM_TYPE
                    port = ROOM_PORT
                }
                nsd.registerService(room, NsdManager.PROTOCOL_DNS_SD, host)
            }
            onDispose { runCatching { nsd.unregisterService(host) } }
        }
    }
    if (!scanning) return emptyMap()
    val rooms = remember(nsd, advertiseId) { mutableStateMapOf<String, String>() }
    DisposableEffect(rooms, nsd, advertiseId) {
        val scan = RoomScan(nsd, app.mainExecutor, advertiseId, rooms)
        runCatching { nsd.discoverServices(ROOM_TYPE, NsdManager.PROTOCOL_DNS_SD, scan) }
        onDispose { scan.close() }
    }
    return rooms.toMap()
}

private class RoomScan(
    private val nsd: NsdManager,
    private val main: Executor,
    private val ownId: String?,
    private val rooms: MutableMap<String, String>
) : NsdManager.DiscoveryListener {
    // Every write runs on the main thread. Identity checks reject late replies after a
    // host disappears and starts a different session with the same identifier.
    private val found = mutableMapOf<String, NsdServiceInfo>()
    private val unsubscribe = mutableMapOf<String, () -> Unit>()
    private val queue = linkedMapOf<String, NsdServiceInfo>()
    private var resolving = false
    private var closed = false

    private fun id(info: NsdServiceInfo): String? =
        roomName.matchEntire(info.serviceName.orEmpty())?.groupValues?.get(1)

    override fun onServiceFound(info: NsdServiceInfo) {
        main.execute {
            val key = id(info) ?: return@execute
            if (closed || key == ownId || key in found || found.size >= 32) return@execute
            found[key] = info
            if (Build.VERSION.SDK_INT >= 34) subscribe(key, info)
            else {
                queue[key] = info
                next()
            }
        }
    }

    override fun onServiceLost(info: NsdServiceInfo) {
        main.execute {
            val key = id(info) ?: return@execute
            found.remove(key)
            rooms.remove(key)
            queue.remove(key)
            unsubscribe.remove(key)?.invoke()
        }
    }

    @Suppress("DEPRECATION")
    private fun update(key: String, original: NsdServiceInfo, resolved: NsdServiceInfo?) {
        if (closed || found[key] !== original) return
        val ip = resolved?.takeIf { it.port == ROOM_PORT && id(it) == key }?.let {
            if (Build.VERSION.SDK_INT >= 34) it.hostAddresses else listOfNotNull(it.host)
        }?.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        if (ip == null) rooms.remove(key) else rooms[key] = ip
    }

    @RequiresApi(34)
    private fun subscribe(key: String, original: NsdServiceInfo) {
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceUpdated(info: NsdServiceInfo) = update(key, original, info)
            override fun onServiceLost() = update(key, original, null)
            override fun onServiceInfoCallbackUnregistered() = Unit
            override fun onServiceInfoCallbackRegistrationFailed(code: Int) {
                if (found[key] === original) {
                    unsubscribe.remove(key)
                    found.remove(key)
                }
            }
        }
        runCatching {
            nsd.registerServiceInfoCallback(original, main, callback)
            unsubscribe[key] = { runCatching { nsd.unregisterServiceInfoCallback(callback) } }
        }.onFailure { found.remove(key) }
    }

    // Android 10–13 permit one outstanding resolution and have no cancellation API.
    @Suppress("DEPRECATION")
    private fun next() {
        if (closed || resolving) return
        val (key, original) = queue.entries.firstOrNull() ?: return
        queue.remove(key)
        resolving = true
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, code: Int) = finish(null)
            override fun onServiceResolved(info: NsdServiceInfo) = finish(info)
            private fun finish(info: NsdServiceInfo?) {
                main.execute {
                    resolving = false
                    update(key, original, info)
                    next()
                }
            }
        }
        runCatching { nsd.resolveService(original, listener) }.onFailure {
            resolving = false
            next()
        }
    }

    override fun onDiscoveryStarted(type: String) = Unit
    override fun onDiscoveryStopped(type: String) = Unit
    override fun onStartDiscoveryFailed(type: String, code: Int) = Unit
    override fun onStopDiscoveryFailed(type: String, code: Int) = Unit

    fun close() {
        closed = true
        runCatching { nsd.stopServiceDiscovery(this) }
        unsubscribe.values.forEach { it() }
        unsubscribe.clear()
        found.clear()
        queue.clear()
        rooms.clear()
    }
}
