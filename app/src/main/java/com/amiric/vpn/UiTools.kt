package com.amiric.vpn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private class Tool(val icon: ImageVector, val title: String, val help: String, val tint: Int, val click: () -> Unit)

@Composable
fun ToolsScreen(a: Actions, nav: Nav) {
    val p = P
    val tints = listOf(p.accent, p.green, p.amber, p.accent2, p.red)
    val tools = listOf(
        Tool(Icons.Default.Refresh, L("اشتراک‌ها", "Subscriptions", "Подписки", "订阅"), L("افزودن، بروزرسانی و حذف", "Add, update and remove", "Добавить, обновить, удалить", "添加、更新、删除"), 2) { nav.open("subs") },
        Tool(GaugeIcon, L("تست سرعت", "Speed test", "Тест скорости", "速度测试"), L("سرعت دانلود هر مسیر رو اندازه بگیر", "Measure the download speed of each route", "Скорость загрузки каждого маршрута", "测量每条线路的下载速度"), 0) { nav.open("speed") },
        Tool(Icons.Default.Search, L("اسکنر SNI", "SNI scanner", "Сканер SNI", "SNI 扫描"), L("ببین خط شما کدوم SNI رو رد می‌کنه", "See which SNI your line lets through", "Какие SNI пропускает ваш провайдер", "查看你的网络放行哪些 SNI"), 1) { nav.open("sni") },
        Tool(Icons.Default.AddCircle, L("ساخت کانفیگ", "Config builder", "Конструктор", "配置生成"), L("کانفیگ رایگان Cloudflare WARP", "A free Cloudflare WARP config", "Бесплатный конфиг Cloudflare WARP", "免费的 Cloudflare WARP 配置"), 2) { nav.open("builder") },
        Tool(ShieldIcon, L("عیب‌یابی", "Health check", "Диагностика", "故障检测"), L("وصله ولی باز نمی‌کنه؟ مرحله‌به‌مرحله چک کن", "Connected but nothing loads? Check step by step", "Подключено, но не грузит? Проверим по шагам", "连上但打不开？逐步检查"), 3) { nav.open("health") },
        Tool(Icons.Default.DateRange, L("مصرف", "Data usage", "Трафик", "流量统计"), L("امروز، این ماه و ۷ روز اخیر", "Today, this month and the last 7 days", "Сегодня, месяц и 7 дней", "今日、本月和最近 7 天"), 0) { nav.open("usage") },
        Tool(Icons.Default.Menu, L("برنامه‌ها", "Per-app", "Приложения", "分应用代理"), L("کدوم برنامه از VPN رد بشه", "Choose which apps use the VPN", "Какие приложения идут через VPN", "选择哪些应用走 VPN"), 1) { nav.open("perapp") },
        Tool(Icons.Default.Share, L("مسیریابی", "Routing", "Маршрутизация", "路由"), L("چی مستقیم بره و چی از سرور", "What goes direct and what through the server", "Что напрямую, а что через сервер", "哪些直连，哪些走代理"), 3) { nav.open("routing") },
        Tool(Icons.Default.LocationOn, L("فایل‌های Geo", "Geo files", "Гео-файлы", "Geo 文件"), L("فهرست سایت‌ها و IPهای هر کشور", "Lists of sites and IPs per country", "Списки сайтов и IP по странам", "按国家划分的域名与 IP 列表"), 0) { nav.open("assets") },
        Tool(Icons.Default.Info, L("گزارش‌ها", "Logs", "Журнал", "日志"), L("پیام‌های هسته و برنامه", "Messages of the core and the app", "Сообщения ядра и приложения", "内核与应用日志"), 1) { nav.open("logs") },
        Tool(Icons.Default.Warning, L("باتری", "Battery", "Батарея", "电池"), L("اجازه بده VPN توی پس‌زمینه بمونه", "Let the VPN stay alive in the background", "Разрешить работу VPN в фоне", "允许 VPN 后台运行"), 2) { a.battery() },
        Tool(Icons.Default.Info, L("پشتیبانی و درباره", "Support & about", "Поддержка", "支持与关于"), L("بازخورد، نسخه و مجوزها", "Feedback, version and licences", "Отзывы, версия и лицензии", "反馈、版本与许可"), 3) { nav.open("about") },
    )
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(L("ابزارها", "Tools", "Утилиты", "工具"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            tools.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { t ->
                        Column(Modifier.weight(1f).fillMaxHeight().squish(onClick = t.click).glass(p).padding(14.dp)) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(tints[t.tint].copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Ic(t.icon, 22, tints[t.tint]) }
                            Gap(10)
                            Text(t.title, color = p.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(t.help, color = p.dim, fontSize = 11.sp, lineHeight = 17.sp)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(BOTTOM_SPACE).navigationBarsPadding())
        }
    }
}

@Composable
private fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), content = content)
}

@Composable
private fun Note(text: String) {
    Text(text, color = P.dim, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

// ---------- data usage ----------
@Composable
fun UsageScreen() {
    val p = P
    val tick = Repo.usageTick
    var confirm by remember { mutableStateOf(false) }
    val month = remember(tick) { Repo.usageMonth() }
    val days = remember(tick) { (6 downTo 0).map { it to Repo.usageDay(it) } }
    PageColumn {
        GlassCard {
            Row(Modifier.fillMaxWidth().padding(18.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(L("امروز", "Today", "Сегодня", "今日"), color = p.dim, fontSize = 12.sp)
                    Text(fmtBytes(days.last().second), color = p.txt, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = ltr)
                }
                Column(Modifier.weight(1f)) {
                    Text(L("این ماه", "This month", "Этот месяц", "本月"), color = p.dim, fontSize = 12.sp)
                    Text(fmtBytes(month), color = p.accent, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = ltr)
                }
            }
        }
        SectionTitle(L("۷ روز اخیر", "Last 7 days", "Последние 7 дней", "最近 7 天"))
        GlassCard {
            val max = maxOf(1L, days.maxOf { it.second })
            Column(Modifier.padding(16.dp)) {
                days.reversed().forEach { (back, bytes) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (back == 0) L("امروز", "Today", "Сегодня", "今天") else L("$back روز قبل", "$back d ago", "$back дн. назад", "$back 天前"), color = p.dim, fontSize = 12.sp, modifier = Modifier.width(78.dp))
                        Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(p.line)) {
                            Box(Modifier.fillMaxWidth(bytes.toFloat() / max).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(p.accent, p.accent2))))
                        }
                        Text(fmtBytes(bytes), color = p.txt, fontSize = 12.sp, style = ltr, modifier = Modifier.padding(start = 10.dp).width(72.dp))
                    }
                }
            }
        }
        Note(L("فقط ترافیکی که از تونل VPN این برنامه رد شده شمرده می‌شه (حالت VPN).", "Only traffic through this app's VPN tunnel is counted (VPN mode).",
            "Считается только трафик через VPN-туннель этого приложения.", "仅统计经过本应用 VPN 隧道的流量（VPN 模式）。"))
        Row(Modifier.padding(horizontal = 20.dp)) { Btn(L("پاک کردن آمار", "Reset statistics", "Сбросить статистику", "清除统计"), filled = false) { confirm = true } }
    }
    if (confirm) ConfirmDialog(L("آمار مصرف پاک بشه؟", "Reset the usage statistics?", "Сбросить статистику?", "清除流量统计？"), { Repo.clearUsage(); confirm = false }, { confirm = false })
}

// ---------- speed test per route ----------
private object SpeedState {
    var results by mutableStateOf(mapOf<String, Double>())
    var current by mutableStateOf("")
    var job: Job? = null
}

@Composable
fun SpeedScreen() {
    val p = P
    val scope = rememberCoroutineScope()
    val selected = Repo.selected()
    // the chosen server first, then the five with the best ping
    val list = (listOfNotNull(selected) + Repo.servers.filter { (Repo.delays[it.id] ?: Repo.pings[it.id] ?: -1) >= 0 }
        .sortedBy { Repo.delays[it.id] ?: Repo.pings[it.id] }.take(5)).distinctBy { it.id }
    val running = SpeedState.current.isNotEmpty()
    fun start(nodes: kotlin.collections.List<Node>) {
        SpeedState.job?.cancel()
        SpeedState.job = scope.launch {
            try { for (n in nodes) { SpeedState.current = n.id; val v = Repo.speedTest(n); SpeedState.results = SpeedState.results + (n.id to v) } }
            finally { SpeedState.current = "" }
        }
    }
    PageColumn {
        Note(L("هر تست حدود ۴ مگابایت از خود سرور دانلود می‌کنه (از حجمت کم می‌شه).", "Each test downloads about 4 MB through the server (it counts against your traffic).",
            "Каждый тест скачивает около 4 МБ через сервер.", "每次测试经服务器下载约 4 MB（计入流量）。"))
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(L("تست همه‌ی این‌ها", "Test these", "Проверить все", "全部测试"), enabled = !running && list.isNotEmpty()) { start(list) }
            if (running) Btn(L("توقف", "Stop", "Стоп", "停止"), filled = false) { SpeedState.job?.cancel() }
        }
        if (list.isEmpty()) Note(L("اول یک سرور انتخاب کن یا پینگ بگیر.", "Choose a server or run a ping test first.", "Сначала выберите сервер или проверьте пинг.", "请先选择节点或测试延迟。"))
        val best = SpeedState.results.filterKeys { id -> list.any { it.id == id } }.values.maxOrNull() ?: 0.0
        list.forEach { n ->
            val v = SpeedState.results[n.id]
            GlassCard {
                Column(Modifier.clickable(enabled = !running) { start(listOf(n)) }.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FlagBadge(flagCode(leadingFlag(n.name)), 34)
                        Text(stripFlags(n.name).ifEmpty { n.host }, color = p.txt, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                        Text(when {
                            SpeedState.current == n.id -> "…"
                            v == null -> L("بزن", "Tap", "Нажми", "点按")
                            v < 0 -> L("ناموفق", "Failed", "Ошибка", "失败")
                            else -> "%.1f Mbps".format(v)
                        }, color = if (v != null && v < 0) p.red else p.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = ltr)
                    }
                    if (SpeedState.current == n.id) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp), color = p.accent, trackColor = p.line)
                    else if (v != null && v > 0 && best > 0) Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(5.dp).clip(CircleShape).background(p.line)) {
                        Box(Modifier.fillMaxWidth((v / best).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(p.accent, p.accent2))))
                    }
                }
            }
        }
    }
}

// ---------- SNI scanner ----------
private const val SNI_DEFAULT = "www.speedtest.net\nwww.cloudflare.com\nwww.microsoft.com\nwww.apple.com\nwww.google.com\ncdn.jsdelivr.net\nwww.samsung.com\nwww.digikala.com\nwww.aparat.com\nchatgpt.com"

private object SniState {
    var ip by mutableStateOf("104.16.132.229")
    var names by mutableStateOf(SNI_DEFAULT)
    var results by mutableStateOf(listOf<Pair<String, Int>>())
    var total by mutableStateOf(0)
    var job: Job? = null
    var busy by mutableStateOf(false)
}

@Composable
fun SniScreen() {
    val p = P
    val scope = rememberCoroutineScope()
    val node = Repo.selected()
    val canApply = node != null && node.proto in listOf("vless", "vmess", "trojan") && node.security == "tls"
    fun start() {
        val names = SniState.names.split('\n', ',', ' ').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(60)
        val ip = SniState.ip.trim()
        if (names.isEmpty() || ip.isEmpty()) return
        SniState.job?.cancel()
        SniState.results = emptyList(); SniState.total = names.size
        SniState.job = scope.launch {
            SniState.busy = true
            try {
                val gate = Semaphore(8)
                coroutineScope {
                    names.map { name ->
                        async {
                            val ms = gate.withPermit { withContext(Dispatchers.IO) { Repo.sniProbe(ip, name) } }
                            SniState.results = (SniState.results + (name to ms)).sortedBy { if (it.second < 0) Int.MAX_VALUE else it.second }
                        }
                    }.awaitAll()
                }
            } finally { SniState.busy = false }
        }
    }
    PageColumn {
        Note(L("برای هر اسم یک دست‌دادن TLS با این IP انجام می‌شه (بدون VPN، روی خط خودت). اسمی که جواب بده از فیلتر رد می‌شه. SNI رو فقط برای سرورهای پشت CDN عوض کن.",
            "A TLS handshake with this IP is made for every name (outside the VPN, on your own line). A name that answers gets through the filter. Change the SNI only for servers behind a CDN.",
            "Для каждого имени выполняется TLS-рукопожатие с этим IP (мимо VPN). Ответившее имя проходит фильтр. Меняйте SNI только для серверов за CDN.",
            "用每个域名与该 IP 做一次 TLS 握手（不经 VPN）。有响应的域名可通过过滤。仅对 CDN 后的节点修改 SNI。"))
        GlassCard {
            Column(Modifier.padding(14.dp)) {
                OutlinedTextField(SniState.ip, { SniState.ip = it }, label = { Text("IP") }, singleLine = true, textStyle = ltr, modifier = Modifier.fillMaxWidth())
                Gap(8)
                OutlinedTextField(SniState.names, { SniState.names = it }, label = { Text("SNI") }, textStyle = ltr, maxLines = 5, modifier = Modifier.fillMaxWidth())
                Gap(10)
                Btn(if (SniState.busy) L("توقف", "Stop", "Стоп", "停止") else L("شروع اسکن", "Start scan", "Начать", "开始扫描")) { if (SniState.busy) SniState.job?.cancel() else start() }
                if (SniState.busy) {
                    val pct = if (SniState.total > 0) SniState.results.size * 100 / SniState.total else 0
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp), color = p.accent, trackColor = p.line)
                    Text("$pct%", color = p.dim, fontSize = 11.sp)
                }
            }
        }
        SniState.results.forEach { (name, ms) ->
            GlassCard {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic(if (ms >= 0) Icons.Default.Check else Icons.Default.Close, 18, if (ms >= 0) p.green else p.red)
                    Text(name, color = p.txt, fontSize = 13.sp, style = ltr, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                    if (ms >= 0) Text("$ms ms", color = p.green, fontSize = 12.sp, style = ltr, modifier = Modifier.padding(end = 8.dp))
                    if (ms >= 0 && canApply) Pill(L("استفاده", "Use", "Взять", "使用")) {
                        node?.let { Repo.replaceNode(it, it.copy(sni = name, raw = "")) }
                        Repo.toast(L("SNI سرور انتخابی عوض شد", "SNI of the selected server changed", "SNI выбранного сервера изменён", "已修改当前节点的 SNI"))
                    }
                }
            }
        }
    }
}

// ---------- config builder (Cloudflare WARP) ----------
@Composable
fun BuilderScreen(nav: Nav) {
    val p = P
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    PageColumn {
        GlassCard {
            Column(Modifier.padding(18.dp)) {
                Text("Cloudflare WARP", color = p.txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Gap(8)
                Text(L("یک حساب رایگان WARP می‌سازه و به‌صورت سرور WireGuard به لیستت اضافه می‌کنه (با هسته‌ی sing-box اجرا می‌شه). آی‌پی کشور رو عوض نمی‌کنه و در بعضی اینترنت‌ها WireGuard بسته‌ست.",
                    "Creates a free WARP account and adds it to your list as a WireGuard server (runs on the sing-box core). It does not change your country, and some networks block WireGuard.",
                    "Создаёт бесплатный аккаунт WARP и добавляет его как сервер WireGuard (ядро sing-box). Страна не меняется; в некоторых сетях WireGuard заблокирован.",
                    "创建免费的 WARP 账户，并作为 WireGuard 节点添加（使用 sing-box 内核）。不会改变你的国家，部分网络会屏蔽 WireGuard。"),
                    color = p.dim, fontSize = 13.sp, lineHeight = 21.sp)
                Gap(12)
                Btn(if (busy) L("در حال ساخت…", "Building…", "Создаю…", "生成中…") else L("بساز و اضافه کن", "Build and add", "Создать и добавить", "生成并添加"), enabled = !busy) {
                    busy = true; error = ""
                    scope.launch {
                        try {
                            Repo.addNode(Repo.buildWarp())
                            Repo.toast(L("WARP اضافه و انتخاب شد", "WARP added and selected", "WARP добавлен и выбран", "WARP 已添加并选中"))
                            nav.tab(0)
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { error = e.message ?: "error" }
                        finally { busy = false }
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp).height(3.dp), color = p.accent, trackColor = p.line)
                if (error.isNotEmpty()) Text(L("ساخته نشد: ", "Failed: ", "Не удалось: ", "失败：") + error + "\n" +
                    L("اگه سرویس Cloudflare بسته‌ست، اول با Direct یا یک سرور وصل شو و دوباره بزن.", "If Cloudflare is blocked, connect first (Direct or a server) and try again.",
                        "Если Cloudflare заблокирован, сначала подключитесь и повторите.", "若 Cloudflare 被屏蔽，请先连接后重试。"), color = p.red, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

// ---------- health check ----------
private enum class Mark { OK, WARN, FAIL }
private class Check(val mark: Mark, val title: String, val detail: String)

private object Health {
    var results by mutableStateOf(listOf<Check>())
    var percent by mutableStateOf(-1)          // -1 = never run
    var busy by mutableStateOf(false)
}

@Composable
fun HealthScreen() {
    val p = P
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun run() {
        if (Health.busy) return
        scope.launch {
            Health.busy = true; Health.results = emptyList(); Health.percent = 0
            val steps = 6
            var done = 0
            fun add(c: Check) { Health.results = Health.results + c; done++; Health.percent = done * 100 / steps }
            try {
                val hev = withContext(Dispatchers.IO) { Repo.loadHev() }
                add(Check(if (hev == null) Mark.OK else Mark.FAIL, L("تونل (tun2socks)", "Tunnel (tun2socks)", "Туннель (tun2socks)", "隧道 (tun2socks)"),
                    if (hev == null) L("سالمه", "Working", "Работает", "正常") else L("بارگذاری نشد؛ نسخه‌ی مخصوص گوشیت (یا universal) رو نصب کن.", "Did not load; install the build for your phone (or universal).", "Не загрузился; установите сборку для вашего телефона.", "加载失败，请安装适合本机的版本。")))

                val node = Repo.selected()
                val engine = Repo.settings.engine
                val ver = withContext(Dispatchers.IO) { Repo.coreVersion(if (engine == "xray") "libxray.so" else "libsingbox.so") }
                add(Check(if (ver != "?" && ver.isNotEmpty()) Mark.OK else Mark.FAIL, L("هسته", "Core", "Ядро", "内核"), ver))

                val geo = Repo.geoAvailable()
                add(Check(if (geo) Mark.OK else Mark.WARN, L("فایل‌های Geo", "Geo files", "Гео-файлы", "Geo 文件"),
                    if (geo) L("نصبن", "Installed", "Установлены", "已安装") else L("نصب نیستن؛ مسدودسازی تبلیغ و قوانین ایران با Xray کامل کار نمی‌کنه.", "Not installed; ad blocking and Iran rules are limited with Xray.", "Не установлены; блокировка рекламы и правила ограничены.", "未安装；广告拦截与伊朗规则受限。")))

                val ms = if (node == null) -1 else Repo.realDelay(node)
                add(Check(if (ms >= 0) Mark.OK else Mark.FAIL, L("سرور انتخابی", "Selected server", "Выбранный сервер", "当前节点"), when {
                    node == null -> L("هیچ سروری انتخاب نشده.", "No server chosen.", "Сервер не выбран.", "未选择节点。")
                    ms >= 0 -> "$ms ms"
                    else -> L("جواب نداد: سرور خاموشه، منقضی شده یا خطت بسته‌ش کرده. سرور دیگه‌ای امتحان کن.", "No answer: the server is down, expired or blocked on your line. Try another one.", "Нет ответа: сервер выключен, истёк или заблокирован. Попробуйте другой.", "无响应：节点已关闭、过期或被屏蔽，请换一个。")
                }))

                if (Repo.state == VState.ON && Repo.settings.proxyUser.isEmpty()) {
                    val t = withContext(Dispatchers.IO) { Repo.probeProxy(Repo.activePort) }
                    add(Check(if (t >= 0) Mark.OK else Mark.FAIL, L("اینترنت از داخل تونل", "Internet through the tunnel", "Интернет через туннель", "隧道内联网"),
                        if (t >= 0) "$t ms" else L("تونل وصله ولی چیزی رد نمی‌شه: سرور رو عوض کن یا هسته‌ی دیگه رو امتحان کن.", "The tunnel is up but nothing passes: change the server or try the other core.", "Туннель есть, но трафик не идёт: смените сервер или ядро.", "隧道已建立但无法通行：请换节点或换内核。")))
                } else add(Check(Mark.WARN, L("اینترنت از داخل تونل", "Internet through the tunnel", "Интернет через туннель", "隧道内联网"),
                    L("برای این تست اول وصل شو.", "Connect first to test this.", "Сначала подключитесь.", "请先连接再测试。")))

                val free = batteryUnrestricted(ctx)
                add(Check(if (free) Mark.OK else Mark.WARN, L("اجرا در پس‌زمینه", "Background use", "Работа в фоне", "后台运行"),
                    if (free) L("آزاده", "Unrestricted", "Без ограничений", "不受限制") else L("گوشی ممکنه VPN رو بخوابونه؛ از ابزار «باتری» اجازه بده.", "The phone may stop the VPN; allow it in the Battery tool.", "Телефон может остановить VPN; разрешите в разделе «Батарея».", "系统可能停止 VPN，请在“电池”中允许。")))
            } finally { Health.busy = false }
        }
    }
    PageColumn {
        GlassCard {
            Column(Modifier.padding(18.dp)) {
                val pct = Health.percent.coerceAtLeast(0)
                Text("$pct%", color = p.accent, fontSize = 34.sp, fontWeight = FontWeight.Bold, style = ltr)
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).height(5.dp), color = p.accent, trackColor = p.line)
                Btn(if (Health.busy) L("در حال بررسی…", "Checking…", "Проверяю…", "检测中…") else L("شروع بررسی", "Run the check", "Проверить", "开始检测"), enabled = !Health.busy) { run() }
            }
        }
        Health.results.forEach { c ->
            val col = when (c.mark) { Mark.OK -> p.green; Mark.WARN -> p.amber; Mark.FAIL -> p.red }
            GlassCard {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ic(when (c.mark) { Mark.OK -> Icons.Default.Check; Mark.WARN -> Icons.Default.Warning; Mark.FAIL -> Icons.Default.Close }, 22, col)
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Text(c.title, color = p.txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(c.detail, color = p.dim, fontSize = 12.sp, lineHeight = 19.sp)
                    }
                }
            }
        }
    }
}
