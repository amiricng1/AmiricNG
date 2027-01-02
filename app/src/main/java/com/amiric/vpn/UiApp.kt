package com.amiric.vpn

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Room the floating bar takes at the bottom of the four main screens. */
val BOTTOM_SPACE = 92.dp

class Nav(val open: (String) -> Unit, val tab: (Int) -> Unit, val back: () -> Unit, val scope: CoroutineScope)

/** Server tests: one at a time (a new one cancels the old one), with their progress in percent. */
object Tests {
    var ids by mutableStateOf<kotlin.collections.List<String>>(emptyList())

    fun percent(): Int {
        val n = ids.size
        if (n == 0) return 0
        return ids.count { Repo.delays.containsKey(it) || Repo.pings.containsKey(it) } * 100 / n
    }

    fun run(scope: CoroutineScope, list: kotlin.collections.List<Node>, done: String = "", block: suspend (kotlin.collections.List<Node>) -> Unit) {
        if (list.isEmpty()) { Repo.toast(L("سروری برای تست نیست.", "No servers to test.", "Нет серверов для проверки.", "没有可测试的服务器。")); return }
        Repo.testJob?.cancel()
        ids = list.map { it.id }
        Repo.testJob = scope.launch {
            try { block(list); if (done.isNotEmpty()) Repo.toast(done) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { Repo.toast(e.message ?: "error") }
        }
    }

    /** Finds the fastest server of [list] and connects to it (or switches to it when already connected). */
    fun best(scope: CoroutineScope, a: Actions, list: kotlin.collections.List<Node>) {
        run(scope, list) { l ->
            Repo.toast(L("در حال پیدا کردن بهترین سرور...", "Finding the best server...", "Ищу лучший сервер...", "正在寻找最快的服务器..."))
            val found = Repo.findBest(l) ?: error(L("هیچ سروری جواب نداد.", "No server responded.", "Ни один сервер не ответил.", "没有服务器响应。"))
            Repo.selectedId = found.node.id
            Repo.save()
            if (Repo.state == VState.OFF) a.toggle() else a.reconnect()
            val name = stripFlags(found.node.name).ifEmpty { found.node.host }
            val kind = if (found.tcpOnly) "TCP " else ""
            Repo.toast(L("بهترین سرور: ", "Best server: ", "Лучший сервер: ", "最快服务器：") + "$name ($kind${found.ms} ms)")
        }
    }
}

/** Runs a short job (import, subscription update, ...) and shows what it answered. */
fun CoroutineScope.say(block: suspend () -> String) {
    launch {
        try { Repo.toast(block()) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Repo.toast(e.message ?: "error") }
    }
}

fun added(n: Int) = L("$n سرور اضافه شد", "$n servers added", "Добавлено серверов: $n", "已添加 $n 个服务器")
fun updated(n: Int) = L("$n سرور بروز شد", "$n servers updated", "Обновлено серверов: $n", "已更新 $n 个服务器")
fun copied() = L("کپی شد", "Copied", "Скопировано", "已复制")

// pages that change how the connection is built: leaving them reconnects, once
private val SETTING_PAGES = setOf("xray", "direct", "routing", "perapp", "assets")

@Composable
fun AmiricApp(a: Actions) {
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    var page by rememberSaveable { mutableStateOf("") }
    val nav = remember { Nav(open = { page = it }, tab = { page = ""; tab = it }, back = { page = "" }, scope = scope) }

    val inSettings = if (page.isNotEmpty()) page in SETTING_PAGES else tab == 3
    LaunchedEffect(inSettings) {
        if (inSettings) Repo.dirty = false
        else if (Repo.dirty) { Repo.dirty = false; a.reconnect() }
    }
    BackHandler(enabled = page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) page = "" else tab = 0 }

    val s = Repo.state
    LaunchedEffect(s) {
        if (s == VState.ON) { Repo.refreshExit(); Repo.refreshLiveDelay() } else { Repo.clearExit(); Repo.liveDelay = -1 }
    }
    // update check: on start, and again once connected in case GitHub was unreachable before
    LaunchedEffect(s) { if (s != VState.CONNECTING) Repo.autoCheckUpdate() }
    LaunchedEffect(Unit) {
        if (Repo.settings.autoPing && !Repo.autoPingDone && Repo.servers.isNotEmpty()) {
            Repo.autoPingDone = true
            Tests.run(scope, Repo.servers.toList()) { Repo.realDelayAll(it) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        AnimatedContent(
            targetState = page.ifEmpty { "tab$tab" },
            transitionSpec = {
                val deeper = !targetState.startsWith("tab")
                (fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.97f) +
                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { if (deeper) -it / 12 else 0 }) togetherWith fadeOut(tween(110))
            },
            modifier = Modifier.fillMaxSize(),
            label = "screen",
        ) { shown ->
            when (shown) {
                "tab0" -> HomeScreen(a, nav)
                "tab1" -> ConfigsScreen(a, nav)
                "tab2" -> ToolsScreen(a, nav)
                "tab3" -> SettingsScreen(a, nav)
                else -> Page(shown, a, nav)
            }
        }
        if (page.isEmpty()) LiquidTabs(
            listOf(
                Icons.Default.Home to L("خانه", "Home", "Главная", "首页"),
                Icons.Default.List to L("کانفیگ‌ها", "Configs", "Серверы", "节点"),
                Icons.Default.Build to L("ابزارها", "Tools", "Утилиты", "工具"),
                Icons.Default.SettingsIcon to L("تنظیمات", "Settings", "Настройки", "设置"),
            ),
            tab,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
        ) { tab = it }
    }

    Repo.updateInfo?.let { u -> UpdateDialog(u.version, { Repo.startUpdate() }, { Repo.cancelUpdate() }) }
}

@Composable
private fun Page(id: String, a: Actions, nav: Nav) {
    val title = when (id) {
        "subs" -> L("اشتراک‌ها", "Subscriptions", "Подписки", "订阅")
        "perapp" -> L("برنامه‌ها", "Per-app", "Приложения", "分应用代理")
        "routing" -> L("مسیریابی", "Routing", "Маршрутизация", "路由")
        "assets" -> L("فایل‌های Geo", "Geo files", "Гео-файлы", "Geo 文件")
        "logs" -> L("گزارش‌ها", "Logs", "Журнал", "日志")
        "usage" -> L("مصرف", "Data usage", "Трафик", "流量统计")
        "speed" -> L("تست سرعت", "Speed test", "Тест скорости", "速度测试")
        "sni" -> L("اسکنر SNI", "SNI scanner", "Сканер SNI", "SNI 扫描")
        "builder" -> L("ساخت کانفیگ", "Config builder", "Конструктор", "配置生成")
        "health" -> L("عیب‌یابی", "Health check", "Диагностика", "故障检测")
        "xray" -> L("سرعت و پایداری", "Speed & stability", "Скорость и стабильность", "速度与稳定")
        "direct" -> "Direct"
        else -> L("درباره", "About", "О приложении", "关于")
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack = nav.back)
        Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            when (id) {
                "subs" -> SubsScreen(nav)
                "perapp" -> PerAppScreen()
                "routing" -> RoutingScreen()
                "assets" -> AssetsScreen()
                "logs" -> LogsScreen()
                "usage" -> UsageScreen()
                "speed" -> SpeedScreen()
                "sni" -> SniScreen()
                "builder" -> BuilderScreen(nav)
                "health" -> HealthScreen()
                "xray" -> XrayScreen(a, nav)
                "direct" -> DirectScreen(a)
                else -> AboutScreen(a)
            }
        }
    }
}
