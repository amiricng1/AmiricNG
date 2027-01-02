package com.amiric.vpn

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// kept outside the screen so they survive a visit to another tab (closed again when the app starts)
private var openAll by mutableStateOf(false)                  // the "All configs" folder
private var openSubs by mutableStateOf(setOf<String>())       // opened subscription folders
private val serverList = LazyListState()                      // scroll position

private fun fmtDate(sec: Long): String = if (sec <= 0) "∞" else SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(sec * 1000))

@Composable
private fun Item(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, enabled = enabled, onClick = onClick)
}

@Composable
fun ConfigsScreen(a: Actions, nav: Nav) {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    val s = Repo.state
    var favOnly by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Node?>(null) }
    var deleting by remember { mutableStateOf<Node?>(null) }
    var plusMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var delAll by remember { mutableStateOf(false) }
    var addSub by remember { mutableStateOf(false) }
    var subInfo by remember { mutableStateOf<Sub?>(null) }
    var subMenu by remember { mutableStateOf<Sub?>(null) }
    var subEdit by remember { mutableStateOf<Sub?>(null) }
    var subDel by remember { mutableStateOf<Sub?>(null) }
    var scanner by remember { mutableStateOf(false) }
    var qrShow by remember { mutableStateOf<Pair<String, String>?>(null) }     // title to text
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) nav.scope.say { added(QrCodec.importFromUri(ctx, uri)) }
    }

    // "All configs" holds only what was added by hand; every subscription is its own folder
    val knownSubs = Repo.subs.map { it.id }.toSet()
    val bySub = Repo.servers.groupBy { it.sub }
    val manual = Repo.servers.filter { it.sub !in knownSubs }
    var manualCount by remember { mutableStateOf(manual.size) }
    LaunchedEffect(manual.size) { if (manual.size > manualCount) openAll = true; manualCount = manual.size }
    val flat = favOnly || q.isNotBlank()
    val flatList = if (flat) Repo.servers.filter { (!favOnly || it.fav) && (q.isBlank() || it.name.contains(q, true) || it.host.contains(q, true)) } else emptyList()

    fun testGroup(l: kotlin.collections.List<Node>) {
        if (l.isNotEmpty()) Tests.run(nav.scope, l, L("تست تموم شد", "Test finished", "Проверка завершена", "测试完成")) { Repo.realDelayAll(it) }
    }
    fun best(l: kotlin.collections.List<Node>) { if (s != VState.CONNECTING) Tests.best(nav.scope, a, l) }
    fun qrOf(n: Node) { qrShow = (stripFlags(n.name).ifEmpty { n.host }) to n.toLink() }
    fun delOf(n: Node) { if (Repo.settings.confirmDelete) deleting = n else Repo.removeServer(n) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(L("کانفیگ‌ها", "Configs", "Серверы", "节点"), L("${Repo.servers.size} سرور", "${Repo.servers.size} servers", "Серверов: ${Repo.servers.size}", "${Repo.servers.size} 个服务器")) {
            IcBtn(Icons.Default.Search, if (search) P.accent else P.txt, 24) { search = !search; if (!search) q = "" }
            IcBtn(if (favOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (favOnly) P.red else P.txt, 24) { favOnly = !favOnly }
            Box {
                IcBtn(Icons.Default.Add, P.accent, 28) { plusMenu = true }
                DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                    Item(L("وارد کردن از کلیپ‌بورد", "Import from clipboard", "Импорт из буфера", "从剪贴板导入")) {
                        plusMenu = false
                        nav.scope.say { added(Repo.importText(clip.getText()?.text ?: "")) }
                    }
                    Item(L("اسکن QR با دوربین", "Scan QR with camera", "Сканировать QR камерой", "相机扫码")) { plusMenu = false; scanner = true }
                    Item(L("QR از گالری", "QR from gallery", "QR из галереи", "从相册识别二维码")) { plusMenu = false; pickImage.launch("image/*") }
                    Item(L("افزودن سابسکریپشن", "Add subscription", "Добавить подписку", "添加订阅")) { plusMenu = false; addSub = true }
                    Item(L("ساخت کانفیگ WARP", "Build a WARP config", "Создать конфиг WARP", "生成 WARP 配置")) { plusMenu = false; nav.open("builder") }
                }
            }
            Box {
                IcBtn(Icons.Default.MoreVert, P.txt, 24) { moreMenu = true }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    if (Repo.testing) Item(L("توقف تست", "Stop test", "Остановить проверку", "停止测试")) { moreMenu = false; Repo.testJob?.cancel() }
                    Item(L("تست پینگ TCP همه", "TCP ping all", "TCP-пинг всех", "全部 TCP 测试")) {
                        moreMenu = false
                        if (Repo.servers.isNotEmpty()) Tests.run(nav.scope, Repo.servers.toList(), L("پینگ تموم شد", "Ping finished", "Пинг завершён", "测试完成")) { Repo.pingAll() }
                    }
                    Item(L("تست تأخیر واقعی همه", "Real delay of all", "Реальная задержка всех", "全部真实延迟")) { moreMenu = false; testGroup(Repo.servers.toList()) }
                    Item(L("مرتب‌سازی بر اساس تأخیر", "Sort by delay", "Сортировать по задержке", "按延迟排序")) { moreMenu = false; Repo.sortByDelay() }
                    Item(L("حذف تکراری‌ها", "Remove duplicates", "Удалить дубликаты", "删除重复")) {
                        moreMenu = false; val n = Repo.removeDuplicates(); Repo.toast(L("$n مورد حذف شد", "$n removed", "Удалено: $n", "已删除 $n 个"))
                    }
                    Item(L("حذف سرورهای خراب", "Delete dead servers", "Удалить нерабочие", "删除无效节点")) {
                        moreMenu = false; val n = Repo.deleteInvalid(); Repo.toast(L("$n مورد حذف شد", "$n removed", "Удалено: $n", "已删除 $n 个"))
                    }
                    Item(L("کپی همه لینک‌ها", "Copy all links", "Копировать все ссылки", "复制全部链接")) {
                        moreMenu = false
                        clip.setText(AnnotatedString(Repo.servers.joinToString("\n") { it.toLink() })); Repo.toast(copied())
                    }
                    Item(L("مدیریت اشتراک‌ها", "Manage subscriptions", "Управление подписками", "管理订阅")) { moreMenu = false; nav.open("subs") }
                    Item(L("حذف همه", "Delete all", "Удалить всё", "全部删除")) { moreMenu = false; delAll = true }
                }
            }
        }

        if (Repo.subBusy > 0) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(3.dp), color = P.accent, trackColor = Color.Transparent)
        if (Repo.testing) Column(Modifier.padding(horizontal = 18.dp)) {
            val pct = Tests.percent()
            LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(3.dp), color = P.accent, trackColor = P.line)
            Text(L("در حال تست ", "Testing ", "Проверка ", "测试中 ") + "$pct%", color = P.dim, fontSize = 11.sp)
        }
        if (search) OutlinedTextField(value = q, onValueChange = { q = it }, singleLine = true,
            label = { Text(L("جستجوی سرور", "Search servers", "Поиск серверов", "搜索节点")) }, shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))

        LazyColumn(Modifier.weight(1f), state = serverList, contentPadding = PaddingValues(bottom = BOTTOM_SPACE + 24.dp)) {
            if (flat) {
                items(flatList, key = { "f" + it.id }) { n ->
                    Box(Modifier.animateItem()) { ServerRow(n, a, nav, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) }) }
                }
                if (flatList.isEmpty()) item(key = "none") { Hint(L("موردی پیدا نشد.", "Nothing found.", "Ничего не найдено.", "没有找到。")) }
            } else {
                item(key = "best") {
                    FolderRow(L("بهترین لوکیشن", "Best location", "Лучший сервер", "最快节点"),
                        L("همه رو تست می‌کنه و به سریع‌ترین وصل می‌شه", "Tests all and connects to the fastest", "Проверит все и подключит к самому быстрому", "测试全部并连接最快的"),
                        "", BoltIcon, P.amber, null) { best(Repo.servers.toList()) }
                }
                item(key = "direct") {
                    FolderRow("Direct · " + L("بدون سرور", "no server", "без сервера", "无需服务器"),
                        L("عبور از فیلتر بدون داشتن سرور", "Gets past filtering without any server", "Обход блокировок без сервера", "无需服务器绕过过滤"),
                        "", ShieldIcon, P.accent, null, selected = Repo.selectedId == Repo.DIRECT_ID,
                        trailing = { IcBtn(SettingsTune, P.dim, 20) { nav.open("direct") } }) {
                        Repo.selectedId = Repo.DIRECT_ID; Repo.save(); a.reconnect()
                    }
                }
                item(key = "all") { Box(Modifier.animateItem()) {
                    FolderRow(L("همه‌ی کانفیگ‌ها", "All configs", "Все конфиги", "全部配置"), L("کانفیگ‌هایی که دستی اضافه کردی", "Added by you", "Добавленные вручную", "手动添加的"),
                        "", Icons.Default.List, P.accent, openAll, count = manual.size, onPing = { testGroup(manual) }) { openAll = !openAll }
                } }
                if (openAll) {
                    if (manual.isEmpty()) item(key = "nomanual") {
                        Hint(L("کانفیگ‌هایی که با دکمه‌ی + اضافه کنی اینجا میان.", "Configs you add with + show up here.", "Здесь появятся конфиги, добавленные кнопкой +.", "用 + 添加的配置显示在这里。"))
                    } else item(key = "bmanual") { BestInFolder { best(manual) } }
                    items(manual, key = { "n" + it.id }) { n ->
                        Box(Modifier.animateItem()) { ServerRow(n, a, nav, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) }) }
                    }
                }
                Repo.subs.forEach { sub ->
                    val gid = sub.id
                    val nodes = bySub[gid].orEmpty()
                    val isOpen = gid in openSubs
                    item(key = "g$gid") {
                        val flag = nodes.firstNotNullOfOrNull { x -> flagCode(leadingFlag(x.name)).takeIf { it.isNotEmpty() } } ?: ""
                        Box(Modifier.animateItem()) {
                            FolderRow(sub.title.ifEmpty { sub.name }, L("اشتراک", "Subscription", "Подписка", "订阅"), flag, GlobeIcon, P.accent, isOpen, count = nodes.size, onPing = { testGroup(nodes) }, onLong = { subMenu = sub }) {
                                openSubs = if (isOpen) openSubs - gid else openSubs + gid
                            }
                        }
                    }
                    if (isOpen) {
                        item(key = "c$gid") {
                            Box(Modifier.animateItem()) { SubCard(sub, onUpdate = { nav.scope.say { updated(Repo.updateSub(sub)) } }, onInfo = { subInfo = sub }) }
                        }
                        item(key = "b$gid") { BestInFolder { best(nodes) } }
                        items(nodes, key = { "n" + it.id }) { n ->
                            Box(Modifier.animateItem()) { ServerRow(n, a, nav, onEdit = { editing = n }, onQr = { qrOf(n) }, onDelete = { delOf(n) }) }
                        }
                    }
                }
                if (Repo.servers.isEmpty()) item(key = "empty") {
                    Hint(L("هنوز سروری نداری. لینک کانفیگ یا اشتراک رو کپی کن و از دکمه‌ی + وارد کن.", "No servers yet. Copy a config or subscription link and import it with +.",
                        "Серверов пока нет. Скопируйте ссылку и импортируйте кнопкой +.", "还没有服务器。复制配置或订阅链接，用 + 导入。"))
                }
            }
        }
    }

    editing?.let { n ->
        PromptDialog(L("ویرایش سرور", "Edit server", "Изменить сервер", "编辑节点"),
            listOf(L("نام", "Name", "Название", "名称"), "Address", "Port", "UUID / password", "SNI", "Path", "Host header"),
            listOf(n.name, n.host, n.port.toString(), n.secret, n.sni, n.path, n.hostHeader),
            { v ->
                Repo.replaceNode(n, n.copy(name = v[0].ifEmpty { n.name }, host = v[1].ifEmpty { n.host }, port = v[2].toIntOrNull() ?: n.port,
                    secret = v[3], sni = v[4], path = v[5], hostHeader = v[6], raw = ""))
                editing = null
            }, { editing = null })
    }
    deleting?.let { n -> ConfirmDialog(L("این سرور حذف بشه؟", "Delete this server?", "Удалить этот сервер?", "删除此节点？"), { Repo.removeServer(n); deleting = null }, { deleting = null }) }
    if (delAll) ConfirmDialog(L("همه‌ی سرورها حذف بشن؟", "Delete all servers?", "Удалить все серверы?", "删除全部节点？"),
        { Repo.servers.clear(); if (Repo.selectedId != Repo.DIRECT_ID) Repo.selectedId = ""; Repo.save(); delAll = false }, { delAll = false })
    if (addSub) PromptDialog(L("افزودن سابسکریپشن", "Add subscription", "Добавить подписку", "添加订阅"), listOf(L("نام", "Name", "Название", "名称"), "URL"), listOf("", ""),
        { v -> addSub = false; nav.scope.say { added(Repo.addSub(v[0], v[1])) } }, { addSub = false })
    subInfo?.let { sub ->
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val left = if (sub.total >= 0 && sub.used >= 0) fmtBytes((sub.total - sub.used).coerceAtLeast(0)) else "—"
        val days = if (sub.expire > 0) ((sub.expire * 1000 - System.currentTimeMillis()) / 86_400_000).toString() else "∞"
        SubInfoDialog(
            sub.title.ifEmpty { sub.name },
            "${L("مصرف", "Used", "Израсходовано", "已用")}: ${fmtBytes(sub.used)}\n${L("حجم کل", "Total", "Всего", "总量")}: ${fmtBytes(sub.total)}\n" +
                "${L("باقی‌مانده", "Remaining", "Остаток", "剩余")}: $left\n${L("انقضا", "Expires", "Истекает", "到期")}: ${fmtDate(sub.expire)}  ($days ${L("روز", "days", "дн.", "天")})\n" +
                "${L("آخرین بروزرسانی", "Last update", "Обновлено", "上次更新")}: ${if (sub.updated > 0) df.format(Date(sub.updated)) else "—"}\n\n${sub.url}",
            onQr = { qrShow = sub.title.ifEmpty { sub.name } to sub.url; subInfo = null },
            onCopy = { clip.setText(AnnotatedString(sub.url)); Repo.toast(copied()) },
            onClose = { subInfo = null },
        )
    }
    subMenu?.let { sub ->
        val title = sub.title.ifEmpty { sub.name }
        val nodes = bySub[sub.id].orEmpty()
        GlassMenu(title, L("${nodes.size} سرور", "${nodes.size} servers", "Серверов: ${nodes.size}", "${nodes.size} 个服务器"), listOf(
            MenuAction(BoltIcon, L("پینگ‌گیری", "Ping", "Пинг", "测试延迟")) { testGroup(nodes) },
            MenuAction(Icons.Default.Refresh, L("بروزرسانی", "Update", "Обновить", "更新")) { nav.scope.say { updated(Repo.updateSub(sub)) } },
            MenuAction(Icons.Default.Edit, L("ویرایش", "Edit", "Изменить", "编辑")) { subEdit = sub },
            MenuAction(CopyIcon, L("کپی لینک", "Copy link", "Копировать ссылку", "复制链接")) { clip.setText(AnnotatedString(sub.url)); Repo.toast(copied()) },
            MenuAction(QrIcon, L("کد QR", "QR code", "QR-код", "二维码")) { qrShow = title to sub.url },
            MenuAction(Icons.Default.Delete, L("حذف", "Delete", "Удалить", "删除"), danger = true) { subDel = sub },
        )) { subMenu = null }
    }
    subEdit?.let { sub ->
        PromptDialog(L("ویرایش اشتراک", "Edit subscription", "Изменить подписку", "编辑订阅"), listOf(L("نام", "Name", "Название", "名称"), "URL"), listOf(sub.name, sub.url),
            { v -> val i = Repo.subs.indexOf(sub); if (i >= 0) { Repo.subs[i] = sub.copy(name = v[0].ifEmpty { sub.name }, url = v[1].ifEmpty { sub.url }); Repo.save() }; subEdit = null },
            { subEdit = null })
    }
    subDel?.let { sub -> ConfirmDialog(L("این اشتراک و سرورهاش حذف بشه؟", "Delete this subscription and its servers?", "Удалить подписку и её серверы?", "删除此订阅及其节点？"), { Repo.removeSub(sub); subDel = null }, { subDel = null }) }
    if (scanner) QrScannerDialog(
        onResult = { text -> scanner = false; nav.scope.say { added(Repo.importText(text)) } },
        onGallery = { scanner = false; pickImage.launch("image/*") },
        onClose = { scanner = false },
    )
    qrShow?.let { (title, text) ->
        QrDialog(title, text, onCopy = { clip.setText(AnnotatedString(text)); Repo.toast(copied()) }, onClose = { qrShow = null })
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = P.dim, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 14.dp))
}

@Composable
private fun SubInfoDialog(title: String, text: String, onQr: () -> Unit, onCopy: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, containerColor = P.panel, shape = RoundedCornerShape(28.dp),
        title = { Text(title, color = P.txt, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(text, color = P.txt, fontSize = 13.sp)
                Gap(12)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn(L("کد QR", "QR code", "QR-код", "二维码"), onClick = onQr)
                    Btn(L("کپی لینک", "Copy link", "Копировать", "复制链接"), filled = false, onClick = onCopy)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(L("بستن", "Close", "Закрыть", "关闭")) } },
    )
}

/** Traffic used / total, expiry date, a bar, and the info and update buttons of a subscription. */
@Composable
private fun SubCard(sub: Sub, onUpdate: () -> Unit, onInfo: () -> Unit) {
    val expired = sub.expire > 0 && sub.expire * 1000 < System.currentTimeMillis()
    GlassCard {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (sub.total >= 0) "${fmtBytes(sub.used)} / ${fmtBytes(sub.total)}" else L("حجم نامشخص", "Traffic unknown", "Трафик неизвестен", "流量未知"),
                    color = P.txt, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(fmtDate(sub.expire), color = if (expired) P.red else P.dim, fontSize = 13.sp, style = ltr)
                IcBtn(Icons.Default.Info, P.dim, 22, onInfo)
                IcBtn(Icons.Default.Refresh, P.accent, 22, onUpdate)
            }
            if (sub.total > 0 && sub.used >= 0) {
                val frac = (sub.used.toFloat() / sub.total.toFloat()).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().padding(end = 8.dp).height(6.dp).clip(CircleShape).background(P.line)) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(CircleShape).background(if (frac > 0.9f) P.red else P.accent))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRow(
    title: String, sub: String, cc: String, icon: ImageVector, tint: Color, open: Boolean?, count: Int = -1, selected: Boolean = false,
    onPing: (() -> Unit)? = null, onLong: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}, onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val long: (() -> Unit)? = onLong?.let { open -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); open() } }
    GlassCard {
        Row(Modifier.fillMaxWidth().background(if (selected) tint.copy(alpha = 0.16f) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = long)
            .padding(start = 12.dp, end = 10.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Ic(icon, 22, tint)
                if (cc.isNotEmpty()) FlagImage(cc, Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = P.txt, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, color = P.dim, fontSize = 11.sp, maxLines = 2)
            }
            if (onPing != null) IcBtn(BoltIcon, P.amber, 20, onPing)
            if (count >= 0) Text("$count", color = P.dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
            trailing()
            // "+" turns into "-" when the folder opens
            if (open != null) {
                val turn by animateFloatAsState(if (open) 0f else 90f, tween(220), label = "folder")
                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(14.dp).height(2.dp).background(P.txt))
                    Box(Modifier.width(14.dp).height(2.dp).graphicsLayer { rotationZ = turn }.background(P.txt))
                }
            }
        }
    }
}

@Composable
private fun BestInFolder(onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 32.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Ic(BoltIcon, 18, P.amber)
        Text(L("بهترین لوکیشن این پوشه", "Best of this folder", "Лучший в этой папке", "本组最快"), color = P.txt, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        Ic(Icons.Default.KeyboardArrowRight, 20, P.dim)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerRow(n: Node, a: Actions, nav: Nav, onEdit: () -> Unit, onQr: () -> Unit, onDelete: () -> Unit) {
    val clip = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val selected = n.id == Repo.selectedId
    val tested by remember(n.id) { derivedStateOf { Repo.delays[n.id] ?: Repo.pings[n.id] } }
    val delay = tested
    val fill by animateColorAsState(if (selected) P.accent.copy(alpha = 0.18f) else Color.Transparent, tween(200), label = "sel")
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp).glass(P, 18.dp).background(fill)
            .border(1.dp, if (selected) P.accent.copy(alpha = 0.7f) else Color.Transparent, shape)
            .combinedClickable(onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }) { Repo.selectedId = n.id; Repo.save(); a.reconnect() }
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlagBadge(flagCode(leadingFlag(n.name)), 36)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(stripFlags(n.name).ifEmpty { n.host }, color = P.txt, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sec = if (n.security.isNotEmpty() && n.security != "none") " / ${n.security}" else ""
            Text("${n.proto.uppercase()} / ${n.net}$sec · ${n.host}:${n.port}", color = P.dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (delay != null) {
            val col = when { delay == -3 -> P.dim; delay < 0 || delay > 800 -> P.red; delay > 300 -> P.amber; else -> P.green }
            Text(when { delay == -3 -> "UDP"; delay < 0 -> "timeout"; else -> "$delay ms" }, color = col, fontSize = 11.sp, style = ltr)
        }
        IcBtn(if (n.fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (n.fav) P.red else P.dim, 19) { Repo.replaceNode(n, n.copy(fav = !n.fav)) }
        IcBtn(Icons.Default.MoreVert, P.dim, 19) { menu = true }
    }
    if (menu) GlassMenu(stripFlags(n.name).ifEmpty { n.host }, "${n.proto.uppercase()} · ${n.host}:${n.port}", listOf(
        MenuAction(BoltIcon, L("پینگ‌گیری", "Ping", "Пинг", "测试延迟")) {
            nav.scope.say { val ms = Repo.realDelay(n); Repo.delays[n.id] = ms; if (ms < 0) "timeout" else "$ms ms" }
        },
        MenuAction(Icons.Default.Edit, L("ویرایش", "Edit", "Изменить", "编辑")) { onEdit() },
        MenuAction(CopyIcon, L("کپی لینک", "Copy link", "Копировать ссылку", "复制链接")) { clip.setText(AnnotatedString(n.toLink())); Repo.toast(copied()) },
        MenuAction(QrIcon, L("کد QR", "QR code", "QR-код", "二维码")) { onQr() },
        MenuAction(Icons.Default.Delete, L("حذف", "Delete", "Удалить", "删除"), danger = true) { onDelete() },
    )) { menu = false }
}
