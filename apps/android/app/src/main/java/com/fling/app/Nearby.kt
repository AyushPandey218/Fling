package com.fling.app

import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.util.UUID
import kotlinx.coroutines.*

private const val SERVICE = "_fling._udp."

// Legacy Android NSD permits a single outstanding resolve. Serialize callbacks on Main.
@Suppress("DEPRECATION")
private class Browser(
    private val nsd: NsdManager,
    private val nets: List<Subnet>,
    private val scope: CoroutineScope
) : NsdManager.DiscoveryListener, NsdManager.RegistrationListener {
    private val pending = linkedMapOf<String, NsdServiceInfo>()
    private val present = mutableSetOf<String>()
    private var resolving = false
    private var closed = false
    private val name = "Fling-Android-" + UUID.randomUUID().toString().take(8)
    val peers = mutableStateMapOf<String, String>()
    var warning by mutableStateOf(false)
        private set

    private fun update(action: () -> Unit) {
        scope.launch(Dispatchers.Main) { if (!closed) action() }
    }

    fun start(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = name
            serviceType = SERVICE
            this.port = port
            setAttribute("v", "1")
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, this) }
            .onFailure { warning = true }
        runCatching { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, this) }
            .onFailure { warning = true }
    }

    fun close() {
        closed = true
        runCatching { nsd.stopServiceDiscovery(this) }
        runCatching { nsd.unregisterService(this) }
    }

    override fun onServiceFound(info: NsdServiceInfo) = update {
        val key = info.serviceName
        if (key != name && present.size < 32 && present.add(key)) {
            pending[key] = info
            resolveNext()
        }
    }

    override fun onServiceLost(info: NsdServiceInfo) = update {
        present.remove(info.serviceName)
        pending.remove(info.serviceName)
        peers.remove(info.serviceName)
    }

    private fun resolveNext() {
        if (resolving || pending.isEmpty()) return
        val key = pending.keys.first()
        val info = pending.remove(key) ?: return
        resolving = true
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(service: NsdServiceInfo, code: Int) = update {
                present.remove(key)
                resolving = false
                resolveNext()
            }
            override fun onServiceResolved(service: NsdServiceInfo) = update {
                resolving = false
                if (key in present && service.attributes["v"]?.decodeToString() == "1") {
                    val addresses = if (Build.VERSION.SDK_INT >= 34) service.hostAddresses
                        else listOfNotNull(service.host)
                    val ip = addresses.firstOrNull { route(it, service.port, nets) != null }
                    if (ip != null) peers[key] = "${ip.hostAddress}:${service.port}"
                }
                resolveNext()
            }
        }
        try {
            nsd.resolveService(info, listener)
        } catch (_: RuntimeException) {
            warning = true
            resolving = false
            present.remove(key)
            resolveNext()
        }
    }

    override fun onStartDiscoveryFailed(type: String, code: Int) = update { warning = true }
    override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = update { warning = true }
    override fun onDiscoveryStarted(type: String) = Unit
    override fun onDiscoveryStopped(type: String) = Unit
    override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
    override fun onServiceRegistered(info: NsdServiceInfo) = Unit
    override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
    override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
}

@Composable
internal fun Nearby(activity: ComponentActivity, close: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var nets by remember { mutableStateOf<List<Subnet>?>(null) }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) close()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (isActive) {
            nets = withContext(Dispatchers.IO) {
                runCatching { networks() }.getOrDefault(emptyList())
            }
            delay(3000)
        }
    }
    key(nets) {
        val local = nets.orEmpty()
        val scope = rememberCoroutineScope()
        val browser = remember { Browser(context.getSystemService(NsdManager::class.java), local, scope) }
        var port by remember { mutableIntStateOf(0) }
        var address by remember { mutableStateOf("") }
        var status by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (local.isEmpty()) return@LaunchedEffect
            try {
                withContext(Dispatchers.IO) {
                    DatagramSocket(0, Inet4Address.getByAddress(ByteArray(4))).use { socket ->
                        socket.soTimeout = 400
                        withContext(Dispatchers.Main) {
                            port = socket.localPort
                            browser.start(port)
                        }
                        val bytes = ByteArray(25)
                        while (isActive) {
                            val packet = DatagramPacket(bytes, bytes.size)
                            try {
                                socket.receive(packet)
                            } catch (_: java.net.SocketTimeoutException) {
                                continue
                            }
                            ensureActive()
                            if (route(packet.address, packet.port, local) != null && respond(bytes, packet.length)) {
                                socket.send(packet)
                                delay(30)
                            }
                        }
                    }
                }
            } catch (_: IOException) {
                port = -1
            } catch (_: SecurityException) {
                port = -1
            } finally {
                browser.close()
            }
        }

        fun check(value: String) {
            if (busy) return
            address = value
            val remote = endpoint(value)
            val source = remote?.let { route(it.address, it.port, local) }
            if (remote == null || source == null) {
                status = "Enter another device's private IPv4 address and port on this subnet."
                return
            }
            busy = true
            status = "Checking…"
            scope.launch {
                val reached = withContext(Dispatchers.IO) {
                    runCatching {
                        DatagramSocket(0, source).use { probe(it, remote) }
                    }.getOrDefault(false)
                }
                status = if (reached) "Reachable at $value. Not paired."
                    else "No reply. Keep Nearby open on both devices and retry."
                busy = false
            }
        }

        AlertDialog(
            onDismissRequest = close,
            containerColor = androidx.compose.ui.graphics.Color(0xFF141819),
            title = { Text("Nearby devices") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Keep Nearby open on both devices on the same Wi-Fi or hotspot.")
                    when {
                        nets == null -> Text("Checking network…")
                        local.isEmpty() || port < 0 -> Text("No network available. Check Wi-Fi or hotspot access.")
                        port > 0 -> {
                            Text("My address")
                            local.forEach { Text("${it.local.hostAddress}:$port") }
                            if (browser.warning) Text("Discovery limited. Try entering an address.")
                            else if (browser.peers.isEmpty()) Text("Searching for devices…")
                            browser.peers.values.distinct().sorted().forEach { peer ->
                                TextButton(onClick = { check(peer) }, enabled = !busy) { Text("$peer · Check") }
                            }
                        }
                    }
                    OutlinedTextField(value = address, onValueChange = { address = it.take(21); status = "" },
                        singleLine = true, enabled = !busy, label = { Text("Enter address") },
                        placeholder = { Text("IPv4:port") })
                    TextButton(onClick = { check(address.trim()) },
                        enabled = !busy && address.isNotBlank() && port > 0) { Text("Check") }
                    if (status.isNotBlank()) Text(status)
                }
            },
            confirmButton = { TextButton(onClick = close) { Text("Done") } }
        )
    }
}
