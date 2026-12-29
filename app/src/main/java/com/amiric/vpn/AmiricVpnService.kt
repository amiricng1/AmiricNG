package com.amiric.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.graphics.BitmapFactory
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import hev.htproxy.TProxyService
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

class AmiricVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.amiric.vpn.START"
        const val ACTION_STOP = "com.amiric.vpn.STOP"
        private const val CHANNEL = "amiric_vpn"
        private const val NOTIF_ID = 1          // while connecting / connected
        private const val OFF_ID = 2            // the swipeable "disconnected" one
    }

    private val exec = Executors.newSingleThreadExecutor()
    private var tun: ParcelFileDescriptor? = null
    private var engine: Process? = null
    private var tunnelStarted = false
    private var tunKey = ""                    // the settings the current VPN interface was built with
    @Volatile private var stopping = false
    @Volatile private var statsRun = false
    @Volatile private var lastLine = ""
    private var retries = 0
    @Volatile private var requests = 0        // every new start/stop request interrupts a running reconnect loop
    private var session = 0
    private var sessionRequest = 0
    private var launchedAt = 0L
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetwork: Network? = null
    @Volatile private var connected = false    // the notification shows the tick only while this is true
    private var foreground = false             // guarded by "this": no update may bring a removed notification back
    private val logoOff by lazy { BitmapFactory.decodeResource(resources, R.drawable.notif_off) }
    private val logoOn by lazy { BitmapFactory.decodeResource(resources, R.drawable.notif_on) }

    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        requests++
        if (intent?.action == ACTION_STOP) {
            val request = requests
            exec.execute { teardown(); state(VState.OFF); removeForeground(); if (request == requests) showDisconnected(); stopSelf() }
            return START_NOT_STICKY
        }
        connected = false
        runCatching { notifications().cancel(OFF_ID) }
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, notification(getString(R.string.app_name_short)),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
            synchronized(this) { foreground = true }
        } catch (t: Throwable) {
            Repo.log("foreground start failed: $t")
        }
        val request = requests
        // several quick taps: only the newest request is worth starting
        exec.execute { if (request == requests) startAll() }
        // sticky: if Android kills the app to free memory, the connection comes back by itself
        return if (Repo.settings.autoReconnect) START_STICKY else START_NOT_STICKY
    }

    override fun onRevoke() {
        requests++
        exec.execute { teardown(); state(VState.OFF); removeForeground(); showDisconnected(); stopSelf() }
    }

    override fun onDestroy() {
        synchronized(this) { foreground = false }
        teardown()
        state(VState.OFF)
        super.onDestroy()
    }

    // ---------- start ----------
    private fun startAll() {
        stopping = false
        stopNetworkWatch()
        retries = 0
        session++
        sessionRequest = requests
        state(VState.CONNECTING)
        try {
            val node = Repo.selected() ?: error(L("اول یک سرور انتخاب کن.", "Select a server first."))
            val engine = Engines.pick(node, Repo.settings.engine)
                ?: error(L("این پروتکل یا ترنسپورت پشتیبانی نمی‌شه: ", "Unsupported protocol/transport: ") + "${node.proto}/${node.net}")
            if (engine != Repo.settings.engine) Repo.log("core switched automatically to $engine (${node.proto}/${node.net} needs it)")
            Repo.noteEngine(engine)
            val st = Repo.settings.copy(engine = engine)
            val ip = if (st.resolveOutbound) Repo.resolveCached(node.host) else node.host
            val port = if (st.dynamicPort) Repo.freePort() else st.port
            Repo.activePort = port
            prepareAssets()
            updateNotification(node.name)
            Repo.log("--- ${node.name} · ${if (st.engine == "xray") "Xray" else "sing-box"} · ${st.mode} ---")
            // Switching servers: keep the VPN interface and swap only the core. Closing it sent apps to the
            // bare network for a moment, and many of them stayed stuck afterwards ("connected but nothing opens").
            val key = tunSettings(st, port)
            val keepTun = st.mode == "vpn" && tun != null && tunnelStarted && key == tunKey
            if (!keepTun) stopTunnel()
            killEngine()
            launchEngine(node, ip, st, port)
            waitPort(port)
            if (st.mode == "vpn" && !keepTun) { establishTun(st, port); tunKey = key }
            state(VState.ON)
            updateNotification(modeLabel(st, port))
            if (st.mode == "vpn" && !keepTun) startStats(st)
            watchNetwork(node, ip, st, port)
            checkServer(st, port)
        } catch (t: Throwable) {
            Repo.log("ERROR: " + android.util.Log.getStackTraceString(t))
            teardown()
            state(VState.OFF)
            Repo.toast(t.message ?: t.toString())
            removeForeground()
            if (sessionRequest == requests) showDisconnected()
            stopSelf()
        }
    }

    /** Everything the VPN interface and tun2socks are built from: if none of it changed they can stay. */
    private fun tunSettings(st: Settings, port: Int) = listOf(
        st.mode, st.mtu, st.vpnDns, st.vpnAddress, st.ipv6, st.blockWebrtc, st.perAppMode, st.perAppList,
        st.httpProxyInVpn, st.engine == "xray", st.proxyUser, st.proxyPass, st.socksUdp, port, st.hevTimeouts, st.hevLog, st.localDns,
    ).joinToString("|")

    /** "Connected" only means the core is running: say so at once when the server itself does not answer. */
    private fun checkServer(st: Settings, port: Int) {
        if (st.proxyUser.isNotEmpty()) return
        val mine = session
        Thread {
            fun current() = !stopping && mine == session && sessionRequest == requests
            var ms = -1
            var tries = 0
            while (ms < 0 && tries < 2 && current()) { tries++; ms = Repo.probeProxy(port) }
            if (ms < 0 && current()) {
                Repo.log("the server does not answer through the proxy")
                Repo.toast(L("این سرور جواب نمی‌ده؛ یه سرور دیگه انتخاب کن.", "This server is not responding; choose another one."))
            }
        }.start()
    }

    private fun resolve(host: String): String {
        val all = InetAddress.getAllByName(host)
        val v4 = all.firstOrNull { it is Inet4Address } ?: all.firstOrNull() ?: error("resolve failed: $host")
        return v4.hostAddress ?: error("resolve failed: $host")
    }

    private fun prepareAssets() {
        for (name in listOf("geoip.dat", "geosite.dat")) {
            val f = File(filesDir, name)
            if (f.exists()) continue
            runCatching { assets.open(name).use { i -> f.outputStream().use { o -> i.copyTo(o) } } }
        }
    }

    private fun launchEngine(node: Node, ip: String, st: Settings, port: Int) {
        val xray = st.engine == "xray"
        val bin = File(applicationInfo.nativeLibraryDir, if (xray) "libxray.so" else "libsingbox.so")
        if (!bin.exists()) error(L("هسته داخل برنامه نیست: ", "Core missing in the app: ") + bin.name)
        val cfg = File(filesDir, "run.json")
        val rules = Repo.rules.toList()
        cfg.writeText(if (xray) XrayConfig.build(Repo.withPin(node, ip), ip, st, rules, port, Repo.geoAvailable()) else SingBoxConfig.build(node, ip, st, rules, port))
        val cmd = if (xray) listOf(bin.path, "run", "-c", cfg.path) else listOf(bin.path, "run", "-c", cfg.path, "-D", filesDir.path)
        val pb = ProcessBuilder(cmd).directory(filesDir).redirectErrorStream(true)
        pb.environment()["XRAY_LOCATION_ASSET"] = filesDir.path
        val p = pb.start()
        engine = p
        launchedAt = SystemClock.elapsedRealtime()
        Thread {
            try {
                p.inputStream.bufferedReader().forEachLine { l ->
                    val line = l.replace(Regex("\u001B\\[[0-9;]*m"), "")
                    lastLine = line
                    Repo.log(line)
                }
            } catch (t: Throwable) { /* process ended */ }
        }.start()
        Thread {
            val code = try { p.waitFor() } catch (t: Throwable) { -1 }
            // checked again on the worker thread: a newer core may have replaced this one in the meantime
            if (!stopping && engine === p) exec.execute { if (engine === p) onEngineDied(code, node, ip, st, port) }
        }.start()
    }

    private fun alive(p: Process) = try { p.exitValue(); false } catch (e: IllegalThreadStateException) { true }

    private fun waitPort(port: Int) {
        repeat(300) {
            val p = engine ?: error("core stopped")
            if (!alive(p)) error(L("هسته بسته شد: ", "Core exited: ") + lastLine)
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 150) }
                return
            } catch (e: Exception) { Thread.sleep(40) }
        }
        error(L("هسته بالا نیومد. لاگ رو ببین.", "Core did not start. Check the log."))
    }

    private fun onEngineDied(code: Int, node: Node, ip: String, st: Settings, port: Int) {
        if (stopping) return
        Repo.log("core exited (code $code)")
        // the 5 retries are per incident, not per session: a core that ran for a minute starts counting again
        if (SystemClock.elapsedRealtime() - launchedAt > 60_000) retries = 0
        while (st.autoReconnect && retries < 5) {
            retries++
            state(VState.CONNECTING, "$retries/5")
            updateNotification(L("تلاش دوباره ", "Reconnecting ") + "$retries/5")
            try {
                Thread.sleep(minOf(1000L * retries, 4000L))
                if (stopping || requests != sessionRequest) return
                killEngine()
                launchEngine(node, ip, st, port)
                waitPort(port)
                state(VState.ON)
                updateNotification(modeLabel(st, port))
                return
            } catch (t: Throwable) { Repo.log("ERROR: $t") }
        }
        teardown()
        state(VState.OFF)
        Repo.toast(L("اتصال قطع شد", "Connection lost"))
        removeForeground()
        showDisconnected()
        stopSelf()
    }

    /** Wi-Fi <-> mobile data: the core's old connections are dead but take minutes to time out, so restart the core at once (the tunnel stays up). */
    private fun watchNetwork(node: Node, ip: String, st: Settings, port: Int) {
        if (Build.VERSION.SDK_INT < 24) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val mine = session
        lastNetwork = null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return
                if (st.mode == "vpn") runCatching { setUnderlyingNetworks(arrayOf(network)) }
                exec.execute {
                    if (stopping || mine != session) return@execute
                    val old = lastNetwork
                    lastNetwork = network
                    if (old != null && old != network && st.autoReconnect) restartCore(node, ip, st, port)
                }
            }

            override fun onLost(network: Network) {
                if (st.mode == "vpn") runCatching { setUnderlyingNetworks(null) }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback); netCallback = callback }
            .onFailure { Repo.log("network watch unavailable: $it") }
    }

    private fun restartCore(node: Node, ip: String, st: Settings, port: Int) {
        Repo.log("network changed: restarting the core")
        killEngine()
        try {
            launchEngine(node, ip, st, port)
            waitPort(port)
        } catch (t: Throwable) {
            Repo.log("ERROR: $t")
            onEngineDied(-1, node, ip, st, port)
        }
    }

    /** Stops the core and waits for it to be gone, so the next one can take the same port. */
    private fun killEngine() {
        val p = engine ?: return
        engine = null
        runCatching { p.destroy() }
        var waited = 0
        while (alive(p) && waited < 1000) { Thread.sleep(20); waited += 20 }
        if (alive(p) && Build.VERSION.SDK_INT >= 26) runCatching { p.destroyForcibly() }
    }

    private fun establishTun(st: Settings, port: Int) {
        val custom = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").find(st.vpnDns.trim())?.value
        val prefix = tunPrefix(st)
        // With the default DNS the address is one inside the tunnel, so the core answers every lookup. With 1.1.1.1
        // Android opened its own DNS-over-TLS connection to it, which some servers cannot reach: apps then stalled.
        val dns = if (st.localDns && (custom == null || custom == "1.1.1.1")) "$prefix.2" else custom ?: "1.1.1.1"
        val b = Builder()
            .setSession("AmiricNG")
            .setMtu(st.mtu)
            .addAddress("$prefix.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(dns)
        // Android treats every VPN as metered by default, so Instagram / Telegram go into data saver: follow the real network instead
        if (Build.VERSION.SDK_INT >= 29) b.setMetered(false)
        // With no IPv6 address or route Android blocks IPv6 for tunneled apps: they use IPv4 at once and nothing leaks.
        // Adding it while IPv6 is off sent apps' IPv6 connections to servers that often have none ("connected, nothing opens").
        if (st.ipv6) { b.addAddress("da26:2626::1", 126); b.addRoute("::", 0) }

        val apps = st.perAppList.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != packageName }
        if (st.perAppMode == "allow" && apps.isNotEmpty()) {
            // push notifications of the chosen apps arrive through Google Play services, which has no icon to pick
            for (a in (apps + "com.google.android.gms" + "com.google.android.gsf").distinct()) runCatching { b.addAllowedApplication(a) }
        } else {
            runCatching { b.addDisallowedApplication(packageName) }   // never route our own engine through the tunnel
            if (st.perAppMode == "bypass") for (a in apps) runCatching { b.addDisallowedApplication(a) }
        }
        if (Build.VERSION.SDK_INT >= 29 && st.httpProxyInVpn && st.proxyUser.isEmpty()) {
            val hp = if (st.engine == "xray") port + 1 else port
            runCatching { b.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", hp)) }
        }
        val fd = b.establish() ?: error(L("دسترسی VPN داده نشد.", "VPN permission not granted."))
        tun = fd

        val t = st.hevTimeouts.split(',').map { it.trim().toIntOrNull() }
        val tcp = (t.getOrNull(0) ?: 1800) * 1000
        val udp = (t.getOrNull(1) ?: 60) * 1000
        val sb = StringBuilder()
        sb.append("tunnel:\n  mtu: ${st.mtu}\n  ipv4: $prefix.2\n")
        if (st.ipv6) sb.append("  ipv6: 'da26:2626::2'\n")
        sb.append("socks5:\n  port: $port\n  address: 127.0.0.1\n  udp: '${if (st.socksUdp) "udp" else "tcp"}'\n")
        if (st.proxyUser.isNotEmpty()) sb.append("  username: '${st.proxyUser}'\n  password: '${st.proxyPass}'\n")
        sb.append("misc:\n  task-stack-size: 81920\n  tcp-read-write-timeout: $tcp\n  udp-read-write-timeout: $udp\n  log-level: ${st.hevLog}\n")
        val yml = File(filesDir, "hev.yml")
        yml.writeText(sb.toString())
        loadNative()
        TProxyService.TProxyStartService(yml.path, fd.fd)
        tunnelStarted = true
    }

    private fun loadNative() {
        Repo.loadHev()?.let { throw IllegalStateException("tun2socks library failed to load:\n$it") }
    }

    private fun startStats(st: Settings) {
        statsRun = true
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        Thread {
            var lastTx = 0L
            var lastRx = 0L
            var paused = false
            while (statsRun) {
                try {
                    // Battery: count only while someone can see the speed (the app on screen, or the notification).
                    // A sleeping thread does not wake the phone.
                    if (!power.isInteractive || !(Repo.uiVisible || Repo.settings.speedInNotif)) {
                        paused = true
                        Thread.sleep(2000)
                        continue
                    }
                    val s = TProxyService.TProxyGetStats()
                    if (s != null && s.size >= 4) {
                        // the first sample after a pause only sets the starting point, or it would show the whole pause as one second
                        val down = if (paused) 0L else maxOf(0L, s[3] - lastRx)
                        val up = if (paused) 0L else maxOf(0L, s[1] - lastTx)
                        paused = false
                        Repo.setSpeed(down, up)
                        lastTx = s[1]; lastRx = s[3]
                        if (Repo.settings.speedInNotif) updateNotification("↓ ${speed(down)}  ↑ ${speed(up)}")
                    }
                    Thread.sleep(1000)
                } catch (e: Throwable) { break }
            }
        }.start()
    }

    private fun speed(b: Long): String = when {
        b >= 1024 * 1024 -> "%.1f MB/s".format(b / 1048576.0)
        b >= 1024 -> "%.0f KB/s".format(b / 1024.0)
        else -> "$b B/s"
    }

    // ---------- stop ----------
    private fun teardown() {
        stopping = true
        stopNetworkWatch()
        stopTunnel()
        killEngine()
    }

    private fun stopNetworkWatch() {
        netCallback?.let { cb -> runCatching { (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(cb) } }
        netCallback = null
    }

    private fun stopTunnel() {
        statsRun = false
        if (tunnelStarted) { runCatching { TProxyService.TProxyStopService() }; tunnelStarted = false }
        runCatching { tun?.close() }
        tun = null
        tunKey = ""
    }

    private fun state(v: VState, note: String = "") {
        connected = v == VState.ON
        Repo.setState(v, note)
    }

    // ---------- notification ----------
    private fun notifications() = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun modeLabel(st: Settings, port: Int) = if (st.mode == "vpn") "VPN" else "127.0.0.1:$port"

    /** The user's logo as status bar icon and picture; a tick in the corner while connected. */
    private fun builder(on: Boolean, status: String, text: String): NotificationCompat.Builder {
        if (Build.VERSION.SDK_INT >= 26) {
            notifications().createNotificationChannel(NotificationChannel(CHANNEL, "AmiricNG", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(if (on) R.drawable.ic_stat_on else R.drawable.ic_stat)
            .setLargeIcon(if (on) logoOn else logoOff)
            .setColor(0xFF0B2A66.toInt())
            .setContentTitle("AmiricNG · $status")
            .setContentText(text)
            .setContentIntent(open)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
    }

    private fun notification(text: String): android.app.Notification {
        val on = connected
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AmiricVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return builder(on, if (on) L("متصل", "Connected") else L("در حال اتصال", "Connecting"), text)
            .addAction(R.drawable.ic_stat, L("قطع", "Disconnect"), stop)
            .setOngoing(true)
            .build()
    }

    @Synchronized
    private fun updateNotification(text: String) {
        if (!foreground) return
        runCatching { notifications().notify(NOTIF_ID, notification(text)) }
    }

    @Synchronized
    @Suppress("DEPRECATION")
    private fun removeForeground() {
        foreground = false
        stopForeground(true)
    }

    /** Stays after a disconnect: the plain logo (no tick) and a button to connect again. It can be swiped away. */
    private fun showDisconnected() {
        runCatching {
            val intent = Intent(this, AmiricVpnService::class.java).setAction(ACTION_START)
            val start = if (Build.VERSION.SDK_INT >= 26) PendingIntent.getForegroundService(this, 2, intent, PendingIntent.FLAG_IMMUTABLE)
                else PendingIntent.getService(this, 2, intent, PendingIntent.FLAG_IMMUTABLE)
            val n = builder(false, L("قطع", "Disconnected"), Repo.selected()?.name ?: "")
                .addAction(R.drawable.ic_stat, L("وصل", "Connect"), start)
                .build()
            notifications().notify(OFF_ID, n)
        }
    }
}
