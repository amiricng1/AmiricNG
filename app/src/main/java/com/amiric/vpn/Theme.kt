package com.amiric.vpn

import android.app.Activity
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlin.math.abs

// ---------- palettes: three brightness levels (light, mid, dark) x five accent colours ----------
data class Pal(
    val dark: Boolean, val bg: Color, val bg2: Color, val panel: Color, val txt: Color, val dim: Color,
    val accent: Color, val accent2: Color, val onAccent: Color,
    val glassHi: Color, val glassLo: Color, val edgeHi: Color, val edgeLo: Color, val line: Color,
    val land: Color, val border: Color, val green: Color, val amber: Color, val red: Color,
)

val ACCENTS = listOf(
    "blue" to (Color(0xFF2F7BFF) to Color(0xFF38D5FF)),
    "violet" to (Color(0xFF7C5CFF) to Color(0xFFC56BFF)),
    "emerald" to (Color(0xFF10B981) to Color(0xFF5EEAD4)),
    "amber" to (Color(0xFFF08C00) to Color(0xFFFFD43B)),
    "rose" to (Color(0xFFE8457C) to Color(0xFFFF8A80)),
)

fun palette(mode: String, accent: String, sysDark: Boolean): Pal {
    val (a, a2) = ACCENTS.firstOrNull { it.first == accent }?.second ?: ACCENTS[0].second
    val m = if (mode == "system") (if (sysDark) "dark" else "light") else mode
    return when (m) {
        "light" -> Pal(false, Color(0xFFF2F5FB), Color(0xFFE3EAF6), Color(0xFFFFFFFF), Color(0xFF0B1530), Color(0xFF5B6478),
            a, a2, Color.White, Color(0xF2FFFFFF), Color(0xB3FFFFFF), Color(0xFFFFFFFF), Color(0x1F0B1530), Color(0x140B1530),
            Color(0xFFD5DEEE), Color(0xFFFFFFFF), Color(0xFF0E9F5B), Color(0xFFB86E00), Color(0xFFD23345))
        "dim" -> Pal(true, Color(0xFF18212F), Color(0xFF222D3F), Color(0xFF263246), Color(0xFFF1F5FB), Color(0xFFA3AEC2),
            a, a2, Color.White, Color(0x24FFFFFF), Color(0x12FFFFFF), Color(0x52FFFFFF), Color(0x14FFFFFF), Color(0x1FFFFFFF),
            Color(0xFF2B374C), Color(0xFF45536C), Color(0xFF4ADE80), Color(0xFFFFC24A), Color(0xFFFF6B7A))
        else -> Pal(true, Color(0xFF05070E), Color(0xFF0A1122), Color(0xFF111A2E), Color(0xFFF5F8FF), Color(0xFF8D96AB),
            a, a2, Color.White, Color(0x1CFFFFFF), Color(0x0BFFFFFF), Color(0x47FFFFFF), Color(0x0FFFFFFF), Color(0x17FFFFFF),
            Color(0xFF111B31), Color(0xFF233252), Color(0xFF4ADE80), Color(0xFFFFC24A), Color(0xFFFF5C6C))
    }
}

val LocalPal = staticCompositionLocalOf { palette("dark", "blue", true) }
val P: Pal
    @Composable @ReadOnlyComposable get() = LocalPal.current

@Composable
fun AmiricTheme(content: @Composable () -> Unit) {
    val s = Repo.settings
    val pal = palette(s.uiMode, s.accent, isSystemInDarkTheme())
    val base = if (pal.dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.panel, onSurface = pal.txt,
        onBackground = pal.txt, surfaceVariant = pal.panel, onSurfaceVariant = pal.dim, outline = pal.line,
        surfaceContainer = pal.panel, surfaceContainerHigh = pal.panel, surfaceContainerHighest = pal.panel,
        surfaceContainerLow = pal.panel, surfaceContainerLowest = pal.panel,
    )
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !pal.dark
            c.isAppearanceLightNavigationBars = !pal.dark
        }
    }
    val dir = if (lang() == "fa") LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalPal provides pal, LocalLayoutDirection provides dir) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

fun updSettings(f: (Settings) -> Settings) {
    Repo.settings = f(Repo.settings)
    Repo.dirty = true
    Repo.save()
}

/** Settings that do not touch the connection (looks, behaviour of the screens): no reconnect afterwards. */
fun updUi(f: (Settings) -> Settings) {
    Repo.settings = f(Repo.settings)
    Repo.save()
}

val ltr = TextStyle(textDirection = TextDirection.Ltr)

// ---------- liquid glass ----------
/** A pane of glass: a faint vertical sheen and a light that catches the top edge. */
fun Modifier.glass(p: Pal, radius: Dp = 22.dp, tint: Color = Color.Transparent): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape)
        .background(Brush.verticalGradient(listOf(p.glassHi, p.glassLo)))
        .background(tint)
        .border(1.dp, Brush.verticalGradient(listOf(p.edgeHi, p.edgeLo, p.edgeLo, p.edgeHi.copy(alpha = p.edgeHi.alpha * 0.5f))), shape)
}

/** Clickable that gives way a little under the finger, like a drop of liquid. */
fun Modifier.squish(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val k by animateFloatAsState(if (down) 0.96f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "squish")
    graphicsLayer { scaleX = k; scaleY = k }.clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}

/** The app background: a deep gradient with two soft pools of the accent colour for the glass to sit on. */
@Composable
fun Backdrop(modifier: Modifier = Modifier) {
    val p = P
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bg2, p.bg)))
        val r = size.width * 0.9f
        val c1 = Offset(size.width * 0.95f, size.height * 0.08f)
        val c2 = Offset(0f, size.height * 0.72f)
        val a = if (p.dark) 0.20f else 0.14f
        drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = a), Color.Transparent), c1, r), r, c1)
        drawCircle(Brush.radialGradient(listOf(p.accent2.copy(alpha = a * 0.7f), Color.Transparent), c2, r), r, c2)
    }
}

/** Switch whose knob stretches like a drop while it travels. */
@Composable
fun AmiricSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val p = P
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val x by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 420f), label = "sw")
    val track by animateColorAsState(if (checked) p.accent else p.dim.copy(alpha = 0.35f), tween(220), label = "swc")
    val click = if (onCheckedChange != null) Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) } else Modifier
    Canvas(Modifier.size(52.dp, 30.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.clip(CircleShape).then(click)) {
        val h = size.height
        drawRoundRect(track, cornerRadius = CornerRadius(h / 2))
        val knob = h - 6.dp.toPx()
        val stretch = (1f - abs(x.coerceIn(0f, 1f) * 2f - 1f)) * 10.dp.toPx()
        val travel = size.width - h
        val cx = h / 2 + travel * (if (rtl) 1f - x else x).coerceIn(0f, 1f)
        val w = knob + stretch
        val left = (cx - w / 2).coerceIn(3.dp.toPx(), size.width - w - 3.dp.toPx())
        drawRoundRect(Color.White, Offset(left, (h - knob) / 2), Size(w, knob), CornerRadius(knob / 2))
        drawRoundRect(Color(0x22000000), Offset(left + 3.dp.toPx(), h / 2 + knob * 0.18f), Size(w - 6.dp.toPx(), knob * 0.2f), CornerRadius(knob))
    }
}

// ---------- building blocks ----------
@Composable
fun ScreenHeader(title: String, subtitle: String = "", onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(46.dp).squish(onClick = onBack).glass(P, 23.dp), contentAlignment = Alignment.Center) { Ic(BackIcon, 22, P.txt) }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = P.txt, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) Text(subtitle, color = P.dim, fontSize = 13.sp)
        }
        trailing()
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(P), content = content)
}

@Composable
fun SectionTitle(text: String) {
    Text(text, color = P.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 26.dp, end = 26.dp, top = 14.dp, bottom = 4.dp))
}

@Composable
fun IconBadge(v: ImageVector, on: Boolean = true) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(if (on) P.accent.copy(alpha = 0.18f) else P.dim.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center) { Ic(v, 22, if (on) P.accent else P.dim) }
}

/**
 * One setting. The first line of its explanation is always visible; tapping the row opens the whole text,
 * so that everybody can find out what the option does before touching it.
 */
@Composable
fun OptionRow(icon: ImageVector, title: String, help: String, on: Boolean = true, trailing: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "help")
    Column(Modifier.fillMaxWidth().clickable { open = !open }.animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))
        .padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, on)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = P.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (!open) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(help, color = P.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                }
            }
            Ic(Icons.Default.KeyboardArrowDown, 18, P.dim, Modifier.graphicsLayer { rotationZ = turn }.padding(end = 2.dp))
            Spacer(Modifier.width(6.dp))
            trailing()
        }
        if (open) Text(help, color = P.dim, fontSize = 13.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
    }
}

@Composable
fun SwitchOpt(icon: ImageVector, title: String, help: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    OptionRow(icon, title, help, checked) { AmiricSwitch(checked, onChange, enabled) }
}

@Composable
fun Pill(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.squish(enabled, onClick).clip(CircleShape).background(P.accent.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, color = if (enabled) P.accent else P.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun ChoiceOpt(icon: ImageVector, title: String, help: String, value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var dlg by remember { mutableStateOf(false) }
    OptionRow(icon, title, help) { Pill((options.firstOrNull { it.first == value }?.second ?: value).take(18) + " ▾") { dlg = true } }
    if (dlg) ChoiceDialog(title, options, value, { onPick(it); dlg = false }, { dlg = false })
}

@Composable
fun TextOpt(icon: ImageVector, title: String, help: String, value: String, display: String = value, onSave: (String) -> Unit) {
    var dlg by remember { mutableStateOf(false) }
    OptionRow(icon, title, help) { Pill(display.ifEmpty { "—" }.let { if (it.length > 14) it.take(12) + "…" else it }) { dlg = true } }
    if (dlg) PromptDialog(title, listOf(title), listOf(value), { onSave(it[0].trim()); dlg = false }, { dlg = false })
}

@Composable
fun ActionOpt(icon: ImageVector, title: String, help: String, label: String, onClick: () -> Unit) {
    OptionRow(icon, title, help) { Pill(label, onClick = onClick) }
}

@Composable
fun Sep() { Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(P.line)) }

/** Tabs with a drop of colour that stretches from one tab to the next. */
@Composable
fun LiquidTabs(tabs: List<Pair<ImageVector, String>>, selected: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val target = selected.toFloat()
    val fast by animateFloatAsState(target, spring(dampingRatio = 0.72f, stiffness = 650f), label = "lead")
    val slow by animateFloatAsState(target, spring(dampingRatio = 0.85f, stiffness = 240f), label = "trail")
    BoxWithConstraints(modifier.glass(P, 30.dp, P.panel.copy(alpha = 0.72f)).padding(5.dp)) {
        val w = maxWidth / tabs.size
        val a = minOf(fast, slow).coerceIn(0f, tabs.size - 1f)
        val b = maxOf(fast, slow).coerceIn(0f, tabs.size - 1f)
        Box(Modifier.offset(x = w * a).width(w * (b - a + 1f)).height(52.dp).clip(RoundedCornerShape(25.dp))
            .background(Brush.verticalGradient(listOf(P.accent.copy(alpha = 0.34f), P.accent.copy(alpha = 0.16f))))
            .border(1.dp, Brush.verticalGradient(listOf(P.edgeHi, Color.Transparent)), RoundedCornerShape(25.dp)))
        Row {
            tabs.forEachIndexed { i, (icon, label) ->
                val on = i == selected
                val k by animateFloatAsState(if (on) 1.12f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "tab")
                Column(Modifier.width(w).height(52.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPick(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Ic(icon, 22, if (on) P.accent else P.dim, Modifier.graphicsLayer { scaleX = k; scaleY = k })
                    Text(label, color = if (on) P.accent else P.dim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun CardBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    var m = modifier.fillMaxWidth().glass(P, 18.dp)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
fun Btn(text: String, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val m = if (filled) Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(P.accent, P.accent2.copy(alpha = 0.85f)))) else Modifier.glass(P, 22.dp)
    Box(Modifier.squish(enabled, onClick).graphicsLayer { alpha = if (enabled) 1f else 0.5f }.then(m).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (filled) P.onAccent else P.txt, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Gap(h: Int = 8) { Spacer(Modifier.height(h.dp)) }

@Composable
fun SegRow(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().glass(P, 22.dp).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (id, label) ->
            val on = id == selected
            val fill by animateColorAsState(if (on) P.accent else Color.Transparent, tween(220), label = "seg")
            Box(Modifier.weight(1f).clip(CircleShape).background(fill).clickable { onPick(id) }.padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center) { Text(label, color = if (on) P.onAccent else P.dim, fontSize = 12.sp) }
        }
    }
}

// ---------- dialogs ----------
@Composable
private fun GlassDialog(title: String, onDismiss: () -> Unit, confirm: @Composable () -> Unit, dismiss: (@Composable () -> Unit)?, body: @Composable () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, containerColor = P.panel, shape = RoundedCornerShape(28.dp),
        title = if (title.isEmpty()) null else { { Text(title, color = P.txt, fontSize = 17.sp) } },
        text = body, confirmButton = confirm, dismissButton = dismiss)
}

@Composable
fun PromptDialog(title: String, labels: List<String>, initial: List<String>, onOk: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val vals = remember { mutableStateListOf<String>().also { it.addAll(initial) } }
    GlassDialog(title, onDismiss,
        { TextButton(onClick = { onOk(vals.toList()) }) { Text(L("تأیید", "OK", "ОК", "确定")) } },
        { TextButton(onClick = onDismiss) { Text(L("انصراف", "Cancel", "Отмена", "取消")) } }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            labels.forEachIndexed { i, l ->
                OutlinedTextField(value = vals[i], onValueChange = { vals[i] = it }, label = { Text(l, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textStyle = ltr)
            }
        }
    }
}

@Composable
fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    GlassDialog(title, onDismiss, {}, { TextButton(onClick = onDismiss) { Text(L("بستن", "Close", "Закрыть", "关闭")) } }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            options.forEach { (v, label) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPick(v) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = v == selected, onClick = { onPick(v) })
                    Text(label, color = P.txt, modifier = Modifier.padding(horizontal = 6.dp))
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(text: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    GlassDialog("", onDismiss,
        { TextButton(onClick = onYes) { Text(L("بله", "Yes", "Да", "是")) } },
        { TextButton(onClick = onDismiss) { Text(L("خیر", "No", "Нет", "否")) } }) { Text(text, color = P.txt) }
}

@Composable
fun MessageDialog(title: String, text: String, onDismiss: () -> Unit) {
    GlassDialog(title, onDismiss, { TextButton(onClick = onDismiss) { Text(L("بستن", "Close", "Закрыть", "关闭")) } }, null) {
        Column(Modifier.verticalScroll(rememberScrollState())) { Text(text, color = P.txt, fontSize = 13.sp) }
    }
}

@Composable
fun UpdateDialog(version: String, onDownload: () -> Unit, onCancel: () -> Unit) {
    GlassDialog(L("نسخه‌ی جدید $version", "New version $version", "Новая версия $version", "新版本 $version"), onCancel,
        { TextButton(onClick = onDownload) { Text(L("دانلود", "Download", "Скачать", "下载")) } },
        { TextButton(onClick = onCancel) { Text(L("بعداً", "Later", "Позже", "以后")) } }) {
        Text(L("فایل توی مرورگر دانلود می‌شه؛ بعدش بازش کن تا نصب بشه.", "The file downloads in your browser; open it there to install.",
            "Файл скачается в браузере; откройте его, чтобы установить.", "文件将在浏览器中下载，打开即可安装。"), color = P.txt, fontSize = 13.sp)
    }
}

// ---------- icons ----------
private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()

val CopyIcon by lazy { icon("Copy", "M8 2h12v14H8zm2 2v10h8V4zM4 6h2v14h10v2H4z") }
val QrIcon by lazy { icon("Qr", "M3 3h8v8H3zm2 2v4h4V5zM13 3h8v8h-8zm2 2v4h4V5zM3 13h8v8H3zm2 2v4h4v-4zM13 13h3v3h-3zM18 13h3v3h-3zM13 18h3v3h-3zM18 18h3v3h-3z") }
val BackIcon by lazy { icon("Back", "M20 11H7.8l5.6-5.6L12 4l-8 8 8 8 1.4-1.4L7.8 13H20z") }
val ShieldIcon by lazy { icon("Shield", "M12 2L4 5v6c0 5 3.4 9.4 8 11 4.6-1.6 8-6 8-11V5zM12 4.1l6 2.3V11c0 3.9-2.5 7.5-6 8.9-3.500-1.400-6-5-6-8.900V6.4z") }
val GlobeIcon by lazy { icon("Globe", "M12 2a10 10 0 100 20 10 10 0 000-20zm7 6h-3c-.3-1.4-.8-2.700-1.400-3.700A8 8 0 0119 8zM12 4c.8 1.100 1.500 2.500 1.900 4h-3.800c.4-1.500 1.100-2.900 1.900-4zM4.300 14a8 8 0 010-4h3.4a16 16 0 000 4zM5 16h3c.3 1.4.8 2.700 1.400 3.700A8 8 0 015 16zM8 8H5a8 8 0 014.400-3.700C8.800 5.300 8.300 6.600 8 8zM12 20c-.8-1.100-1.500-2.500-1.900-4h3.800c-.4 1.500-1.100 2.900-1.900 4zM14.300 14H9.700a14 14 0 010-4h4.600a14 14 0 010 4zM14.600 19.700c.6-1 1.100-2.300 1.400-3.700h3a8 8 0 01-4.400 3.700zM16.300 14a16 16 0 000-4h3.400a8 8 0 010 4z") }
val GaugeIcon by lazy { icon("Gauge", "M12 4a10 10 0 00-8.700 15h2.4A8 8 0 1118.300 19h2.4A10 10 0 0012 4zm4.500 4.100l-5.6 4.500a2 2 0 102.500 2.700z") }
val TimerIcon by lazy { icon("Timer", "M9 1h6v2H9zM12 4a9 9 0 100 18 9 9 0 000-18zm0 16a7 7 0 110-14 7 7 0 010 14zm-1-12h2v6h-2z") }
val BlockIcon by lazy { icon("Block", "M12 2a10 10 0 100 20 10 10 0 000-20zM4 12a8 8 0 0112.900-6.300L5.700 16.900A8 8 0 014 12zm8 8a8 8 0 01-4.900-1.700L18.300 7.100A8 8 0 0112 20z") }
val ShareNetIcon by lazy { icon("Lan", "M10 3h4v5h-1v3h6v5h2v5h-6v-5h2v-3H7v3h2v5H3v-5h2v-5h6V8h-1z") }
val DiskIcon by lazy { icon("Disk", "M4 4h13l3 3v13H4zm2 2v12h12V8l-2-2v4H7V6zm3 0v2h5V6zm3 6a2.500 2.500 0 100 5 2.500 2.500 0 000-5z") }

@Composable
fun Ic(v: ImageVector, size: Int = 22, tint: Color = P.dim, modifier: Modifier = Modifier) {
    Icon(v, null, modifier.size(size.dp), tint = tint)
}

@Composable
fun IcBtn(v: ImageVector, tint: Color = P.dim, size: Int = 22, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Ic(v, size, tint) }
}

fun fmtBytes(b: Long): String {
    if (b < 0) return "—"
    val u = listOf("B", "KB", "MB", "GB", "TB")
    var n = b.toDouble(); var i = 0
    while (n >= 1024 && i < 4) { n /= 1024; i++ }
    return (if (i == 0) n.toLong().toString() else "%.1f".format(n)) + " " + u[i]
}

fun fmtSpeed(b: Long): String {
    var n = b.toDouble(); var i = 0
    val u = listOf("B/s", "KB/s", "MB/s", "GB/s")
    while (n >= 1024 && i < 3) { n /= 1024; i++ }
    return (if (i == 0) n.toLong().toString() else "%.1f".format(n)) + " " + u[i]
}

// ---------- flags (bundled images: they look the same on every phone) ----------
private val flagCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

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

/** Display name without flag letters and pictographs. */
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

/** Two regional-indicator symbols -> "us". */
fun flagCode(emoji: String): String {
    if (emoji.length < 4) return ""
    val a = emoji.codePointAt(0)
    val b = emoji.codePointAt(Character.charCount(a))
    return "" + ('a' + (a - 0x1F1E6)) + ('a' + (b - 0x1F1E6))
}

@Composable
fun FlagImage(cc: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    val code = cc.lowercase()
    val bmp = remember(code) {
        flagCache[code] ?: runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.assets.open("flags/$code.webp").use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 160) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            ctx.assets.open("flags/$code.webp").use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
        }.getOrNull()?.also { flagCache[code] = it }
    }
    if (bmp != null) Image(bitmap = bmp, contentDescription = null, modifier = modifier, contentScale = contentScale)
}

/** Flag of a server in a circle, or a globe when its name has none. */
@Composable
fun FlagBadge(cc: String, size: Int = 40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(P.dim.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Ic(GlobeIcon, size / 2, P.dim)
        if (cc.isNotEmpty()) FlagImage(cc, Modifier.fillMaxSize())
    }
}
val SettingsTune by lazy { icon("Tune", "M3 17v2h6v-2zM3 5v2h10V5zm10 16v-2h8v-2h-8v-2h-2v6zM7 9v2H3v2h4v2h2V9zm14 4v-2H11v2zm-6-4h2V7h4V5h-4V3h-2z") }
