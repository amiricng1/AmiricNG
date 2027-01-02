package com.amiric.vpn

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.Binarizer
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// ---------- QR encode / decode (ZXing core: pure Java, works on phones without Google Play services) ----------
object QrCodec {
    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to java.lang.Boolean.TRUE,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )

    /** Black-on-white QR bitmap, every module is a whole number of pixels so it stays razor sharp when scaled. */
    fun encode(text: String, targetPx: Int = 720): Bitmap {
        val hints = HashMap<EncodeHintType, Any>()
        hints[EncodeHintType.MARGIN] = 2
        hints[EncodeHintType.ERROR_CORRECTION] = if (text.length > 700) ErrorCorrectionLevel.L else ErrorCorrectionLevel.M
        // plain ASCII links (almost all of them) need no charset marker; names with Persian letters / emoji do
        if (text.any { it.code > 127 }) hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        val k = maxOf(1, targetPx / m.width)
        val w = m.width * k
        val h = m.height * k
        val px = IntArray(w * h)
        val black = 0xFF000000.toInt()
        val white = 0xFFFFFFFF.toInt()
        for (y in 0 until h) {
            val my = y / k
            val row = y * w
            for (x in 0 until w) px[row + x] = if (m.get(x / k, my)) black else white
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun scaleDown(src: Bitmap, maxSide: Int): Bitmap {
        val big = maxOf(src.width, src.height)
        if (big <= maxSide) return src
        val f = maxSide.toFloat() / big
        return Bitmap.createScaledBitmap(src, (src.width * f).toInt().coerceAtLeast(1), (src.height * f).toInt().coerceAtLeast(1), true)
    }

    /** Looks for a QR code in a picture (gallery / screenshot). Tries a few sizes and both polarities. */
    fun decode(src: Bitmap): String? {
        val makers = listOf<(LuminanceSource) -> Binarizer>({ HybridBinarizer(it) }, { GlobalHistogramBinarizer(it) })
        for (side in intArrayOf(1600, 900, 500)) {
            val b = scaleDown(src, side)
            val w = b.width
            val h = b.height
            val px = IntArray(w * h)
            b.getPixels(px, 0, w, 0, 0, w, h)
            val ls = RGBLuminanceSource(w, h, px)
            for (mk in makers) {
                for (inverted in booleanArrayOf(false, true)) {
                    try {
                        val s: LuminanceSource = if (inverted) ls.invert() else ls
                        return QRCodeReader().decode(BinaryBitmap(mk(s)), decodeHints).text
                    } catch (e: Exception) { /* not found at this setting, try the next one */ }
                }
            }
        }
        return null
    }

    fun decodeUri(ctx: Context, uri: Uri): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        return decode(bmp)
    }

    /** Reads a QR code from a picture and adds what it contains (config link, several links or a subscription URL). */
    suspend fun importFromUri(ctx: Context, uri: Uri): Int {
        val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { decodeUri(ctx, uri) }
            ?: error(L("توی عکس QR کدی پیدا نشد.", "No QR code found in the picture.", "На картинке нет QR-кода.", "图片中未找到二维码。"))
        return Repo.importText(text)
    }
}

/** Feeds camera frames (Y plane) to ZXing. Calls [onFound] once per detected code. */
private class QrAnalyzer(private val onFound: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = QRCodeReader()
    private val hints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to java.lang.Boolean.TRUE,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )

    override fun analyze(image: ImageProxy) {
        try {
            val plane = image.planes[0]
            val buf = plane.buffer
            val data = ByteArray(buf.remaining())
            buf.get(data)
            val src = PlanarYUVLuminanceSource(data, plane.rowStride, image.height, 0, 0, image.width, image.height, false)
            var text: String? = null
            try { text = reader.decode(BinaryBitmap(HybridBinarizer(src)), hints).text } catch (e: Exception) { /* nothing in this frame */ }
            if (text == null) {
                try { text = reader.decode(BinaryBitmap(HybridBinarizer(src.invert())), hints).text } catch (e: Exception) { /* nothing */ }
            }
            if (text != null) onFound(text)
        } catch (e: Exception) {
            // a bad frame must never crash the scanner
        } finally {
            reader.reset()
            image.close()
        }
    }
}

private fun Context.findActivity(): ComponentActivity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is ComponentActivity) return c
        c = c.baseContext
    }
    return null
}

// ---------- lightning bolt icon (Material icons-core has none) ----------
val BoltIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Bolt", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(pathData = PathParser().parsePathString("M13 2L4 14h6l-1 8 9-12h-6z").toNodes(), fill = SolidColor(Color.Black))
        .build()
}

// ---------- UI ----------
@Composable
private fun ScanPill(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0x66000000)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Full-screen camera view that reports the first QR code it sees. */
@Composable
fun QrScannerDialog(onResult: (String) -> Unit, onGallery: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val onResultNow by rememberUpdatedState(onResult)
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var denied by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf("") }
    var cam by remember { mutableStateOf<Camera?>(null) }
    var hasFlash by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; denied = !ok }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.CAMERA) }

    val previewView = remember {
        PreviewView(ctx).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE   // TextureView: Compose can draw on top of it
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(granted) {
        var provider: ProcessCameraProvider? = null
        val exec = Executors.newSingleThreadExecutor()
        if (granted) {
            val done = AtomicBoolean(false)
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                try {
                    val owner = ctx.findActivity() ?: error("no activity")
                    val p = future.get()
                    provider = p
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val selector = ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build()
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(selector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(exec, QrAnalyzer { text ->
                        if (done.compareAndSet(false, true)) previewView.post { onResultNow(text) }
                    })
                    p.unbindAll()
                    val c = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    cam = c
                    hasFlash = c.cameraInfo.hasFlashUnit()
                } catch (e: Exception) {
                    failure = e.message ?: "camera error"
                }
            }, ContextCompat.getMainExecutor(ctx))
        }
        onDispose {
            runCatching { provider?.unbindAll() }
            cam = null
            exec.shutdown()
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (granted) AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            // aiming frame
            Box(Modifier.align(Alignment.Center).size(250.dp).border(3.dp, Color.White, RoundedCornerShape(18.dp)))
            // top bar: close | flash | gallery
            Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IcBtn(Icons.Default.Close, Color.White, 24, onClose)
                Spacer(Modifier.weight(1f))
                if (hasFlash) ScanPill(if (torch) L("فلش ✓", "Flash ✓", "Вспышка ✓", "闪光灯 ✓") else L("فلش", "Flash", "Вспышка", "闪光灯")) { torch = !torch; cam?.cameraControl?.enableTorch(torch) }
                ScanPill(L("گالری", "Gallery", "Галерея", "相册"), onGallery)
            }
            // hint / problems
            val msg = when {
                failure.isNotEmpty() -> failure
                denied -> L("اجازه‌ی دوربین داده نشد. از «گالری» عکس QR رو انتخاب کن یا اجازه رو توی تنظیمات گوشی بده.",
                    "Camera permission was denied. Pick a QR picture from the gallery, or allow the camera in the phone settings.")
                else -> L("QR کد رو داخل کادر بگیر", "Point the camera at a QR code", "Наведите камеру на QR-код", "将相机对准二维码")
            }
            Text(msg, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 28.dp, vertical = 48.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Color(0x77000000)).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

/** Shows a QR code for a server link / subscription URL, with a copy button. */
@Composable
fun QrDialog(title: String, text: String, onCopy: () -> Unit, onClose: () -> Unit) {
    val bmp = remember(text) { runCatching { QrCodec.encode(text) }.getOrNull() }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = P.panel,
        title = { Text(title, color = P.txt, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(), contentDescription = null, filterQuality = FilterQuality.None,
                        modifier = Modifier.size(260.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                    )
                } else {
                    Text(L("این لینک برای QR کد خیلی طولانیه.", "This link is too long for a QR code.", "Ссылка слишком длинная для QR-кода.", "链接太长，无法生成二维码。"), color = P.amber, fontSize = 13.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(if (text.length > 110) text.take(110) + "…" else text, color = P.dim, fontSize = 11.sp, style = ltr, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(L("بستن", "Close", "Закрыть", "关闭")) } },
        dismissButton = { TextButton(onClick = onCopy) { Text(L("کپی لینک", "Copy link", "Копировать ссылку", "复制链接")) } },
    )
}
