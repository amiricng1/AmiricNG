package com.amiric.vpn

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

class MenuAction(val icon: ImageVector, val label: String, val danger: Boolean = false, val run: () -> Unit)

/** Long-press menu: a liquid glass sheet over a blurred screen (real blur on Android 12+). */
@Composable
fun GlassMenu(title: String, subtitle: String, actions: List<MenuAction>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val p = P
        val ctx = LocalContext.current
        val view = LocalView.current
        val blur = Build.VERSION.SDK_INT >= 31 &&
            (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).isCrossWindowBlurEnabled
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setDimAmount(if (blur) 0.28f else 0.5f)
            if (Build.VERSION.SDK_INT >= 31 && blur) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.attributes = window.attributes.apply { blurBehindRadius = 70 }
            }
        }
        val pop = remember { Animatable(0f) }
        LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 420f)) }
        val shape = RoundedCornerShape(32.dp)
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss).padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier.widthIn(max = 340.dp).fillMaxWidth()
                    .graphicsLayer { val k = 0.86f + 0.14f * pop.value; scaleX = k; scaleY = k; alpha = pop.value.coerceIn(0f, 1f) }
                    .clip(shape)
                    .background(p.panel.copy(alpha = if (blur) 0.58f else 0.94f))
                    .background(Brush.verticalGradient(listOf(p.glassHi, Color.Transparent, p.accent.copy(alpha = 0.10f))))
                    .border(1.2.dp, Brush.linearGradient(listOf(p.edgeHi, p.edgeLo, p.edgeLo, p.edgeHi)), shape)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(title, color = p.txt, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotEmpty()) Text(subtitle, color = p.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                actions.forEach { a ->
                    val tint = if (a.danger) p.red else p.txt
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp).squish(onClick = { onDismiss(); a.run() }).glass(p, 20.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background((if (a.danger) p.red else p.accent).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Ic(a.icon, 18, if (a.danger) p.red else p.accent)
                        }
                        Text(a.label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                }
            }
        }
    }
}
