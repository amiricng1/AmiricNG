package com.amiric.vpn

import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.util.UUID

data class Node(
    var id: String = "", var name: String = "", var proto: String = "", var host: String = "", var port: Int = 443,
    var secret: String = "", var flow: String = "", var method: String = "", var aid: Int = 0, var scy: String = "auto",
    var security: String = "", var sni: String = "", var alpn: String = "", var fp: String = "",
    var insecure: Boolean = false, var pbk: String = "", var sid: String = "",
    var net: String = "tcp", var path: String = "", var hostHeader: String = "", var service: String = "",
    var sub: String = "",          // id of the subscription group ("" = added manually)
    var raw: String = "",          // original share link
    var fav: Boolean = false,
    var x: Map<String, String> = emptyMap(),   // protocol-specific extras (xhttp mode, hysteria2 obfs, wireguard keys ...)
)

fun Node.xv(k: String): String = x[k].orEmpty()

data class Sub(
    var id: String = "", var name: String = "", var url: String = "", var enabled: Boolean = true,
    var title: String = "",              // profile-title header (nice display name)
    var used: Long = -1, var total: Long = -1, var expire: Long = 0, // bytes / bytes / epoch seconds
    var updated: Long = 0,
)

data class RouteRule(
    var id: String = "", var remark: String = "",
    var domain: String = "", var ip: String = "", var port: String = "",
    var network: String = "", var protocol: String = "",
    var outbound: String = "proxy",     // proxy | direct | block
    var enabled: Boolean = true,
)

data class Settings(
    // UI
    var language: String = "auto", var uiMode: String = "dark", var dynamicColor: Boolean = false,
    var speedInNotif: Boolean = false, var confirmDelete: Boolean = false, var twoColumn: Boolean = false,
    var showAllTab: Boolean = true, var autoPing: Boolean = false, var blockWebrtc: Boolean = true,
    // VPN
    var mode: String = "vpn",                       // vpn | proxy
    var ipv6: Boolean = false, var preferIpv6: Boolean = false,
    var localDns: Boolean = true, var fakeDns: Boolean = false,
    var vpnDns: String = "1.1.1.1", var httpProxyInVpn: Boolean = false, var bypassLan: Boolean = true,
    var vpnAddress: String = "10.10.14", var mtu: Int = 1500,
    var blockQuic: Boolean = true,      // apps use TCP, much faster than QUIC carried inside a TCP proxy
    var tunedV125: Boolean = false,
    var tunedV126: Boolean = false,     // one-time upgrade of old saved defaults
    var hevLog: String = "warn", var hevTimeouts: String = "1800,60",
    var tunedV128: Boolean = false, var askedBattery: Boolean = false,
    var tunedV129: Boolean = false,
    // Core
    var engine: String = "xray",                    // xray | singbox
    var engineMigrated: Boolean = false,
    var sniffing: Boolean = true, var routeOnly: Boolean = false,
    var allowLan: Boolean = false, var dynamicPort: Boolean = false, var port: Int = 10808,
    var proxyUser: String = "", var proxyPass: String = "", var socksUdp: Boolean = true,
    var remoteDns: String = "https://1.1.1.1/dns-query", var directDns: String = "8.8.8.8",
    var dnsHosts: String = "", var logLevel: String = "warning", var resolveOutbound: Boolean = true,
    // Mux (Xray only)
    var mux: Boolean = false, var muxTcp: Int = 8, var muxXudp: Int = 8, var muxQuic: String = "reject",
    // Fragment
    var fragment: Boolean = false, var fragPackets: String = "tlshello", var fragLength: String = "50-100",
    var fragInterval: String = "10-20", var fragMaxSplit: String = "10",
    // Observatory (balancer groups)
    var leastPingInterval: String = "3m", var leastLoadInterval: String = "5m", var leastLoadMethod: String = "HEAD",
    var leastLoadSampling: Int = 2, var leastLoadTimeout: String = "30s",
    // Advanced
    var bootConnect: Boolean = false, var delayUrl: String = "https://www.gstatic.com/generate_204",
    var delayConcurrent: Int = 10, var infoUrl: String = "https://api.ip.sb/geoip",
    // Routing
    var routePreset: String = "global",             // global | bypass_ir | blacklist
    var domainStrategy: String = "AsIs",
    var autoReconnect: Boolean = true,
    // 1.3.0
    var accent: String = "blue",
    var themedIcon: Boolean = true,
    var tfo: Boolean = true, var bigBuffer: Boolean = true, var warmOnScreen: Boolean = true,
    var smartDnsCache: Boolean = true, var resolveMode: String = "UseIPv4",   // UseIPv4 | UseIPv6 | AsIs
    var kaFirst: Int = 180, var kaEvery: Int = 45,
    var killSwitch: Boolean = false, var adBlock: Boolean = false, var blockIpv6Leak: Boolean = true,
    var directDomains: String = "", var connectOnStart: Boolean = false,
    // Direct mode: get past filtering with no server
    var directLevel: String = "auto",                // auto | light | medium | strong
    var directNoise: Boolean = true, var directSplitAll: Boolean = false, var directLearn: Boolean = true,
    var tunedV130: Boolean = false,
    // Per-app
    var perAppMode: String = "off",                 // off | allow | bypass
    var perAppList: String = "",
)

object Parser {
    private fun dec(s: String): String {
        var t = s.replace(Regex("\\s"), "").replace('-', '+').replace('_', '/')
        while (t.length % 4 != 0) t += "="
        return String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8)
    }

    fun parseSub(text0: String): List<Node> {
        var text = text0.trim()
        if (!text.contains("://")) text = runCatching { dec(text) }.getOrDefault(text)
        return text.lines().mapNotNull { parse(it.trim()) }
    }

    fun parse(link: String): Node? = runCatching {
        val l = link.trim()
        when {
            l.startsWith("vless://") -> url(l, "vless")
            l.startsWith("trojan://") -> url(l, "trojan")
            l.startsWith("vmess://") -> vmess(l)
            l.startsWith("ss://") -> ss(l)
            l.startsWith("hysteria2://") || l.startsWith("hy2://") -> hy2(l)
            l.startsWith("tuic://") -> tuic(l)
            l.startsWith("wireguard://") || l.startsWith("wg://") -> wg(l)
            l.startsWith("socks://") || l.startsWith("socks5://") || l.startsWith("socks4://") -> socks(l)
            else -> null
        }?.also { it.raw = l }
    }.getOrNull()

    /** Normalised transport name used by both engines' config builders. */
    private fun normNet(t: String) = when (t.lowercase()) {
        "", "tcp", "raw" -> "tcp"
        "splithttp", "xhttp" -> "xhttp"
        "h2", "http" -> "http"
        "mkcp", "kcp" -> "kcp"
        else -> t.lowercase()
    }

    private fun id() = UUID.randomUUID().toString()

    private fun url(link: String, proto: String): Node {
        val u = Uri.parse(link)
        val host = (u.host ?: error("no host")).trim('[', ']')
        fun q(k: String) = u.getQueryParameter(k) ?: ""
        val x = mutableMapOf<String, String>()
        fun put(k: String, v: String) { if (v.isNotEmpty()) x[k] = v }
        put("xmode", q("mode")); put("xextra", q("extra")); put("spx", q("spx")); put("seed", q("seed"))
        put("hdr", q("headerType").takeIf { it != "none" } ?: ""); put("authority", q("authority"))
        put("enc", q("encryption").takeIf { it != "none" } ?: "")
        // TLS extras: pinned certificate SHA-256 (pcs), verify-by-name (vcn), Encrypted Client Hello (ech)
        put("pcs", q("pcs").ifEmpty { q("pinSHA256") }.ifEmpty { q("pinnedPeerCertSha256") })
        put("vcn", q("vcn").ifEmpty { q("verifyPeerCertByName") })
        put("ech", q("ech").ifEmpty { q("echConfigList") })
        return Node(
            id = id(), name = (u.fragment ?: "").ifEmpty { host }, proto = proto, host = host,
            port = if (u.port > 0) u.port else 443,
            secret = u.userInfo ?: "", flow = q("flow"),
            security = q("security").ifEmpty { if (proto == "trojan") "tls" else "" },
            sni = q("sni"), alpn = q("alpn"), fp = q("fp"),
            insecure = q("allowInsecure") == "1" || q("insecure") == "1",
            pbk = q("pbk"), sid = q("sid"),
            net = normNet(q("type")), path = q("path"), hostHeader = q("host"), service = q("serviceName"),
            x = x,
        )
    }

    private fun vmess(link: String): Node {
        val j = JSONObject(dec(link.removePrefix("vmess://")))
        val host = j.optString("add")
        val x = mutableMapOf<String, String>()
        j.optString("type").takeIf { it.isNotEmpty() && it != "none" }?.let { x["hdr"] = it }
        j.optString("seed").takeIf { it.isNotEmpty() }?.let { x["seed"] = it }
        for (k in listOf("pcs", "vcn", "ech")) j.optString(k).takeIf { it.isNotEmpty() }?.let { x[k] = it }
        return Node(
            id = id(), name = j.optString("ps").ifEmpty { host }, proto = "vmess",
            host = host, port = j.optString("port").toInt(), secret = j.optString("id"),
            aid = j.optString("aid").toIntOrNull() ?: 0, scy = j.optString("scy").ifEmpty { "auto" },
            security = if (j.optString("tls") == "tls") "tls" else "", sni = j.optString("sni"),
            alpn = j.optString("alpn"), fp = j.optString("fp"),
            net = normNet(j.optString("net")), path = j.optString("path"),
            hostHeader = j.optString("host"), service = j.optString("path"), x = x,
        )
    }

    private fun ss(link: String): Node {
        var rest = link.removePrefix("ss://")
        var name = ""
        val h = rest.indexOf('#')
        if (h >= 0) { name = Uri.decode(rest.substring(h + 1)); rest = rest.substring(0, h) }
        rest = rest.substringBefore('?').trimEnd('/')
        val cred: String
        val hp: String
        if (rest.contains('@')) {
            val i = rest.lastIndexOf('@')
            val c = rest.substring(0, i)
            hp = rest.substring(i + 1)
            cred = if (c.contains(':')) Uri.decode(c) else dec(c)
        } else {
            val d = dec(rest)
            val i = d.lastIndexOf('@')
            cred = d.substring(0, i); hp = d.substring(i + 1)
        }
        val pi = hp.lastIndexOf(':')
        val host = hp.substring(0, pi).trim('[', ']')
        return Node(
            id = id(), name = name.ifEmpty { host }, proto = "ss",
            host = host, port = hp.substring(pi + 1).toInt(),
            method = cred.substringBefore(':'), secret = cred.substringAfter(':'),
        )
    }

    private fun hy2(link: String): Node {
        val u = Uri.parse(link)
        val host = (u.host ?: error("no host")).trim('[', ']')
        fun q(k: String) = u.getQueryParameter(k) ?: ""
        val x = mutableMapOf<String, String>()
        if (q("obfs").isNotEmpty()) { x["obfs"] = q("obfs"); x["obfsPw"] = q("obfs-password") }
        return Node(
            id = id(), name = (u.fragment ?: "").ifEmpty { host }, proto = "hysteria2", host = host,
            port = if (u.port > 0) u.port else 443, secret = Uri.decode(u.userInfo ?: ""),
            security = "tls", sni = q("sni"), alpn = q("alpn"), insecure = q("insecure") == "1" || q("allowInsecure") == "1", x = x,
        )
    }

    private fun tuic(link: String): Node {
        val u = Uri.parse(link)
        val host = (u.host ?: error("no host")).trim('[', ']')
        fun q(k: String) = u.getQueryParameter(k) ?: ""
        val ui = u.userInfo ?: ""
        val x = mutableMapOf("pw" to ui.substringAfter(':', ""))
        q("congestion_control").takeIf { it.isNotEmpty() }?.let { x["cc"] = it }
        q("udp_relay_mode").takeIf { it.isNotEmpty() }?.let { x["udp"] = it }
        return Node(
            id = id(), name = (u.fragment ?: "").ifEmpty { host }, proto = "tuic", host = host,
            port = if (u.port > 0) u.port else 443, secret = ui.substringBefore(':'),
            security = "tls", sni = q("sni"), alpn = q("alpn"),
            insecure = q("allow_insecure") == "1" || q("insecure") == "1" || q("allowInsecure") == "1", x = x,
        )
    }

    private fun wg(link: String): Node {
        val u = Uri.parse(link)
        val host = (u.host ?: error("no host")).trim('[', ']')
        fun q(k: String) = u.getQueryParameter(k) ?: ""
        val x = mutableMapOf<String, String>()
        fun put(k: String, v: String) { if (v.isNotEmpty()) x[k] = v }
        put("pub", q("publickey").ifEmpty { q("publicKey") }); put("addr", q("address")); put("mtu", q("mtu"))
        put("reserved", q("reserved")); put("psk", q("presharedkey"))
        return Node(
            id = id(), name = (u.fragment ?: "").ifEmpty { host }, proto = "wireguard", host = host,
            port = if (u.port > 0) u.port else 51820, secret = Uri.decode(u.userInfo ?: ""), x = x,
        )
    }

    private fun socks(link: String): Node {
        val u = Uri.parse(link)
        val host = (u.host ?: error("no host")).trim('[', ']')
        var ui = u.userInfo ?: ""
        if (ui.isNotEmpty() && !ui.contains(':')) ui = runCatching { dec(ui) }.getOrDefault(ui)
        val x = if (ui.contains(':')) mapOf("user" to ui.substringBefore(':')) else emptyMap()
        return Node(
            id = id(), name = (u.fragment ?: "").ifEmpty { host }, proto = "socks", host = host,
            port = if (u.port > 0) u.port else 1080, secret = ui.substringAfter(':', ""), x = x,
        )
    }
}

/** Share link of a node (original link when we have it, otherwise rebuilt from the fields). */
fun Node.toLink(): String {
    if (raw.isNotEmpty()) return raw
    val nm = Uri.encode(name)
    return when (proto) {
        "vless", "trojan" -> {
            val q = mutableListOf<String>()
            fun add(k: String, v: String) { if (v.isNotEmpty()) q += "$k=${Uri.encode(v)}" }
            add("type", net); add("security", security); add("sni", sni); add("alpn", alpn); add("fp", fp)
            add("flow", flow); add("path", path); add("host", hostHeader); add("serviceName", service)
            add("pbk", pbk); add("sid", sid)
            if (insecure) q += "allowInsecure=1"
            "$proto://${Uri.encode(secret)}@$host:$port?${q.joinToString("&")}#$nm"
        }
        "vmess" -> {
            val j = JSONObject()
                .put("v", "2").put("ps", name).put("add", host).put("port", port.toString()).put("id", secret)
                .put("aid", aid.toString()).put("scy", scy).put("net", net).put("type", "none")
                .put("host", hostHeader).put("path", path).put("tls", security).put("sni", sni)
                .put("alpn", alpn).put("fp", fp)
            "vmess://" + Base64.encodeToString(j.toString().toByteArray(), Base64.NO_WRAP)
        }
        else -> "ss://" + Base64.encodeToString("$method:$secret".toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING) +
            "@$host:$port#$nm"
    }
}
