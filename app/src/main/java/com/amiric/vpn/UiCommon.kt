package com.amiric.vpn

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Pal(
    val bg: Color, val panel: Color, val line: Color, val txt: Color, val dim: Color, val nav: Color,
    val blue: Color, val accent: Color, val green: Color, val amber: Color, val red: Color, val onAccent: Color,
)

// Logo palette: black -> deep navy gradient background, white + steel-grey accents (the gradient itself is the window background).
val DarkPal = Pal(
    bg = Color.Transparent, panel = Color(0xFF0A1830), line = Color(0xFF1E2F4D), txt = Color(0xFFFEFDFD), dim = Color(0xFF84888E),
    nav = Color(0xFF01132F), blue = Color(0xFF01132F), accent = Color.White, green = Color(0xFF52E08F),
    amber = Color(0xFFFFC24A), red = Color(0xFFFF5C6C), onAccent = Color(0xFF01132F),
)
val LightPal = Pal(
    bg = Color(0xFFEEF1F6), panel = Color.White, line = Color(0xFFD5DBE6), txt = Color(0xFF01132F), dim = Color(0xFF5E6675),
    nav = Color.White, blue = Color(0xFF01132F), accent = Color(0xFF01132F), green = Color(0xFF12B866),
    amber = Color(0xFFD98A00), red = Color(0xFFD93A4A), onAccent = Color.White,
)

val LocalPal = staticCompositionLocalOf { DarkPal }

/** Thin line (a little lighter than the navy background) under the subscription chips. */
val BlueLine = Color(0xFF2A4C84)

val P: Pal
    @Composable
    @ReadOnlyComposable
    get() = LocalPal.current

@Composable
fun AmiricTheme(content: @Composable () -> Unit) {
    val s = Repo.settings
    val sysDark = isSystemInDarkTheme()
    val dark = when (s.uiMode) { "light" -> false; "dark" -> true; else -> sysDark }
    val ctx = LocalContext.current
    var pal = if (dark) DarkPal else LightPal
    var scheme = if (dark)
        darkColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.panel, onSurface = pal.txt, onBackground = pal.txt,
            surfaceVariant = pal.panel, onSurfaceVariant = pal.dim, outline = pal.line,
            surfaceContainer = pal.panel, surfaceContainerHigh = pal.panel, surfaceContainerHighest = pal.panel,
            surfaceContainerLow = pal.panel, surfaceContainerLowest = pal.panel)
    else
        lightColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.panel, onSurface = pal.txt, onBackground = pal.txt,
            surfaceVariant = pal.panel, onSurfaceVariant = pal.dim, outline = pal.line,
            surfaceContainer = pal.panel, surfaceContainerHigh = pal.panel, surfaceContainerHighest = pal.panel,
            surfaceContainerLow = pal.panel, surfaceContainerLowest = pal.panel)
    if (s.dynamicColor && Build.VERSION.SDK_INT >= 31) {
        scheme = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        pal = pal.copy(accent = scheme.primary, bg = scheme.background, panel = scheme.surfaceVariant, txt = scheme.onBackground,
            dim = scheme.onSurfaceVariant, line = scheme.outline, nav = scheme.surface)
    }
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }
    val dir = if (Repo.isFa()) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalPal provides pal, LocalLayoutDirection provides dir) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

fun updSettings(f: (Settings) -> Settings) {
    Repo.settings = f(Repo.settings)
    Repo.dirty = true
    Repo.save()
}

val ltr = TextStyle(textDirection = TextDirection.Ltr)

@Composable
fun CardBox(modifier: Modifier = Modifier, borderColor: Color? = null, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    var m = modifier.fillMaxWidth().clip(shape).background(P.panel).border(BorderStroke(1.dp, borderColor ?: P.line), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
fun Btn(text: String, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (filled) P.accent else P.panel, contentColor = if (filled) P.onAccent else P.txt),
        border = if (filled) null else BorderStroke(1.dp, P.line),
    ) { Text(text, fontSize = 13.sp) }
}

@Composable
fun SectionHeader(title: String, open: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = P.accent, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Ic(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, 24, P.accent)
    }
}

@Composable
fun SwitchRow(title: String, desc: String = "", checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = if (enabled) P.txt else P.dim, fontSize = 15.sp)
            if (desc.isNotEmpty()) Text(desc, color = P.dim, fontSize = 12.sp)
        }
        AmiricSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun InfoRow(title: String, value: String, enabled: Boolean = true, onClick: (() -> Unit)? = null) {
    var m = Modifier.fillMaxWidth()
    if (onClick != null && enabled) m = m.clickable(onClick = onClick)
    Column(m.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = if (enabled) P.txt else P.dim, fontSize = 15.sp)
        if (value.isNotEmpty()) Text(value, color = P.dim, fontSize = 13.sp, style = ltr)
    }
}

@Composable
fun TextRow(title: String, value: String, display: String = value, enabled: Boolean = true, onSave: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    InfoRow(title, display.ifEmpty { "—" }, enabled) { open = true }
    if (open) PromptDialog(title, listOf(title), listOf(value), { onSave(it[0].trim()); open = false }, { open = false })
}

@Composable
fun ChoiceRow(title: String, value: String, options: List<Pair<String, String>>, enabled: Boolean = true, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    InfoRow(title, options.firstOrNull { it.first == value }?.second ?: value, enabled) { open = true }
    if (open) ChoiceDialog(title, options, value, { onPick(it); open = false }, { open = false })
}

@Composable
fun PromptDialog(title: String, labels: List<String>, initial: List<String>, onOk: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val vals = remember { mutableStateListOf<String>().also { it.addAll(initial) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.panel,
        title = { Text(title, color = P.txt, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                labels.forEachIndexed { i, l ->
                    OutlinedTextField(
                        value = vals[i], onValueChange = { vals[i] = it }, label = { Text(l, fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textStyle = ltr,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onOk(vals.toList()) }) { Text(L("تأیید", "OK")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("انصراف", "Cancel")) } },
    )
}

@Composable
fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.panel,
        title = { Text(title, color = P.txt, fontSize = 17.sp) },
        text = {
            Column {
                options.forEach { (v, label) ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(v) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = v == selected, onClick = { onPick(v) })
                        Text(label, color = P.txt, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("بستن", "Close")) } },
    )
}

@Composable
fun ConfirmDialog(text: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.panel,
        text = { Text(text, color = P.txt) },
        confirmButton = { TextButton(onClick = onYes) { Text(L("بله", "Yes")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("خیر", "No")) } },
    )
}

@Composable
fun MessageDialog(title: String, text: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.panel,
        title = { Text(title, color = P.txt, fontSize = 17.sp) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(text, color = P.txt, fontSize = 13.sp) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L("بستن", "Close")) } },
    )
}

@Composable
fun UpdateDialog(version: String, progress: Int, error: String, ready: Boolean, onDownload: () -> Unit, onCancel: () -> Unit) {
    val busy = progress >= 0
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        containerColor = P.panel,
        title = { Text(L("نسخه‌ی جدید $version", "New version $version"), color = P.txt, fontSize = 17.sp) },
        text = {
            Column {
                Text(
                    if (busy) L("در حال دانلود... ${progress}٪", "Downloading... ${progress}%")
                    else if (ready) L("آپدیت قبلاً دانلود شده و آماده‌ی نصبه.", "The update is already downloaded and ready to install.")
                    else L("یه آپدیت جدید از AmiricNG منتشر شده. دانلود و نصب بشه؟", "A new AmiricNG update is available. Download and install it?"),
                    color = P.txt, fontSize = 13.sp,
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = P.amber, fontSize = 12.sp)
                }
            }
        },
        confirmButton = { if (!busy) TextButton(onClick = onDownload) { Text(if (ready) L("نصب", "Install") else L("دانلود", "Download")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(L("لغو", "Cancel")) } },
    )
}

@Composable
fun Gap(h: Int = 8) { Spacer(Modifier.height(h.dp)) }

@Composable
fun SegRow(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(P.panel).border(1.dp, P.line, RoundedCornerShape(10.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (id, label) ->
            val on = id == selected
            androidx.compose.foundation.layout.Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) P.accent else Color.Transparent)
                    .clickable { onPick(id) }.padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) P.onAccent else P.dim, fontSize = 13.sp) }
        }
    }
}


// ---------- consistent vector icons (no emoji / glyph size differences) ----------
@Composable
fun Ic(v: ImageVector, size: Int = 22, tint: Color = P.dim, modifier: Modifier = Modifier) {
    Icon(v, null, modifier.size(size.dp), tint = tint)
}

@Composable
fun IcBtn(v: ImageVector, tint: Color = P.dim, size: Int = 22, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Ic(v, size, tint) }
}

fun fmtBytes(b: Long): String {
    if (b < 0) return "—"
    val u = listOf("B", "KB", "MB", "GB", "TB")
    var n = b.toDouble(); var i = 0
    while (n >= 1024 && i < 4) { n /= 1024; i++ }
    return (if (i == 0) n.toLong().toString() else "%.1f".format(n)) + " " + u[i]
}

@Composable
fun AmiricSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    androidx.compose.material3.Switch(
        checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
        colors = androidx.compose.material3.SwitchDefaults.colors(
            checkedThumbColor = P.onAccent, checkedTrackColor = P.accent, checkedBorderColor = P.accent,
            uncheckedThumbColor = P.dim, uncheckedTrackColor = P.panel, uncheckedBorderColor = P.line,
        ),
    )
}


// ---------- flags (bundled Twemoji images: look the same on every phone and on Windows) ----------
private val flagCache = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

/** Two regional-indicator symbols -> "us". */
fun flagCode(emoji: String): String {
    if (emoji.length < 4) return ""
    val a = emoji.codePointAt(0)
    val b = emoji.codePointAt(Character.charCount(a))
    return "" + ('a' + (a - 0x1F1E6)) + ('a' + (b - 0x1F1E6))
}

/**
 * Country flag from assets/flags. Small uses (list rows) are decoded at about 160 px so hundreds of high-resolution flags never eat the memory;
 * [big] (the header background) is decoded in full for a sharp picture.
 */
@Composable
fun FlagImage(cc: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit, alignment: Alignment = Alignment.Center, big: Boolean = false) {
    val ctx = LocalContext.current
    val code = cc.lowercase()
    val key = if (big) "$code@L" else code
    val bmp = remember(key) {
        flagCache[key] ?: runCatching {
            val opts = BitmapFactory.Options()
            if (!big) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.assets.open("flags/$code.webp").use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 160) sample *= 2
                opts.inSampleSize = sample
            }
            ctx.assets.open("flags/$code.webp").use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
        }.getOrNull()?.also { flagCache[key] = it }
    }
    if (bmp != null) Image(bitmap = bmp, contentDescription = null, modifier = modifier, contentScale = contentScale, alignment = alignment)
}

/** Regular octagon with a vertex on top - the shape of the logo. */
val OctagonShape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = minOf(cx, cy)
    for (k in 0 until 8) {
        val ang = Math.toRadians(-90.0 + 45.0 * k)
        val x = (cx + r * cos(ang)).toFloat()
        val y = (cy + r * sin(ang)).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
