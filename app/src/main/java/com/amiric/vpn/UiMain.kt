package com.amiric.vpn

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- flags ----------
fun flagOf(code: String): String =
    if (code.length == 2) code.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("") else ""

private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF

fun leadingFlag(name: String): String {
    var i = 0
    while (i < name.length) {
        val cp = name.codePointAt(i)
        val n = Character.charCount(cp)
        if (isRegional(cp) && i + n < name.length) {
            val cp2 = name.codePointAt(i + n)
            if (isRegional(cp2)) return String(Character.toChars(cp)) + String(Character.toChars(cp2))
        }
        i += n
    }
    return ""
}

/** Display name: no flag letters, and no pictographs (they render at random sizes next to text). */
fun stripFlags(name: String): String {
    val sb = StringBuilder()
    var i = 0
    while (i < name.length) {
        val cp = name.codePointAt(i)
        val pictograph = isRegional(cp) || cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF || cp == 0xFE0F || cp == 0x20E3 || cp == 0x200D
        if (!pictograph) sb.appendCodePoint(cp)
        i += Character.charCount(cp)
    }
    return sb.toString().trim()
}

private fun fmtDate(sec: Long): String = if (sec <= 0) "∞" else SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(sec * 1000))

// readable on top of any flag
private val shadowStyle = TextStyle(shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 8f))
private val hostStyle = TextStyle(textDirection = TextDirection.Ltr, shadow = Shadow(Color(0xCC000000), Offset(0f, 2f), 8f))

// ---------- app shell ----------
@Composable
fun AmiricApp(a: Actions) {
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("main") }
    var busy by remember { mutableStateOf(false) }
    var addSub by remember { mutableStateOf(false) }
    var delAll by remember { mutableStateOf(false) }
    val drawer = rememberDrawerState(DrawerValue.Closed)

    fun task(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { Repo.toast(block()) } catch (e: Exception) { Repo.toast(e.message ?: "error") }
            busy = false
        }
    }
    fun go(s: String) {
        if (screen == "settings" && s != "settings" && Repo.dirty) { Repo.dirty = false; a.reconnect() }
        screen = s
    }

    BackHandler(enabled = screen != "main" || drawer.isOpen) {
        if (drawer.isOpen) scope.launch { drawer.close() } else go("main")
    }

    if (screen == "main") {
        ModalNavigationDrawer(
            drawerState = drawer,
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = P.panel) {
                    Column(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("AmiricNG", color = P.txt, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    @Composable
                    fun Item(icon: ImageVector, text: String, click: () -> Unit) {
                        Row(Modifier.fillMaxWidth().clickable { scope.launch { drawer.close() }; click() }.padding(horizontal = 22.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Ic(icon, 22, P.dim, Modifier.padding(end = 18.dp))
                            Text(text, color = P.txt, fontSize = 16.sp)
                        }
                    }
                    Item(Icons.Default.Star, L("اشتراک‌ها", "Subscriptions")) { go("subs") }
                    Item(Icons.Default.Person, L("تنظیمات هر برنامه", "Per-app settings")) { go("perapp") }
                    Item(Icons.Default.Place, L("تنظیمات مسیریابی", "Routing Settings")) { go("routing") }
                    Item(Icons.Default.Build, L("فایل‌های دارایی (Geo)", "Asset files")) { go("assets") }
                    Item(Icons.Default.SettingsIcon, L("تنظیمات", "Settings")) { go("settings") }
                    HorizontalDivider(color = P.line)
                    Item(Icons.Default.List, L("لاگ", "Logcat")) { go("logs") }
                    Item(Icons.Default.Refresh, L("بررسی آپدیت", "Check for update")) { task { Repo.checkUpdate() } }
                    Item(Icons.Default.KeyboardArrowDown, L("پشتیبان‌گیری", "Backup")) { a.backup() }
                    Item(Icons.Default.KeyboardArrowUp, L("بازیابی", "Restore")) { a.restore() }
                    Item(Icons.Default.Info, L("درباره", "About")) { go("about") }
                }
            },
        ) {
            MainScreen(a, ::task, openDrawer = { scope.launch { drawer.open() } }, openLogs = { go("logs") },
                onAddSub = { addSub = true }, onDeleteAll = { delAll = true })
        }
    } else {
        Scaffold(
            containerColor = P.bg,
            topBar = {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IcBtn(Icons.AutoMirrored.Filled.ArrowBack, P.txt, 24) { go("main") }
                    Text(
                        when (screen) {
                            "subs" -> L("اشتراک‌ها", "Subscriptions"); "perapp" -> L("تنظیمات هر برنامه", "Per-app settings")
                            "routing" -> L("تنظیمات مسیریابی", "Routing Settings"); "assets" -> L("فایل‌های دارایی", "Asset files")
                            "settings" -> L("تنظیمات", "Settings"); "logs" -> L("لاگ", "Logcat"); else -> L("درباره", "About")
                        },
                        color = P.txt, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (screen) {
                    "subs" -> SubsScreen()
                    "perapp" -> PerAppScreen()
                    "routing" -> RoutingScreen()
                    "assets" -> AssetsScreen()
                    "settings" -> SettingsScreen(a)
                    "logs" -> LogsScreen()
                    else -> AboutScreen(a)
                }
            }
        }
    }

    if (addSub) PromptDialog(L("افزودن سابسکریپشن", "Add subscription"), listOf(L("نام", "Name"), "URL"), listOf("", ""),
        { v -> addSub = false; task { val n = Repo.addSub(v[0], v[1]); L("$n سرور اضافه شد", "$n servers added") } }, { addSub = false })
    if (delAll) ConfirmDialog(L("همه‌ی سرورها حذف بشن؟", "Delete all servers?"),
        { Repo.servers.clear(); Repo.selectedId = ""; Repo.save(); delAll = false }, { delAll = false })
}

// ---------- Windscribe-style main screen ----------
@Composable
private fun MainScreen(
    a: Actions, task: (suspend () -> String) -> Unit, openDrawer: () -> Unit, openLogs: () -> Unit,
    onAddSub: () -> Unit, onDeleteAll: () -> Unit,
) {
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val s = Repo.state
    val node = Repo.selected()
    var view by remember { mutableStateOf("all") }          // all | fav
    var search by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(false) }
    var group by remember { mutableStateOf("__all") }
    var editing by remember { mutableStateOf<Node?>(null) }
    var deleting by remember { mutableStateOf<Node?>(null) }
    var plusMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var infoDlg by remember { mutableStateOf(false) }
    var subInfo by remember { mutableStateOf<Sub?>(null) }
    var scanner by remember { mutableStateOf(false) }
    var qrShow by remember { mutableStateOf<Pair<String, String>?>(null) }     // title to text
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val ctx = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) task { val n = QrCodec.importFromUri(ctx, uri); L("$n سرور اضافه شد", "$n servers added") }
    }

    LaunchedEffect(s) {
        if (s == VState.ON) {
            Repo.refreshExit()
            Repo.refreshLiveDelay()
            while (true) { now = System.currentTimeMillis(); delay(1000) }
        } else { Repo.clearExit(); Repo.liveDelay = -1 }
    }
    val sec = if (s == VState.ON) ((now - Repo.since) / 1000).coerceAtLeast(0) else 0
    val time = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%02d:%02d".format(sec / 60, sec % 60)

    val counts = Repo.servers.groupingBy { it.sub }.eachCount()
    val groups = buildList {
        if (Repo.settings.showAllTab) add(Triple("__all", L("همه", "All"), Repo.servers.size))
        Repo.subs.forEach { add(Triple(it.id, it.title.ifEmpty { it.name }, counts[it.id] ?: 0)) }
        if (Repo.servers.any { it.sub == "" }) add(Triple("", L("دستی", "Manual"), counts[""] ?: 0))
    }
    val g = if (groups.any { it.first == group }) group else (groups.firstOrNull()?.first ?: "__all")
    val curSub = Repo.subs.firstOrNull { it.id == g }
    val list = Repo.servers.filter {
        (g == "__all" || it.sub == g) && (view != "fav" || it.fav) &&
            (q.isBlank() || it.name.contains(q, true) || it.host.contains(q, true))
    }

    val cc = if (s == VState.ON && Repo.exitCountry.isNotEmpty()) Repo.exitCountry.lowercase() else (node?.let { flagCode(leadingFlag(it.name)) } ?: "")
    val pillColor = when (s) { VState.ON -> P.green; VState.CONNECTING -> P.amber; else -> P.dim }
    val ring = when (s) { VState.ON -> P.green; VState.CONNECTING -> P.amber; else -> P.dim }
    val ringAnim by animateColorAsState(ring, tween(300), label = "ring")
    // the pulse only exists while connecting, so nothing animates (or recomposes) when idle
    val pulse: State<Float>? = if (s == VState.CONNECTING) {
        rememberInfiniteTransition(label = "pulse").animateFloat(1f, 1.07f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulseS")
    } else null

    // Tests: one at a time - starting a new one cancels the old one instead of overlapping with it.
    fun runTest(done: String, block: suspend () -> Unit) {
        Repo.testJob?.cancel()
        Repo.testJob = scope.launch {
            try { block(); if (done.isNotEmpty()) Repo.toast(done) } catch (e: CancellationException) { throw e } catch (e: Exception) { Repo.toast(e.message ?: "error") }
        }
    }
    // Tests every server of the current tab, picks the one with the lowest delay and connects to it (or switches to it when already connected).
    fun connectBest(l: List<Node>) {
        if (l.isEmpty()) { Repo.toast(L("سروری برای تست نیست.", "No servers to test.")); return }
        Repo.testJob?.cancel()
        Repo.testJob = scope.launch {
            try {
                Repo.toast(L("در حال پیدا کردن بهترین سرور...", "Finding the best server..."))
                val (best, ms) = Repo.findBest(l) ?: error(L("هیچ سروری جواب نداد.", "No server responded."))
                Repo.selectedId = best.id
                Repo.save()
                if (Repo.state == VState.OFF) a.toggle() else a.reconnect()
                val nm = stripFlags(best.name).ifEmpty { best.host }
                Repo.toast(L("بهترین سرور: $nm ($ms ms)", "Best server: $nm ($ms ms)"))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Repo.toast(e.message ?: "error") }
        }
    }
    // update check: on start, and again once connected in case GitHub was unreachable before
    LaunchedEffect(s) { if (s == VState.OFF || s == VState.ON) Repo.autoCheckUpdate() }
    LaunchedEffect(Unit) {
        if (Repo.settings.autoPing && !Repo.autoPingDone && Repo.servers.isNotEmpty()) {
            Repo.autoPingDone = true
            runTest("") { Repo.realDelayAll(Repo.servers.toList()) }
        }
    }

    // Core switch + ping/speed rows slide away when the list is scrolled down (like a collapsing toolbar).
    val listState = rememberLazyListState()
    var hideTop by remember { mutableStateOf(false) }
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -10f) hideTop = true else if (available.y > 10f) hideTop = false
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }.collect { if (it) hideTop = false }
    }
    val extras = !collapsed && !(hideTop && list.size > 6)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxSize().background(P.bg).navigationBarsPadding().nestedScroll(nested)) {
            // ---------------- header: the country flag is the background, the power button sits in the middle ----------------
            Box(Modifier.fillMaxWidth().then(if (P.bg == Color.Transparent) Modifier else Modifier.background(Color(0xFF01132F)))) {
                if (cc.isNotEmpty()) {
                    FlagImage(cc, Modifier.matchParentSize(), ContentScale.Crop)
                    // dark veil: the white texts stay readable on any flag, and the flag fades into the page colour at the bottom
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x66000A1E), Color(0x8C000A1E), Color(0xE601132F)))))
                }
                Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp).padding(bottom = 4.dp)) {
                    Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = openDrawer), contentAlignment = Alignment.CenterStart) {
                            Ic(Icons.Default.Menu, 26, Color.White)
                        }
                        Image(painterResource(R.drawable.logo), null, Modifier.padding(start = 4.dp).size(28.dp))
                        Text("AmiricNG", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, style = shadowStyle, modifier = Modifier.padding(start = 8.dp))
                    }

                    // core switch (Xray / sing-box, small pills) + exit IP
                    AnimatedVisibility(extras) {
                        Row(Modifier.padding(top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf("xray" to "Xray", "singbox" to "sing-box").forEach { (id, label) ->
                                val on = Repo.settings.engine == id
                                Text(label, color = if (on) P.onAccent else Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(end = 5.dp).clip(RoundedCornerShape(11.dp))
                                        .background(if (on) P.accent else Color(0x40000000))
                                        .clickable { if (!on) { updSettings { it.copy(engine = id) }; Repo.dirty = false; a.reconnect() } }
                                        .padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                            if (s == VState.ON && Repo.activeEngine.isNotEmpty() && Repo.activeEngine != Repo.settings.engine)
                                Text("→ ${if (Repo.activeEngine == "xray") "Xray" else "sing-box"}", color = P.amber, fontSize = 11.sp, modifier = Modifier.padding(end = 5.dp))
                            Spacer(Modifier.weight(1f))
                            Text(if (s == VState.ON) Repo.exitIp.ifEmpty { "…" } else "—", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, style = shadowStyle)
                        }
                    }

                    // hero: bypass switch (left) | power button (centre, where the flag used to be)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(L("عبور ایران", "IRAN BYPASS"), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, style = shadowStyle)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AmiricSwitch(checked = Repo.settings.routePreset == "bypass_ir", onCheckedChange = { on ->
                                    updSettings { it.copy(routePreset = if (on) "bypass_ir" else "global") }; Repo.dirty = false; a.reconnect()
                                })
                                IcBtn(Icons.Default.Info, Color.White.copy(alpha = 0.85f), 20) { infoDlg = true }
                            }
                        }
                        // power button: octagon like the logo, white disc, status-coloured border
                        Box(
                            Modifier.size(96.dp).graphicsLayer { val k = pulse?.value ?: 1f; scaleX = k; scaleY = k }.border(3.dp, ringAnim, OctagonShape).padding(6.dp).clip(OctagonShape).background(Color.White).clickable(onClick = a.toggle),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(38.dp)) {
                                val sw = 5.dp.toPx()
                                val c = Color(0xFF01132F)
                                drawArc(c, -60f, 300f, false, topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
                                drawLine(c, Offset(size.width / 2, sw / 2), Offset(size.width / 2, size.height * 0.48f), sw, StrokeCap.Round)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    }

                    // status, server address, its ping and (when connected) time + traffic - no protocol and no config name any more
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(when (s) { VState.ON -> "ON"; VState.CONNECTING -> "···"; else -> "OFF" }, color = pillColor, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x55000000)).border(1.dp, pillColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 13.dp, vertical = 3.dp))
                        Text(
                            node?.host ?: L("یک سرور انتخاب کن", "Select a location"),
                            color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = hostStyle, modifier = Modifier.padding(top = 6.dp),
                        )
                        // ping right under the address: live while connected, otherwise the last test result of this server
                        val ping: Int? = if (s == VState.ON) Repo.liveDelay.takeIf { it >= 0 } else node?.let { Repo.delays[it.id] ?: Repo.pings[it.id] }
                        val pingTxt = when {
                            ping != null && ping >= 0 -> "$ping ms"
                            s == VState.ON -> "ping —"
                            ping == -3 -> "UDP"
                            ping != null -> "timeout"
                            else -> " "
                        }
                        val pingCol = when {
                            s == VState.ON && ping == null -> P.amber
                            ping == null || ping == -3 -> Color.White.copy(alpha = 0.8f)
                            ping < 0 || ping > 800 -> P.red
                            ping > 300 -> P.amber
                            else -> P.green
                        }
                        Text(pingTxt, color = pingCol, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = shadowStyle,
                            modifier = Modifier.padding(top = 1.dp).clickable(enabled = s == VState.ON) { scope.launch { Repo.refreshLiveDelay() } })
                        AnimatedVisibility(extras) {
                            if (s == VState.ON) Text("↓ ${fmtSpeed(Repo.downBps)}   ↑ ${fmtSpeed(Repo.upBps)}   $time", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, style = shadowStyle, modifier = Modifier.padding(top = 2.dp))
                            else if (s == VState.CONNECTING) Text(Repo.note.ifEmpty { L("در حال اتصال...", "Connecting...") }, color = P.amber, fontSize = 12.sp, style = shadowStyle, modifier = Modifier.padding(top = 2.dp))
                        }
                    }

                    // quick icons, centred
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        val icons = listOf(
                            Icons.Default.Place to "all",
                            (if (view == "fav") Icons.Default.Favorite else Icons.Default.FavoriteBorder) to "fav",
                            Icons.Default.List to "log",
                            Icons.Default.Search to "search",
                            (if (collapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp) to "collapse",
                        )
                        icons.forEach { (ic, id) ->
                            val on = (id == "all" && view == "all") || (id == "fav" && view == "fav") || (id == "search" && search)
                            Box(Modifier.padding(horizontal = 2.dp).size(38.dp).clip(CircleShape).background(if (on) Color(0x44FFFFFF) else Color.Transparent)
                                .clickable {
                                    when (id) {
                                        "all" -> view = "all"
                                        "fav" -> view = if (view == "fav") "all" else "fav"
                                        "log" -> openLogs()
                                        "search" -> { search = !search; if (!search) q = "" }
                                        else -> collapsed = !collapsed
                                    }
                                }, contentAlignment = Alignment.Center) { Ic(ic, 21, if (on) Color.White else Color.White.copy(alpha = 0.75f)) }
                        }
                    }
                }
            }
            HorizontalDivider(color = P.line)
            // thin white line while a subscription is updating (or a ping test is running)
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                if (Repo.subBusy > 0 || Repo.testing) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.Transparent)
            }

            // ---------------- locations ----------------
            if (search) OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, label = { Text(L("جستجوی سرور", "Search locations")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp))

            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 2.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (view == "fav") L("موردعلاقه‌ها", "FAVOURITES") else L("همه‌ی سرورها", "ALL LOCATIONS"), color = P.dim, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(16.dp).background(P.line))
                Text("${list.size}", color = P.dim, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                IcBtn(BoltIcon, P.amber, 24) { connectBest(list) }
                Box {
                    IcBtn(Icons.Default.Add, P.txt, 24) { plusMenu = true }
                    DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                        DropdownMenuItem(text = { Text(L("وارد کردن از کلیپ‌بورد", "Import from clipboard")) }, onClick = {
                            plusMenu = false
                            task { val n = Repo.importText(clip.getText()?.text ?: ""); L("$n سرور اضافه شد", "$n servers added") }
                        })
                        DropdownMenuItem(text = { Text(L("اسکن QR با دوربین", "Scan QR with camera")) }, onClick = { plusMenu = false; scanner = true })
                        DropdownMenuItem(text = { Text(L("QR از گالری", "QR code from gallery")) }, onClick = { plusMenu = false; pickImage.launch("image/*") })
                        DropdownMenuItem(text = { Text(L("افزودن سابسکریپشن", "Add subscription")) }, onClick = { plusMenu = false; onAddSub() })
                    }
                }
                Box {
                    IcBtn(Icons.Default.MoreVert, P.txt, 24) { moreMenu = true }
                    DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                        if (Repo.testing) DropdownMenuItem(text = { Text(L("توقف تست", "Stop test")) }, onClick = { moreMenu = false; Repo.testJob?.cancel() })
                        DropdownMenuItem(text = { Text(L("تست پینگ TCP همه", "TCP ping all")) }, onClick = {
                            moreMenu = false; if (Repo.servers.isNotEmpty()) runTest(L("پینگ تموم شد", "Ping finished")) { Repo.pingAll() }
                        })
                        DropdownMenuItem(text = { Text(L("تست تأخیر واقعی همه", "Real delay test all")) }, onClick = {
                            moreMenu = false; if (Repo.servers.isNotEmpty()) runTest(L("تست تموم شد", "Test finished")) { Repo.realDelayAll(list) }
                        })
                        DropdownMenuItem(text = { Text(L("مرتب‌سازی بر اساس تأخیر", "Sort by delay")) }, onClick = { moreMenu = false; Repo.sortByDelay() })
                        DropdownMenuItem(text = { Text(L("حذف تکراری‌ها", "Remove duplicates")) }, onClick = {
                            moreMenu = false; val n = Repo.removeDuplicates(); Repo.toast(L("$n مورد حذف شد", "$n removed"))
                        })
                        DropdownMenuItem(text = { Text(L("حذف سرورهای خراب", "Delete invalid")) }, onClick = {
                            moreMenu = false; val n = Repo.deleteInvalid(); Repo.toast(L("$n مورد حذف شد", "$n removed"))
                        })
                        DropdownMenuItem(text = { Text(L("کپی همه لینک‌ها", "Export all links")) }, onClick = {
                            moreMenu = false
                            clip.setText(AnnotatedString(Repo.servers.joinToString("\n") { it.toLink() })); Repo.toast(L("کپی شد", "Copied"))
                        })
                        DropdownMenuItem(text = { Text(L("حذف همه", "Delete all")) }, onClick = { moreMenu = false; onDeleteAll() })
                    }
                }
            }

            if (groups.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 18.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                items(groups) { grp ->
                    val on = grp.first == g
                    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) P.accent else P.panel)
                        .clickable { group = grp.first }.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(grp.second, color = if (on) P.onAccent else P.txt, fontSize = 13.sp, maxLines = 1)
                        Text("${grp.third}", color = if (on) P.accent else P.txt, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp).clip(CircleShape).background(if (on) P.onAccent else P.line).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                }
            }

            if (groups.size > 1) Box(Modifier.fillMaxWidth().height(1.dp).background(BlueLine))

            curSub?.let { sub ->
                SubCard(sub, onUpdate = { task { val n = Repo.updateSub(sub); L("$n سرور بروز شد", "$n servers updated") } },
                    onInfo = { subInfo = sub }, onBest = { connectBest(list) })
            }

            if (list.isEmpty()) {
                Text(L("هنوز سروری نداری. لینک کانفیگ یا سابسکریپشن رو کپی کن و از منوی + وارد کن.",
                    "No locations yet. Copy a config link or subscription and import it from the + menu."),
                    color = P.dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp))
            } else {
                val rows = if (Repo.settings.twoColumn) list.chunked(2) else list.map { listOf(it) }
                LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(rows, key = { r -> r.first().id }) { r ->
                        Row(Modifier.fillMaxWidth().animateItem()) {
                            r.forEach { n ->
                                Box(Modifier.weight(1f)) {
                                    LocationRow(n, n.id == Repo.selectedId, task, a, onEdit = { editing = n },
                                        onQr = { qrShow = (stripFlags(n.name).ifEmpty { n.host }) to n.toLink() }, onDelete = {
                                        if (Repo.settings.confirmDelete) deleting = n else Repo.removeServer(n)
                                    })
                                }
                            }
                            if (r.size == 1 && Repo.settings.twoColumn) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    editing?.let { n ->
        PromptDialog(L("ویرایش سرور", "Edit server"),
            listOf(L("نام", "Name"), "Address", "Port", L("UUID / رمز", "UUID / password"), "SNI", "Path", "Host header"),
            listOf(n.name, n.host, n.port.toString(), n.secret, n.sni, n.path, n.hostHeader),
            { v ->
                Repo.replaceNode(n, n.copy(name = v[0].ifEmpty { n.name }, host = v[1].ifEmpty { n.host }, port = v[2].toIntOrNull() ?: n.port,
                    secret = v[3], sni = v[4], path = v[5], hostHeader = v[6], raw = ""))
                editing = null
            }, { editing = null })
    }
    deleting?.let { n -> ConfirmDialog(L("این سرور حذف بشه؟", "Delete this server?"), { Repo.removeServer(n); deleting = null }, { deleting = null }) }
    Repo.updateInfo?.let { u -> UpdateDialog(u.version, Repo.updateProgress, Repo.updateError, { Repo.startUpdate() }, { Repo.cancelUpdate() }) }
    if (infoDlg) MessageDialog(L("عبور ایران", "Iran bypass"),
        L("وقتی روشنه، دامنه‌های .ir (و با Xray + فایل‌های Geo، ترافیک ایران) مستقیم و بدون سرور می‌رن. جزئیات بیشتر: منو > تنظیمات مسیریابی.",
            "When on, .ir domains (and Iran traffic with Xray + geo files) go direct, not through the server. More in Menu > Routing Settings.")) { infoDlg = false }
    subInfo?.let { sub ->
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val left = if (sub.total >= 0 && sub.used >= 0) fmtBytes((sub.total - sub.used).coerceAtLeast(0)) else "—"
        val days = if (sub.expire > 0) ((sub.expire * 1000 - System.currentTimeMillis()) / 86_400_000).toString() else "∞"
        SubInfoDialog(
            sub.title.ifEmpty { sub.name },
            "${L("مصرف", "Used")}: ${fmtBytes(sub.used)}\n${L("حجم کل", "Total")}: ${fmtBytes(sub.total)}\n${L("باقی‌مانده", "Remaining")}: $left\n" +
                "${L("انقضا", "Expire")}: ${fmtDate(sub.expire)}  ($days ${L("روز", "days")})\n" +
                "${L("آخرین بروزرسانی", "Last update")}: ${if (sub.updated > 0) df.format(Date(sub.updated)) else "—"}\n\n${sub.url}",
            onQr = { qrShow = sub.title.ifEmpty { sub.name } to sub.url; subInfo = null },
            onCopy = { clip.setText(AnnotatedString(sub.url)); Repo.toast(L("کپی شد", "Copied")) },
            onClose = { subInfo = null },
        )
    }
    if (scanner) QrScannerDialog(
        onResult = { text -> scanner = false; task { val n = Repo.importText(text); L("$n سرور اضافه شد", "$n servers added") } },
        onGallery = { scanner = false; pickImage.launch("image/*") },
        onClose = { scanner = false },
    )
    qrShow?.let { (title, text) ->
        QrDialog(title, text, onCopy = { clip.setText(AnnotatedString(text)); Repo.toast(L("کپی شد", "Copied")) }, onClose = { qrShow = null })
    }
}

/** Subscription details with a QR code button and a copy-link button. */
@Composable
private fun SubInfoDialog(title: String, text: String, onQr: () -> Unit, onCopy: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = P.panel,
        title = { Text(title, color = P.txt, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(text, color = P.txt, fontSize = 13.sp, style = ltr)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(L("کد QR", "QR code"), filled = true, onClick = onQr)
                    Btn(L("کپی لینک", "Copy link"), filled = false, onClick = onCopy)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(L("بستن", "Close")) } },
    )
}

/** Subscription card: name, traffic used / total, expiry date, progress bar, info + update buttons (like v2rayNG). */
@Composable
private fun SubCard(sub: Sub, onUpdate: () -> Unit, onInfo: () -> Unit, onBest: () -> Unit) {
    val expired = sub.expire > 0 && sub.expire * 1000 < System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(P.panel)
        .border(1.dp, P.line, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sub.title.ifEmpty { sub.name }, color = P.txt, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IcBtn(BoltIcon, P.amber, 22, onBest)
            IcBtn(Icons.Default.Info, P.dim, 22, onInfo)
            IcBtn(Icons.Default.Refresh, P.accent, 22, onUpdate)
        }
        Row(Modifier.fillMaxWidth().padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (sub.total >= 0) "${fmtBytes(sub.used)} / ${fmtBytes(sub.total)}" else L("حجم نامشخص", "Traffic unknown"), color = P.txt, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(fmtDate(sub.expire), color = if (expired) P.red else P.dim, fontSize = 14.sp)
        }
        if (sub.total > 0 && sub.used >= 0) {
            val frac = (sub.used.toFloat() / sub.total.toFloat()).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().padding(top = 8.dp, end = 14.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(P.line)) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(if (frac > 0.9f) P.red else P.accent))
            }
        }
    }
}

@Composable
private fun LocationRow(n: Node, selected: Boolean, task: (suspend () -> String) -> Unit, a: Actions, onEdit: () -> Unit, onQr: () -> Unit, onDelete: () -> Unit) {
    val clip = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    val delay = Repo.delays[n.id] ?: Repo.pings[n.id]
    val cc = flagCode(leadingFlag(n.name))
    val shape = RoundedCornerShape(14.dp)
    val outline by animateColorAsState(if (selected) Color.White else Color.Transparent, tween(180), label = "selOutline")
    val fill by animateColorAsState(if (selected) Color(0x14FFFFFF) else Color.Transparent, tween(180), label = "selFill")
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).clip(shape).background(fill).border(1.5.dp, outline, shape)
                .clickable { Repo.selectedId = n.id; Repo.save(); a.reconnect() }.padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(P.panel), contentAlignment = Alignment.Center) {
                if (cc.isNotEmpty()) FlagImage(cc, Modifier.size(28.dp)) else Ic(Icons.Default.Place, 20, P.dim)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(stripFlags(n.name).ifEmpty { n.host }, color = P.txt, fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sec = if (n.security.isNotEmpty() && n.security != "none") " / ${n.security}" else ""
                Text("${n.proto.uppercase()} / ${n.net}$sec · ${n.host}:${n.port}", color = P.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (n.fav) Ic(Icons.Default.Favorite, 14, P.accent, Modifier.padding(end = 8.dp))
            val col = when { delay == null || delay == -3 -> P.dim; delay < 0 || delay > 800 -> P.red; delay > 300 -> P.amber; else -> P.green }
            if (delay != null) Text(when { delay == -3 -> "UDP"; delay < 0 -> "timeout"; else -> "$delay ms" }, color = col, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
            Signal(delay)
            Box {
                IcBtn(Icons.Default.MoreVert, P.dim, 22) { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(L("ویرایش", "Edit")) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(if (n.fav) L("حذف از موردعلاقه", "Remove favourite") else L("افزودن به موردعلاقه", "Add to favourites")) },
                        onClick = { menu = false; Repo.replaceNode(n, n.copy(fav = !n.fav)) })
                    DropdownMenuItem(text = { Text(L("کپی لینک", "Share (copy link)")) }, onClick = {
                        menu = false; clip.setText(AnnotatedString(n.toLink())); Repo.toast(L("کپی شد", "Copied"))
                    })
                    DropdownMenuItem(text = { Text(L("کد QR", "QR code")) }, onClick = { menu = false; onQr() })
                    DropdownMenuItem(text = { Text(L("تست تأخیر واقعی", "Real delay test")) }, onClick = {
                        menu = false; task { val ms = Repo.realDelay(n); Repo.delays[n.id] = ms; if (ms < 0) "timeout" else "$ms ms" }
                    })
                    DropdownMenuItem(text = { Text(L("حذف", "Delete")) }, onClick = { menu = false; onDelete() })
                }
            }
        }
        HorizontalDivider(color = P.line.copy(alpha = 0.6f), modifier = Modifier.padding(start = 72.dp))
    }
}

@Composable
private fun Signal(delay: Int?) {
    val bars = when { delay == null || delay < 0 -> 0; delay < 150 -> 4; delay < 300 -> 3; delay < 600 -> 2; else -> 1 }
    val on = P.green
    val off = P.line
    Canvas(Modifier.size(width = 20.dp, height = 16.dp)) {
        val w = size.width / 7f
        for (i in 0 until 4) {
            val h = size.height * (0.35f + 0.22f * i)
            drawRect(if (i < bars) on else off, topLeft = Offset(i * 2 * w, size.height - h), size = Size(w * 1.3f, h))
        }
    }
}

fun fmtSpeed(b: Long): String {
    var n = b.toDouble(); var i = 0
    val u = listOf("B/s", "KB/s", "MB/s", "GB/s")
    while (n >= 1024 && i < 3) { n /= 1024; i++ }
    return (if (i == 0) n.toLong().toString() else "%.1f".format(n)) + " " + u[i]
}
