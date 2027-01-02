package com.amiric.vpn

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.Locale
import java.util.PriorityQueue
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

enum class VState { OFF, CONNECTING, ON }

data class Persist(
    var servers: List<Node> = emptyList(), var subs: List<Sub> = emptyList(), var rules: List<RouteRule> = emptyList(),
    var selectedId: String = "", var settings: Settings = Settings(),
)

/** Persian / English text picker. */

object Repo {
    const val UPDATE_REPO = "amiricng1/AmiricNG"
    var ctx: Context? = null
        private set
    private val gson = Gson()
    val main = Handler(Looper.getMainLooper())
    private val logIo = Executors.newSingleThreadExecutor()

    val servers = mutableStateListOf<Node>()
    val subs = mutableStateListOf<Sub>()
    val rules = mutableStateListOf<RouteRule>()
    val pings = mutableStateMapOf<String, Int>()
    val delays = mutableStateMapOf<String, Int>()
    val logs = mutableStateListOf<String>()
    var selectedId by mutableStateOf("")
    var settings by mutableStateOf(Settings())
    var state by mutableStateOf(VState.OFF)
    var note by mutableStateOf("")
    var downBps by mutableLongStateOf(0L)
    var upBps by mutableLongStateOf(0L)
    var since by mutableLongStateOf(0L)
    var activePort = 10808
    var exitIp by mutableStateOf("")
    /** > 0 while a subscription is being downloaded (drives the thin white progress line). */
    var subBusy by mutableIntStateOf(0)
    private var testRuns by mutableIntStateOf(0)
    val testing: Boolean get() = testRuns > 0
    var testJob: kotlinx.coroutines.Job? = null
    var autoPingDone = false
    @Volatile var uiVisible = false             // the app is on screen: only then is the speed counted
    var exitCountry by mutableStateOf("")
    var liveDelay by mutableStateOf(-1)
    var activeEngine by mutableStateOf("")
    var dirty = false
    var blocked by mutableStateOf(false)             // kill switch: the tunnel is up with no core behind it
    var sessionDown by mutableLongStateOf(0L)
    var sessionUp by mutableLongStateOf(0L)
    var usageTick by mutableIntStateOf(0)            // bumps when the stored usage changes

    private fun usagePrefs() = ctx!!.getSharedPreferences("usage", Context.MODE_PRIVATE)
    private fun stamp(pattern: String, back: Int = 0): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, -back)
        return java.text.SimpleDateFormat(pattern, Locale.US).format(cal.time)
    }

    /** Called from the counter thread with the bytes that went through the tunnel since the last call. */
    @Synchronized
    fun addUsage(down: Long, up: Long) {
        if (down + up <= 0 || ctx == null) return
        val p = usagePrefs()
        val m = "m" + stamp("yyyy-MM"); val d = "d" + stamp("yyyy-MM-dd")
        p.edit().putLong(m, p.getLong(m, 0) + down + up).putLong(d, p.getLong(d, 0) + down + up).apply()
        main.post { sessionDown += down; sessionUp += up; usageTick++ }
    }
    fun usageMonth(): Long = if (ctx == null) 0 else usagePrefs().getLong("m" + stamp("yyyy-MM"), 0)
    fun usageDay(back: Int): Long = if (ctx == null) 0 else usagePrefs().getLong("d" + stamp("yyyy-MM-dd", back), 0)
    fun clearUsage() { if (ctx != null) { usagePrefs().edit().clear().apply(); usageTick++ } }

    const val DIRECT_ID = "direct"
    fun directNode() = Node(id = DIRECT_ID, name = L("Direct · بدون سرور", "Direct · no server", "Direct · без сервера", "Direct · 无需服务器"),
        proto = "direct", host = "", port = 0)

    /** Network the phone is on, to remember which Direct level works there (no permission needed for the operator name). */
    private fun networkName(): String = runCatching {
        val cm = ctx!!.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        @Suppress("DEPRECATION")
        val wifi = cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true }
        if (wifi) "wifi" else (ctx!!.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager).networkOperatorName.ifEmpty { "mobile" }
    }.getOrDefault("net")

    /** "Auto" Direct level: the remembered one first, then from light to strong, until a filtered site answers. */
    suspend fun pickDirectLevel(st: Settings): String {
        if (st.directLevel != "auto") return st.directLevel
        val p = usagePrefs()
        val key = "route_" + networkName()
        val saved = if (st.directLearn) p.getString(key, null) else null
        val order = (listOfNotNull(saved) + listOf("light", "medium", "strong")).distinct()
        for (level in order) {
            val ms = realDelay(directNode(), st.copy(directLevel = level), "https://www.youtube.com/generate_204")
            log("Direct: $level -> ${if (ms < 0) "no answer" else "$ms ms"}")
            if (ms >= 0) { if (st.directLearn) p.edit().putString(key, level).apply(); return level }
        }
        return "medium"
    }
    fun forgetRoutes() { val p = usagePrefs(); val e = p.edit(); p.all.keys.filter { it.startsWith("route_") }.forEach { e.remove(it) }; e.apply() }

    /** TLS handshake to [ip]:443 asking for [sni]: the time in ms, or -1. The app itself is outside the VPN, so this tests the real line. */
    fun sniProbe(ip: String, sni: String): Int = runCatching {
        val t0 = System.nanoTime()
        val raw = Socket()
        raw.use {
            it.connect(InetSocketAddress(ip, 443), 3000)
            it.soTimeout = 3000
            val f = javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory
            (f.createSocket(it, sni, 443, true) as javax.net.ssl.SSLSocket).use { s -> s.startHandshake() }
        }
        ((System.nanoTime() - t0) / 1_000_000).toInt()
    }.getOrDefault(-1)

    /** Registers a free Cloudflare WARP account and returns it as a WireGuard server (keys are made by the bundled core). */
    suspend fun buildWarp(): Node = withContext(Dispatchers.IO) {
        val pr = ProcessBuilder(nativeFile("libxray.so").path, "wg").redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText()
        pr.waitFor()
        fun field(name: String) = Regex("(?m)^" + name + "[^:]*:\\s*(\\S+)").find(out)?.groupValues?.get(1) ?: error("key generation failed")
        val priv = field("PrivateKey")
        val pub = field("Password")
        val tos = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.000'Z'", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        val body = JSONObject().put("key", pub).put("install_id", "").put("fcm_token", "").put("tos", tos).put("type", "Android").put("locale", "en_US")
        val viaProxy = state == VState.ON && settings.proxyUser.isEmpty()
        val proxy = if (viaProxy) Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", activePort)) else Proxy.NO_PROXY
        val c = URL("https://api.cloudflareclient.com/v0a2158/reg").openConnection(proxy) as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 10000; c.doOutput = true; c.requestMethod = "POST"
        c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        c.setRequestProperty("User-Agent", "okhttp/3.12.1")
        c.setRequestProperty("CF-Client-Version", "a-6.10-2158")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode !in 200..299) error("WARP: HTTP ${c.responseCode}")
        val conf = JSONObject(c.inputStream.bufferedReader().readText()).getJSONObject("config")
        val peer = conf.getJSONArray("peers").getJSONObject(0).getString("public_key")
        val addr = conf.getJSONObject("interface").getJSONObject("addresses")
        val cid = android.util.Base64.decode(conf.getString("client_id"), android.util.Base64.DEFAULT)
        Node(
            id = UUID.randomUUID().toString(), name = "Cloudflare WARP", proto = "wireguard",
            host = "engage.cloudflareclient.com", port = 2408, secret = priv,
            x = mapOf("pub" to peer, "addr" to (addr.getString("v4") + "/32," + addr.getString("v6") + "/128"),
                "reserved" to cid.joinToString(",") { (it.toInt() and 255).toString() }, "mtu" to "1280"),
        )
    }

    fun addNode(n: Node) { servers.add(n); selectedId = n.id; save() }

    fun isFa(): Boolean = lang() == "fa"

    private fun logFile() = File(ctx!!.filesDir, "app.log")

    fun init(c: Context) {
        if (ctx != null) return
        val app = c.applicationContext
        ctx = app

        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { logFile().appendText("CRASH in ${t.name}: ${Log.getStackTraceString(e)}\n") }
            prev?.uncaughtException(t, e)
        }

        runCatching {
            val json = app.getSharedPreferences("amiric", Context.MODE_PRIVATE).getString("data2", null)
            if (json != null) {
                val p = gson.fromJson(json, Persist::class.java)
                servers.addAll(p.servers); subs.addAll(p.subs); rules.addAll(p.rules)
                selectedId = p.selectedId
                @Suppress("USELESS_ELVIS") run { settings = p.settings ?: Settings() }
            }
        }

        if (!settings.engineMigrated) { settings = settings.copy(engine = "xray", engineMigrated = true); save() }
        // 1.2.6: new defaults, applied once to saved settings too (all can be turned on again in Settings)
        if (!settings.tunedV126) {
            settings = settings.copy(
                tunedV126 = true, autoPing = false, blockQuic = false,
                routePreset = if (settings.routePreset == "bypass_ir") "global" else settings.routePreset,
                mtu = if (settings.mtu == 8500) 1500 else settings.mtu,
                delayConcurrent = if (settings.delayConcurrent == 8) 10 else settings.delayConcurrent,
            )
            save()
        }
        // 1.2.8: keep quiet connections (notifications) for 30 minutes instead of 5
        if (!settings.tunedV128) {
            settings = settings.copy(tunedV128 = true, hevTimeouts = if (settings.hevTimeouts == "300,60") "1800,60" else settings.hevTimeouts)
            save()
        }
        // 1.2.9: QUIC is blocked for TCP servers (faster upload); can be turned off again in Settings
        if (!settings.tunedV129) {
            settings = settings.copy(tunedV129 = true, blockQuic = true)
            save()
        }
        // 1.3.0: the notification shows the speed (the counter still sleeps while the screen is off)
        if (!settings.tunedV130) {
            settings = settings.copy(tunedV130 = true, speedInNotif = true)
            save()
        }
        // servers saved by older builds: re-read the original link so new fields (xhttp mode/extra, encryption, ...) are filled in
        runCatching {
            var changed = false
            for (i in servers.indices) {
                val n = servers[i]
                if (n.raw.isNotEmpty() && n.x.isEmpty()) {
                    Parser.parse(n.raw)?.let { servers[i] = it.copy(id = n.id, sub = n.sub, fav = n.fav); changed = true }
                }
            }
            if (changed) save()
        }

        // keep the log of the previous session (also shows crashes)
        runCatching {
            val f = logFile()
            if (f.exists()) {
                val lines = f.readLines().takeLast(400)
                f.writeText(lines.joinToString("\n") + "\n")
                if (lines.isNotEmpty()) { logs.add("—— previous session ——"); logs.addAll(lines.takeLast(200)); logs.add("—— new session ——") }
            }
        }
        if (Build.VERSION.SDK_INT >= 30) runCatching {
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val r = am.getHistoricalProcessExitReasons(app.packageName, 0, 1).firstOrNull()
            if (r != null && r.reason in listOf(ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_CRASH,
                    ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR)) {
                logs.add("last exit: reason=${r.reason} status=${r.status} ${r.description ?: ""}")
            }
        }
    }

    fun save() {
        val c = ctx ?: return
        c.getSharedPreferences("amiric", Context.MODE_PRIVATE).edit()
            .putString("data2", exportJson()).apply()
    }

    fun exportJson(): String = gson.toJson(Persist(servers.toList(), subs.toList(), rules.toList(), selectedId, settings))

    fun importJson(json: String) {
        val p = gson.fromJson(json, Persist::class.java) ?: error("bad backup")
        servers.clear(); servers.addAll(p.servers)
        subs.clear(); subs.addAll(p.subs)
        rules.clear(); rules.addAll(p.rules)
        selectedId = p.selectedId
        settings = p.settings
        save()
    }

    fun selected(): Node? = if (selectedId == DIRECT_ID) directNode() else servers.firstOrNull { it.id == selectedId }

    fun log(line: String) {
        main.post {
            logs.add(line)
            if (logs.size > 800) repeat(150) { logs.removeAt(0) }
        }
        logIo.execute { runCatching { logFile().appendText(line + "\n") } }
    }

    fun toast(msg: String) { main.post { ctx?.let { Toast.makeText(it, msg, Toast.LENGTH_SHORT).show() } } }

    fun setState(s: VState, n: String = "") {
        main.post {
            state = s; note = n
            progressPct = when (s) { VState.ON -> 100; VState.CONNECTING -> 15; else -> 0 }
            if (s == VState.ON) since = System.currentTimeMillis()
            if (s != VState.ON) { downBps = 0; upBps = 0 }
        }
    }

    var progressPct by mutableIntStateOf(0)          // how far connecting has got, in percent
    fun progress(p: Int) { main.post { if (state == VState.CONNECTING) progressPct = p } }

    fun setSpeed(down: Long, up: Long) { main.post { downBps = down; upBps = up } }

    // ---------- servers ----------
    private fun key(n: Node) = listOf(n.proto, n.host, n.port, n.secret, n.net, n.path, n.sni, n.service).joinToString("|")

    /** The folder a server is shown in: its subscription, or "" (added by hand, the "All configs" folder). */
    private fun folderOf(n: Node): String = if (subs.any { it.id == n.sub }) n.sub else ""

    private fun addNodes(list: List<Node>, sub: String): Int {
        // duplicates are only skipped inside the same folder: a config that is also in a subscription can still be added by hand
        val seen = servers.filter { folderOf(it) == sub }.map { key(it) }.toMutableSet()
        var added = 0
        for (n in list) {
            if (!seen.add(key(n))) continue
            n.sub = sub
            servers.add(n); added++
        }
        return added
    }

    fun removeServer(n: Node) {
        servers.remove(n)
        pings.remove(n.id); delays.remove(n.id)
        if (selectedId == n.id) selectedId = servers.firstOrNull()?.id ?: ""
        save()
    }

    fun removeDuplicates(): Int {
        val seen = mutableSetOf<String>()
        val dup = servers.filter { !seen.add(folderOf(it) + "|" + key(it)) }
        servers.removeAll(dup.toSet())
        if (servers.none { it.id == selectedId }) selectedId = servers.firstOrNull()?.id ?: ""
        save()
        return dup.size
    }

    fun deleteInvalid(): Int {
        val bad = servers.filter { pings[it.id] == -1 || delays[it.id] == -1 }
        servers.removeAll(bad.toSet())
        if (servers.none { it.id == selectedId }) selectedId = servers.firstOrNull()?.id ?: ""
        save()
        return bad.size
    }

    fun sortByDelay() {
        fun score(n: Node): Int { val d = delays[n.id] ?: pings[n.id] ?: Int.MAX_VALUE - 1; return if (d < 0) Int.MAX_VALUE else d }
        val sorted = servers.sortedBy { score(it) }
        servers.clear(); servers.addAll(sorted)
        save()
    }

    fun replaceNode(old: Node, new: Node) {
        val i = servers.indexOf(old)
        if (i >= 0) { servers[i] = new; save() }
    }

    // ---------- subscriptions ----------
    class HttpRes(val body: String, val headers: Map<String, String>)

    private fun httpGetFull(url: String, timeoutMs: Int = 20000): HttpRes {
        val viaProxy = state == VState.ON && settings.proxyUser.isEmpty()
        val proxy = if (viaProxy) Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", activePort)) else Proxy.NO_PROXY
        val c = URL(url).openConnection(proxy) as HttpURLConnection
        c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
        c.setRequestProperty("User-Agent", "v2rayN/6.0")
        if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
        val h = HashMap<String, String>()
        for ((k, v) in c.headerFields) if (k != null) h[k.lowercase()] = v.firstOrNull().orEmpty()
        return HttpRes(c.inputStream.bufferedReader().use { it.readText() }, h)
    }

    private fun httpGet(url: String, timeoutMs: Int = 20000): String = httpGetFull(url, timeoutMs).body

    private fun decodeTitle(t: String): String = runCatching {
        if (t.startsWith("base64:")) String(Base64.decode(t.removePrefix("base64:"), Base64.DEFAULT), Charsets.UTF_8) else Uri.decode(t)
    }.getOrDefault(t).trim()

    private suspend fun fetchSub(sub: Sub): Int {
        subBusy++
        try { return fetchSubInner(sub) } finally { subBusy-- }
    }

    private suspend fun fetchSubInner(sub: Sub): Int {
        val res = withContext(Dispatchers.IO) { httpGetFull(sub.url) }
        val list = withContext(Dispatchers.Default) { Parser.parseSub(res.body) }
        if (list.isEmpty()) error(L("هیچ کانفیگ معتبری توی سابسکریپشن نبود.", "No valid configs in the subscription.", "В подписке нет рабочих конфигов.", "订阅中没有有效配置。"))
        // traffic / expiry from the "subscription-userinfo" header (upload=..; download=..; total=..; expire=..)
        val ui = res.headers["subscription-userinfo"].orEmpty()
        fun num(k: String) = Regex("$k=(\\d+)").find(ui)?.groupValues?.get(1)?.toLongOrNull()
        val title = decodeTitle(res.headers["profile-title"].orEmpty())
        val si = subs.indexOfFirst { it.id == sub.id }
        if (si >= 0) {
            val cur = subs[si]
            subs[si] = cur.copy(
                title = title.ifEmpty { cur.title },
                used = if (ui.isNotEmpty()) (num("upload") ?: 0L) + (num("download") ?: 0L) else cur.used,
                total = num("total") ?: cur.total, expire = num("expire") ?: cur.expire, updated = System.currentTimeMillis(),
            )
        }
        val oldName = selected()?.takeIf { it.sub == sub.id }?.name
        servers.removeAll { it.sub == sub.id }
        addNodes(list, sub.id)
        if (servers.none { it.id == selectedId }) {
            selectedId = servers.firstOrNull { it.sub == sub.id && it.name == oldName }?.id ?: servers.firstOrNull()?.id ?: ""
        }
        save()
        return list.size
    }

    suspend fun addSub(name: String, url: String): Int {
        val u = url.trim()
        if (!Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(u)) error(L("آدرس سابسکریپشن معتبر نیست.", "Invalid subscription URL.", "Неверный адрес подписки.", "订阅地址无效。"))
        val sub = Sub(UUID.randomUUID().toString(), name.trim().ifEmpty { runCatching { URL(u).host }.getOrDefault("sub") }, u)
        subs.add(sub); save()
        return fetchSub(sub)
    }

    suspend fun updateSub(sub: Sub): Int = fetchSub(sub)

    suspend fun updateSubs(): Int {
        val list = subs.filter { it.enabled }
        if (list.isEmpty()) error(L("سابسکریپشن فعالی نیست.", "No enabled subscriptions.", "Нет включённых подписок.", "没有已启用的订阅。"))
        var total = 0
        var err: String? = null
        for (s in list) runCatching { fetchSub(s) }.onSuccess { total += it }.onFailure { err = it.message }
        if (total == 0 && err != null) error(err!!)
        return total
    }

    fun removeSub(sub: Sub) {
        subs.remove(sub)
        servers.removeAll { it.sub == sub.id }
        if (servers.none { it.id == selectedId }) selectedId = servers.firstOrNull()?.id ?: ""
        save()
    }

    suspend fun importText(text: String): Int {
        val t = text.trim()
        if (t.isEmpty()) error(L("کلیپ‌بورد خالیه.", "Clipboard is empty.", "Буфер обмена пуст.", "剪贴板为空。"))
        if (Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(t)) return addSub("", t)
        val list = Parser.parseSub(t)
        if (list.isEmpty()) error(L("لینک معتبر پیدا نشد.", "No valid link found.", "Рабочая ссылка не найдена.", "未找到有效链接。"))
        val n = addNodes(list, "")
        if (selectedId != DIRECT_ID && servers.none { it.id == selectedId }) selectedId = servers.first().id
        save()
        return n
    }

    // ---------- tests ----------
    private const val PING_PARALLEL = 64
    /** Longest "Best Location" may spend testing; starting the core afterwards keeps tap-to-connected under 15 s. */
    const val BEST_BUDGET_MS = 12_500L
    /** After the first server passes the real test, others get this long to beat it. */
    private const val BEST_GRACE_MS = 2_500L

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val pingIo = Dispatchers.IO.limitedParallelism(PING_PARALLEL)

    /** Servers reached over UDP: a TCP connect says nothing about them. */
    fun isUdp(n: Node) = n.proto in Engines.udpProtos || n.net == "kcp" || (n.net == "xhttp" && n.alpn.trim() == "h3")

    private fun endpointKey(n: Node) = n.host.lowercase() + ":" + n.port

    suspend fun pingAll() = withContext(Dispatchers.Main) {
        testRuns++
        try {
            pings.clear()
            delays.clear()          // a new test must not be hidden behind old real-delay numbers
            val (udp, tcp) = servers.toList().partition { isUdp(it) }
            udp.forEach { pings[it.id] = -3 }
            pingEndpoints(tcp, early = { same, ms -> main.post { same.forEach { if (it.id !in pings) pings[it.id] = ms } } }) { same, ms -> same.forEach { pings[it.id] = ms } }
        } finally { testRuns-- }
    }

    /** Pings every host:port once (servers that share it share the answer); [report] runs on the caller's thread. */
    private suspend fun pingEndpoints(list: List<Node>, early: (List<Node>, Int) -> Unit = { _, _ -> }, report: (List<Node>, Int) -> Unit) {
        coroutineScope {
            list.groupBy { endpointKey(it) }.values.forEach { same ->
                launch {
                    val ms = withContext(pingIo) { tcpPing(same[0].host, same[0].port) { early(same, it) } }
                    report(same, ms)
                }
            }
        }
    }

    class Best(val node: Node, val ms: Int, val tcpOnly: Boolean)

    private class Probe(val nodes: List<Node>, val ms: Int, val real: Boolean)

    /**
     * The fastest server of [list], decided within [BEST_BUDGET_MS].
     * Every server is TCP pinged; the ones that answer are real-delay tested right away, lowest ping first.
     * If none passes the real test in time, the best server that answered the ping is returned. Null when nothing answers.
     */
    suspend fun findBest(list: List<Node>): Best? = withContext(Dispatchers.Main) {
        if (list.isEmpty()) return@withContext null
        testRuns++
        // not a child of this coroutine: blocking probes still running at the deadline must not hold the answer back
        val probes = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            list.forEach { pings.remove(it.id); delays.remove(it.id) }
            val events = Channel<Probe>(Channel.UNLIMITED)
            val tcp = HashMap<String, Int>()      // id -> TCP ping (only servers that answered)
            val real = HashMap<String, Int>()     // id -> real delay (every server that was tested)
            val (udpNodes, tcpNodes) = list.partition { isUdp(it) }
            udpNodes.forEach { pings[it.id] = -3 }
            val udpQueue = ArrayDeque(udpNodes)
            val tcpQueue = PriorityQueue<Pair<Node, Int>>(11) { a, b -> a.second.compareTo(b.second) }

            val groups = tcpNodes.groupBy { endpointKey(it) }.values
            var waitingPings = groups.size
            groups.forEach { same ->
                probes.launch { events.send(Probe(same, withContext(pingIo) { tcpPing(same[0].host, same[0].port) }, false)) }
            }

            val workers = settings.delayConcurrent.coerceIn(4, 12)
            var running = 0
            var udpRunning = 0
            fun now() = System.nanoTime() / 1_000_000
            val deadline = now() + BEST_BUDGET_MS
            var firstOk = 0L
            while (true) {
                while (running < workers) {
                    // UDP servers can't be pre-filtered: don't let them take every worker while pings are still coming in
                    val udpAllowed = udpQueue.isNotEmpty() && (udpRunning < workers / 2 || (tcpQueue.isEmpty() && waitingPings == 0))
                    val takeUdp = udpAllowed && (tcpQueue.isEmpty() || udpRunning <= running - udpRunning)
                    val n = if (takeUdp) udpQueue.removeFirst() else tcpQueue.poll()?.first ?: break
                    running++
                    if (takeUdp) udpRunning++
                    probes.launch { events.send(Probe(listOf(n), realDelay(n), true)) }
                }
                if (running == 0 && waitingPings == 0) break
                val until = if (firstOk > 0) minOf(deadline, firstOk + BEST_GRACE_MS) else deadline
                val left = until - now()
                if (left <= 0) break
                val e = withTimeoutOrNull(left) { events.receive() } ?: break
                if (e.real) {
                    val n = e.nodes[0]
                    running--
                    if (isUdp(n)) udpRunning--
                    real[n.id] = e.ms
                    delays[n.id] = e.ms
                    if (e.ms >= 0 && firstOk == 0L) firstOk = now()
                } else {
                    waitingPings--
                    for (n in e.nodes) {
                        pings[n.id] = e.ms
                        if (e.ms >= 0) { tcp[n.id] = e.ms; tcpQueue.add(n to e.ms) }
                    }
                }
            }

            val passed = list.filter { (real[it.id] ?: -1) >= 0 }.minByOrNull { real.getValue(it.id) }
            if (passed != null) return@withContext Best(passed, real.getValue(passed.id), false)
            // nothing passed in time: take a server that answered the ping - untested ones before ones that failed the real test
            val answered = list.filter { it.id in tcp }
                .minWithOrNull(compareBy<Node> { if (real[it.id] == -1) 1 else 0 }.thenBy { tcp.getValue(it.id) })
            answered?.let { delays.remove(it.id); Best(it, tcp.getValue(it.id), true) }
        } finally {
            probes.cancel()       // kills the test cores that are still running
            testRuns--
        }
    }

    private val dnsCache = ConcurrentHashMap<String, Pair<String, Long>>()

    private val pinCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** allowInsecure is deprecated in Xray: for such links pin the server's leaf certificate instead (same effect, supported). */
    fun withPin(n: Node, ip: String): Node {
        if (n.security != "tls" || !n.insecure || n.xv("pcs").isNotEmpty()) return n
        val sni = n.sni.ifEmpty { n.hostHeader.ifEmpty { n.host } }
        val key = "$ip:${n.port}:$sni"
        val pin = pinCache[key] ?: runCatching {
            val trustAll = object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            }
            val ctx = javax.net.ssl.SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf<javax.net.ssl.TrustManager>(trustAll), null)
            val raw = Socket()
            raw.connect(InetSocketAddress(ip, n.port), 4000)
            raw.soTimeout = 4000
            (ctx.socketFactory.createSocket(raw, sni, n.port, true) as javax.net.ssl.SSLSocket).use { ssl ->
                ssl.startHandshake()
                val der = ssl.session.peerCertificates[0].encoded
                java.security.MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }
            }
        }.getOrNull()
        if (pin.isNullOrEmpty()) return n
        pinCache[key] = pin
        return n.copy(x = n.x + ("pcs" to pin))
    }

    /** Resolve once (IPv4 preferred) and remember the answer for 5 minutes: DNS time must not be part of the ping. */
    fun resolveCached(host: String, v6: Boolean = false): String {
        if (host.isEmpty() || Regex("^[\\d.]+$").matches(host) || host.contains(':')) return host
        val now = System.currentTimeMillis()
        val key = if (v6) "6:$host" else host
        dnsCache[key]?.let { if (now - it.second < 300_000) return it.first }
        val all = java.net.InetAddress.getAllByName(host)
        val want = all.firstOrNull { (it is java.net.Inet6Address) == v6 } ?: all.first()
        val ip = want.hostAddress ?: error("resolve failed: $host")
        dnsCache[key] = ip to now
        return ip
    }

    /** The address the core should dial, following the "server address" setting. */
    fun serverAddress(host: String, st: Settings): String = when (st.resolveMode) {
        "AsIs" -> host
        else -> resolveCached(host, st.resolveMode == "UseIPv6")
    }

    private fun connectMs(ip: String, port: Int, timeout: Int): Int = try {
        val t0 = System.nanoTime()
        Socket().use { it.connect(InetSocketAddress(ip, port), timeout) }
        ((System.nanoTime() - t0) / 1_000_000).toInt()
    } catch (e: Exception) { -1 }

    /** TCP connect time to the resolved IP: best of two for a live server, one retry for a silent one. -1 = no answer. */
    private fun tcpPing(host: String, port: Int, early: (Int) -> Unit = {}): Int {
        val ip = try { resolveCached(host) } catch (e: Exception) { return -1 }
        val first = connectMs(ip, port, 1500)
        if (first < 0) return connectMs(ip, port, 1200)
        early(first)        // shown at once; the second sample only refines it
        val second = connectMs(ip, port, minOf(1500, first * 2 + 200))
        return if (second < 0) first else minOf(first, second)
    }

    private val usedPorts = java.util.Collections.synchronizedSet(HashSet<Int>())

    /** Free local port that no other test/instance of ours has been handed already (parallel tests used to collide). */
    fun freePort(): Int {
        repeat(30) {
            val p = ServerSocket(0).use { it.localPort }
            if (usedPorts.add(p)) return p
        }
        return ServerSocket(0).use { it.localPort }
    }
    private fun releasePort(p: Int) { usedPorts.remove(p) }

    fun nativeFile(name: String): File = File(ctx!!.applicationInfo.nativeLibraryDir, name)
    fun geoAvailable(): Boolean = File(ctx!!.filesDir, "geoip.dat").exists() && File(ctx!!.filesDir, "geosite.dat").exists()

    /** Real delay: starts a throw-away core instance for the node and times a request through it. */
    suspend fun realDelay(n: Node, base: Settings = settings, url: String = base.delayUrl): Int =
        withCore(n, base, -1) { port, _ -> timeThroughProxy(port, url) }

    /** Starts a private copy of the core for [n], runs [block] against its local proxy and stops it again. */
    private suspend fun <T> withCore(n: Node, st0: Settings, failed: T, block: suspend (Int, Settings) -> T): T = withContext(Dispatchers.IO) {
        val c = ctx ?: return@withContext failed
        val engine = Engines.pick(n, st0.engine) ?: return@withContext failed
        val port = freePort()
        val st = st0.copy(engine = engine, proxyUser = "", proxyPass = "", allowLan = false, httpProxyInVpn = false)
        val xray = engine == "xray"
        val bin = nativeFile(if (xray) "libxray.so" else "libsingbox.so")
        if (!bin.exists()) return@withContext failed
        val cfg = File(c.cacheDir, "t_${n.id}_$port.json")
        var p: Process? = null
        var killer: kotlinx.coroutines.Job? = null
        fun kill(x: Process?) { runCatching { if (android.os.Build.VERSION.SDK_INT >= 26) x?.destroyForcibly() else x?.destroy() } }
        try {
            val ip = runCatching { serverAddress(n.host, st) }.getOrDefault(n.host)
            cfg.writeText(if (xray) XrayConfig.build(withPin(n, ip), ip, st, rules.toList(), port, geoAvailable()) else SingBoxConfig.build(n, ip, st, rules.toList(), port))
            val cmd = if (xray) listOf(bin.path, "run", "-c", cfg.path) else listOf(bin.path, "run", "-c", cfg.path, "-D", c.cacheDir.path)
            val pb = ProcessBuilder(cmd).directory(c.filesDir).redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = c.filesDir.path
            val proc = pb.start()
            p = proc
            // a cancelled test (deadline reached / new test started) must not keep its core alive
            killer = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { kill(proc) } }
            val tail = java.util.concurrent.ConcurrentLinkedQueue<String>()
            Thread { runCatching { proc.inputStream.bufferedReader().forEachLine { l -> tail.add(l); if (tail.size > 12) tail.poll() } } }.start()
            var up = false
            val upBy = System.nanoTime() + 6_000_000_000L
            while (!up && isActive && System.nanoTime() < upBy) {
                try { Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 150) }; up = true } catch (e: Exception) { Thread.sleep(25) }
            }
            if (!isActive) return@withContext failed
            if (!up) { log("test ${n.name} [$engine]: core did not start\n" + tail.joinToString("\n")); return@withContext failed }
            val r = block(port, st)
            if (r == failed && isActive) log("test ${n.name} [$engine]: no answer through the server\n" + tail.joinToString("\n"))
            r
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Throwable) { log("test ${n.name} [$engine]: $e"); failed } finally {
            killer?.cancel()
            kill(p)
            cfg.delete()
            releasePort(port)
        }
    }

    /** Download speed through one server in Mbit/s (-1 when it fails). Reads at most 4 MB or 8 seconds. */
    suspend fun speedTest(n: Node): Double = withCore(n, settings, -1.0) { port, _ ->
        runCatching {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
            val c = URL("https://speed.cloudflare.com/__down?bytes=4000000").openConnection(proxy) as HttpURLConnection
            c.connectTimeout = 5000; c.readTimeout = 5000
            try {
                var total = 0L
                var t0 = 0L
                c.inputStream.use { i ->
                    val buf = ByteArray(32 * 1024)
                    val stop = System.nanoTime() + 8_000_000_000L
                    while (System.nanoTime() < stop) {
                        val r = i.read(buf); if (r < 0) break
                        if (t0 == 0L) t0 = System.nanoTime() else total += r
                    }
                }
                val sec = (System.nanoTime() - t0) / 1e9
                if (total <= 0 || sec <= 0) -1.0 else total * 8 / sec / 1e6
            } finally { c.disconnect() }
        }.getOrDefault(-1.0)
    }

    private val delayFallbacks = listOf("http://cp.cloudflare.com/generate_204", "https://www.gstatic.com/generate_204")

    /** Time a request through the local proxy. The configured URL goes first; if it fails fast (blocked or reset) a fallback URL is tried,
     *  so a blocked test URL no longer marks a working server as dead. Best of two requests, so one slow packet can't ruin the number.
     *  A dead server costs about 6.5 s at most. */
    private fun timeThroughProxy(port: Int, url: String): Int {
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port))
        fun hit(u: String, timeout: Int): Int {
            val t0 = System.nanoTime()
            val conn = URL(u).openConnection(proxy) as HttpURLConnection
            conn.connectTimeout = timeout; conn.readTimeout = timeout
            val code = conn.responseCode
            runCatching { conn.inputStream.use { it.readBytes() } }
            return if (code in 200..399) ((System.nanoTime() - t0) / 1_000_000).toInt() else -1
        }
        val deadline = System.nanoTime() / 1_000_000 + 6500
        for (u in (listOf(url) + delayFallbacks).distinct()) {
            val left = (deadline - System.nanoTime() / 1_000_000).toInt()
            if (left < 1500) break
            val first = runCatching { hit(u, minOf(4500, left)) }.getOrDefault(-1)
            if (first < 0) continue
            val warm = runCatching { hit(u, 2000) }.getOrDefault(-1)
            return if (warm >= 0) minOf(first, warm) else first
        }
        return -1
    }

    fun probeProxy(port: Int): Int = runCatching { timeThroughProxy(port, settings.delayUrl) }.getOrDefault(-1)

    suspend fun refreshLiveDelay() {
        if (state != VState.ON || settings.proxyUser.isNotEmpty()) return
        val ms = withContext(Dispatchers.IO) { runCatching { timeThroughProxy(activePort, settings.delayUrl) }.getOrDefault(-1) }
        withContext(Dispatchers.Main) { liveDelay = ms }
    }

    fun noteEngine(e: String) { main.post { activeEngine = e } }

    suspend fun realDelayAll(list: List<Node> = servers.toList()) = withContext(Dispatchers.Main) {
        testRuns++
        try {
            list.forEach { delays.remove(it.id); pings.remove(it.id) }
            // quick TCP check first: a server that does not even accept a connection needs no core and no 9 s wait
            val tcp = HashMap<String, Int>()
            if (settings.resolveOutbound) pingEndpoints(list.filterNot { isUdp(it) }) { same, ms ->
                same.forEach { if (ms < 0) delays[it.id] = -1 else tcp[it.id] = ms }
            }
            val alive = list.filter { delays[it.id] != -1 }.sortedBy { tcp[it.id] ?: 500 }
            val sem = Semaphore(settings.delayConcurrent.coerceIn(1, 16))
            suspend fun pass(l: List<Node>) {
                coroutineScope {
                    l.forEach { n -> launch { delays[n.id] = sem.withPermit { realDelay(n) } } }
                }
            }
            pass(alive)
            // one more try for the failures: a flaky first attempt must not mark a working server as dead
            val failed = alive.filter { delays[it.id] == -1 }
            if (failed.isNotEmpty() && failed.size < alive.size && failed.size <= 6) pass(failed)
        } finally { testRuns-- }
    }

    /** Exit IP + country of the running connection (used for the flag background and the IP label). */
    suspend fun refreshExit() {
        repeat(3) {
            if (state != VState.ON) return
            try {
                val body = withContext(Dispatchers.IO) { httpGet(settings.infoUrl, 8000) }
                val j = JSONObject(body)
                val cc = listOf("country_code", "countryCode", "country").map { j.optString(it) }.firstOrNull { it.length == 2 } ?: ""
                val ip = j.optString("ip")
                withContext(Dispatchers.Main) { exitIp = ip; exitCountry = cc.uppercase() }
                if (ip.isNotEmpty()) return
            } catch (e: Exception) { /* retry */ }
            kotlinx.coroutines.delay(2000)
        }
    }

    fun clearExit() { exitIp = ""; exitCountry = "" }

    suspend fun connectionInfo(): String = withContext(Dispatchers.IO) {
        val body = httpGet(settings.infoUrl, 10000).trim()
        runCatching {
            val j = JSONObject(body)
            listOf(j.optString("ip"), j.optString("country"), j.optString("organization")).filter { it.isNotEmpty() }.joinToString(" · ")
        }.getOrNull()?.ifEmpty { null } ?: body.take(120)
    }

    // ---------- about / update / assets ----------
    fun appVersion(): String = runCatching { ctx!!.packageManager.getPackageInfo(ctx!!.packageName, 0).versionName ?: "?" }.getOrDefault("?")

    fun coreVersion(lib: String): String = runCatching {
        val p = ProcessBuilder(nativeFile(lib).path, "version").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readLine().orEmpty()
        p.destroy()
        out.trim()
    }.getOrDefault("?")

    private var hevTried = false
    private var hevErr: String? = null

    /** Loads libhev-socks5-tunnel once; returns the FIRST error (later attempts only say "previous attempt"). */
    @Synchronized
    fun loadHev(): String? {
        if (!hevTried) {
            hevTried = true
            try {
                System.loadLibrary("hev-socks5-tunnel")
                Class.forName("hev.htproxy.TProxyService")
            } catch (t: Throwable) {
                hevErr = Log.getStackTraceString(t)
            }
        }
        return hevErr
    }

    fun hevStatus(): String = loadHev()?.lineSequence()?.firstOrNull()?.take(160) ?: "OK"

    fun diagnostics(): String {
        val dir = File(ctx!!.applicationInfo.nativeLibraryDir)
        val files = dir.listFiles()?.joinToString(", ") { "${it.name}(${it.length() / 1024}K)" } ?: "?"
        return "ABI: ${Build.SUPPORTED_ABIS.joinToString()}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nlibs: $files\ntun2socks: ${hevStatus()}"
    }

    class UpdateInfo(val version: String, val url: String, val apk: String)
    var updateInfo by mutableStateOf<UpdateInfo?>(null)
    private var updateChecked = false

    /** The APK to download: the one built for this phone's CPU (first match in the phone's own preference order), else the universal one. */
    private fun pickApk(assets: org.json.JSONArray?): String {
        if (assets == null) return ""
        val apks = (0 until assets.length()).map { assets.getJSONObject(it) }.filter { it.optString("name").endsWith(".apk") }
        for (abi in android.os.Build.SUPPORTED_ABIS) {
            val m = apks.firstOrNull { it.optString("name").contains(abi) }
            if (m != null) return m.optString("browser_download_url")
        }
        val a = apks.firstOrNull { it.optString("name").contains("universal") } ?: apks.firstOrNull()
        return a?.optString("browser_download_url") ?: ""
    }

    private fun verParts(v: String) = v.removePrefix("v").split('.', '-', '+').map { it.toIntOrNull() ?: 0 }
    fun isNewer(remote: String, local: String): Boolean {
        val a = verParts(remote); val b = verParts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Silent check (app start, and again after connecting if GitHub was unreachable): shows a dialog only when a newer release exists. */
    suspend fun autoCheckUpdate() {
        if (updateChecked) return
        withContext(Dispatchers.IO) {
            try {
                val j = JSONObject(httpGet("https://api.github.com/repos/$UPDATE_REPO/releases/latest", 10000))
                val tag = j.optString("tag_name").removePrefix("v")
                updateChecked = true
                if (tag.isNotEmpty() && isNewer(tag, appVersion())) updateInfo = UpdateInfo(tag, j.optString("html_url"), pickApk(j.optJSONArray("assets")))
            } catch (e: Exception) { /* offline, or the repo is private: try again later */ }
            Unit
        }
    }

    /** Downloading is left to the browser: an app that installs APKs itself is what Play Protect warns about most. */
    fun startUpdate() {
        val u = updateInfo ?: return
        updateInfo = null
        runCatching {
            ctx!!.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(u.apk.ifEmpty { u.url }))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast(it.message ?: "error") }
    }

    fun cancelUpdate() { updateInfo = null }

    /** Menu > Check for update: a newer release opens the Download / Cancel dialog; otherwise says why not. */
    suspend fun checkUpdate(): String = withContext(Dispatchers.IO) {
        try {
            val j = JSONObject(httpGet("https://api.github.com/repos/$UPDATE_REPO/releases/latest", 10000))
            val tag = j.optString("tag_name").removePrefix("v")
            if (tag.isEmpty()) L("ریلیزی پیدا نشد.", "No release found.", "Релиз не найден.", "未找到发布版本。")
            else if (!isNewer(tag, appVersion())) L("نسخه‌ی شما به‌روزه ($tag).", "You are up to date ($tag).", "У вас последняя версия ($tag).", "已是最新版本（$tag）。")
            else {
                updateInfo = (UpdateInfo(tag, j.optString("html_url"), pickApk(j.optJSONArray("assets"))))
                L("نسخه‌ی جدید $tag پیدا شد.", "New version $tag found.", "Найдена новая версия $tag.", "发现新版本 $tag。")
            }
        } catch (e: Exception) {
            L("بررسی ممکن نشد (${e.message}). ریپازیتوری باید public باشه و Release داشته باشه.", "Could not check (${e.message}). The repo must be public and have a Release.", "Не удалось проверить (${e.message}).", "检查失败（${e.message}）。")
        }
    }

    fun assetFiles(): List<Triple<String, Long, Long>> {
        val d = ctx!!.filesDir
        return listOf("geoip.dat", "geosite.dat").map { n -> File(d, n).let { Triple(n, if (it.exists()) it.length() else -1L, it.lastModified()) } }
    }

    suspend fun updateAssets(baseUrl: String): Int = withContext(Dispatchers.IO) {
        val d = ctx!!.filesDir
        var n = 0
        for (name in listOf("geoip.dat", "geosite.dat")) {
            val proxy = if (state == VState.ON && settings.proxyUser.isEmpty()) Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", activePort)) else Proxy.NO_PROXY
            val c = URL(baseUrl.trimEnd('/') + "/" + name).openConnection(proxy) as HttpURLConnection
            c.connectTimeout = 20000; c.readTimeout = 60000
            if (c.responseCode !in 200..299) error("$name: HTTP ${c.responseCode}")
            val tmp = File(d, "$name.tmp")
            c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (tmp.length() < 1000) error("$name: bad file")
            tmp.copyTo(File(d, name), overwrite = true); tmp.delete()
            n++
        }
        n
    }
}

