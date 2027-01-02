package com.amiric.vpn

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(a: Actions, nav: Nav) {
    val p = P
    val s = Repo.state
    val node = Repo.selected()
    val cc = if (s == VState.ON && Repo.exitCountry.isNotEmpty()) Repo.exitCountry.lowercase() else node?.let { flagCode(leadingFlag(it.name)) } ?: ""

    Box(Modifier.fillMaxSize()) {
        WorldMap(cc, s == VState.ON, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to p.bg.copy(alpha = 0.75f), 0.16f to Color.Transparent, 0.48f to Color.Transparent, 0.92f to p.bg)))
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = BOTTOM_SPACE - 8.dp)) {
            val screen = maxHeight
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = screen), horizontalAlignment = Alignment.CenterHorizontally) {
                TopLine(nav)
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                StatusBlock(s)
                Gap(6)
                PowerOrb(s, Repo.progressPct, a.toggle)
                Text(
                    when (s) {
                        VState.OFF -> L("برای اتصال بزن", "Tap to connect", "Нажмите для подключения", "点按连接")
                        VState.CONNECTING -> Repo.note.ifEmpty { L("برای لغو بزن", "Tap to cancel", "Нажмите для отмены", "点按取消") }
                        VState.ON -> L("برای قطع بزن", "Tap to disconnect", "Нажмите для отключения", "点按断开")
                    }, color = p.dim, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
                if (Repo.blocked) GlassCard {
                    Column(Modifier.padding(14.dp)) {
                        Text(L("کلید قطع فعاله: اینترنت بسته شده تا چیزی بدون VPN بیرون نره.", "Kill switch: the internet is blocked so nothing leaves without the VPN.",
                            "Kill switch: интернет заблокирован, чтобы ничего не ушло мимо VPN.", "断网保护已启用：网络已阻断，避免流量绕过 VPN。"), color = p.amber, fontSize = 13.sp)
                        Gap(8)
                        Btn(L("باز کردن اینترنت (قطع VPN)", "Unblock (turn VPN off)", "Разблокировать (выключить VPN)", "解除阻断（关闭 VPN）"), filled = false, onClick = a.disconnect)
                    }
                }
                LocationCard(a, nav, node, cc)
                AnimatedVisibility(s == VState.ON, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { StatsCard(nav) }
                CoreCard(a)
                Gap(6)
            }
        }
    }
}

@Composable
private fun TopLine(nav: Nav) {
    val tick = Repo.usageTick
    val today = remember(tick) { Repo.usageDay(0) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(34.dp))
        Text("AmiricNG", color = P.txt, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 9.dp).weight(1f))
        Row(Modifier.squish { nav.open("usage") }.glass(P, 18.dp).padding(horizontal = 13.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(L("امروز", "Today", "Сегодня", "今日"), color = P.dim, fontSize = 12.sp)
            Text("  ${fmtBytes(today)}", color = P.txt, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = ltr)
        }
    }
}

/** Time of the running connection; ticks only while the window is in front. */
@Composable
private fun SessionClock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { while (focused) { now = System.currentTimeMillis(); delay(1000) } }
    val sec = ((now - Repo.since) / 1000).coerceAtLeast(0)
    Text("%02d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60), color = P.txt, fontSize = 30.sp, fontWeight = FontWeight.Light, style = ltr)
}

@Composable
private fun StatusBlock(s: VState) {
    val col by animateColorAsState(when { Repo.blocked -> P.amber; s == VState.ON -> P.green; s == VState.CONNECTING -> P.amber; else -> P.dim }, tween(400), label = "st")
    Row(Modifier.glass(P, 20.dp).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                Repo.blocked -> L("اینترنت مسدوده", "Internet blocked", "Интернет заблокирован", "网络已阻断")
                s == VState.ON -> L("وی‌پی‌ان وصله", "VPN connected", "VPN подключён", "VPN 已连接")
                s == VState.CONNECTING -> L("در حال اتصال ", "Connecting ", "Подключение ", "正在连接 ") + "${Repo.progressPct}%"
                else -> L("وصل نیستی", "Not connected", "Не подключено", "未连接")
            }, color = col, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
    }
    if (s == VState.ON) SessionClock()
}

/** The connect button: a glass drop in a ring. The ring fills with the progress of connecting and turns green when it is up. */
@Composable
private fun PowerOrb(s: VState, pct: Int, onClick: () -> Unit) {
    val p = P
    val on = s == VState.ON
    val busy = s == VState.CONNECTING
    val main by animateColorAsState(when (s) { VState.ON -> p.green; VState.CONNECTING -> p.amber; else -> p.accent }, tween(500), label = "orbC")
    val second by animateColorAsState(when (s) { VState.ON -> Color(0xFF14B8A6); VState.CONNECTING -> Color(0xFFFF8A3D); else -> p.accent2 }, tween(500), label = "orbC2")
    val fill by animateFloatAsState(when (s) { VState.ON -> 1f; VState.CONNECTING -> pct / 100f; else -> 0f }, tween(700, easing = FastOutSlowInEasing), label = "orbF")
    val turn = remember { Animatable(-90f) }
    LaunchedEffect(busy) { if (busy) while (true) turn.animateTo(turn.value + 360f, tween(1100, easing = LinearEasing)) }
    val ripple = remember { Animatable(1f) }
    LaunchedEffect(on) { if (on) { ripple.snapTo(0f); ripple.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing)) } }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.4f, stiffness = 500f), label = "orbP")
    Box(Modifier.size(208.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = 66.dp.toPx()
            drawCircle(Brush.radialGradient(listOf(main.copy(alpha = 0.40f), Color.Transparent), c, size.width / 2), size.width / 2, c)
            drawCircle(main.copy(alpha = 0.18f), r + 24.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            val sw = 5.dp.toPx()
            val rr = r + 12.dp.toPx()
            drawCircle(main.copy(alpha = 0.18f), rr, c, style = Stroke(sw))
            if (fill > 0f) drawArc(main, -90f, 360f * fill, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(sw, cap = StrokeCap.Round))
            if (busy) drawArc(Color.White.copy(alpha = 0.8f), turn.value, 36f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(sw, cap = StrokeCap.Round))
            if (ripple.value < 1f) drawCircle(main.copy(alpha = 0.6f * (1f - ripple.value)), rr + ripple.value * 38.dp.toPx(), c, style = Stroke(2.dp.toPx()))
        }
        Box(Modifier.size(132.dp).graphicsLayer { scaleX = k; scaleY = k }.clip(CircleShape)
            .background(Brush.linearGradient(listOf(main, second)))
            .clickable(interactionSource = src, indication = null, onClick = onClick), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                // the gloss of a liquid drop: light from above, a thin bright rim
                drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent), 0f, size.height * 0.55f),
                    Offset(size.width * 0.14f, size.height * 0.05f), Size(size.width * 0.72f, size.height * 0.48f))
                drawCircle(Color.White.copy(alpha = 0.35f), size.width / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                val sw = 6.dp.toPx()
                val cx = size.width / 2
                val cy = size.height / 2
                val r = 24.dp.toPx()
                drawArc(Color.White, -60f, 300f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
                drawLine(Color.White, Offset(cx, cy - r * 1.3f), Offset(cx, cy - r * 0.15f), sw, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun LocationCard(a: Actions, nav: Nav, node: Node?, cc: String) {
    val p = P
    val s = Repo.state
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable { nav.tab(1) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            FlagBadge(cc, 46)
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(node?.let { stripFlags(it.name).ifEmpty { it.host } } ?: L("یک سرور انتخاب کن", "Choose a server", "Выберите сервер", "请选择服务器"),
                    color = p.txt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val info = when {
                    node == null -> L("از بخش کانفیگ‌ها", "In the Configs tab", "Во вкладке «Серверы»", "在「节点」页面")
                    node.proto == "direct" -> L("عبور از فیلتر بدون سرور", "Gets past filtering without a server", "Обход блокировок без сервера", "无需服务器绕过过滤")
                    else -> "${node.proto.uppercase()} · ${node.net} · " + pingText(node)
                }
                Text(info, color = p.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Ic(Icons.Default.KeyboardArrowRight, 26, p.dim, Modifier.graphicsLayer { scaleX = if (rtl) -1f else 1f })
        }
        if (Repo.testing) {
            val pct = Tests.percent()
            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(3.dp), color = p.accent, trackColor = p.line)
            Text(L("در حال تست سرورها ", "Testing servers ", "Проверка серверов ", "正在测试服务器 ") + "$pct%", color = p.dim, fontSize = 11.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp))
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Quick(BoltIcon, L("بهترین لوکیشن", "Best location", "Лучший сервер", "最快节点"), p.amber, Modifier.weight(1f)) {
                if (s != VState.CONNECTING) Tests.best(nav.scope, a, Repo.servers.toList())
            }
            Quick(ShieldIcon, L("بدون سرور", "Direct", "Без сервера", "直连模式"), p.accent, Modifier.weight(1f)) {
                Repo.selectedId = Repo.DIRECT_ID; Repo.save()
                if (s == VState.OFF) a.toggle() else a.reconnect()
            }
        }
    }
}

fun pingText(n: Node): String {
    val live = if (Repo.state == VState.ON && n.id == Repo.selectedId) Repo.liveDelay.takeIf { it >= 0 } else null
    val d = live ?: Repo.delays[n.id] ?: Repo.pings[n.id]
    return when { d == null -> n.host; d == -3 -> "UDP"; d < 0 -> "timeout"; else -> "$d ms" }
}

@Composable
private fun Quick(icon: ImageVector, text: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.squish(onClick = onClick).clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.16f)).padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Ic(icon, 18, tint)
        Spacer(Modifier.width(7.dp))
        Text(text, color = P.txt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun StatsCard(nav: Nav) {
    val p = P
    val scope = rememberCoroutineScope()
    GlassCard {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Stat(Icons.Default.KeyboardArrowDown, L("دانلود", "Download", "Загрузка", "下载"), fmtSpeed(Repo.downBps), p.green, Modifier.weight(1f))
            Stat(Icons.Default.KeyboardArrowUp, L("آپلود", "Upload", "Отдача", "上传"), fmtSpeed(Repo.upBps), p.accent, Modifier.weight(1f))
            Stat(GaugeIcon, L("مصرف", "Used", "Расход", "已用"), fmtBytes(Repo.sessionDown + Repo.sessionUp), p.amber, Modifier.weight(1f).clickable { nav.open("usage") })
        }
        Sep()
        Row(Modifier.fillMaxWidth().clickable { scope.launch { Repo.refreshLiveDelay() } }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(GlobeIcon, 16, p.dim)
            Text(Repo.exitIp.ifEmpty { "—" }, color = p.txt, fontSize = 12.sp, style = ltr, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            Text(if (Repo.liveDelay >= 0) "${Repo.liveDelay} ms" else "— ms", color = p.green, fontSize = 12.sp, style = ltr)
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, label: String, value: String, tint: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, 16, tint)
            Text(" $label", color = P.dim, fontSize = 11.sp)
        }
        Text(value, color = P.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = ltr, maxLines = 1)
    }
}

/** Core and Iran bypass: the two things people switch most often. */
@Composable
private fun CoreCard(a: Actions) {
    fun apply(f: (Settings) -> Settings) { updSettings(f); Repo.dirty = false; a.reconnect() }
    GlassCard {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SegRow(listOf("xray" to "Xray", "singbox" to "sing-box"), Repo.settings.engine) { id -> if (id != Repo.settings.engine) apply { it.copy(engine = id) } }
            }
            Text(L("عبور ایران", "Iran direct", "Иран напрямую", "伊朗直连"), color = P.dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
            AmiricSwitch(Repo.settings.routePreset == "bypass_ir", { on -> apply { it.copy(routePreset = if (on) "bypass_ir" else "global") } })
        }
        if (Repo.state == VState.ON && Repo.activeEngine.isNotEmpty() && Repo.activeEngine != Repo.settings.engine)
            Text(L("این سرور با هسته‌ی دیگه کار می‌کنه: ", "This server runs on the other core: ", "Этот сервер работает на другом ядре: ", "此节点使用另一个内核：") +
                (if (Repo.activeEngine == "xray") "Xray" else "sing-box"), color = P.amber, fontSize = 11.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp))
    }
}
