package com.amiric.vpn

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One country of assets/world.txt: "CC|x,y|x,y x,y ...;x,y ..." on a 3600 x 1800 plate. */
private class Country(val cc: String, val cx: Float, val cy: Float, val path: Path, val bounds: Rect)

@Volatile private var worldCache: List<Country>? = null

private fun parseCountry(line: String): Country? {
    val parts = line.split('|')
    if (parts.size != 3) return null
    val (cx, cy) = parts[1].split(',').map { it.toFloat() }
    val path = Path()
    var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
    for (ring in parts[2].split(';')) {
        var first = true
        for (pt in ring.split(' ')) {
            val i = pt.indexOf(',')
            if (i < 0) continue
            val x = pt.substring(0, i).toFloat()
            val y = pt.substring(i + 1).toFloat()
            if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
        }
        path.close()
    }
    return Country(parts[0], cx, cy, path, Rect(l, t, r, b))
}

private fun loadWorld(c: Context): List<Country> = worldCache ?: c.assets.open("world.txt").bufferedReader().useLines { lines ->
    lines.mapNotNull { runCatching { parseCountry(it) }.getOrNull() }.toList()
}.also { worldCache = it }

/**
 * The world behind the connect button. It slides to the country of the selected server; once connected it zooms in on the
 * exit country, lights it up and sends a few pulses from it (a few, not for ever: an endless animation eats the battery).
 */
@Composable
fun WorldMap(cc: String, connected: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val world by produceState(initialValue = worldCache ?: emptyList()) {
        value = withContext(Dispatchers.Default) { runCatching { loadWorld(ctx) }.getOrDefault(emptyList()) }
    }
    val target = remember(world, cc) { world.firstOrNull { it.cc.equals(cc, true) } }
    val cx by animateFloatAsState(target?.cx ?: 2330f, tween(1400, easing = FastOutSlowInEasing), label = "mapX")
    val cy by animateFloatAsState(target?.cy ?: 580f, tween(1400, easing = FastOutSlowInEasing), label = "mapY")
    val span by animateFloatAsState(if (connected && target != null) 700f else 1200f, tween(1400, easing = FastOutSlowInEasing), label = "mapZ")
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(connected, cc) {
        if (connected) repeat(4) { pulse.snapTo(0f); pulse.animateTo(1f, tween(1500, easing = LinearEasing)) }
    }
    val p = P
    Canvas(modifier) {
        if (world.isEmpty()) return@Canvas
        val k = size.width / span
        val ax = size.width / 2
        val ay = size.height * 0.34f
        val view = Rect(cx - ax / k, cy - ay / k, cx + (size.width - ax) / k, cy + (size.height - ay) / k)
        val lit = if (connected) p.green else p.accent
        withTransform({
            translate(ax - cx * k, ay - cy * k)
            scale(k, k, Offset.Zero)
        }) {
            val edge = Stroke(0.8.dp.toPx() / k)
            for (c in world) {
                if (!c.bounds.overlaps(view)) continue
                val on = c === target
                drawPath(c.path, if (on) lit.copy(alpha = 0.34f) else p.land)
                drawPath(c.path, if (on) lit else p.border, style = edge)
            }
        }
        if (target != null) {
            val at = Offset(ax + (target.cx - cx) * k, ay + (target.cy - cy) * k)
            if (connected && pulse.value < 1f) drawCircle(lit.copy(alpha = 0.6f * (1f - pulse.value)), 8.dp.toPx() + pulse.value * 52.dp.toPx(), at, style = Stroke(2.dp.toPx()))
            drawCircle(lit.copy(alpha = 0.30f), 13.dp.toPx(), at)
            drawCircle(Color.White, 6.dp.toPx(), at)
            drawCircle(lit, 4.dp.toPx(), at)
        }
    }
}
