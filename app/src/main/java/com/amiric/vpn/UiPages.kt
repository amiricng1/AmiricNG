package com.amiric.vpn

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun cancelText() = L("انصراف", "Cancel", "Отмена", "取消")
private fun okText() = L("تأیید", "OK", "ОК", "确定")

// ---------- subscriptions ----------
@Composable
fun SubsScreen(nav: Nav) {
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Sub?>(null) }
    var del by remember { mutableStateOf<Sub?>(null) }
    val name = L("نام", "Name", "Название", "名称")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(L("افزودن", "Add", "Добавить", "添加"), enabled = Repo.subBusy == 0) { add = true }
            Btn(L("بروزرسانی همه", "Update all", "Обновить все", "全部更新"), filled = false, enabled = Repo.subBusy == 0) { nav.scope.say { updated(Repo.updateSubs()) } }
        }
        if (Repo.subs.isEmpty()) Text(L("اشتراکی ثبت نشده.", "No subscriptions yet.", "Подписок пока нет.", "暂无订阅。"), color = P.dim)
        Repo.subs.toList().forEach { sub ->
            val count = Repo.servers.count { it.sub == sub.id }
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(sub.title.ifEmpty { sub.name }, color = P.txt, maxLines = 1, fontWeight = FontWeight.SemiBold)
                    Text(sub.url, color = P.dim, fontSize = 11.sp, maxLines = 1, style = ltr)
                    Text(L("$count سرور", "$count servers", "Серверов: $count", "$count 个节点"), color = P.dim, fontSize = 12.sp)
                    if (sub.total >= 0) Text("${fmtBytes(sub.used)} / ${fmtBytes(sub.total)}" + (if (sub.expire > 0) " · " + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(sub.expire * 1000)) else ""),
                        color = P.dim, fontSize = 12.sp, style = ltr)
                }
                AmiricSwitch(sub.enabled, { v -> val i = Repo.subs.indexOf(sub); if (i >= 0) { Repo.subs[i] = sub.copy(enabled = v); Repo.save() } })
                Column {
                    IcBtn(Icons.Default.Refresh, P.accent, 22) { nav.scope.say { updated(Repo.updateSub(sub)) } }
                    IcBtn(Icons.Default.Edit, P.dim, 20) { edit = sub }
                    IcBtn(Icons.Default.Delete, P.red, 20) { del = sub }
                }
            }
        }
        Gap(24)
    }
    if (add) PromptDialog(L("افزودن اشتراک", "Add subscription", "Добавить подписку", "添加订阅"), listOf(name, "URL"), listOf("", ""),
        { v -> add = false; nav.scope.say { added(Repo.addSub(v[0], v[1])) } }, { add = false })
    edit?.let { sub ->
        PromptDialog(L("ویرایش اشتراک", "Edit subscription", "Изменить подписку", "编辑订阅"), listOf(name, "URL"), listOf(sub.name, sub.url),
            { v -> val i = Repo.subs.indexOf(sub); if (i >= 0) { Repo.subs[i] = sub.copy(name = v[0].ifEmpty { sub.name }, url = v[1].ifEmpty { sub.url }); Repo.save() }; edit = null },
            { edit = null })
    }
    del?.let { sub -> ConfirmDialog(L("این اشتراک و سرورهاش حذف بشه؟", "Delete this subscription and its servers?", "Удалить подписку и её серверы?", "删除此订阅及其节点？"), { Repo.removeSub(sub); del = null }, { del = null }) }
}

// ---------- per-app ----------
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
        SegRow(listOf("off" to L("خاموش", "Off", "Выкл", "关闭"), "allow" to L("فقط انتخابی‌ها", "Only selected", "Только выбранные", "仅所选"),
            "bypass" to L("به‌جز انتخابی‌ها", "All but selected", "Кроме выбранных", "排除所选")), s.perAppMode) { v -> updSettings { it.copy(perAppMode = v) } }
        Gap(8)
        OutlinedTextField(value = q, onValueChange = { q = it }, label = { Text(L("جستجو", "Search", "Поиск", "搜索")) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Gap(4)
        if (s.perAppMode == "allow") Text(L("Google Play services هم خودکار از VPN رد می‌شه تا نوتیف‌ها برسن.", "Google Play services also goes through the VPN, so notifications arrive.",
            "Сервисы Google Play тоже идут через VPN, чтобы приходили уведомления.", "Google Play 服务也走 VPN，以便收到通知。"), color = P.dim, fontSize = 12.sp)
        Text(L("${chosen.size} برنامه انتخاب شده.", "${chosen.size} selected.", "Выбрано: ${chosen.size}.", "已选 ${chosen.size} 个。"), color = P.dim, fontSize = 12.sp)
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

// ---------- routing rules ----------
@Composable
private fun RuleField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), textStyle = ltr)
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
        title = { Text(L("قانون مسیریابی", "Routing rule", "Правило", "路由规则"), color = P.txt, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RuleField(L("نام", "Name", "Название", "名称"), remark) { remark = it }
                RuleField(L("دامنه‌ها (با فاصله یا ,)", "Domains (space or comma)", "Домены", "域名"), domain) { domain = it }
                Text("example.com · full:a.com · keyword:ads · regexp:\\.ir\$ · geosite:category-ir (Xray)", color = P.dim, fontSize = 11.sp, style = ltr)
                Gap(6)
                RuleField("IP / CIDR", ip) { ip = it }
                Text("1.2.3.4 · 10.0.0.0/8 · geoip:ir (Xray)", color = P.dim, fontSize = 11.sp, style = ltr)
                Gap(6)
                RuleField(L("پورت (مثل 80,443,1000-2000)", "Port (80,443,1000-2000)", "Порт", "端口"), port) { port = it }
                RuleField(L("پروتکل‌ها (http,tls,bittorrent)", "Protocols (http,tls,bittorrent)", "Протоколы", "协议"), protocol) { protocol = it }
                SegRow(listOf("" to "TCP+UDP", "tcp" to "TCP", "udp" to "UDP"), network) { network = it }
                Gap(8)
                SegRow(listOf("proxy" to "Proxy", "direct" to "Direct", "block" to "Block"), out) { out = it }
            }
        },
        confirmButton = { TextButton(onClick = { onOk(init.copy(remark = remark, domain = domain, ip = ip, port = port, network = network, protocol = protocol, outbound = out)) }) { Text(okText()) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(cancelText()) } },
    )
}

@Composable
fun RoutingScreen() {
    var editing by remember { mutableStateOf<RouteRule?>(null) }
    var isNew by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("قوانین تو قبل از حالت کلی مسیریابی اعمال می‌شن.", "Your rules apply before the general routing mode.", "Ваши правила применяются раньше общего режима.", "自定义规则优先于全局模式。"), color = P.dim, fontSize = 13.sp)
        Row { Btn(L("افزودن قانون", "Add rule", "Добавить правило", "添加规则")) { isNew = true; editing = RouteRule(id = java.util.UUID.randomUUID().toString()) } }
        if (Repo.rules.isEmpty()) Text(L("قانونی نیست.", "No rules.", "Правил нет.", "暂无规则。"), color = P.dim)
        Repo.rules.toList().forEach { r ->
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(r.remark.ifEmpty { r.domain.ifEmpty { r.ip.ifEmpty { "—" } } }, color = P.txt, maxLines = 1)
                    Text("${r.outbound.uppercase()} · ${listOf(r.domain, r.ip, r.port, r.protocol).filter { it.isNotEmpty() }.joinToString(" | ").take(60)}", color = P.dim, fontSize = 11.sp, maxLines = 2, style = ltr)
                }
                AmiricSwitch(r.enabled, { v -> val i = Repo.rules.indexOf(r); if (i >= 0) { Repo.rules[i] = r.copy(enabled = v); Repo.dirty = true; Repo.save() } })
                IcBtn(Icons.Default.Edit, P.dim, 20) { isNew = false; editing = r }
                IcBtn(Icons.Default.Delete, P.red, 20) { Repo.rules.remove(r); Repo.dirty = true; Repo.save() }
            }
        }
        Gap(24)
    }
    editing?.let { r ->
        RuleDialog(r, { nr ->
            if (isNew) Repo.rules.add(nr) else { val i = Repo.rules.indexOfFirst { it.id == r.id }; if (i >= 0) Repo.rules[i] = nr }
            Repo.dirty = true; Repo.save(); editing = null
        }, { editing = null })
    }
}

// ---------- geo files ----------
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
            try { Repo.updateAssets(base); Repo.toast(L("بروز شد", "Updated", "Обновлено", "已更新")); tick++ } catch (e: Exception) { Repo.toast(e.message ?: "error") }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("این فایل‌ها فقط برای Xray-core (قوانین geosite:/geoip:) استفاده می‌شن.", "Used by Xray-core only (geosite:/geoip: rules).", "Только для Xray-core (geosite:/geoip:).", "仅用于 Xray-core（geosite:/geoip: 规则）。"), color = P.dim, fontSize = 13.sp)
        val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        files.forEach { (name, size, time) ->
            CardBox {
                Column(Modifier.weight(1f)) {
                    Text(name, color = P.txt, style = ltr)
                    Text(if (size < 0) L("نصب نشده", "Not installed", "Не установлен", "未安装") else "${fmtBytes(size)} · ${df.format(Date(time))}", color = P.dim, fontSize = 12.sp)
                }
            }
        }
        Btn(L("بروزرسانی (قوانین ایران · Chocolate4U)", "Update (Iran rules · Chocolate4U)", "Обновить (правила Ирана)", "更新（伊朗规则）"), enabled = !busy) { update("https://github.com/Chocolate4U/Iran-v2ray-rules/releases/latest/download") }
        Btn(L("بروزرسانی (Loyalsoldier)", "Update (Loyalsoldier)", "Обновить (Loyalsoldier)", "更新（Loyalsoldier）"), filled = false, enabled = !busy) { update("https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download") }
        Btn(L("آدرس دلخواه", "Custom URL", "Свой URL", "自定义地址"), filled = false, enabled = !busy) { custom = true }
        Gap(24)
    }
    if (custom) PromptDialog(L("آدرس پایه (شامل geoip.dat و geosite.dat)", "Base URL (with geoip.dat and geosite.dat)", "Базовый URL", "基础地址"), listOf("URL"), listOf("https://"),
        { v -> custom = false; update(v[0]) }, { custom = false })
}

// ---------- logs ----------
@Composable
fun LogsScreen() {
    val clip = LocalClipboardManager.current
    val listState = rememberLazyListState()
    LaunchedEffect(Repo.logs.size) { if (Repo.logs.isNotEmpty()) listState.scrollToItem(Repo.logs.lastIndex) }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            Btn(L("کپی", "Copy", "Копировать", "复制"), filled = false) { clip.setText(AnnotatedString(Repo.logs.joinToString("\n"))); Repo.toast(copied()) }
            Btn(L("پاک کردن", "Clear", "Очистить", "清空"), filled = false) { Repo.logs.clear() }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 12.dp).glass(P, 16.dp).background(P.panel.copy(alpha = 0.6f)).padding(10.dp)) {
            items(Repo.logs.toList()) { l -> Text(l, color = P.dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = ltr) }
        }
    }
}

// ---------- about ----------
@Composable
fun AboutScreen(a: Actions) {
    var dlg by remember { mutableStateOf("") }
    val versions by produceState(initialValue = "") {
        value = withContext(Dispatchers.IO) { "sing-box: ${Repo.coreVersion("libsingbox.so")}\nXray: ${Repo.coreVersion("libxray.so")}\n${Repo.diagnostics()}" }
    }
    @Composable
    fun Line(icon: ImageVector, text: String, click: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon)
            Text(text, color = P.txt, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
    val licenses = L("مجوزهای متن‌باز", "Open-source licences", "Открытые лицензии", "开源许可")
    val privacy = L("سیاست حریم خصوصی", "Privacy policy", "Конфиденциальность", "隐私政策")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(androidx.compose.ui.res.painterResource(R.drawable.logo), null, Modifier.size(100.dp))
            Text("AmiricNG", color = P.txt, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("v${Repo.appVersion()} · com.amiric.vpn", color = P.dim, fontSize = 13.sp, style = ltr)
        }
        GlassCard {
            Line(Icons.Default.Build, L("سورس کد", "Source code", "Исходный код", "源代码")) { a.openUrl("https://github.com/${Repo.UPDATE_REPO}") }
            Sep()
            Line(Icons.Default.Send, L("پشتیبانی و بازخورد", "Support and feedback", "Поддержка и отзывы", "支持与反馈")) { a.openUrl("https://github.com/${Repo.UPDATE_REPO}/issues") }
            Sep()
            Line(Icons.Default.Star, licenses) { dlg = "licenses" }
            Sep()
            Line(Icons.Default.Lock, privacy) { dlg = "privacy" }
        }
        Text(versions, color = P.dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = ltr, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
    }
    when (dlg) {
        "licenses" -> MessageDialog(licenses,
            "AmiricNG — GPL-3.0\nsing-box — GPL-3.0+ (SagerNet)\nXray-core — MPL-2.0 (XTLS)\nhev-socks5-tunnel — MIT (heiher)\nTwemoji flags — CC-BY 4.0 (Twitter / jdecked)\n" +
                "World map: Natural Earth (public domain) via world-atlas — ISC\nCountry codes: mledoze/countries — ODbL\nZXing — Apache-2.0\nAndroidX / Jetpack Compose / CameraX — Apache-2.0\nGson — Apache-2.0\nkotlinx.coroutines — Apache-2.0") { dlg = "" }
        "privacy" -> MessageDialog(privacy,
            L("AmiricNG داده‌ای از شما جمع‌آوری نمی‌کنه. کانفیگ‌ها و اشتراک‌ها روی دستگاه شما ذخیره می‌شن. برنامه برای نمایش IP و کشور به سرویس اطلاعات IP، برای بررسی آپدیت به GitHub، و اگه «ساخت کانفیگ» رو بزنید به Cloudflare درخواست می‌فرسته.",
                "AmiricNG collects no data. Configs and subscriptions stay on your device. The app asks an IP information service for your exit IP and country, GitHub for updates, and Cloudflare only if you use the config builder.",
                "AmiricNG не собирает данные. Конфиги хранятся на устройстве. Приложение обращается к сервису IP-информации, GitHub и, в конструкторе, к Cloudflare.",
                "AmiricNG 不收集数据。配置仅存于本机。应用会访问 IP 信息服务、GitHub（检查更新），使用配置生成时访问 Cloudflare。")) { dlg = "" }
    }
}
