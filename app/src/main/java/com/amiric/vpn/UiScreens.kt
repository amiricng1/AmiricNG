package com.amiric.vpn

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

// =====================================================================================
// Settings (same structure as v2rayNG: UI / VPN / Core / Mux / Fragment / Observatory / Advanced / Mode)
// =====================================================================================
@Composable
fun SettingsScreen(a: Actions) {
    val s = Repo.settings
    var oUi by remember { mutableStateOf(true) }
    var oVpn by remember { mutableStateOf(true) }
    var oCore by remember { mutableStateOf(true) }
    var oMux by remember { mutableStateOf(false) }
    var oFrag by remember { mutableStateOf(false) }
    var oObs by remember { mutableStateOf(false) }
    var oAdv by remember { mutableStateOf(true) }
    var oMode by remember { mutableStateOf(true) }
    fun int(v: String, lo: Int, hi: Int, f: (Settings, Int) -> Settings) { v.toIntOrNull()?.let { n -> updSettings { f(it, n.coerceIn(lo, hi)) } } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // first option on the screen, outside the collapsible sections
        SwitchRow(L("تست تأخیر واقعی خودکار هنگام ورود", "Auto real-delay test on app start"), L("با باز شدن برنامه تأخیر واقعی (از طریق هسته، نه پینگ TCP) همه‌ی سرورها تست می‌شه.", "Real delay (through the core, not TCP ping) is measured for every server when the app opens."), s.autoPing) { v -> updSettings { it.copy(autoPing = v) } }
        HorizontalDivider(color = P.line)

        // ---------- UI ----------
        SectionHeader(L("تنظیمات رابط کاربری", "UI settings"), oUi) { oUi = !oUi }
        if (oUi) {
            SwitchRow(L("نمایش سرعت", "Enable speed display"), L("سرعت فعلی در نوتیفیکیشن نشون داده می‌شه.", "Show current speeds in the notification."), s.speedInNotif) { v -> updSettings { it.copy(speedInNotif = v) } }
            SwitchRow(L("تأیید قبل از حذف کانفیگ", "Delete config confirmation"), L("حذف سرور نیاز به تأیید دوباره داره.", "Deleting a config requires a second confirmation."), s.confirmDelete) { v -> updSettings { it.copy(confirmDelete = v) } }
            SwitchRow(L("نمایش دو ستونه", "Use two-column layout"), L("لیست سرورها در دو ستون.", "Display the profile list in two columns."), s.twoColumn) { v -> updSettings { it.copy(twoColumn = v) } }
            SwitchRow(L("رنگ پویا", "Enable dynamic color"), L("فقط اندروید ۱۲ به بالا.", "Only works on Android 12+ devices"), s.dynamicColor,
                enabled = android.os.Build.VERSION.SDK_INT >= 31) { v -> updSettings { it.copy(dynamicColor = v) } }
            ChoiceRow(L("زبان", "Language"), s.language, listOf("auto" to L("خودکار", "Auto"), "fa" to "فارسی", "en" to "English")) { v -> updSettings { it.copy(language = v) } }
            ChoiceRow(L("حالت نمایش", "UI mode settings"), s.uiMode, listOf("system" to L("مطابق سیستم", "Follow system"), "light" to L("روشن", "Light"), "dark" to L("تیره", "Dark"))) { v -> updSettings { it.copy(uiMode = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- VPN ----------
        SectionHeader(L("تنظیمات VPN", "VPN Settings"), oVpn) { oVpn = !oVpn }
        if (oVpn) {
            // the window loses focus while Android's dialog is open: read the real state again when it comes back
            val ctx = LocalContext.current
            val focused = LocalWindowInfo.current.isWindowFocused
            val free = remember(focused) { batteryUnrestricted(ctx) }
            SwitchRow(L("اجرا در پس‌زمینه بدون محدودیت", "Unrestricted background use"), L("برای اینکه گوشی VPN رو نخوابونه و نوتیف‌ها برسن", "Keeps the phone from stopping the VPN, so notifications arrive"), free) { _ -> a.battery() }
            InfoRow(L("Always-on VPN (تونل دائمی کل گوشی)", "Always-on VPN"), L("تنظیمات VPN گوشی ← چرخ‌دنده‌ی AmiricNG ← VPN همیشه روشن", "Android VPN settings → AmiricNG gear → Always-on VPN"), onClick = a.vpnSettings)
            SwitchRow("IPv6", L("افزودن آدرس و مسیر IPv6 به رابط VPN", "Add IPv6 address and routes to the VPN interface"), s.ipv6) { v -> updSettings { it.copy(ipv6 = v) } }
            SwitchRow(L("اولویت IPv6", "Prefer IPv6"), L("ترجیح IPv6 هنگام resolve کردن دامنه", "Prefer IPv6 addresses when resolving domain names"), s.preferIpv6, enabled = s.ipv6) { v -> updSettings { it.copy(preferIpv6 = v) } }
            SwitchRow(L("DNS محلی (توسط هسته)", "Enable local DNS"), L("DNS توسط ماژول DNS هسته پردازش می‌شه (برای مسیریابی ir و LAN لازمه)", "DNS processed by the core's DNS module (needed for routing bypass)"), s.localDns) { v -> updSettings { it.copy(localDns = v) } }
            SwitchRow("FakeDNS", L("IP ساختگی برای دامنه‌ها (سریع‌تر، ولی با بعضی برنامه‌ها کار نمی‌کنه)", "FakeDNS returns synthetic IP addresses (faster, may not work with some apps)"), s.fakeDns, enabled = s.localDns) { v -> updSettings { it.copy(fakeDns = v) } }
            TextRow(L("DNS رابط VPN (فقط IPv4)", "VPN DNS (IPv4 only)"), s.vpnDns) { v -> updSettings { it.copy(vpnDns = v) } }
            SwitchRow(L("افزودن HTTP proxy به VPN", "Add HTTP proxy to VPN"), L("مرورگرها مستقیم از پروکسی HTTP استفاده کنن (اندروید ۱۰+)", "Let browsers use the HTTP proxy directly (Android 10+)"), s.httpProxyInVpn, enabled = android.os.Build.VERSION.SDK_INT >= 29) { v -> updSettings { it.copy(httpProxyInVpn = v) } }
            SwitchRow(L("عبور LAN از VPN", "Bypass LAN in VPN mode"), L("آدرس‌های شبکه محلی مستقیم برن", "Local network addresses go direct"), s.bypassLan) { v -> updSettings { it.copy(bypassLan = v) } }
            ChoiceRow(L("آدرس رابط VPN", "VPN Interface Address"), s.vpnAddress,
                listOf("10.10.14", "10.1.10", "172.19.0", "192.168.30", "26.26.26", "198.18.0").map { it to "$it.x" }) { v -> updSettings { it.copy(vpnAddress = v) } }
            TextRow("VPN MTU (1500)", s.mtu.toString()) { v -> int(v, 576, 9000) { st, n -> st.copy(mtu = n) } }
            SwitchRow(L("آپلود سریع‌تر (بستن QUIC)", "Faster upload (block QUIC)"), L("برنامه‌ها به‌جای QUIC از TCP استفاده می‌کنن. اگه برنامه‌ای باز نشد خاموشش کن. با اتصال بعدی اعمال می‌شه.", "Apps use TCP instead of QUIC. Turn it off if an app does not open. Applies on the next connect."), s.blockQuic) { v -> updSettings { it.copy(blockQuic = v) } }
            SwitchRow("Use Hev TUN", L("روشن: VPN برای کل گوشی (TUN با hev-socks5-tunnel). خاموش: فقط پروکسی محلی، بدون VPN. با اتصال بعدی اعمال می‌شه.", "On: system-wide VPN (TUN via hev-socks5-tunnel). Off: local proxy only, no VPN. Applies on the next connect."), s.mode == "vpn") { v -> updSettings { it.copy(mode = if (v) "vpn" else "proxy") } }
            SwitchRow(L("جلوگیری از نشت WebRTC", "Block WebRTC leaks"), L("درخواست‌های STUN رو می‌بنده تا آی‌پی اصلی لو نره. تماس‌های WebRTC ممکنه از مسیر دیگه‌ای برقرار بشن.", "Blocks STUN requests so your real IP cannot leak. WebRTC calls may fall back to relays."), s.blockWebrtc) { v -> updSettings { it.copy(blockWebrtc = v) } }
            ChoiceRow("Hev TUN log level", s.hevLog, listOf("debug", "info", "warn", "error").map { it to it }) { v -> updSettings { it.copy(hevLog = v) } }
            TextRow(L("Timeout خواندن/نوشتن Hev (ثانیه؛ TCP,UDP)", "Hev TUN read/write timeout (seconds; TCP,UDP)"), s.hevTimeouts) { v -> updSettings { it.copy(hevTimeouts = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Core ----------
        SectionHeader(L("تنظیمات هسته", "Core Settings"), oCore) { oCore = !oCore }
        if (oCore) {
            ChoiceRow(L("هسته", "Core"), s.engine, listOf("singbox" to "sing-box", "xray" to "Xray-core")) { v -> updSettings { it.copy(engine = v) } }
            SwitchRow("Sniffing", L("تشخیص دامنه‌ی مقصد از ترافیک", "Detect destination domains from traffic"), s.sniffing) { v -> updSettings { it.copy(sniffing = v) } }
            SwitchRow("routeOnly", L("دامنه‌ی sniff شده فقط برای مسیریابی استفاده بشه (فقط Xray)", "Use the sniffed domain for routing only (Xray)"), s.routeOnly, enabled = s.sniffing) { v -> updSettings { it.copy(routeOnly = v) } }
            SwitchRow(L("پروکسی محلی", "Enable local proxy"), L("در حالت VPN همیشه فعاله.", "Always on in VPN mode."), true, enabled = false) {}
            SwitchRow(L("اجازه‌ی اتصال از LAN", "Allow connections from the LAN"), L("دستگاه‌های دیگه با IP شما به پروکسی وصل بشن. فقط در شبکه‌ی مطمئن.", "Other devices can use your proxy. Trusted networks only."), s.allowLan) { v -> updSettings { it.copy(allowLan = v) } }
            SwitchRow(L("پورت محلی تصادفی", "Enable dynamic local proxy port"), L("هر بار یک پورت تصادفی", "Use a random local proxy port"), s.dynamicPort) { v -> updSettings { it.copy(dynamicPort = v) } }
            TextRow(L("پورت پروکسی محلی", "Local proxy port"), s.port.toString(), enabled = !s.dynamicPort) { v -> int(v, 1024, 65535) { st, n -> st.copy(port = n) } }
            TextRow(L("نام کاربری پروکسی (اختیاری)", "Local proxy username (optional)"), s.proxyUser) { v -> updSettings { it.copy(proxyUser = v) } }
            TextRow(L("رمز پروکسی (اختیاری)", "Local proxy password (optional)"), s.proxyPass, display = "•".repeat(s.proxyPass.length)) { v -> updSettings { it.copy(proxyPass = v) } }
            SwitchRow("SOCKS5 UDP", L("پشتیبانی UDP در SOCKS5", "UDP over SOCKS5"), s.socksUdp) { v -> updSettings { it.copy(socksUdp = v) } }
            TextRow("Remote DNS (UDP/TCP/HTTPS/QUIC)", s.remoteDns) { v -> updSettings { it.copy(remoteDns = v.ifEmpty { "https://1.1.1.1/dns-query" }) } }
            TextRow("Direct DNS", s.directDns) { v -> updSettings { it.copy(directDns = v.ifEmpty { "8.8.8.8" }) } }
            TextRow("DNS host mappings (domain:address,…)", s.dnsHosts) { v -> updSettings { it.copy(dnsHosts = v) } }
            ChoiceRow("Log Level", s.logLevel, listOf("debug", "info", "warning", "error", "none").map { it to it }) { v -> updSettings { it.copy(logLevel = v) } }
            SwitchRow("Outbound domain resolution", L("آدرس دامنه‌ی سرور قبل از اتصال به IP تبدیل بشه", "Resolve the server address to an IP before connecting"), s.resolveOutbound) { v -> updSettings { it.copy(resolveOutbound = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Mux ----------
        SectionHeader("Mux Settings", oMux) { oMux = !oMux }
        if (oMux) {
            SwitchRow("Enable Mux", L("سریع‌تر ولی ممکنه پایدار نباشه (فقط Xray)", "Faster, but may be unstable (Xray only)"), s.mux) { v -> updSettings { it.copy(mux = v) } }
            TextRow("TCP connections (-1…1024)", s.muxTcp.toString(), enabled = s.mux) { v -> int(v, -1, 1024) { st, n -> st.copy(muxTcp = n) } }
            TextRow("XUDP connections (-1…1024)", s.muxXudp.toString(), enabled = s.mux) { v -> int(v, -1, 1024) { st, n -> st.copy(muxXudp = n) } }
            ChoiceRow("Handling of QUIC in mux tunnel", s.muxQuic, listOf("reject", "skip", "allow").map { it to it }, enabled = s.mux) { v -> updSettings { it.copy(muxQuic = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Fragment ----------
        SectionHeader("Fragment Settings", oFrag) { oFrag = !oFrag }
        if (oFrag) {
            SwitchRow("Enable Fragment", L("تکه‌تکه کردن TLS hello", "Split the TLS hello packet"), s.fragment) { v -> updSettings { it.copy(fragment = v) } }
            TextRow("Fragment Packets", s.fragPackets, enabled = s.fragment) { v -> updSettings { it.copy(fragPackets = v.ifEmpty { "tlshello" }) } }
            TextRow("Fragment Length (min-max)", s.fragLength, enabled = s.fragment) { v -> updSettings { it.copy(fragLength = v.ifEmpty { "50-100" }) } }
            TextRow("Fragment Interval (min-max)", s.fragInterval, enabled = s.fragment) { v -> updSettings { it.copy(fragInterval = v.ifEmpty { "10-20" }) } }
            TextRow("Fragment Max Split", s.fragMaxSplit, enabled = s.fragment) { v -> updSettings { it.copy(fragMaxSplit = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Observatory ----------
        SectionHeader("Observatory Settings", oObs) { oObs = !oObs }
        if (oObs) {
            InfoRow(L("برای گروه‌های Balancer (به‌زودی). مقدارها ذخیره می‌شن ولی هنوز استفاده نمی‌شن.", "For Balancer groups (coming soon). Values are stored but not used yet."), "", enabled = false)
            TextRow("leastPing Interval", s.leastPingInterval) { v -> updSettings { it.copy(leastPingInterval = v) } }
            TextRow("leastLoad Interval", s.leastLoadInterval) { v -> updSettings { it.copy(leastLoadInterval = v) } }
            TextRow("leastLoad HTTP method", s.leastLoadMethod) { v -> updSettings { it.copy(leastLoadMethod = v) } }
            TextRow("leastLoad Sampling", s.leastLoadSampling.toString()) { v -> int(v, 1, 100) { st, n -> st.copy(leastLoadSampling = n) } }
            TextRow("leastLoad Timeout", s.leastLoadTimeout) { v -> updSettings { it.copy(leastLoadTimeout = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Advanced ----------
        SectionHeader(L("تنظیمات پیشرفته", "Advanced Settings"), oAdv) { oAdv = !oAdv }
        if (oAdv) {
            SwitchRow(L("اتصال بعد از روشن شدن دستگاه", "Connect after device boot"), L("اندروید ممکنه شروع در پس‌زمینه رو محدود کنه.", "Android may restrict background starts."), s.bootConnect) { v -> updSettings { it.copy(bootConnect = v) } }
            TextRow("Real delay test URL", s.delayUrl) { v -> updSettings { it.copy(delayUrl = v.ifEmpty { "https://www.gstatic.com/generate_204" }) } }
            TextRow("Concurrent real-delay tests", s.delayConcurrent.toString()) { v -> int(v, 1, 16) { st, n -> st.copy(delayConcurrent = n) } }
            TextRow("Current connection info test URL", s.infoUrl) { v -> updSettings { it.copy(infoUrl = v.ifEmpty { "https://api.ip.sb/geoip" }) } }
            SwitchRow(L("اتصال مجدد خودکار", "Auto reconnect"), L("اگر هسته قطع شد تا ۵ بار دوباره وصل شه", "Restart the core up to 5 times if it stops"), s.autoReconnect) { v -> updSettings { it.copy(autoReconnect = v) } }
        }
        HorizontalDivider(color = P.line)

        // ---------- Mode ----------
        SectionHeader(L("حالت اتصال", "Mode Settings"), oMode) { oMode = !oMode }
        if (oMode) {
            ChoiceRow(L("حالت", "Mode"), s.mode, listOf("vpn" to "VPN", "proxy" to L("فقط پروکسی", "Proxy only"))) { v -> updSettings { it.copy(mode = v) } }
            SwitchRow("Enable root mode (root users)", L("پشتیبانی نمی‌شه.", "Not supported."), false, enabled = false) {}
            SwitchRow("Share VPN with LAN / tethered devices (root users)", L("پشتیبانی نمی‌شه.", "Not supported."), false, enabled = false) {}
        }
        Gap(24)
    }
}

// =====================================================================================
// Subscriptions
// =====================================================================================
@Composable
fun SubsScreen() {
    val scope = rememberCoroutineScope()
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Sub?>(null) }
    var del by remember { mutableStateOf<Sub?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { Repo.toast(block()) } catch (e: Exception) { Repo.toast(e.message ?: "error") }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(L("افزودن", "Add"), enabled = !busy) { add = true }
            Btn(L("بروزرسانی همه", "Update all"), filled = false, enabled = !busy) { run { val n = Repo.updateSubs(); L("$n سرور بروز شد", "$n servers updated") } }
        }
        if (Repo.subs.isEmpty()) Text(L("اشتراکی ثبت نشده.", "No subscriptions."), color = P.dim)
        Repo.subs.toList().forEach { sub ->
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(sub.title.ifEmpty { sub.name }, color = P.txt, maxLines = 1)
                    Text(sub.url, color = P.dim, fontSize = 11.sp, maxLines = 1, style = ltr)
                    Text(L("${Repo.servers.count { it.sub == sub.id }} سرور", "${Repo.servers.count { it.sub == sub.id }} servers"), color = P.dim, fontSize = 12.sp)
                    if (sub.total >= 0) Text("${fmtBytes(sub.used)} / ${fmtBytes(sub.total)}" + (if (sub.expire > 0) " · " + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(sub.expire * 1000)) else ""),
                        color = P.dim, fontSize = 12.sp, style = ltr)
                }
                AmiricSwitch(checked = sub.enabled, onCheckedChange = { v ->
                    val i = Repo.subs.indexOf(sub); if (i >= 0) { Repo.subs[i] = sub.copy(enabled = v); Repo.save() }
                })
                IcBtn(Icons.Default.Refresh, P.accent, 22) { run { val n = Repo.updateSub(sub); L("$n سرور بروز شد", "$n servers updated") } }
                IcBtn(Icons.Default.Edit, P.dim, 20) { edit = sub }
                IcBtn(Icons.Default.Delete, P.red, 20) { del = sub }
            }
        }
    }
    if (add) PromptDialog(L("افزودن اشتراک", "Add subscription"), listOf(L("نام", "Name"), "URL"), listOf("", ""),
        { v -> add = false; run { val n = Repo.addSub(v[0], v[1]); L("$n سرور اضافه شد", "$n servers added") } }, { add = false })
    edit?.let { sub ->
        PromptDialog(L("ویرایش اشتراک", "Edit subscription"), listOf(L("نام", "Name"), "URL"), listOf(sub.name, sub.url),
            { v -> val i = Repo.subs.indexOf(sub); if (i >= 0) { Repo.subs[i] = sub.copy(name = v[0].ifEmpty { sub.name }, url = v[1].ifEmpty { sub.url }); Repo.save() }; edit = null },
            { edit = null })
    }
    del?.let { sub -> ConfirmDialog(L("این اشتراک و سرورهاش حذف بشه؟", "Delete this subscription and its servers?"), { Repo.removeSub(sub); del = null }, { del = null }) }
}

// =====================================================================================
// Per-app settings
// =====================================================================================
private fun loadApps(ctx: android.content.Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .filter { it.first != ctx.packageName }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }
}

@Composable
fun PerAppScreen() {
    val ctx = LocalContext.current
    val s = Repo.settings
    var q by remember { mutableStateOf("") }
    val apps by produceState(initialValue = emptyList<Pair<String, String>>()) { value = withContext(Dispatchers.Default) { loadApps(ctx) } }
    val chosen = s.perAppList.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val shown = apps.filter { q.isBlank() || it.second.contains(q, true) || it.first.contains(q, true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Gap(8)
        SegRow(listOf("off" to L("خاموش", "Off"), "allow" to L("فقط انتخابی‌ها با VPN", "Only selected via VPN"), "bypass" to L("انتخابی‌ها بدون VPN", "Selected bypass VPN")), s.perAppMode) { v ->
            updSettings { it.copy(perAppMode = v) }
        }
        Gap(8)
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text(L("جستجو", "Search")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Gap(4)
        if (s.perAppMode == "allow") Text(L("Google Play services هم خودکار از VPN رد می‌شه تا نوتیف‌ها برسن.", "Google Play services also goes through the VPN, so notifications arrive."), color = P.dim, fontSize = 12.sp)
        Text(L("${chosen.size} برنامه انتخاب شده. تغییرات با اتصال بعدی اعمال می‌شه.", "${chosen.size} selected. Changes apply on the next connect."), color = P.dim, fontSize = 12.sp)
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.first }) { app ->
                val pkg = app.first
                val icon = remember(pkg) { runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(64, 64).asImageBitmap() }.getOrNull() }
                fun toggle() {
                    val n = if (pkg in chosen) chosen - pkg else chosen + pkg
                    updSettings { it.copy(perAppList = n.joinToString(",")) }
                }
                Row(Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) Image(icon, null, Modifier.size(36.dp)) else Box(Modifier.size(36.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(app.second, color = P.txt, fontSize = 15.sp, maxLines = 1)
                        Text(pkg, color = P.dim, fontSize = 11.sp, maxLines = 1, style = ltr)
                    }
                    Checkbox(checked = pkg in chosen, onCheckedChange = { toggle() })
                }
            }
        }
    }
}

// =====================================================================================
// Routing
// =====================================================================================
@Composable
private fun RuleField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label, fontSize = 12.sp) },
        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), textStyle = ltr)
}

@Composable
private fun RuleDialog(init: RouteRule, onOk: (RouteRule) -> Unit, onDismiss: () -> Unit) {
    var remark by remember { mutableStateOf(init.remark) }
    var domain by remember { mutableStateOf(init.domain) }
    var ip by remember { mutableStateOf(init.ip) }
    var port by remember { mutableStateOf(init.port) }
    var network by remember { mutableStateOf(init.network) }
    var protocol by remember { mutableStateOf(init.protocol) }
    var out by remember { mutableStateOf(init.outbound) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.panel,
        title = { Text(L("قانون مسیریابی", "Routing rule"), color = P.txt, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RuleField(L("نام", "Remark"), remark) { remark = it }
                RuleField(L("دامنه‌ها (با فاصله یا ,)", "Domains (space or comma separated)"), domain) { domain = it }
                Text("example.com · full:a.com · keyword:ads · regexp:\\.ir\$ · geosite:category-ir (Xray)", color = P.dim, fontSize = 11.sp, style = ltr)
                Gap(6)
                RuleField("IP / CIDR", ip) { ip = it }
                Text("1.2.3.4 · 10.0.0.0/8 · geoip:ir (Xray)", color = P.dim, fontSize = 11.sp, style = ltr)
                Gap(6)
                RuleField(L("پورت (مثل 80,443,1000-2000)", "Port (e.g. 80,443,1000-2000)"), port) { port = it }
                RuleField(L("پروتکل‌ها (http,tls,bittorrent)", "Protocols (http,tls,bittorrent)"), protocol) { protocol = it }
                SegRow(listOf("" to L("TCP+UDP", "TCP+UDP"), "tcp" to "TCP", "udp" to "UDP"), network) { network = it }
                Gap(8)
                SegRow(listOf("proxy" to "Proxy", "direct" to "Direct", "block" to "Block"), out) { out = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onOk(init.copy(remark = remark, domain = domain, ip = ip, port = port, network = network, protocol = protocol, outbound = out)) }) { Text(L("تأیید", "OK")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("انصراف", "Cancel")) } },
    )
}

@Composable
fun RoutingScreen() {
    val s = Repo.settings
    var editing by remember { mutableStateOf<RouteRule?>(null) }
    var isNew by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("حالت مسیریابی", "Routing mode"), color = P.accent, fontSize = 15.sp)
        SegRow(listOf("global" to L("همه از سرور", "Global"), "bypass_ir" to L("ایران مستقیم", "Bypass Iran"), "blacklist" to L("لیست سیاه", "Blacklist")), s.routePreset) { v ->
            updSettings { it.copy(routePreset = v) }
        }
        Text(
            when (s.routePreset) {
                "global" -> L("همه‌ی ترافیک از سرور می‌گذره (به‌جز قوانین زیر و LAN).", "All traffic goes through the server (except the rules below and LAN).")
                "bypass_ir" -> L("دامنه‌های .ir مستقیم می‌رن. با Xray و فایل‌های Geo، geosite/geoip ایران هم اعمال می‌شه.", ".ir domains go direct. With Xray + geo files, Iran geosite/geoip is used too.")
                else -> L("همه‌چیز مستقیمه؛ فقط قانون‌هایی که Proxy هستن از سرور می‌گذرن.", "Everything is direct; only rules set to Proxy use the server.")
            }, color = P.dim, fontSize = 12.sp,
        )
        ChoiceRow("Domain strategy (Xray)", s.domainStrategy, listOf("AsIs", "IPIfNonMatch", "IPOnDemand").map { it to it }) { v -> updSettings { it.copy(domainStrategy = v) } }
        HorizontalDivider(color = P.line)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("قوانین سفارشی", "Custom rules"), color = P.accent, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Btn(L("افزودن قانون", "Add rule")) { isNew = true; editing = RouteRule(id = java.util.UUID.randomUUID().toString()) }
        }
        if (Repo.rules.isEmpty()) Text(L("قانونی نیست.", "No rules."), color = P.dim)
        Repo.rules.toList().forEach { r ->
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(r.remark.ifEmpty { r.domain.ifEmpty { r.ip.ifEmpty { "—" } } }, color = P.txt, maxLines = 1)
                    Text("${r.outbound.uppercase()} · ${listOf(r.domain, r.ip, r.port, r.protocol).filter { it.isNotEmpty() }.joinToString(" | ").take(60)}", color = P.dim, fontSize = 11.sp, maxLines = 2, style = ltr)
                }
                AmiricSwitch(checked = r.enabled, onCheckedChange = { v -> val i = Repo.rules.indexOf(r); if (i >= 0) { Repo.rules[i] = r.copy(enabled = v); Repo.dirty = true; Repo.save() } })
                IcBtn(Icons.Default.Edit, P.dim, 20) { isNew = false; editing = r }
                IcBtn(Icons.Default.Delete, P.red, 20) { Repo.rules.remove(r); Repo.dirty = true; Repo.save() }
            }
        }
    }
    editing?.let { r ->
        RuleDialog(r, { nr ->
            if (isNew) Repo.rules.add(nr) else { val i = Repo.rules.indexOfFirst { it.id == r.id }; if (i >= 0) Repo.rules[i] = nr }
            Repo.dirty = true; Repo.save(); editing = null
        }, { editing = null })
    }
}

// =====================================================================================
// Asset files (geoip.dat / geosite.dat for Xray)
// =====================================================================================
@Composable
fun AssetsScreen() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var custom by remember { mutableStateOf(false) }
    val files = remember(tick) { Repo.assetFiles() }
    fun update(base: String) {
        if (busy) return
        busy = true
        scope.launch {
            try { Repo.updateAssets(base); Repo.toast(L("بروز شد", "Updated")); tick++ } catch (e: Exception) { Repo.toast(e.message ?: "error") }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("این فایل‌ها فقط برای Xray-core (قوانین geosite:/geoip:) استفاده می‌شن.", "These files are used by Xray-core only (geosite:/geoip: rules)."), color = P.dim, fontSize = 12.sp)
        val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        files.forEach { (name, size, time) ->
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(name, color = P.txt)
                    Text(if (size < 0) L("نصب نشده", "Not installed") else "${size / 1024} KB · ${df.format(Date(time))}", color = P.dim, fontSize = 12.sp)
                }
            }
        }
        Btn(L("بروزرسانی (قوانین ایران - Chocolate4U)", "Update (Iran rules – Chocolate4U)"), enabled = !busy) {
            update("https://github.com/Chocolate4U/Iran-v2ray-rules/releases/latest/download")
        }
        Btn(L("بروزرسانی (Loyalsoldier)", "Update (Loyalsoldier)"), filled = false, enabled = !busy) {
            update("https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download")
        }
        Btn(L("آدرس دلخواه", "Custom URL"), filled = false, enabled = !busy) { custom = true }
    }
    if (custom) PromptDialog(L("آدرس پایه (شامل geoip.dat و geosite.dat)", "Base URL (containing geoip.dat and geosite.dat)"), listOf("URL"), listOf("https://"),
        { v -> custom = false; update(v[0]) }, { custom = false })
}

// =====================================================================================
// Logcat
// =====================================================================================
@Composable
fun LogsScreen() {
    val clip = LocalClipboardManager.current
    val listState = rememberLazyListState()
    LaunchedEffect(Repo.logs.size) { if (Repo.logs.isNotEmpty()) listState.scrollToItem(Repo.logs.lastIndex) }
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            Btn(L("کپی", "Copy"), filled = false) { clip.setText(AnnotatedString(Repo.logs.joinToString("\n"))); Repo.toast(L("لاگ کپی شد", "Log copied")) }
            Btn(L("پاک‌کردن", "Clear"), filled = false) { Repo.logs.clear() }
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(P.panel).padding(10.dp)) {
            items(Repo.logs.toList()) { l -> Text(l, color = P.dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = ltr) }
        }
    }
}

// =====================================================================================
// About
// =====================================================================================
@Composable
fun AboutScreen(a: Actions) {
    var dlg by remember { mutableStateOf("") }
    val versions by produceState(initialValue = "") {
        value = withContext(Dispatchers.IO) {
            "sing-box: ${Repo.coreVersion("libsingbox.so")}\nXray: ${Repo.coreVersion("libxray.so")}\n${Repo.diagnostics()}"
        }
    }
    @Composable
    fun Row2(icon: ImageVector, text: String, click: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Ic(icon, 22, P.dim, Modifier.padding(end = 18.dp))
            Text(text, color = P.txt, fontSize = 16.sp)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row2(Icons.Default.Build, L("سورس کد", "Source code")) { a.openUrl("https://github.com/${Repo.UPDATE_REPO}") }
        Row2(Icons.Default.Star, L("مجوزهای متن‌باز", "Open-source licenses")) { dlg = "licenses" }
        Row2(Icons.Default.Person, L("مترجم‌ها", "Translators")) { dlg = "translators" }
        Row2(Icons.Default.Create, L("بازخورد", "Feedback")) { a.openUrl("https://github.com/${Repo.UPDATE_REPO}/issues") }
        Row2(Icons.Default.Lock, L("سیاست حریم خصوصی", "Privacy policy")) { dlg = "privacy" }
        Gap(24)
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("v${Repo.appVersion()}", color = P.txt, fontSize = 15.sp)
            Text("com.amiric.vpn", color = P.dim, fontSize = 13.sp)
            Gap(10)
            Text(versions, color = P.dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = ltr)
        }
        Gap(24)
    }
    when (dlg) {
        "licenses" -> MessageDialog(L("مجوزهای متن‌باز", "Open-source licenses"),
            "AmiricNG — GPL-3.0\nsing-box — GPL-3.0+ (SagerNet)\nXray-core — MPL-2.0 (XTLS)\nhev-socks5-tunnel — MIT (heiher)\nTwemoji flags — CC-BY 4.0 (Twitter / jdecked)\nAndroidX / Jetpack Compose — Apache-2.0\nGson — Apache-2.0\nkotlinx.coroutines — Apache-2.0") { dlg = "" }
        "translators" -> MessageDialog(L("مترجم‌ها", "Translators"), "فارسی / English — AmiricNG") { dlg = "" }
        "privacy" -> MessageDialog(L("سیاست حریم خصوصی", "Privacy policy"),
            L("AmiricNG هیچ داده‌ای جمع‌آوری یا ارسال نمی‌کنه. کانفیگ‌ها و اشتراک‌ها فقط روی دستگاه شما ذخیره می‌شن و ترافیک فقط به سروری که خودتان انتخاب کرده‌اید می‌ره.",
                "AmiricNG does not collect or send any data. Configs and subscriptions are stored only on your device, and traffic goes only to the server you selected.")) { dlg = "" }
    }
}
