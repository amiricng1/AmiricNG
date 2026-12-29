package com.amiric.vpn

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalWindowInfo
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

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            val dir = if (targetState == "main") -1 else 1
            (fadeIn(tween(200)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * it / 10 }) togetherWith fadeOut(tween(100))
        },
        modifier = Modifier.fillMaxSize().background(P.bg),
        label = "screen",
    ) { shown ->
    if (shown == "main") {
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
                        when (shown) {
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
                when (shown) {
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
    }

    if (addSub) PromptDialog(L("افزودن سابسکریپشن", "Add subscription"), listOf(L("نام", "Name"), "URL"), listOf("", ""),
        { v -> addSub = false; task { val n = Repo.addSub(v[0], v[1]); L("$n سرور اضافه شد", "$n servers added") } }, { addSub = false })
    if (delAll) ConfirmDialog(L("همه‌ی سرورها حذف بشن؟", "Delete all servers?"),
        { Repo.servers.clear(); Repo.selectedId = ""; Repo.save(); delAll = false }, { delAll = false })
}

// Kept outside the screen so they survive a visit to Settings or the log (closed again when the app starts).
private var openAll by mutableStateOf(false)                  // the "All configs" folder
private var openSubs by mutableStateOf(setOf<String>())       // opened subscription folders
private val serverList = LazyListState()                      // scroll position

/** Speed and time of the running connection. Its own composable, so the 1-second tick redraws only this line. */
@Composable
private fun SessionLine() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // tick only while the window is in front: nothing to draw otherwise, and a 1-second timer costs battery
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { while (focused) { now = System.currentTimeMillis(); delay(1000) } }
    val sec = ((now - Repo.since) / 1000).coerceAtLeast(0)
    val time = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%02d:%02d".format(sec / 60, sec % 60)
    Text("↓ ${fmtSpeed(Repo.downBps)}   ↑ ${fmtSpeed(Repo.upBps)}   $time",
        color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, style = shadowStyle, modifier = Modifier.padding(top = 2.dp))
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
    var editing by remember { mutableStateOf<Node?>(null) }
    var deleting by remember { mutableStateOf<Node?>(null) }
    var plusMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var infoDlg by remember { mutableStateOf(false) }
    var subInfo by remember { mutableStateOf<Sub?>(null) }
    var scanner by remember { mutableStateOf(false) }
    var qrShow by remember { mutableStateOf<Pair<String, String>?>(null) }     // title to text
    val ctx = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) task { val n = QrCodec.importFromUri(ctx, uri); L("$n سرور اضافه شد", "$n servers added") }
    }

    LaunchedEffect(s) {
        if (s == VState.ON) {
            Repo.refreshExit()
            Repo.refreshLiveDelay()
        } else { Repo.clearExit(); Repo.liveDelay = -1 }
    }
    // folders: "All configs" holds only what was added by hand (single or multiple configs); every subscription is its own folder
    val knownSubs = Repo.subs.map { it.id }.toSet()
    val bySub = Repo.servers.groupBy { it.sub }
    val manual = Repo.servers.filter { it.sub !in knownSubs }
    // newly added configs: open the folder they went into
    var manualCount by remember { mutableStateOf(manual.size) }
    LaunchedEffect(manual.size) { if (manual.size > manualCount) openAll = true; manualCount = manual.size }
    val flat = view == "fav" || q.isNotBlank()
    val flatList = if (flat) Repo.servers.filter { (view != "fav" || it.fav) && (q.isBlank() || it.name.contains(q, true) || it.host.contains(q, true)) } else emptyList()

    val cc = if (s == VState.ON && Repo.exitCountry.isNotEmpty()) Repo.exitCountry.lowercase() else (node?.let { flagCode(leadingFlag(it.name)) } ?: "")
    val pillColor = when (s) { VState.ON -> P.green; VState.CONNECTING -> P.amber; else -> Color.White.copy(alpha = 0.75f) }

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
                val found = Repo.findBest(l) ?: error(L("هیچ سروری جواب نداد.", "No server responded."))
                val best = found.node
                Repo.selectedId = best.id
                Repo.save()
                if (Repo.state == VState.OFF) a.toggle() else a.reconnect()
                val nm = stripFlags(best.name).ifEmpty { best.host }
                val kind = if (found.tcpOnly) L("پینگ TCP: ", "TCP ping: ") else ""
                Repo.toast(L("بهترین سرور: $nm ($kind${found.ms} ms)", "Best server: $nm ($kind${found.ms} ms)"))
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
    val listState = serverList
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
    val extras = !(hideTop && Repo.servers.size > 6)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val flagShown = s != VState.OFF && cc.isNotEmpty()
        val panelBg = if (P.bg == Color.Transparent) PanelDark else P.bg
        val flagA by animateFloatAsState(if (flagShown) 1f else 0f, tween(650), label = "flagA")
        val infoBg by animateColorAsState(if (flagShown) Color.Transparent else InfoNavy, tween(650), label = "infoBg")
        val tabBg by animateColorAsState(if (flagShown) Color(0xB3050912) else panelBg, tween(650), label = "tabBg")
        // ping of the selected server: live while connected, otherwise its last test result
        val tested by remember(node?.id) { derivedStateOf { node?.let { Repo.delays[it.id] ?: Repo.pings[it.id] } } }
        val ping: Int? = if (s == VState.ON) Repo.liveDelay.takeIf { it >= 0 } else tested
        val pingTxt = when {
            ping != null && ping >= 0 -> "$ping ms"
            s == VState.ON -> "— ms"
            ping == -3 -> "UDP"
            ping != null -> "timeout"
            else -> "— ms"
        }
        val pingCol = when {
            s == VState.ON && ping == null -> P.amber
            ping == null || ping == -3 -> Color.White.copy(alpha = 0.8f)
            ping < 0 || ping > 800 -> P.red
            ping > 300 -> P.amber
            else -> P.green
        }
        var nodeMenu by remember { mutableStateOf(false) }
        fun testGroup(l: List<Node>) { if (l.isNotEmpty()) runTest(L("تست تموم شد", "Test finished")) { Repo.realDelayAll(l) } }
        fun testSelected() {
            val n = node ?: return
            if (s == VState.ON) scope.launch { Repo.refreshLiveDelay() } else runTest("") { Repo.delays[n.id] = Repo.realDelay(n) }
        }

        Column(Modifier.fillMaxSize().background(P.bg).navigationBarsPadding().nestedScroll(nested)) {
            // ================= top block: header + address row + icon tabs. While connected the flag covers all of it =================
            Box(Modifier.fillMaxWidth()) {
                if (cc.isNotEmpty() && flagA > 0.01f) {
                    FlagImage(cc, Modifier.matchParentSize().alpha(flagA), ContentScale.Crop, Alignment.TopStart, big = true)
                    Box(Modifier.matchParentSize().alpha(flagA).background(Color(0x99000000)))
                }
                Column(Modifier.fillMaxWidth()) {
                    // ---------- header ----------
                    Box(Modifier.fillMaxWidth().background(OffHeader, alpha = 1f - flagA)) {
                        val sbTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        // thin curved line around the power button
                        Canvas(Modifier.matchParentSize()) {
                            val y = (sbTop + 66.dp).toPx()
                            val yTop = (sbTop + 3.dp).toPx()
                            val w = size.width
                            val path = Path().apply {
                                moveTo(0f, y); lineTo(w * 0.60f, y)
                                cubicTo(w * 0.68f, y, w * 0.71f, yTop, w * 0.82f, yTop)
                                lineTo(w, yTop)
                            }
                            drawPath(path, Color(0x33FFFFFF), style = Stroke(1.5.dp.toPx()))
                        }
                        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = 12.dp)) {
                            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = openDrawer), contentAlignment = Alignment.Center) {
                                    Ic(Icons.Default.Menu, 26, Color.White)
                                }
                                Image(painterResource(R.drawable.logo), null, Modifier.padding(start = 6.dp).size(28.dp))
                                Text("AmiricNG", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, style = shadowStyle, modifier = Modifier.padding(start = 8.dp))
                            }
                            // status pill + protocol / port (tap = edit this server)
                            Row(Modifier.padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(when (s) { VState.ON -> "ON"; VState.CONNECTING -> "•••"; else -> "OFF" }, color = pillColor, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x55000000)).border(1.dp, pillColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                        .padding(horizontal = 13.dp, vertical = 3.dp))
                                Row(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = node != null) { editing = node }.padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(node?.let { "${it.proto.uppercase()}  ${it.port}" } ?: "", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, style = shadowStyle)
                                    Ic(Icons.Default.KeyboardArrowRight, 22, Color.White.copy(alpha = 0.7f))
                                }
                            }
                            // big title: the config's own name (flags / emoji removed)
                            val nm = node?.let { stripFlags(it.name).ifEmpty { it.host } } ?: L("یک سرور انتخاب کن", "Select a location")
                            val titleSp = when { nm.length <= 14 -> 34; nm.length <= 20 -> 28; nm.length <= 28 -> 22; else -> 18 }
                            Text(
                                nm,
                                fontWeight = FontWeight.Bold,
                                color = Color.White, fontSize = titleSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shadowStyle,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
                            )
                            // core switch (small pills) + Iran bypass, and time / traffic while connected
                            AnimatedVisibility(extras) {
                                Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        listOf("xray" to "Xray", "singbox" to "sing-box").forEach { (id, label) ->
                                            val on = Repo.settings.engine == id
                                            Text(label, color = if (on) P.onAccent else Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(end = 5.dp).clip(RoundedCornerShape(11.dp))
                                                    .background(if (on) P.accent else Color(0x40000000))
                                                    .clickable { if (!on) { updSettings { it.copy(engine = id) }; Repo.dirty = false; a.reconnect() } }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp))
                                        }
                                        if (s == VState.ON && Repo.activeEngine.isNotEmpty() && Repo.activeEngine != Repo.settings.engine)
                                            Text("→ ${if (Repo.activeEngine == "xray") "Xray" else "sing-box"}", color = P.amber, fontSize = 11.sp)
                                        Spacer(Modifier.weight(1f))
                                        Text(L("عبور ایران", "IRAN BYPASS"), color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, style = shadowStyle)
                                        Spacer(Modifier.width(6.dp))
                                        AmiricSwitch(checked = Repo.settings.routePreset == "bypass_ir", onCheckedChange = { on ->
                                            updSettings { it.copy(routePreset = if (on) "bypass_ir" else "global") }; Repo.dirty = false; a.reconnect()
                                        })
                                        IcBtn(Icons.Default.Info, Color.White.copy(alpha = 0.85f), 20) { infoDlg = true }
                                    }
                                    if (s == VState.ON) SessionLine()
                                    else if (s == VState.CONNECTING) Text(Repo.note.ifEmpty { L("در حال اتصال...", "Connecting...") }, color = P.amber, fontSize = 12.sp, style = shadowStyle, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                        // round power button, top right
                        Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 26.dp, end = 14.dp)) { PowerButton(s, a.toggle) }
                    }

                    // ---------- address row: ping (tap = test again) | server address ----------
                    // while connected: the server's IP address (short and readable); otherwise its host name
                    val addr = if (s == VState.ON && Repo.exitIp.isNotEmpty()) Repo.exitIp else node?.host ?: ""
                    val addrSp = when { addr.length <= 15 -> 20; addr.length <= 19 -> 18; addr.length <= 24 -> 16; else -> 14 }
                    Row(Modifier.fillMaxWidth().background(infoBg).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { testSelected() }.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Signal(ping)
                            Text(pingTxt, color = pingCol, fontSize = addrSp.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 10.dp))
                            Ic(Icons.Default.KeyboardArrowRight, 20, Color.White.copy(alpha = 0.7f))
                        }
                        Text(addr, color = Color.White, fontSize = addrSp.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End, style = ltr, modifier = Modifier.weight(1f).padding(start = 8.dp, end = 4.dp))
                        Box {
                            IcBtn(Icons.Default.MoreVert, Color.White.copy(alpha = 0.7f), 22) { nodeMenu = true }
                            DropdownMenu(expanded = nodeMenu, onDismissRequest = { nodeMenu = false }) {
                                DropdownMenuItem(text = { Text(L("کپی لینک", "Copy link")) }, enabled = node != null, onClick = {
                                    nodeMenu = false; node?.let { clip.setText(AnnotatedString(it.toLink())); Repo.toast(L("کپی شد", "Copied")) }
                                })
                                DropdownMenuItem(text = { Text(L("کد QR", "QR code")) }, enabled = node != null, onClick = {
                                    nodeMenu = false; node?.let { qrShow = (stripFlags(it.name).ifEmpty { it.host }) to it.toLink() }
                                })
                                DropdownMenuItem(text = { Text(L("ویرایش", "Edit")) }, enabled = node != null, onClick = { nodeMenu = false; editing = node })
                            }
                        }
                    }

                    // ---------- icon tabs: locations | favourites | log | search | + (everything on the left, like the picture) ----------
                    Box(Modifier.fillMaxWidth().background(infoBg)) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                                .background(tabBg)
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TabIcon(Icons.Default.Place, view == "all" && !search) { view = "all"; if (search) { search = false; q = "" } }
                            TabIcon(if (view == "fav") Icons.Default.Favorite else Icons.Default.FavoriteBorder, view == "fav") { view = if (view == "fav") "all" else "fav" }
                            TabIcon(Icons.Default.List, false) { openLogs() }
                            TabIcon(Icons.Default.Search, search) { search = !search; if (!search) q = "" }
                            Box {
                                TabIcon(Icons.Default.Add, false) { plusMenu = true }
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
                            Spacer(Modifier.weight(1f))
                            Box {
                                IcBtn(Icons.Default.MoreVert, Color.White.copy(alpha = 0.85f), 24) { moreMenu = true }
                                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                    if (Repo.testing) DropdownMenuItem(text = { Text(L("توقف تست", "Stop test")) }, onClick = { moreMenu = false; Repo.testJob?.cancel() })
                                    DropdownMenuItem(text = { Text(L("تست پینگ TCP همه", "TCP ping all")) }, onClick = {
                                        moreMenu = false; if (Repo.servers.isNotEmpty()) runTest(L("پینگ تموم شد", "Ping finished")) { Repo.pingAll() }
                                    })
                                    DropdownMenuItem(text = { Text(L("تست تأخیر واقعی همه", "Real delay test all")) }, onClick = {
                                        moreMenu = false; if (Repo.servers.isNotEmpty()) runTest(L("تست تموم شد", "Test finished")) { Repo.realDelayAll(Repo.servers.toList()) }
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
                    }
                }
            }

            // ================= locations =================
            Column(Modifier.weight(1f).fillMaxWidth().background(panelBg)) {
                // thin white line while a subscription is updating (or a ping test is running)
                Box(Modifier.fillMaxWidth().height(2.dp)) {
                    if (Repo.subBusy > 0 || Repo.testing) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.Transparent)
                }
                if (search) OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true, label = { Text(L("جستجوی سرور", "Search locations")) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp))

                Text("${if (view == "fav") L("موردعلاقه‌ها", "Favourites") else L("همه‌ی سرورها", "All locations")} (${if (flat) flatList.size else Repo.servers.size})",
                    color = P.dim, fontSize = 17.sp, modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 6.dp))

                if (Repo.servers.isEmpty()) {
                    Text(L("هنوز سروری نداری. لینک کانفیگ یا سابسکریپشن رو کپی کن و از دکمه‌ی + وارد کن.",
                        "No locations yet. Copy a config link or subscription and import it with the + button."),
                        color = P.dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 40.dp, start = 24.dp, end = 24.dp))
                } else {
                    fun qrOf(n: Node) { qrShow = (stripFlags(n.name).ifEmpty { n.host }) to n.toLink() }
                    fun delOf(n: Node) { if (Repo.settings.confirmDelete) deleting = n else Repo.removeServer(n) }
                    LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                        if (flat) {
                            // favourites / search results: one flat list
                            items(flatList, key = { "f" + it.id }) { n ->
                                Box(Modifier.animateItem()) {
                                    LocationRow(n, n.id == Repo.selectedId, task, a, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) })
                                }
                            }
                            if (flatList.isEmpty()) item(key = "none") {
                                Text(L("موردی پیدا نشد.", "Nothing found."), color = P.dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 30.dp))
                            }
                        } else {
                            // best location over every server
                            item(key = "best") { BestRow(L("بهترین لوکیشن", "Best Location"), s != VState.CONNECTING) { connectBest(Repo.servers.toList()) } }
                            // "All configs": the servers added by hand. Subscriptions follow as folders of their own. Everything starts closed.
                            item(key = "all") { Box(Modifier.animateItem()) {
                                GroupRow(L("همه‌ی کانفیگ‌ها", "All configs"), manual.size, openAll, "", Icons.Default.List,
                                    onPing = { testGroup(manual) }) { openAll = !openAll }
                            } }
                            if (openAll) {
                                if (manual.isEmpty()) item(key = "nomanual") {
                                    Text(L("کانفیگ‌هایی که با دکمه‌ی + اضافه کنی اینجا میان.", "Configs you add with the + button show up here."),
                                        color = P.dim, fontSize = 13.sp, modifier = Modifier.animateItem().padding(horizontal = 28.dp, vertical = 8.dp))
                                } else item(key = "bmanual") { Box(Modifier.animateItem()) {
                                    BestRow(L("بهترین لوکیشن", "Best Location"), s != VState.CONNECTING, indent = true) { connectBest(manual) }
                                } }
                                items(manual, key = { "n" + it.id }) { n ->
                                    Box(Modifier.animateItem()) {
                                        LocationRow(n, n.id == Repo.selectedId, task, a, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) })
                                    }
                                }
                            }
                            Repo.subs.forEach { sub ->
                                val gid = sub.id
                                val nodes = bySub[gid].orEmpty()
                                val isOpen = gid in openSubs
                                item(key = "g$gid") {
                                    val flag = nodes.firstNotNullOfOrNull { x -> flagCode(leadingFlag(x.name)).takeIf { it.isNotEmpty() } } ?: ""
                                    Box(Modifier.animateItem()) {
                                        GroupRow(sub.title.ifEmpty { sub.name }, nodes.size, isOpen, flag, Icons.Default.Place, onPing = { testGroup(nodes) }) {
                                            openSubs = if (isOpen) openSubs - gid else openSubs + gid
                                        }
                                    }
                                }
                                if (isOpen) {
                                    item(key = "c$gid") {
                                        Box(Modifier.animateItem()) {
                                            SubCard(sub, onUpdate = { task { val n = Repo.updateSub(sub); L("$n سرور بروز شد", "$n servers updated") } }, onInfo = { subInfo = sub })
                                        }
                                    }
                                    item(key = "b$gid") { Box(Modifier.animateItem()) {
                                        BestRow(L("بهترین لوکیشن", "Best Location"), s != VState.CONNECTING, indent = true) { connectBest(nodes) }
                                    } }
                                    items(nodes, key = { "n" + it.id }) { n ->
                                        Box(Modifier.animateItem()) {
                                            LocationRow(n, n.id == Repo.selectedId, task, a, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) })
                                        }
                                    }
                                }
                            }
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
    Repo.updateInfo?.let { u -> UpdateDialog(u.version, Repo.updateProgress, Repo.updateError, Repo.updateReady, { Repo.startUpdate() }, { Repo.cancelUpdate() }) }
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
private fun SubCard(sub: Sub, onUpdate: () -> Unit, onInfo: () -> Unit) {
    val expired = sub.expire > 0 && sub.expire * 1000 < System.currentTimeMillis()
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(P.panel)
        .border(1.dp, P.line, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sub.title.ifEmpty { sub.name }, color = P.txt, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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

private val InfoNavy = Color(0xFF0D1830)
private val PanelDark = Color(0xFF050912)
// disconnected header: dark at the top, grey below (like the picture)
private val OffHeader = Brush.verticalGradient(0f to Color(0xFF0A090F), 0.42f to Color(0xFF1B1317), 0.62f to Color(0xFF43464C), 1f to Color(0xFF5E6167))

/**
 * Round power button. Pressing it gives a soft squeeze; while connecting a short arc turns around it; when the connection is up the arc
 * grows into a full green ring, the button pops, a ripple leaves it and a green glow stays. The line of the symbol slides through the ring.
 */
@Composable
private fun PowerButton(s: VState, onClick: () -> Unit) {
    val on = s == VState.ON
    val busy = s == VState.CONNECTING
    val t by animateFloatAsState(if (s == VState.OFF) 0f else 1f, tween(450, easing = FastOutSlowInEasing), label = "pwT")
    val ringAlpha by animateFloatAsState(if (s == VState.OFF) 0f else 1f, tween(350), label = "pwA")
    val ringColor by animateColorAsState(if (on) Color(0xFF52E08F) else Color.White.copy(alpha = 0.7f), tween(500), label = "pwC")
    val sweep by animateFloatAsState(if (on) 360f else if (busy) 110f else 0f, tween(650, easing = FastOutSlowInEasing), label = "pwS")
    val glow by animateFloatAsState(if (on) 1f else 0f, tween(700), label = "pwG")
    val angle = remember { Animatable(-90f) }
    LaunchedEffect(busy) { if (busy) { while (true) angle.animateTo(angle.value + 360f, tween(1000, easing = LinearEasing)) } }
    val ripple = remember { Animatable(1f) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on) {
            launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(1000, easing = LinearOutSlowInEasing)) }
            pop.animateTo(1.09f, tween(140))
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val pk by animateFloatAsState(if (pressed) 0.93f else 1f, tween(90), label = "pwP")
    val green = Color(0xFF52E08F)
    Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.requiredSize(180.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val btnR = 42.dp.toPx()
            if (glow > 0f) drawCircle(Brush.radialGradient(listOf(green.copy(alpha = 0.38f * glow), Color.Transparent), c, btnR * 1.9f), btnR * 1.9f, c)
            if (ripple.value < 1f) drawCircle(green.copy(alpha = 0.55f * (1f - ripple.value)), btnR + 8.dp.toPx() + ripple.value * 34.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            if (ringAlpha > 0f && sweep > 0f) {
                val sw = 3.dp.toPx()
                val rr = 50.dp.toPx() - sw / 2
                drawArc(ringColor.copy(alpha = ringColor.alpha * ringAlpha), angle.value, sweep, false, topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2), style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Box(
            Modifier.size(84.dp).graphicsLayer { val k = pop.value * pk; scaleX = k; scaleY = k }.clip(CircleShape).background(Color.White)
                .clickable(interactionSource = press, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(46.dp)) {
                val sw = 4.5.dp.toPx()
                val c = Color(0xFF14151C)
                val r = size.width * 0.36f
                val cx = size.width / 2
                val cy = size.height / 2
                drawArc(c, -60f, 300f, false, topLeft = Offset(cx - r, cy - r), size = Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
                // off: the line points down out of the ring; on: it has slid up through the gap (classic power symbol)
                drawLine(c, Offset(cx, lerp(cy, cy - r * 1.25f, t)), Offset(cx, lerp(cy + r * 1.45f, cy + r * 0.05f, t)), sw, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun TabIcon(icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.padding(end = 4.dp).size(42.dp).clip(CircleShape).background(if (selected) Color.White else Color.Transparent).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(icon, 22, if (selected) Color(0xFF14151C) else Color.White.copy(alpha = 0.88f))
    }
}

/** "Best Location": tests the servers of its folder and connects to the fastest. */
@Composable
private fun BestRow(label: String, enabled: Boolean, indent: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f).clickable(enabled = enabled, onClick = onClick)
        .padding(start = if (indent) 28.dp else 16.dp, end = 16.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(P.panel), contentAlignment = Alignment.Center) { Ic(BoltIcon, 22, P.amber) }
        Text(label, color = P.txt, fontSize = 19.sp, modifier = Modifier.weight(1f).padding(start = 14.dp))
        Ic(Icons.Default.KeyboardArrowRight, 26, P.dim)
    }
}

/** A folder row (All configs / a subscription): flag or icon, name, count and + / - on the right. */
@Composable
private fun GroupRow(title: String, count: Int, open: Boolean, cc: String, icon: ImageVector, indent: Boolean = false, onPing: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (indent) 28.dp else 16.dp, end = 16.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(P.panel), contentAlignment = Alignment.Center) {
            if (cc.isNotEmpty()) FlagImage(cc, Modifier.fillMaxSize(), ContentScale.Crop) else Ic(icon, 22, P.dim)
        }
        Text(title, color = P.txt, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 14.dp))
        if (onPing != null) IcBtn(BoltIcon, P.amber, 22, onPing)
        Text("$count", color = P.dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
        // "+" turns into "-" when the folder opens
        val turn by animateFloatAsState(if (open) 0f else 90f, tween(220), label = "folder")
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(16.dp).height(2.dp).background(P.txt))
            Box(Modifier.width(16.dp).height(2.dp).graphicsLayer { rotationZ = turn }.background(P.txt))
        }
    }
}

@Composable
private fun LocationRow(n: Node, selected: Boolean, task: (suspend () -> String) -> Unit, a: Actions, onEdit: () -> Unit, onQr: () -> Unit, onDelete: () -> Unit) {
    val clip = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    val tested by remember(n.id) { derivedStateOf { Repo.delays[n.id] ?: Repo.pings[n.id] } }
    val delay = tested
    val cc = flagCode(leadingFlag(n.name))
    val fill by animateColorAsState(if (selected) Color(0x1FFFFFFF) else Color.Transparent, tween(180), label = "selFill")
    Row(
        Modifier.fillMaxWidth().background(fill).clickable { Repo.selectedId = n.id; Repo.save(); a.reconnect() }
            .padding(start = 28.dp, end = 2.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(P.panel), contentAlignment = Alignment.Center) {
            if (cc.isNotEmpty()) FlagImage(cc, Modifier.fillMaxSize(), ContentScale.Crop) else Ic(Icons.Default.Place, 20, P.dim)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(stripFlags(n.name).ifEmpty { n.host }, color = P.txt, fontSize = 18.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sec = if (n.security.isNotEmpty() && n.security != "none") " / ${n.security}" else ""
            Text("${n.proto.uppercase()} / ${n.net}$sec · ${n.host}:${n.port}", color = P.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (delay != null) {
            val col = when { delay == -3 -> P.dim; delay < 0 || delay > 800 -> P.red; delay > 300 -> P.amber; else -> P.green }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                Signal(delay)
                Text(when { delay == -3 -> "UDP"; delay < 0 -> "timeout"; else -> "$delay ms" }, color = col, fontSize = 11.sp)
            }
        }
        IcBtn(if (n.fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (n.fav) P.red else P.txt.copy(alpha = 0.85f), 22) { Repo.replaceNode(n, n.copy(fav = !n.fav)) }
        Box {
            IcBtn(Icons.Default.MoreVert, P.dim, 20) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(L("ویرایش", "Edit")) }, onClick = { menu = false; onEdit() })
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
