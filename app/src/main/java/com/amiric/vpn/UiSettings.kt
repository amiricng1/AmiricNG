package com.amiric.vpn

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private var settingsTab by mutableStateOf(0)

private fun number(v: String, lo: Int, hi: Int, f: (Settings, Int) -> Settings) {
    v.trim().toIntOrNull()?.let { n -> updSettings { f(it, n.coerceIn(lo, hi)) } }
}

/** A titled block of options on one pane of glass. */
@Composable
private fun Group(title: String = "", content: @Composable ColumnScope.() -> Unit) {
    if (title.isNotEmpty()) SectionTitle(title)
    GlassCard(content = content)
}

/** A block that stays closed until asked for: the options most people never need. */
@Composable
private fun Fold(title: String, help: String, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    GlassCard {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = P.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(help, color = P.dim, fontSize = 12.sp)
            }
            Ic(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, 24, P.dim)
        }
        if (open) { Sep(); content() }
    }
}

@Composable
private fun LinkOpt(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, help: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = P.txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(help, color = P.dim, fontSize = 12.sp)
        }
        Ic(Icons.Default.KeyboardArrowRight, 22, P.dim)
    }
}

@Composable
fun SettingsScreen(a: Actions, nav: Nav) {
    val s = Repo.settings
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(L("تنظیمات", "Settings", "Настройки", "设置"), L("روی هر گزینه بزن تا توضیح کاملش باز بشه", "Tap an option to read what it does", "Нажмите на пункт, чтобы узнать подробнее", "点按选项查看说明"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // the first option of the screen, above the tabs
            Group {
                SwitchOpt(TimerIcon, L("پینگ خودکار موقع باز شدن", "Auto ping on app start", "Автопинг при запуске", "启动时自动测速"),
                    L("با باز شدن برنامه تأخیر واقعی همه‌ی سرورها تست می‌شه. مصرف باتری و حجم بیشتری داره؛ برای همین پیش‌فرض خاموشه.", "Measures the real delay of every server when the app opens. It costs battery and data, so it is off by default.",
                        "При запуске измеряет задержку всех серверов. Расходует батарею и трафик, поэтому выключено по умолчанию.", "打开应用时测试所有节点的真实延迟。较耗电和流量，默认关闭。"),
                    s.autoPing) { v -> updUi { it.copy(autoPing = v) } }
            }
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SegRow(listOf("0" to L("ظاهر", "Look", "Вид", "外观"), "1" to L("اتصال", "Connect", "Связь", "连接"), "2" to L("امنیت", "Security", "Защита", "安全"),
                    "3" to L("مسیرها", "Routes", "Маршруты", "路由"), "4" to L("پشتیبان", "Backup", "Копии", "备份")), settingsTab.toString()) { settingsTab = it.toInt() }
            }
            Crossfade(settingsTab, animationSpec = tween(200), label = "tabs") { t ->
                Column {
                    when (t) {
                        0 -> LookTab()
                        1 -> ConnectTab(a, nav)
                        2 -> SecurityTab(a)
                        3 -> RoutesTab(nav)
                        else -> BackupTab(a, nav)
                    }
                }
            }
            Spacer(Modifier.height(BOTTOM_SPACE + 12.dp).navigationBarsPadding())
        }
    }
}

// =================================================================== look
@Composable
private fun LookTab() {
    val s = Repo.settings
    Group(L("زبان", "Language", "Язык", "语言")) {
        ChoiceOpt(GlobeIcon, L("زبان برنامه", "App language", "Язык приложения", "应用语言"),
            L("«خودکار» زبان گوشی رو دنبال می‌کنه (فارسی، انگلیسی، روسی یا چینی).", "Auto follows the phone (Persian, English, Russian or Chinese).",
                "«Авто» следует языку телефона.", "“自动”跟随手机语言。"),
            s.language, listOf("auto" to L("خودکار", "Auto", "Авто", "自动")) + LANGS) { v -> updUi { it.copy(language = v) } }
    }
    Group(L("تم", "Theme", "Тема", "主题")) {
        Column(Modifier.padding(14.dp)) {
            SegRow(listOf("system" to L("خودکار", "Auto", "Авто", "自动"), "light" to L("روشن", "Light", "Светлая", "浅色"),
                "dim" to L("میانه", "Mid", "Средняя", "柔和"), "dark" to L("تاریک", "Dark", "Тёмная", "深色")), s.uiMode) { v -> updUi { it.copy(uiMode = v) } }
            Gap(14)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ACCENTS.forEach { (id, colors) ->
                    val on = s.accent == id
                    val ring by animateColorAsState(if (on) P.txt else Color.Transparent, tween(200), label = "dot")
                    Box(Modifier.size(46.dp).border(2.dp, ring, CircleShape).padding(5.dp).clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(colors.first, colors.second)))
                        .clickable { updUi { it.copy(accent = id) } }, contentAlignment = Alignment.Center) {
                        if (on) Ic(Icons.Default.Check, 18, Color.White)
                    }
                }
            }
        }
        Sep()
        SwitchOpt(Icons.Default.Home, L("آیکن گوشی هم‌رنگ تم", "Home screen icon in the theme colour", "Значок в цвет темы", "桌面图标跟随主题色"),
            L("وقتی از برنامه بیرون برید، آیکن روی صفحه‌ی گوشی هم‌رنگ تم می‌شه. بعضی گوشی‌ها میانبر قبلی رو برمی‌دارن و باید دوباره از لیست برنامه‌ها بیاریدش.",
                "When you leave the app, its icon takes the theme colour. Some phones remove the old home screen shortcut and you have to add it again.",
                "Когда вы выходите из приложения, значок принимает цвет темы. Некоторые телефоны удаляют старый ярлык, и его нужно добавить снова.",
                "离开应用后，图标会变为主题色。部分手机会移除原来的桌面快捷方式，需要重新添加。"),
            s.themedIcon) { v -> updUi { it.copy(themedIcon = v) } }
    }
    Group(L("رفتار", "Behaviour", "Поведение", "行为")) {
        SwitchOpt(Icons.Default.Notifications, L("سرعت در نوتیفیکیشن", "Speed in the notification", "Скорость в уведомлении", "通知中显示网速"),
            L("سرعت دانلود و آپلود لحظه‌ای توی نوتیف نشون داده می‌شه. مصرف کل همیشه هست. روشن بودنش کمی باتری بیشتری می‌بره.", "Live download and upload speed in the notification. Total usage is always shown. Uses a little more battery.",
                "Текущая скорость в уведомлении. Общий расход показывается всегда. Немного расходует батарею.", "在通知中显示实时上下行速度，总流量始终显示。略增耗电。"),
            s.speedInNotif) { v -> updSettings { it.copy(speedInNotif = v) } }
        Sep()
        SwitchOpt(Icons.Default.Delete, L("تأیید قبل از حذف", "Confirm before deleting", "Подтверждать удаление", "删除前确认"),
            L("قبل از حذف هر سرور یک بار می‌پرسه.", "Asks once before a server is deleted.", "Спрашивает перед удалением сервера.", "删除节点前先询问。"),
            s.confirmDelete) { v -> updUi { it.copy(confirmDelete = v) } }
    }
}

// =================================================================== connection
@Composable
private fun ConnectTab(a: Actions, nav: Nav) {
    val s = Repo.settings
    val ctx = LocalContext.current
    // the window loses focus while Android's dialog is open: read the real state again when it comes back
    val focused = LocalWindowInfo.current.isWindowFocused
    val free = remember(focused) { batteryUnrestricted(ctx) }

    Group {
        LinkOpt(GaugeIcon, L("سرعت، DNS و پایداری", "Speed, DNS and stability", "Скорость, DNS и стабильность", "速度、DNS 与稳定性"),
            L("تنظیمات هسته‌ی Xray و sing-box", "Xray and sing-box tuning", "Настройка Xray и sing-box", "Xray 与 sing-box 调优")) { nav.open("xray") }
        Sep()
        LinkOpt(ShieldIcon, "Direct", L("عبور از فیلتر بدون سرور", "Get past filtering without a server", "Обход блокировок без сервера", "无需服务器绕过过滤")) { nav.open("direct") }
    }
    Group(L("اتصال", "Connection", "Подключение", "连接")) {
        ChoiceOpt(ShieldIcon, L("حالت اتصال", "Connection mode", "Режим", "连接模式"),
            L("VPN کل گوشی رو از تونل رد می‌کنه. «فقط پروکسی» فقط یک پروکسی محلی باز می‌کنه.", "VPN sends the whole phone through the tunnel. Proxy only just opens a local proxy.",
                "VPN направляет весь телефон через туннель. «Только прокси» открывает локальный прокси.", "VPN 让整机走隧道；“仅代理”只开启本地代理。"),
            s.mode, listOf("vpn" to "VPN", "proxy" to L("فقط پروکسی", "Proxy only", "Только прокси", "仅代理"))) { v -> updSettings { it.copy(mode = v) } }
        Sep()
        ChoiceOpt(Icons.Default.Build, L("هسته", "Core", "Ядро", "内核"),
            L("موتوری که اتصال رو می‌سازه. اگه سروری با یکی کار نکنه، برنامه خودش از اون یکی استفاده می‌کنه.", "The engine that builds the connection. If a server does not run on one, the app uses the other by itself.",
                "Движок соединения. Если сервер не работает на одном, приложение использует другое.", "建立连接的引擎。节点不兼容时会自动使用另一个。"),
            s.engine, listOf("xray" to "Xray-core", "singbox" to "sing-box")) { v -> updSettings { it.copy(engine = v) } }
        Sep()
        SwitchOpt(Icons.Default.Refresh, L("اتصال مجدد خودکار", "Auto reconnect", "Автопереподключение", "自动重连"),
            L("اگه هسته قطع بشه تا ۵ بار دوباره وصل می‌شه.", "Restarts the core up to 5 times if it stops.", "Перезапускает ядро до 5 раз при сбое.", "内核停止时最多重启 5 次。"),
            s.autoReconnect) { v -> updSettings { it.copy(autoReconnect = v) } }
        Sep()
        SwitchOpt(Icons.Default.PlayArrow, L("اتصال موقع باز شدن برنامه", "Connect when the app opens", "Подключаться при запуске", "打开应用即连接"),
            L("با باز کردن برنامه به سرور انتخابی وصل می‌شه.", "Connects to the selected server as soon as the app opens.", "Подключается к выбранному серверу при открытии.", "打开应用后连接所选节点。"),
            s.connectOnStart) { v -> updUi { it.copy(connectOnStart = v) } }
        Sep()
        SwitchOpt(Icons.Default.Home, L("اتصال بعد از روشن شدن گوشی", "Connect after boot", "Подключаться после загрузки", "开机后连接"),
            L("بعد از ریستارت گوشی خودش وصل می‌شه. بعضی گوشی‌ها جلوی این کار رو می‌گیرن.", "Connects by itself after a restart. Some phones block this.", "Подключается после перезагрузки; некоторые телефоны это блокируют.", "重启后自动连接，部分手机会阻止。"),
            s.bootConnect) { v -> updUi { it.copy(bootConnect = v) } }
    }
    Group(L("روشن موندن", "Staying alive", "Работа в фоне", "后台保活")) {
        SwitchOpt(Icons.Default.Warning, L("بدون محدودیت باتری", "No battery restriction", "Без ограничения батареи", "不受电池限制"),
            L("اجازه می‌ده VPN با صفحه‌ی خاموش قطع نشه و نوتیف برنامه‌ها برسه.", "Keeps the VPN up with the screen off, so notifications arrive.", "VPN не отключается при выключенном экране, уведомления приходят.", "熄屏时保持 VPN，消息通知可正常到达。"),
            free) { _ -> a.battery() }
        Sep()
        ActionOpt(Icons.Default.Lock, "Always-on VPN", L("تنظیمات VPN گوشی رو باز می‌کنه: چرخ‌دنده‌ی AmiricNG ← «VPN همیشه روشن». اندروید خودش تونل رو همیشه وصل نگه می‌داره.", "Opens the phone's VPN settings: AmiricNG gear → Always-on VPN. Android then keeps the tunnel up itself.",
            "Открывает настройки VPN: шестерёнка AmiricNG → «Постоянная VPN».", "打开系统 VPN 设置：AmiricNG 齿轮 → “始终开启的 VPN”。"), L("باز کردن", "Open", "Открыть", "打开"), a.vpnSettings)
        Sep()
        SwitchOpt(Icons.Default.Star, L("گرم کردن با روشن شدن صفحه", "Warm up when the screen turns on", "Прогрев при включении экрана", "亮屏时预热"),
            L("وقتی صفحه روشن می‌شه یک درخواست کوچک می‌فرسته تا اولین صفحه سریع‌تر باز بشه.", "Sends one tiny request when the screen turns on, so the first page opens faster.", "Отправляет маленький запрос, чтобы первая страница открылась быстрее.", "亮屏时发一个小请求，首个页面打开更快。"),
            s.warmOnScreen) { v -> updSettings { it.copy(warmOnScreen = v) } }
    }

    Fold("VPN / TUN", L("MTU، IPv6، DNS تونل و LAN", "MTU, IPv6, tunnel DNS and LAN", "MTU, IPv6, DNS туннеля и LAN", "MTU、IPv6、隧道 DNS 与局域网")) {
        TextOpt(Icons.Default.Build, "MTU", L("اندازه‌ی بسته‌های تونل. اگه بعضی سایت‌ها نصفه باز می‌شن کمترش کن (۱۴۰۰). پیش‌فرض برنامه رو دست نزن مگه مشکل داشتی.", "Packet size of the tunnel. Lower it (1400) if some pages load only halfway.",
            "Размер пакета туннеля. Уменьшите (1400), если страницы грузятся наполовину.", "隧道包大小。若网页只加载一半可调低（1400）。"), s.mtu.toString()) { v -> number(v, 576, 9000) { st, n -> st.copy(mtu = n) } }
        Sep()
        SwitchOpt(GlobeIcon, "IPv6", L("آدرس IPv6 هم وارد تونل می‌شه. فقط اگه سرورت IPv6 داره روشنش کن، وگرنه بعضی برنامه‌ها باز نمی‌شن.", "IPv6 goes into the tunnel too. Enable it only if your server has IPv6, otherwise some apps will not load.",
            "Включайте, только если у сервера есть IPv6, иначе часть приложений не откроется.", "仅当服务器支持 IPv6 时开启，否则部分应用打不开。"), s.ipv6) { v -> updSettings { it.copy(ipv6 = v) } }
        Sep()
        SwitchOpt(GlobeIcon, L("اولویت IPv6", "Prefer IPv6", "Предпочитать IPv6", "优先 IPv6"), L("موقع پیدا کردن آدرس سایت‌ها IPv6 اول امتحان می‌شه.", "IPv6 addresses are tried first.", "Сначала пробуются адреса IPv6.", "优先尝试 IPv6 地址。"),
            s.preferIpv6, enabled = s.ipv6) { v -> updSettings { it.copy(preferIpv6 = v) } }
        Sep()
        SwitchOpt(Icons.Default.Search, L("DNS داخل هسته", "DNS inside the core", "DNS внутри ядра", "内核处理 DNS"), L("درخواست‌های DNS رو خود هسته داخل تونل جواب می‌ده. خاموشش نکن مگه دلیل داشته باشی.", "The core answers DNS inside the tunnel. Keep it on unless you know why not.",
            "Ядро отвечает на DNS внутри туннеля. Лучше не выключать.", "由内核在隧道内处理 DNS，建议保持开启。"), s.localDns) { v -> updSettings { it.copy(localDns = v) } }
        Sep()
        SwitchOpt(Icons.Default.Star, "FakeDNS", L("برای دامنه‌ها IP ساختگی می‌ده؛ کمی سریع‌تره ولی بعضی برنامه‌ها باهاش مشکل دارن.", "Answers with synthetic IPs: slightly faster, but some apps dislike it.",
            "Выдаёт фиктивные IP: чуть быстрее, но не все приложения это любят.", "返回虚拟 IP，略快，但部分应用不兼容。"), s.fakeDns, enabled = s.localDns) { v -> updSettings { it.copy(fakeDns = v) } }
        Sep()
        TextOpt(Icons.Default.Search, L("DNS تونل", "Tunnel DNS", "DNS туннеля", "隧道 DNS"), L("آدرس DNS که اندروید توی تونل می‌بینه.", "The DNS address Android sees inside the tunnel.", "Адрес DNS, который видит Android в туннеле.", "Android 在隧道内看到的 DNS 地址。"), s.vpnDns) { v -> updSettings { it.copy(vpnDns = v) } }
        Sep()
        SwitchOpt(Icons.Default.Home, L("شبکه‌ی محلی مستقیم", "Keep the local network direct", "Локальная сеть напрямую", "局域网直连"), L("چاپگر، مودم و دستگاه‌های خونه بدون VPN در دسترس می‌مونن.", "Printers, the router and home devices stay reachable.", "Принтеры и роутер остаются доступны.", "打印机、路由器等仍可访问。"), s.bypassLan) { v -> updSettings { it.copy(bypassLan = v) } }
        Sep()
        SwitchOpt(Icons.Default.Share, L("پروکسی HTTP روی VPN", "HTTP proxy in the VPN", "HTTP-прокси в VPN", "VPN 附带 HTTP 代理"), L("مرورگرها مستقیم از پروکسی استفاده می‌کنن (اندروید ۱۰ به بالا).", "Browsers use the proxy directly (Android 10+).", "Браузеры используют прокси напрямую (Android 10+).", "浏览器直接使用代理（Android 10+）。"),
            s.httpProxyInVpn, enabled = android.os.Build.VERSION.SDK_INT >= 29) { v -> updSettings { it.copy(httpProxyInVpn = v) } }
        Sep()
        ChoiceOpt(Icons.Default.Menu, L("آدرس رابط VPN", "VPN interface address", "Адрес интерфейса VPN", "VPN 接口地址"), L("فقط اگه با شبکه‌ی خونه تداخل داشت عوضش کن.", "Change only if it clashes with your home network.", "Меняйте только при конфликте с домашней сетью.", "仅在与家庭网络冲突时修改。"),
            s.vpnAddress, listOf("10.10.14", "10.1.10", "172.19.0", "192.168.30", "26.26.26", "198.18.0").map { it to "$it.x" }) { v -> updSettings { it.copy(vpnAddress = v) } }
        Sep()
        ChoiceOpt(Icons.Default.Info, L("سطح گزارش تونل", "Tunnel log level", "Уровень лога туннеля", "隧道日志级别"), L("برای عیب‌یابی روی debug بذار.", "Use debug when looking for a fault.", "Для поиска ошибок выберите debug.", "排查问题时选 debug。"), s.hevLog, listOf("debug", "info", "warn", "error").map { it to it }) { v -> updSettings { it.copy(hevLog = v) } }
        Sep()
        TextOpt(TimerIcon, L("مهلت تونل (ثانیه)", "Tunnel timeouts (seconds)", "Тайм-ауты туннеля (с)", "隧道超时（秒）"), L("دو عدد: اتصال TCP و UDP بی‌کار بعد از این مدت بسته می‌شه.", "Two numbers: idle TCP and UDP connections close after this time.", "Два числа: простаивающие TCP и UDP закрываются через это время.", "两个数字：空闲 TCP 与 UDP 连接超时。"), s.hevTimeouts) { v -> updSettings { it.copy(hevTimeouts = v) } }
    }

    Fold(L("پروکسی محلی", "Local proxy", "Локальный прокси", "本地代理"), L("پورت، رمز و اشتراک روی وای‌فای", "Port, password and sharing over Wi-Fi", "Порт, пароль и раздача по Wi-Fi", "端口、密码与局域网共享")) {
        SwitchOpt(Icons.Default.Share, L("اشتراک VPN روی شبکه", "Share the VPN on the LAN", "Раздавать VPN по сети", "局域网共享 VPN"),
            L("دستگاه‌های دیگه‌ی همون وای‌فای می‌تونن IP گوشیت و این پورت رو به‌عنوان پروکسی بذارن. فقط توی شبکه‌ی خودت روشنش کن و رمز بذار.", "Other devices on the same Wi-Fi can use your phone's IP and this port as a proxy. Use only on your own network, with a password.",
                "Устройства в той же сети смогут использовать телефон как прокси. Только в своей сети и с паролем.", "同一 Wi-Fi 下的设备可把手机当代理。仅限自家网络并设置密码。"), s.allowLan) { v -> updSettings { it.copy(allowLan = v) } }
        Sep()
        SwitchOpt(Icons.Default.Refresh, L("پورت تصادفی", "Random port", "Случайный порт", "随机端口"), L("هر بار یک پورت دیگه؛ برنامه‌های دیگه سخت‌تر پروکسی رو پیدا می‌کنن.", "A new port every time, harder for other apps to find.", "Каждый раз новый порт.", "每次使用新端口。"), s.dynamicPort) { v -> updSettings { it.copy(dynamicPort = v) } }
        Sep()
        TextOpt(Icons.Default.Build, L("پورت", "Port", "Порт", "端口"), L("پورت SOCKS/HTTP محلی.", "Local SOCKS/HTTP port.", "Локальный порт SOCKS/HTTP.", "本地 SOCKS/HTTP 端口。"), s.port.toString()) { v -> number(v, 1024, 65535) { st, n -> st.copy(port = n) } }
        Sep()
        TextOpt(Icons.Default.Person, L("نام کاربری", "Username", "Имя пользователя", "用户名"), L("اختیاری.", "Optional.", "Необязательно.", "可选。"), s.proxyUser) { v -> updSettings { it.copy(proxyUser = v) } }
        Sep()
        TextOpt(Icons.Default.Lock, L("رمز", "Password", "Пароль", "密码"), L("اختیاری.", "Optional.", "Необязательно.", "可选。"), s.proxyPass, "•".repeat(s.proxyPass.length)) { v -> updSettings { it.copy(proxyPass = v) } }
        Sep()
        SwitchOpt(Icons.Default.Send, "SOCKS5 UDP", L("UDP هم از پروکسی رد می‌شه (بازی و تماس).", "UDP goes through the proxy too (games, calls).", "UDP тоже идёт через прокси.", "UDP 也走代理（游戏、通话）。"), s.socksUdp) { v -> updSettings { it.copy(socksUdp = v) } }
    }

    Fold(L("تست‌ها و گزارش", "Tests and logging", "Тесты и журнал", "测试与日志"), L("آدرس تست، هم‌زمانی و سطح گزارش", "Test address, concurrency and log level", "Адрес теста, потоки и журнал", "测试地址、并发与日志")) {
        TextOpt(TimerIcon, L("آدرس تست تأخیر", "Delay test URL", "URL теста задержки", "延迟测试地址"), L("آدرسی که برای سنجیدن تأخیر واقعی باز می‌شه.", "The address opened to measure the real delay.", "Адрес для измерения задержки.", "用于测量延迟的地址。"), s.delayUrl, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updUi { it.copy(delayUrl = v.ifEmpty { "https://www.gstatic.com/generate_204" }) } }
        Sep()
        TextOpt(Icons.Default.List, L("تست هم‌زمان", "Tests at once", "Тестов одновременно", "并发测试数"), L("بیشتر = سریع‌تر، ولی گوشی‌های ضعیف‌تر اذیت می‌شن.", "More is faster but heavier for weak phones.", "Больше — быстрее, но тяжелее для слабых телефонов.", "越多越快，但弱机负担更大。"), s.delayConcurrent.toString()) { v -> number(v, 1, 16) { st, n -> st.copy(delayConcurrent = n) } }
        Sep()
        TextOpt(GlobeIcon, L("آدرس اطلاعات IP", "IP info URL", "URL сведений об IP", "IP 信息地址"), L("برای پیدا کردن کشور و IP خروجی.", "Used to find the exit IP and country.", "Для определения выходного IP и страны.", "用于查询出口 IP 与国家。"), s.infoUrl, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updUi { it.copy(infoUrl = v.ifEmpty { "https://api.ip.sb/geoip" }) } }
        Sep()
        ChoiceOpt(Icons.Default.Info, L("سطح گزارش هسته", "Core log level", "Уровень лога ядра", "内核日志级别"), L("warning برای استفاده‌ی عادی؛ debug برای عیب‌یابی.", "warning for daily use, debug to look for faults.", "warning — обычно, debug — для отладки.", "日常用 warning，排错用 debug。"), s.logLevel, listOf("debug", "info", "warning", "error", "none").map { it to it }) { v -> updSettings { it.copy(logLevel = v) } }
    }
}

// =================================================================== security
@Composable
private fun SecurityTab(a: Actions) {
    val s = Repo.settings
    Group {
        SwitchOpt(BlockIcon, L("کلید قطع (Kill switch)", "Kill switch", "Kill switch", "断网保护"),
            L("اگه هسته از کار بیفته و دوباره وصل نشه، اینترنت گوشی بسته می‌مونه تا چیزی با IP خودت بیرون نره. فقط در حالت VPN. برای حفاظت حتی موقع ریستارت، «Block connections without VPN» اندروید رو هم روشن کن.",
                "If the core dies and cannot restart, the internet stays blocked so nothing leaves with your own IP. VPN mode only. For protection across restarts also enable Android's “Block connections without VPN”.",
                "Если ядро упало и не перезапустилось, интернет остаётся заблокированным. Только режим VPN.", "内核崩溃且无法重启时保持断网，避免以真实 IP 访问。仅 VPN 模式。"),
            s.killSwitch) { v -> updSettings { it.copy(killSwitch = v) } }
        Sep()
        ActionOpt(Icons.Default.Lock, L("مسدودسازی خود اندروید", "Android's own lockdown", "Блокировка средствами Android", "系统级断网保护"),
            L("توی تنظیمات VPN گوشی: Always-on VPN و Block connections without VPN.", "In the phone's VPN settings: Always-on VPN and Block connections without VPN.", "В настройках VPN телефона.", "在系统 VPN 设置中开启。"),
            L("باز کردن", "Open", "Открыть", "打开"), a.vpnSettings)
        Sep()
        SwitchOpt(ShieldIcon, L("مسدود کردن تبلیغ و ردیاب", "Block ads and trackers", "Блокировать рекламу и трекеры", "拦截广告与跟踪器"),
            L("DNS مخصوص ضدتبلیغ (AdGuard) استفاده می‌شه و با فایل‌های Geo دامنه‌های تبلیغاتی هم بسته می‌شن. تبلیغ داخل خود یوتیوب و اینستا رو حذف نمی‌کنه.",
                "Uses an ad-blocking DNS (AdGuard) and, with the Geo files, blocks ad domains. It does not remove ads inside YouTube or Instagram themselves.",
                "DNS с блокировкой рекламы (AdGuard) и список рекламных доменов. Рекламу внутри YouTube не убирает.", "使用 AdGuard 广告拦截 DNS 并屏蔽广告域名。无法去除 YouTube 内置广告。"),
            s.adBlock) { v -> updSettings { it.copy(adBlock = v) } }
        Sep()
        SwitchOpt(Icons.Default.Warning, L("جلوگیری از نشت WebRTC", "Stop WebRTC leaks", "Защита от утечек WebRTC", "防止 WebRTC 泄露"),
            L("درخواست‌های STUN بسته می‌شن تا مرورگر IP واقعی رو لو نده. تماس‌های تصویری ممکنه از مسیر کندتری برقرار بشن.", "STUN requests are blocked so a browser cannot reveal your real IP. Video calls may take a slower path.",
                "Блокирует STUN, чтобы браузер не раскрыл IP. Видеозвонки могут идти медленнее.", "屏蔽 STUN，避免浏览器暴露真实 IP。视频通话可能走较慢路径。"),
            s.blockWebrtc) { v -> updSettings { it.copy(blockWebrtc = v) } }
        Sep()
        SwitchOpt(GlobeIcon, L("جلوگیری از نشت IPv6", "Stop IPv6 leaks", "Защита от утечек IPv6", "防止 IPv6 泄露"),
            L("وقتی IPv6 تونل خاموشه، IPv6 گوشی هم مسدود می‌شه تا از کنار VPN رد نشه. بهتره روشن بمونه.", "While IPv6 is off in the tunnel, the phone's IPv6 is blocked too so it cannot bypass the VPN. Best left on.",
                "Пока IPv6 выключен в туннеле, он блокируется, чтобы не идти мимо VPN.", "隧道未启用 IPv6 时同时阻断系统 IPv6，防止绕过。"),
            s.blockIpv6Leak) { v -> updSettings { it.copy(blockIpv6Leak = v) } }
    }
}

// =================================================================== routes
@Composable
private fun RoutesTab(nav: Nav) {
    val s = Repo.settings
    Group {
        ChoiceOpt(Icons.Default.Share, L("مسیر ترافیک", "Traffic routing", "Маршрутизация трафика", "流量路由"),
            L("«همه از سرور»: همه‌چیز از VPN. «ایران مستقیم»: سایت‌های ایرانی بدون VPN (برای بانک و اپ‌های داخلی). «لیست سیاه»: فقط چیزهایی که خودت تعیین کردی از سرور.",
                "All: everything through the server. Iran direct: Iranian sites skip the VPN (banks, local apps). Blacklist: only what your rules say goes through the server.",
                "Всё через сервер; Иран напрямую; или только по вашим правилам.", "全局代理；伊朗直连；或仅按规则代理。"),
            s.routePreset, listOf("global" to L("همه از سرور", "All", "Всё", "全局"), "bypass_ir" to L("ایران مستقیم", "Iran direct", "Иран напрямую", "伊朗直连"), "blacklist" to L("لیست سیاه", "Blacklist", "Чёрный список", "黑名单"))) { v -> updSettings { it.copy(routePreset = v) } }
        Sep()
        TextOpt(Icons.Default.Home, L("دامنه‌های مستقیم من", "My direct domains", "Мои прямые домены", "我的直连域名"),
            L("دامنه‌هایی که نباید از VPN رد بشن، با ویرگول جدا کن. مثال: digikala.com, shaparak.ir", "Domains that must skip the VPN, separated by commas. Example: digikala.com, shaparak.ir",
                "Домены в обход VPN через запятую.", "不走 VPN 的域名，用逗号分隔。"), s.directDomains, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updSettings { it.copy(directDomains = v) } }
        Sep()
        SwitchOpt(Icons.Default.Send, L("بستن QUIC (آپلود سریع‌تر)", "Block QUIC (faster upload)", "Блокировать QUIC (быстрее отдача)", "屏蔽 QUIC（上传更快）"),
            L("اینستا و بقیه به‌جای QUIC از TCP استفاده می‌کنن که داخل تونل خیلی بهتر آپلود می‌کنه. اگه برنامه‌ای باز نشد خاموشش کن.", "Apps fall back from QUIC to TCP, which uploads far better inside a tunnel. Turn it off if an app will not open.",
                "Приложения переходят с QUIC на TCP — отдача в туннеле заметно быстрее.", "应用从 QUIC 回退到 TCP，隧道内上传快得多。打不开时请关闭。"),
            s.blockQuic) { v -> updSettings { it.copy(blockQuic = v) } }
        Sep()
        ChoiceOpt(Icons.Default.Search, "Domain strategy", L("فقط Xray: کی آدرس دامنه برای قوانین IP پیدا بشه.", "Xray only: when a domain is resolved to match IP rules.", "Только Xray: когда резолвить домен для IP-правил.", "仅 Xray：何时解析域名以匹配 IP 规则。"),
            s.domainStrategy, listOf("AsIs", "IPIfNonMatch", "IPOnDemand").map { it to it }) { v -> updSettings { it.copy(domainStrategy = v) } }
    }
    Group {
        LinkOpt(Icons.Default.List, L("قوانین سفارشی", "Custom rules", "Свои правила", "自定义规则"), L("دامنه، IP و پورت دلخواه", "Your own domains, IPs and ports", "Свои домены, IP и порты", "自定义域名、IP、端口")) { nav.open("routing") }
        Sep()
        LinkOpt(Icons.Default.Menu, L("برنامه‌ها", "Per-app", "Приложения", "分应用代理"), L("کدوم برنامه از VPN رد بشه", "Which apps use the VPN", "Какие приложения идут через VPN", "哪些应用走 VPN")) { nav.open("perapp") }
        Sep()
        LinkOpt(Icons.Default.LocationOn, L("فایل‌های Geo", "Geo files", "Гео-файлы", "Geo 文件"), "geoip.dat / geosite.dat") { nav.open("assets") }
    }
}

// =================================================================== backup
@Composable
private fun BackupTab(a: Actions, nav: Nav) {
    val clip = LocalClipboardManager.current
    var reset by remember { mutableStateOf(false) }
    Group {
        ActionOpt(DiskIcon, L("پشتیبان‌گیری", "Back up", "Создать копию", "备份"), L("سرورها، اشتراک‌ها و تنظیمات توی یک فایل ذخیره می‌شن. فایل رو به کسی نده؛ رمز سرورها داخلشه.", "Servers, subscriptions and settings are saved to one file. Do not share it: it holds your server passwords.",
            "Серверы, подписки и настройки в одном файле. Не передавайте его: внутри пароли.", "将节点、订阅与设置保存到文件。文件含密码，请勿分享。"), L("ذخیره", "Save", "Сохранить", "保存"), a.backup)
        Sep()
        ActionOpt(Icons.Default.Refresh, L("بازیابی", "Restore", "Восстановить", "恢复"), L("از فایل پشتیبان برمی‌گردونه و جای اطلاعات فعلی رو می‌گیره.", "Restores a backup file, replacing what is there now.", "Восстанавливает из файла, заменяя текущие данные.", "从备份文件恢复，覆盖当前数据。"), L("انتخاب فایل", "Pick file", "Выбрать", "选择文件"), a.restore)
        Sep()
        ActionOpt(Icons.Default.Clear, L("تنظیمات اولیه", "Reset settings", "Сбросить настройки", "重置设置"), L("همه‌ی تنظیمات به حالت اول برمی‌گرده. سرورها و اشتراک‌ها می‌مونن.", "All settings go back to their defaults. Servers and subscriptions stay.", "Настройки по умолчанию; серверы остаются.", "设置恢复默认，节点与订阅保留。"), L("ریست", "Reset", "Сброс", "重置")) { reset = true }
    }
    Group {
        ActionOpt(Icons.Default.Create, L("کپی گزارش خطا", "Copy error report", "Скопировать отчёт", "复制错误报告"), L("مشخصات گوشی و آخرین پیام‌های برنامه کپی می‌شه تا برای پشتیبانی بفرستی. قبل از فرستادن آدرس سرورها رو بپوشون.", "Copies phone details and the latest messages for support. Hide server addresses before sending it.",
            "Копирует сведения о телефоне и журнал для поддержки. Скройте адреса серверов.", "复制机型信息与最近日志用于反馈，发送前请遮盖服务器地址。"), L("کپی", "Copy", "Копировать", "复制")) {
            val report = "AmiricNG ${Repo.appVersion()}\n${Repo.diagnostics()}\nengine=${Repo.settings.engine} mode=${Repo.settings.mode}\n\n" + Repo.logs.takeLast(80).joinToString("\n")
            clip.setText(AnnotatedString(report)); Repo.toast(copied())
        }
        Sep()
        ActionOpt(Icons.Default.AccountCircle, L("دکمه در تنظیمات سریع", "Quick settings button", "Кнопка быстрых настроек", "快捷设置开关"), L("دکمه‌ی وصل/قطع AmiricNG رو به پنل بالای گوشی اضافه می‌کنه.", "Adds an AmiricNG on/off button to the quick settings panel.", "Добавляет кнопку AmiricNG в шторку.", "将 AmiricNG 开关添加到下拉面板。"), L("افزودن", "Add", "Добавить", "添加"), a.addTile)
        Sep()
        ActionOpt(Icons.Default.DateRange, L("بررسی آپدیت", "Check for update", "Проверить обновление", "检查更新"), L("نسخه‌ی تازه رو از GitHub نگاه می‌کنه؛ دانلودش توی مرورگر انجام می‌شه.", "Looks for a new release on GitHub; the download happens in your browser.", "Ищет новую версию на GitHub; скачивание в браузере.", "在 GitHub 查找新版本，经浏览器下载。"), L("بررسی", "Check", "Проверить", "检查")) { nav.scope.say { Repo.checkUpdate() } }
        Sep()
        LinkOpt(Icons.Default.Info, L("درباره", "About", "О приложении", "关于"), L("نسخه، مجوزها و حریم خصوصی", "Version, licences and privacy", "Версия, лицензии, приватность", "版本、许可与隐私")) { nav.open("about") }
    }
    if (reset) ConfirmDialog(L("همه‌ی تنظیمات به حالت اول برگرده؟", "Reset all settings?", "Сбросить все настройки?", "重置全部设置？"), {
        // keep what is not a preference: one-time upgrades already done, and the language
        updSettings { Settings(language = it.language, engineMigrated = true, tunedV125 = true, tunedV126 = true, tunedV128 = true, tunedV129 = true, tunedV130 = true, askedBattery = it.askedBattery, speedInNotif = true) }
        reset = false
    }, { reset = false })
}

// =================================================================== speed, DNS, stability
@Composable
fun XrayScreen(a: Actions, nav: Nav) {
    val s = Repo.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Group(L("سرعت", "Speed", "Скорость", "速度")) {
            SwitchOpt(Icons.Default.PlayArrow, "TCP Fast Open", L("دست‌دادن اتصال یک رفت‌وبرگشت کوتاه‌تر می‌شه. اگه گوشی یا سرور پشتیبانی نکنه، بی‌اثره.", "Saves one round trip when a connection opens. No effect if the phone or server lacks it.",
                "Экономит один обмен при соединении, если поддерживается.", "建连时省一次往返，不支持则无效果。"), s.tfo) { v -> updSettings { it.copy(tfo = v) } }
            Sep()
            SwitchOpt(GaugeIcon, L("بافر بزرگ‌تر", "Bigger buffer", "Большой буфер", "大缓冲区"), L("سرعت آپلود و دانلود روی خط‌های دور بالاتر می‌ره. کمی رم بیشتر مصرف می‌شه.", "Faster transfers on long-distance lines, at the cost of some memory.",
                "Быстрее на дальних каналах, чуть больше памяти.", "远距离线路传输更快，略增内存占用。"), s.bigBuffer) { v -> updSettings { it.copy(bigBuffer = v) } }
            Sep()
            SwitchOpt(Icons.Default.Star, L("گرم کردن با روشن شدن صفحه", "Warm up on screen on", "Прогрев при включении экрана", "亮屏预热"), L("اولین صفحه بعد از روشن کردن گوشی سریع‌تر باز می‌شه.", "The first page after waking the phone opens faster.", "Первая страница открывается быстрее.", "唤醒后首个页面更快。"), s.warmOnScreen) { v -> updSettings { it.copy(warmOnScreen = v) } }
            Sep()
            SwitchOpt(Icons.Default.Share, "Mux", L("چند درخواست از یک اتصال رد می‌شن. صفحه‌ها گاهی سریع‌تر باز می‌شن ولی سرعت دانلود/آپلود معمولاً کمتر می‌شه. فقط Xray.", "Several requests share one connection. Pages may open faster, but transfers are usually slower. Xray only.",
                "Несколько запросов в одном соединении. Обычно снижает скорость передачи. Только Xray.", "多请求复用一个连接，通常会降低传输速度。仅 Xray。"), s.mux) { v -> updSettings { it.copy(mux = v) } }
            if (s.mux) {
                Sep()
                TextOpt(Icons.Default.Build, "Mux TCP", "-1 … 1024", s.muxTcp.toString()) { v -> number(v, -1, 1024) { st, n -> st.copy(muxTcp = n) } }
                Sep()
                TextOpt(Icons.Default.Build, "Mux XUDP", "-1 … 1024", s.muxXudp.toString()) { v -> number(v, -1, 1024) { st, n -> st.copy(muxXudp = n) } }
                Sep()
                ChoiceOpt(Icons.Default.Build, "Mux QUIC", L("رفتار با QUIC داخل mux", "How mux treats QUIC", "Обработка QUIC в mux", "mux 中的 QUIC 处理"), s.muxQuic, listOf("reject", "skip", "allow").map { it to it }) { v -> updSettings { it.copy(muxQuic = v) } }
            }
        }
        Group("DNS") {
            TextOpt(Icons.Default.Search, L("سرور DNS", "DNS server", "DNS-сервер", "DNS 服务器"), L("DNS‌ای که داخل تونل استفاده می‌شه. پیش‌فرض Cloudflare است. https://… یا یک IP.", "The DNS used inside the tunnel. Cloudflare by default. An https:// address or an IP.",
                "DNS внутри туннеля (по умолчанию Cloudflare).", "隧道内使用的 DNS，默认 Cloudflare。"), s.remoteDns, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updSettings { it.copy(remoteDns = v.ifEmpty { "https://1.1.1.1/dns-query" }) } }
            Sep()
            SwitchOpt(Icons.Default.Done, L("حافظه‌ی هوشمند DNS", "Smart DNS cache", "Умный кэш DNS", "智能 DNS 缓存"), L("آدرس سایت‌های تکراری از حافظه فوری جواب داده می‌شه و پشت‌صحنه تازه می‌شه.", "Repeat lookups are answered at once from memory and refreshed in the background.",
                "Повторные запросы отвечаются из кэша и обновляются в фоне.", "重复解析直接用缓存并在后台刷新。"), s.smartDnsCache) { v -> updSettings { it.copy(smartDnsCache = v) } }
            Sep()
            ChoiceOpt(GlobeIcon, L("پیدا کردن آدرس سرور", "Server address lookup", "Разрешение адреса сервера", "服务器地址解析"), L("اسم سرور قبل از اتصال به IP تبدیل می‌شه. «فقط IPv4» برای بیشتر خط‌ها بهتره؛ «دست‌نخورده» تبدیل رو به هسته می‌سپره.", "The server name is turned into an IP before connecting. IPv4 suits most lines; As is leaves it to the core.",
                "IPv4 подходит большинству; «Как есть» — решает ядро.", "IPv4 适合大多数网络；“原样”交给内核处理。"),
                s.resolveMode, listOf("UseIPv4" to L("فقط IPv4", "IPv4 only", "Только IPv4", "仅 IPv4"), "UseIPv6" to L("اول IPv6", "IPv6 first", "Сначала IPv6", "IPv6 优先"), "AsIs" to L("دست‌نخورده", "As is", "Как есть", "原样"))) { v -> updSettings { it.copy(resolveMode = v) } }
            Sep()
            TextOpt(Icons.Default.Home, L("DNS مستقیم", "Direct DNS", "Прямой DNS", "直连 DNS"), L("برای سایت‌هایی که بدون VPN می‌رن.", "For sites that skip the VPN.", "Для сайтов в обход VPN.", "用于直连网站。"), s.directDns) { v -> updSettings { it.copy(directDns = v.ifEmpty { "8.8.8.8" }) } }
            Sep()
            TextOpt(Icons.Default.List, "DNS hosts", "domain:address, …", s.dnsHosts, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updSettings { it.copy(dnsHosts = v) } }
        }
        Group(L("پایداری", "Stability", "Стабильность", "稳定性")) {
            TextOpt(TimerIcon, L("اولین زنده‌نگه‌داشتن (ثانیه)", "Keepalive: first probe (s)", "Keepalive: первая проверка (с)", "保活首次探测（秒）"),
                L("بعد از این‌قدر بی‌کاری، اولین سیگنال «زنده‌ام» فرستاده می‌شه. عدد کمتر (مثل ۱۱) اتصال رو روی خط‌های ناپایدار بهتر نگه می‌داره ولی باتری بیشتری می‌بره.", "Idle time before the first keepalive. A small value (11) holds shaky lines better but uses more battery.",
                    "Пауза до первой проверки. Малое значение держит связь лучше, но тратит батарею.", "空闲多久后首次保活。较小值更稳但更耗电。"), s.kaFirst.toString()) { v -> number(v, 5, 600) { st, n -> st.copy(kaFirst = n) } }
            Sep()
            TextOpt(TimerIcon, L("تکرار (ثانیه)", "Keepalive: every (s)", "Keepalive: каждые (с)", "保活间隔（秒）"), L("فاصله‌ی سیگنال‌های بعدی.", "Gap between the following probes.", "Интервал следующих проверок.", "后续探测间隔。"), s.kaEvery.toString()) { v -> number(v, 5, 300) { st, n -> st.copy(kaEvery = n) } }
            Sep()
            SwitchOpt(Icons.Default.Search, "Sniffing", L("اسم سایت از خود ترافیک خونده می‌شه تا قوانین مسیریابی درست کار کنن.", "Reads the site name from the traffic so routing rules work.", "Определяет имя сайта из трафика для правил.", "从流量识别域名，使路由规则生效。"), s.sniffing) { v -> updSettings { it.copy(sniffing = v) } }
            Sep()
            SwitchOpt(Icons.Default.Share, "routeOnly", L("اسم خونده‌شده فقط برای مسیریابی استفاده بشه (فقط Xray).", "Use the sniffed name for routing only (Xray).", "Имя только для маршрутизации (Xray).", "嗅探结果仅用于路由（Xray）。"), s.routeOnly, enabled = s.sniffing) { v -> updSettings { it.copy(routeOnly = v) } }
        }
        Group(L("تکه‌تکه کردن TLS", "TLS fragment", "Фрагментация TLS", "TLS 分片")) {
            SwitchOpt(Icons.Default.Menu, "Fragment", L("اولین بسته‌ی TLS رو تکه می‌کنه تا فیلتر نتونه اسم سایت رو بخونه. فقط وقتی سرور وصل نمی‌شه امتحانش کن.", "Splits the first TLS packet so the filter cannot read the name. Try it only when a server will not connect.",
                "Делит первый TLS-пакет, чтобы фильтр не прочёл имя.", "拆分首个 TLS 包，使过滤器读不到域名。连不上时再试。"), s.fragment) { v -> updSettings { it.copy(fragment = v) } }
            if (s.fragment) {
                Sep()
                TextOpt(Icons.Default.Build, "Packets", "tlshello / 1-3", s.fragPackets) { v -> updSettings { it.copy(fragPackets = v.ifEmpty { "tlshello" }) } }
                Sep()
                TextOpt(Icons.Default.Build, "Length", "min-max", s.fragLength) { v -> updSettings { it.copy(fragLength = v.ifEmpty { "50-100" }) } }
                Sep()
                TextOpt(Icons.Default.Build, "Interval", "min-max (ms)", s.fragInterval) { v -> updSettings { it.copy(fragInterval = v.ifEmpty { "10-20" }) } }
                Sep()
                TextOpt(Icons.Default.Build, "Max split", "min-max", s.fragMaxSplit) { v -> updSettings { it.copy(fragMaxSplit = v) } }
            }
        }
        Group(L("عیب‌یابی", "Diagnostics", "Диагностика", "诊断")) {
            LinkOpt(ShieldIcon, L("عیب‌یابی اتصال", "Connection health check", "Проверка соединения", "连接检测"), L("مرحله‌به‌مرحله با درصد پیشرفت", "Step by step, with progress", "По шагам, с прогрессом", "分步检测并显示进度")) { nav.open("health") }
            Sep()
            LinkOpt(Icons.Default.List, L("گزارش‌ها", "Logs", "Журнал", "日志"), L("پیام‌های هسته و تونل", "Messages of the core and tunnel", "Сообщения ядра и туннеля", "内核与隧道日志")) { nav.open("logs") }
        }
    }
}

// =================================================================== Direct
@Composable
fun DirectScreen(a: Actions) {
    val s = Repo.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        GlassCard {
            Column(Modifier.padding(18.dp)) {
                Text(L("Direct بدون هیچ سروری کار می‌کنه: اولین بسته‌های اتصال رو تکه‌تکه می‌کنه تا فیلتر اسم سایت رو نفهمه.", "Direct works with no server at all: it splits the first packets of a connection so the filter cannot read the site name.",
                    "Direct работает без сервера: делит первые пакеты, чтобы фильтр не прочёл имя сайта.", "直连模式无需任何服务器：拆分连接的首批数据包，使过滤器读不到域名。"), color = P.txt, fontSize = 14.sp, lineHeight = 22.sp)
                Gap(8)
                Text(L("IP تو عوض نمی‌شه و برای مخفی شدن نیست. روی همه‌ی اینترنت‌ها و همه‌ی سایت‌ها هم جواب نمی‌ده؛ سایت‌هایی که با IP بسته شدن (یا خودشون ایران رو بستن) سرور می‌خوان.",
                    "Your IP does not change: it is not for privacy. It does not work on every network or site; sites blocked by IP, or that block your country, need a server.",
                    "Ваш IP не меняется — это не анонимность. Работает не везде; блокировки по IP требуют сервера.", "IP 不会改变，不提供隐私保护。并非所有网络和网站都有效；按 IP 封锁的网站仍需服务器。"), color = P.amber, fontSize = 13.sp, lineHeight = 21.sp)
                Gap(12)
                Btn(if (Repo.selectedId == Repo.DIRECT_ID) L("Direct انتخاب شده ✓", "Direct is selected ✓", "Direct выбран ✓", "已选直连 ✓") else L("استفاده از Direct", "Use Direct", "Использовать Direct", "使用直连")) {
                    Repo.selectedId = Repo.DIRECT_ID; Repo.save(); a.reconnect()
                }
            }
        }
        Group {
            ChoiceOpt(GaugeIcon, L("شدت", "Strength", "Сила", "强度"), L("«خودکار» از سبک شروع می‌کنه و هرکدوم روی اینترنت تو جواب داد همون رو نگه می‌داره. قوی‌تر یعنی شانس بیشتر ولی کندتر.", "Auto starts light and keeps the first level that works on your network. Stronger gets through more often but is slower.",
                "«Авто» начинает с лёгкого и запоминает рабочий уровень.", "“自动”从轻度开始，记住本网络可用的级别。"),
                s.directLevel, listOf("auto" to L("خودکار", "Auto", "Авто", "自动"), "light" to L("سبک", "Light", "Лёгкий", "轻度"), "medium" to L("متوسط", "Medium", "Средний", "中度"), "strong" to L("قوی", "Strong", "Сильный", "强力"))) { v -> updSettings { it.copy(directLevel = v) } }
            Sep()
            SwitchOpt(Icons.Default.Send, L("بسته‌های کمکی", "Helper packets", "Вспомогательные пакеты", "辅助数据包"), L("قبل از ارتباط UDP چند بایت تصادفی می‌فرسته تا فیلتر گیج بشه.", "Sends a few random bytes ahead of UDP traffic to confuse the filter.", "Шлёт случайные байты перед UDP.", "在 UDP 流量前发送随机字节干扰过滤。"), s.directNoise) { v -> updSettings { it.copy(directNoise = v) } }
            Sep()
            SwitchOpt(Icons.Default.Menu, L("تکه کردن بقیه‌ی بسته‌ها", "Split other packets too", "Делить и другие пакеты", "同时拆分其他数据包"), L("علاوه بر دست‌دادن TLS، چند بسته‌ی اول هر اتصال تکه می‌شه. کندتره؛ فقط اگه لازم شد.", "Splits the first few packets of every connection, not only the TLS hello. Slower.", "Делит первые пакеты каждого соединения. Медленнее.", "拆分每个连接的前几个包，而不仅是 TLS 握手。较慢。"), s.directSplitAll) { v -> updSettings { it.copy(directSplitAll = v) } }
            Sep()
            SwitchOpt(Icons.Default.Done, L("یادگیری مسیر", "Route learning", "Запоминать уровень", "路由学习"), L("برای هر اینترنت (وای‌فای یا اپراتور) شدتی که جواب داده رو به خاطر می‌سپره.", "Remembers, per network (Wi-Fi or operator), the level that worked.", "Помнит рабочий уровень для каждой сети.", "按网络记住可用的级别。"), s.directLearn) { v -> updSettings { it.copy(directLearn = v) } }
            Sep()
            ActionOpt(Icons.Default.Delete, L("پاک کردن مسیرهای یادگرفته", "Forget learned routes", "Забыть уровни", "清除学习记录"), L("دفعه‌ی بعد دوباره از سبک تست می‌کنه.", "The next connection tests from light again.", "Следующее подключение проверит заново.", "下次连接重新检测。"), L("پاک کن", "Forget", "Забыть", "清除")) {
                Repo.forgetRoutes(); Repo.toast(L("پاک شد", "Cleared", "Очищено", "已清除"))
            }
        }
        Group(L("همراه با Direct", "Used with Direct too", "Также для Direct", "直连相关设置")) {
            TextOpt(Icons.Default.Search, L("DNS خارجی", "Foreign DNS", "Зарубежный DNS", "境外 DNS"), L("برای سایت‌های خارجی؛ به‌صورت رمزگذاری‌شده (https) بهتره.", "For foreign sites; an encrypted (https) one is best.", "Для зарубежных сайтов; лучше https.", "用于境外网站，建议 https。"), s.remoteDns, L("ویرایش", "Edit", "Изменить", "编辑")) { v -> updSettings { it.copy(remoteDns = v.ifEmpty { "https://1.1.1.1/dns-query" }) } }
            Sep()
            TextOpt(Icons.Default.Home, L("DNS داخلی", "Domestic DNS", "Местный DNS", "境内 DNS"), L("برای سایت‌های ایرانی.", "For Iranian sites.", "Для иранских сайтов.", "用于伊朗网站。"), s.directDns) { v -> updSettings { it.copy(directDns = v.ifEmpty { "8.8.8.8" }) } }
            Sep()
            SwitchOpt(GlobeIcon, "IPv6", L("اگه اینترنتت IPv6 داره، بعضی وقت‌ها فیلترش کمتره.", "If your network has IPv6, it is sometimes filtered less.", "IPv6 иногда фильтруется меньше.", "若网络支持 IPv6，有时过滤更少。"), s.ipv6) { v -> updSettings { it.copy(ipv6 = v) } }
            Sep()
            SwitchOpt(Icons.Default.Favorite, L("سازگاری مرورگر (بستن QUIC)", "Browser compatibility (block QUIC)", "Совместимость браузера (без QUIC)", "浏览器兼容（屏蔽 QUIC）"), L("مرورگر رو مجبور می‌کنه از TCP استفاده کنه که تکه‌تکه کردن روش اثر داره.", "Makes the browser use TCP, which fragmenting works on.", "Заставляет браузер использовать TCP.", "让浏览器使用分片可作用的 TCP。"), s.blockQuic) { v -> updSettings { it.copy(blockQuic = v) } }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Btn(L("برگشت تنظیمات Direct به حالت اول", "Reset Direct settings", "Сбросить настройки Direct", "重置直连设置"), filled = false) {
                updSettings { it.copy(directLevel = "auto", directNoise = true, directSplitAll = false, directLearn = true) }
                Repo.forgetRoutes()
            }
        }
    }
}
