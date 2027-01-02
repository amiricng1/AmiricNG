package com.amiric.vpn

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext

/** The logo in the app's accent colour: only the blue glass changes hue, the silver "A" stays. */
@Composable
fun AppLogo(modifier: Modifier = Modifier) {
    val res = LocalContext.current.resources
    val accent = P.accent.toArgb()
    val image = remember(accent) { tinted(BitmapFactory.decodeResource(res, R.drawable.logo_square), accent).asImageBitmap() }
    Image(image, null, modifier)
}

private fun tinted(src: Bitmap, accent: Int): Bitmap {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent, hsv)
    val shift = hsv[0] - 218f            // 218 = hue of the blue in the artwork
    if (kotlin.math.abs(shift) < 8f) return src
    val px = IntArray(src.width * src.height)
    src.getPixels(px, 0, src.width, 0, 0, src.width, src.height)
    for (i in px.indices) {
        val c = px[i]
        android.graphics.Color.colorToHSV(c, hsv)
        if (hsv[1] < 0.18f) continue
        hsv[0] = (hsv[0] + shift + 360f) % 360f
        px[i] = android.graphics.Color.HSVToColor(c ushr 24, hsv)
    }
    return Bitmap.createBitmap(px, src.width, src.height, Bitmap.Config.ARGB_8888)
}
