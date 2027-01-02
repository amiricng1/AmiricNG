package com.amiric.vpn

import android.net.Uri
import com.google.gson.GsonBuilder
import com.google.gson.ToNumberPolicy

private fun obj(vararg p: Pair<String, Any?>): Map<String, Any?> = p.filter { it.second != null }.toMap()
private fun s(x: String): String? = x.ifEmpty { null }
private fun csv(x: String): List<String>? =
    x.split(',').map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null }
private val gson = GsonBuilder().setPrettyPrinting().create()
private val parseGson = GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create()
private fun jsonMap(s: String): Map<*, *>? =
    if (s.isBlank()) null else runCatching { parseGson.fromJson(s, Map::class.java) }.getOrNull()
/** First three numbers of the VPN interface address: the phone is .1, the tunnel (and its DNS) is .2 */
fun tunPrefix(st: Settings) = st.vpnAddress.trim().removeSuffix(".x").removeSuffix(".").ifEmpty { "10.10.14" }
// Every socket that goes out over the radio:
// - keepalive every 3 minutes (Xray's 45 s keeps the phone's radio awake)
// - BBR, which keeps upload fast on lines that lose packets. Where the phone's kernel does not offer it to apps,
//   Xray notes that at info level and the connection carries on with the system default.
private fun radioSockopt(st: Settings): Map<String, Any?> = obj(
    "tcpKeepAliveIdle" to st.kaFirst.coerceIn(5, 600), "tcpKeepAliveInterval" to st.kaEvery.coerceIn(5, 600),
    "tcpcongestion" to "bbr", "tcpFastOpen" to if (st.tfo) true else null,
)
const val ADBLOCK_DNS = "https://dns.adguard-dns.com/dns-query"
private const val DEFAULT_DNS = "https://1.1.1.1/dns-query"
/** Fragment pieces of the TLS hello for the Direct mode: packets, length, interval. */
private fun directFragment(st: Settings): Map<String, Any?> {
    val (p, len, gap) = when (st.directLevel) {
        "light" -> Triple("tlshello", "100-200", "5-10")
        "strong" -> Triple("1-3", "3-9", "1-3")
        else -> Triple("tlshello", "30-60", "10-15")
    }
    return obj("packets" to if (st.directSplitAll) "1-3" else p, "length" to len, "interval" to gap)
}
private fun isIp(h: String) = h.contains(':') || Regex("^[\\d.]+$").matches(h)
private fun items(t: String) = t.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }

class DnsSpec(val type: String, val server: String, val port: Int?, val path: String?)

fun parseDns(raw: String): DnsSpec {
    val v = raw.trim()
    fun hostOf(): String = Uri.parse(v).host ?: v.substringAfter("://").substringBefore('/')
    fun portOf(): Int? = Uri.parse(v).port.takeIf { it > 0 }
    return when {
        v.startsWith("https://") -> DnsSpec("https", hostOf(), portOf(), Uri.parse(v).path.orEmpty().ifEmpty { "/dns-query" })
        v.startsWith("h3://") -> DnsSpec("h3", hostOf(), portOf(), Uri.parse(v).path.orEmpty().ifEmpty { "/dns-query" })
        v.startsWith("tls://") -> DnsSpec("tls", hostOf(), portOf(), null)
        v.startsWith("quic://") -> DnsSpec("quic", hostOf(), portOf(), null)
        v.startsWith("tcp://") -> DnsSpec("tcp", hostOf(), portOf(), null)
        v.startsWith("udp://") -> DnsSpec("udp", hostOf(), portOf(), null)
        else -> DnsSpec("udp", v, null, null)
    }
}

private fun hostsMap(t: String): Map<String, String> =
    t.split(',', '\n').mapNotNull {
        val i = it.indexOf(':')
        if (i <= 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim()
    }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }.toMap()

private fun portParts(t: String): Pair<List<Int>, List<String>> {
    val ports = mutableListOf<Int>(); val ranges = mutableListOf<String>()
    for (p in items(t)) {
        if (p.contains('-')) ranges += p.replace('-', ':') else p.toIntOrNull()?.let { ports += it }
    }
    return ports to ranges
}

/** sing-box (1.12+ DNS format, works on 1.12 – 1.14). SOCKS/HTTP "mixed" inbound, fed by tun2socks. */
object SingBoxConfig {
    private fun tls(n: Node, st: Settings): Map<String, Any?>? {
        if (n.security != "tls" && n.security != "reality") return null
        val fp = n.fp.ifEmpty { if (n.security == "reality") "chrome" else "" }
        return obj(
            "enabled" to true,
            "server_name" to n.sni.ifEmpty { n.hostHeader.ifEmpty { n.host } },
            "insecure" to n.insecure,
            "alpn" to csv(n.alpn),
            "utls" to if (fp.isNotEmpty()) obj("enabled" to true, "fingerprint" to fp) else null,
            "reality" to if (n.security == "reality") obj("enabled" to true, "public_key" to n.pbk, "short_id" to n.sid) else null,
            "fragment" to if (st.fragment) true else null,
        )
    }

    private fun transport(n: Node): Map<String, Any?>? {
        val h = n.hostHeader.ifEmpty { n.host }
        return when (n.net) {
            "ws" -> obj("type" to "ws", "path" to n.path.ifEmpty { "/" }, "headers" to obj("Host" to h))
            "grpc" -> obj("type" to "grpc", "service_name" to n.service)
            "http", "h2" -> obj("type" to "http", "host" to listOf(h), "path" to n.path.ifEmpty { "/" })
            "httpupgrade" -> obj("type" to "httpupgrade", "host" to h, "path" to n.path.ifEmpty { "/" })
            else -> null
        }
    }

    /** 3 minutes keeps quiet connections (notifications) through mobile NAT without waking the radio all the time. */
    private fun keepAlive(n: Node, st: Settings, o: Map<String, Any?>): Map<String, Any?> =
        if (n.proto in Engines.udpProtos) o
        else o + obj("tcp_keep_alive" to "${st.kaFirst.coerceIn(5, 600)}s", "tcp_keep_alive_interval" to "${st.kaEvery.coerceIn(5, 600)}s",
            "tcp_fast_open" to if (st.tfo) true else null)

    private fun outbound(n: Node, ip: String, st: Settings): Map<String, Any?> = when (n.proto) {
        "vless" -> obj("type" to "vless", "tag" to "proxy", "server" to ip, "server_port" to n.port, "uuid" to n.secret,
            "flow" to s(n.flow), "packet_encoding" to "xudp", "tls" to tls(n, st), "transport" to transport(n))
        "vmess" -> obj("type" to "vmess", "tag" to "proxy", "server" to ip, "server_port" to n.port, "uuid" to n.secret,
            "security" to n.scy, "alter_id" to n.aid, "tls" to tls(n, st), "transport" to transport(n))
        "trojan" -> obj("type" to "trojan", "tag" to "proxy", "server" to ip, "server_port" to n.port, "password" to n.secret,
            "tls" to tls(n, st), "transport" to transport(n))
        "socks" -> obj("type" to "socks", "tag" to "proxy", "server" to ip, "server_port" to n.port, "version" to "5",
            "username" to s(n.xv("user")), "password" to s(n.secret))
        "http" -> obj("type" to "http", "tag" to "proxy", "server" to ip, "server_port" to n.port,
            "username" to s(n.xv("user")), "password" to s(n.secret), "tls" to tls(n, st))
        "hysteria2" -> obj("type" to "hysteria2", "tag" to "proxy", "server" to ip, "server_port" to n.port, "password" to n.secret,
            "obfs" to if (n.xv("obfs").isNotEmpty()) obj("type" to n.xv("obfs"), "password" to n.xv("obfsPw")) else null,
            "tls" to obj("enabled" to true, "server_name" to n.sni.ifEmpty { n.host }, "insecure" to n.insecure, "alpn" to (csv(n.alpn) ?: listOf("h3"))))
        "tuic" -> obj("type" to "tuic", "tag" to "proxy", "server" to ip, "server_port" to n.port, "uuid" to n.secret, "password" to n.xv("pw"),
            "congestion_control" to n.xv("cc").ifEmpty { "bbr" }, "udp_relay_mode" to s(n.xv("udp")),
            "tls" to obj("enabled" to true, "server_name" to n.sni.ifEmpty { n.host }, "insecure" to n.insecure, "alpn" to (csv(n.alpn) ?: listOf("h3"))))
        else -> obj("type" to "shadowsocks", "tag" to "proxy", "server" to ip, "server_port" to n.port,
            "method" to n.method, "password" to n.secret)
    }

    /** WireGuard is an "endpoint" (not an outbound) in sing-box 1.11+. It is addressable by its tag like an outbound. */
    private fun wgEndpoint(n: Node, ip: String): Map<String, Any?> = obj(
        "type" to "wireguard", "tag" to "proxy",
        "address" to (csv(n.xv("addr")) ?: listOf("10.0.0.2/32")),
        "private_key" to n.secret, "mtu" to n.xv("mtu").toIntOrNull(),
        "peers" to listOf(obj(
            "address" to ip, "port" to n.port, "public_key" to n.xv("pub"), "pre_shared_key" to s(n.xv("psk")),
            "allowed_ips" to listOf("0.0.0.0/0", "::/0"),
            "reserved" to csv(n.xv("reserved"))?.mapNotNull { it.toIntOrNull() },
        )),
    )

    private fun dnsServer(tag: String, spec: DnsSpec, detour: String?): Map<String, Any?> {
        val web = spec.type == "https" || spec.type == "h3"
        return obj(
            "type" to spec.type, "tag" to tag, "server" to spec.server, "server_port" to spec.port,
            "path" to if (web) spec.path else null,
            "detour" to detour,
            "domain_resolver" to if (!isIp(spec.server)) "bootstrap" else null,
        )
    }

    /** Domain / IP / port / network / protocol matchers of a custom rule (null when the rule matches nothing). */
    private fun match(r: RouteRule, domainsOnly: Boolean): Map<String, Any?>? {
        val full = mutableListOf<String>(); val suffix = mutableListOf<String>()
        val kw = mutableListOf<String>(); val rx = mutableListOf<String>(); val cidr = mutableListOf<String>()
        for (d in items(r.domain)) when {
            d.startsWith("full:") -> full += d.removePrefix("full:")
            d.startsWith("keyword:") -> kw += d.removePrefix("keyword:")
            d.startsWith("regexp:") -> rx += d.removePrefix("regexp:")
            d.startsWith("geosite:") || d.startsWith("ext:") -> Unit      // geo lists: Xray only
            else -> suffix += d.removePrefix("domain:").removePrefix("*.").removePrefix(".")
        }
        if (!domainsOnly) for (i in items(r.ip)) {
            if (i.startsWith("geoip:") || i.startsWith("ext:")) continue
            cidr += if ('/' in i) i else if (':' in i) "$i/128" else "$i/32"
        }
        val (ports, ranges) = if (domainsOnly) emptyList<Int>() to emptyList<String>() else portParts(r.port)
        val m = obj(
            "domain" to full.ifEmpty { null }, "domain_suffix" to suffix.ifEmpty { null },
            "domain_keyword" to kw.ifEmpty { null }, "domain_regex" to rx.ifEmpty { null },
            "ip_cidr" to cidr.ifEmpty { null },
            "port" to ports.ifEmpty { null }, "port_range" to ranges.ifEmpty { null },
            "network" to if (domainsOnly) null else s(r.network),
            "protocol" to if (domainsOnly) null else csv(r.protocol),
        )
        return if (m.isEmpty()) null else m
    }

    fun build(n: Node, ip: String, st: Settings, rules: List<RouteRule>, port: Int): String {
        val active = rules.filter { it.enabled }
        val hosts = hostsMap(st.dnsHosts)
        val blacklist = st.routePreset == "blacklist"
        val fake = st.fakeDns && st.localDns

        // sing-box asks one remote resolver only, and servers behind Cloudflare workers cannot reach 1.1.1.1
        val remote = if (st.remoteDns != DEFAULT_DNS) st.remoteDns else if (st.adBlock) ADBLOCK_DNS else "https://8.8.8.8/dns-query"
        val servers = mutableListOf<Any>(
            dnsServer("remote", parseDns(remote), "proxy"),
            dnsServer("direct", parseDns(st.directDns), null),
            obj("type" to "udp", "tag" to "bootstrap", "server" to "8.8.8.8"),
        )
        if (hosts.isNotEmpty()) servers += obj("type" to "hosts", "tag" to "hosts", "predefined" to hosts)
        if (fake) servers += obj("type" to "fakeip", "tag" to "fakeip", "inet4_range" to "198.18.0.0/15", "inet6_range" to "fc00::/18")

        val dnsRules = mutableListOf<Any>()
        if (hosts.isNotEmpty()) dnsRules += obj("domain" to hosts.keys.toList(), "server" to "hosts")
        for (r in active) {
            val m = match(r, true) ?: continue
            dnsRules += when (r.outbound) {
                "block" -> m + ("action" to "reject")
                "direct" -> m + ("server" to "direct")
                else -> m + ("server" to "remote")
            }
        }
        if (st.routePreset == "bypass_ir") dnsRules += obj("domain_suffix" to listOf("ir"), "server" to "direct")
        val ownDns = items(st.directDomains).map { it.removePrefix("domain:").removePrefix("*.").removePrefix(".") }
        if (ownDns.isNotEmpty()) dnsRules += obj("domain_suffix" to ownDns, "server" to "direct")
        if (fake) dnsRules += obj("query_type" to listOf("A", "AAAA"), "server" to "fakeip")

        val strategy = if (!st.ipv6) "ipv4_only" else if (st.preferIpv6) "prefer_ipv6" else "prefer_ipv4"

        val route = mutableListOf<Any>()
        if (st.sniffing) route += obj("action" to "sniff")
        if (st.localDns) {
            route += obj("protocol" to "dns", "action" to "hijack-dns")
            route += obj("port" to listOf(53), "action" to "hijack-dns")
        }
        // the tunnel's own DNS address serves plain DNS only: refuse the rest at once (Android probes it for DNS-over-TLS)
        route += obj("ip_cidr" to listOf("${tunPrefix(st)}.0/30"), "action" to "reject")
        if (st.blockWebrtc) {   // STUN is how WebRTC learns your real public IP
            if (st.sniffing) route += obj("protocol" to "stun", "action" to "reject")
            route += obj("network" to "udp", "port" to listOf(3478, 5349), "action" to "reject")
            route += obj("network" to "udp", "port_range" to listOf("19302:19309"), "action" to "reject")
        }
        if (st.bypassLan) route += obj("ip_is_private" to true, "outbound" to "direct")
        val own = items(st.directDomains).map { it.removePrefix("domain:").removePrefix("*.").removePrefix(".") }
        if (own.isNotEmpty()) route += obj("domain_suffix" to own, "outbound" to "direct")
        for (r in active) {
            val m = match(r, false) ?: continue
            route += if (r.outbound == "block") m + ("action" to "reject") else m + ("outbound" to r.outbound)
        }
        if (st.routePreset == "bypass_ir") route += obj("domain_suffix" to listOf("ir"), "outbound" to "direct")
        // hysteria2 / tuic / wireguard are UDP tunnels and carry QUIC well; TCP based protocols don't
        if (st.blockQuic && !blacklist && n.proto !in Engines.udpProtos) route += obj("network" to "udp", "port" to listOf(443), "action" to "reject")

        val level = when (st.logLevel) { "warning" -> "warn"; "none" -> "panic"; else -> st.logLevel }
        val users = if (st.proxyUser.isNotEmpty()) listOf(obj("username" to st.proxyUser, "password" to st.proxyPass)) else null

        val cfg = obj(
            "log" to obj("level" to level, "timestamp" to true),
            "dns" to obj("servers" to servers, "rules" to dnsRules, "final" to if (blacklist) "direct" else "remote", "strategy" to strategy),
            "inbounds" to listOf(obj(
                "type" to "mixed", "tag" to "mixed-in", "listen" to if (st.allowLan) "0.0.0.0" else "127.0.0.1",
                "listen_port" to port, "users" to users,
            )),
            "outbounds" to if (n.proto == "wireguard") listOf(obj("type" to "direct", "tag" to "direct"))
                else listOf(keepAlive(n, st, outbound(n, ip, st)), obj("type" to "direct", "tag" to "direct")),
            "endpoints" to if (n.proto == "wireguard") listOf(wgEndpoint(n, ip)) else null,
            "route" to obj("rules" to route, "final" to if (blacklist) "direct" else "proxy", "default_domain_resolver" to "bootstrap"),
        )
        return gson.toJson(cfg)
    }
}

/** Xray-core config: SOCKS inbound (UDP on) with DNS interception, traffic is fed by tun2socks. */
object XrayConfig {
    private fun stream(n: Node, st: Settings): Map<String, Any?> {
        val h = n.hostHeader.ifEmpty { n.host }
        val sec = if (n.security == "tls" || n.security == "reality") n.security else "none"
        val fp = n.fp.ifEmpty { if (n.security == "reality") "chrome" else "" }
        val net = if (n.net == "h2") "http" else n.net
        val frag = st.fragment && sec != "none"
        val tcpHttp = net == "tcp" && n.xv("hdr") == "http"
        return obj(
            "network" to net,
            "security" to sec,
            "tlsSettings" to if (sec == "tls") {
                // a pinned certificate replaces chain validation; current Xray refuses to start if allowInsecure is present
                val pin = n.xv("pcs").split(',').map { it.replace(":", "").replace(" ", "").lowercase() }.filter { it.isNotEmpty() }.joinToString(",")
                obj("serverName" to n.sni.ifEmpty { h },
                    "alpn" to csv(n.alpn), "fingerprint" to s(fp),
                    "pinnedPeerCertSha256" to s(pin), "verifyPeerCertByName" to s(n.xv("vcn")), "echConfigList" to s(n.xv("ech")))
            } else null,
            "realitySettings" to if (sec == "reality") obj("serverName" to n.sni.ifEmpty { h }, "fingerprint" to fp,
                "publicKey" to n.pbk, "shortId" to n.sid, "spiderX" to s(n.xv("spx"))) else null,
            "tcpSettings" to if (tcpHttp) obj("header" to obj("type" to "http", "request" to obj(
                "version" to "1.1", "method" to "GET", "path" to listOf(n.path.ifEmpty { "/" }),
                "headers" to obj("Host" to (csv(n.hostHeader) ?: listOf(n.host)), "Connection" to listOf("keep-alive"))))) else null,
            "wsSettings" to if (net == "ws") obj("path" to n.path.ifEmpty { "/" }, "headers" to obj("Host" to h)) else null,
            "grpcSettings" to if (net == "grpc") obj("serviceName" to n.service, "multiMode" to (n.xv("xmode") == "multi"),
                "authority" to s(n.xv("authority"))) else null,
            "httpupgradeSettings" to if (net == "httpupgrade") obj("path" to n.path.ifEmpty { "/" }, "host" to h) else null,
            "httpSettings" to if (net == "http") obj("host" to listOf(h), "path" to n.path.ifEmpty { "/" }) else null,
            "xhttpSettings" to if (net == "xhttp") obj("host" to s(n.hostHeader), "path" to n.path.ifEmpty { "/" },
                "mode" to n.xv("xmode").ifEmpty { "auto" }, "extra" to jsonMap(n.xv("xextra"))) else null,
            "kcpSettings" to if (net == "kcp") obj("mtu" to 1350, "tti" to 50, "uplinkCapacity" to 12, "downlinkCapacity" to 100,
                "congestion" to false, "readBufferSize" to 2, "writeBufferSize" to 2, "seed" to s(n.xv("seed")),
                "header" to obj("type" to n.xv("hdr").ifEmpty { "none" })) else null,
            "sockopt" to (obj("tcpNoDelay" to true, "dialerProxy" to if (frag) "fragment" else null) + radioSockopt(st)),
        )
    }

    private fun outbound(n: Node, ip: String, st: Settings): Map<String, Any?> {
        // flat "settings" format: current Xray no longer reads the old vnext / servers lists
        val server = obj("address" to ip, "port" to n.port)
        val settings: Map<String, Any?> = server + when (n.proto) {
            "vless" -> obj("id" to n.secret, "encryption" to n.xv("enc").ifEmpty { "none" }, "flow" to s(n.flow))
            "vmess" -> obj("id" to n.secret, "security" to n.scy)
            "trojan" -> obj("password" to n.secret)
            "socks", "http" -> obj("user" to s(n.xv("user")), "pass" to s(n.secret))
            else -> obj("method" to n.method, "password" to n.secret)
        }
        val protocol = if (n.proto == "ss") "shadowsocks" else n.proto
        val withStream = n.proto in setOf("vless", "vmess", "trojan")
        val mux = if (st.mux && n.flow.isEmpty() && withStream)
            obj("enabled" to true, "concurrency" to st.muxTcp, "xudpConcurrency" to st.muxXudp, "xudpProxyUDP443" to st.muxQuic) else null
        return obj("tag" to "proxy", "protocol" to protocol, "settings" to settings,
            "streamSettings" to if (withStream) stream(n, st) else null, "mux" to mux)
    }

    private fun domains(t: String, geo: Boolean): List<String> = items(t).mapNotNull { d ->
        when {
            d.startsWith("geosite:") || d.startsWith("ext:") -> if (geo) d else null
            d.startsWith("domain:") || d.startsWith("full:") || d.startsWith("keyword:") || d.startsWith("regexp:") -> d
            else -> "domain:" + d.removePrefix("*.").removePrefix(".")
        }
    }

    private fun ips(t: String, geo: Boolean): List<String> = items(t).mapNotNull {
        if (it.startsWith("geoip:") || it.startsWith("ext:")) (if (geo) it else null) else it
    }

    fun build(n: Node, ip: String, st: Settings, rules: List<RouteRule>, port: Int, geo: Boolean): String {
        val active = rules.filter { it.enabled }
        val ir = st.routePreset == "bypass_ir"
        val blacklist = st.routePreset == "blacklist"
        val fake = st.fakeDns && st.localDns
        val hosts = hostsMap(st.dnsHosts)

        val directDomains = mutableListOf<String>()
        for (r in active) if (r.outbound == "direct") directDomains += domains(r.domain, geo)
        directDomains += domains(st.directDomains, geo)
        if (ir) { directDomains += "regexp:\\.ir$"; if (geo) directDomains += "geosite:category-ir" }

        val dnsServers = mutableListOf<Any>()
        if (fake) dnsServers += "fakedns"
        if (directDomains.isNotEmpty()) dnsServers += obj("address" to st.directDns, "domains" to directDomains, "tag" to "dns-direct",
            // only for the direct domains: without this every foreign name was asked here first, outside the VPN
            "skipFallback" to true)
        val remoteDns = if (st.adBlock && st.remoteDns == DEFAULT_DNS) ADBLOCK_DNS else st.remoteDns
        dnsServers += obj("address" to remoteDns, "tag" to "dns-remote")
        // second resolver for servers that cannot reach 1.1.1.1 (e.g. Cloudflare workers); a custom DNS is never overridden
        if (remoteDns == DEFAULT_DNS) dnsServers += obj("address" to "https://8.8.8.8/dns-query", "tag" to "dns-remote")

        val xr = mutableListOf<Any>()
        if (st.localDns) xr += obj("type" to "field", "inboundTag" to listOf("socks-in"), "network" to "udp", "port" to "53", "outboundTag" to "dns-out")
        // the tunnel's own DNS address serves plain DNS only: refuse the rest at once (Android probes it for DNS-over-TLS)
        val self = listOf("${tunPrefix(st)}.0/30")
        if (st.localDns) xr += obj("type" to "field", "inboundTag" to listOf("socks-in"), "ip" to self, "port" to "53", "outboundTag" to "dns-out")
        xr += obj("type" to "field", "inboundTag" to listOf("socks-in"), "ip" to self, "outboundTag" to "block")
        if (directDomains.isNotEmpty()) xr += obj("type" to "field", "inboundTag" to listOf("dns-direct"), "outboundTag" to "direct")
        xr += obj("type" to "field", "inboundTag" to listOf("dns-remote"), "outboundTag" to "proxy")
        if (st.blockWebrtc) xr += obj("type" to "field", "network" to "udp", "port" to "3478,5349,19302-19309", "outboundTag" to "block")
        if (st.bypassLan) xr += obj("type" to "field", "ip" to Rules.PRIVATE, "outboundTag" to "direct")
        if (st.adBlock && geo) xr += obj("type" to "field", "domain" to listOf("geosite:category-ads-all"), "outboundTag" to "block")
        val own = domains(st.directDomains, geo)
        if (own.isNotEmpty()) xr += obj("type" to "field", "domain" to own, "outboundTag" to "direct")
        for (r in active) {
            val d = domains(r.domain, geo); val i = ips(r.ip, geo)
            val m = obj("domain" to d.ifEmpty { null }, "ip" to i.ifEmpty { null }, "port" to s(r.port),
                "network" to s(r.network), "protocol" to csv(r.protocol))
            if (m.isEmpty()) continue
            xr += m + mapOf("type" to "field", "outboundTag" to r.outbound)
        }
        if (ir) {
            xr += obj("type" to "field", "domain" to listOf("regexp:\\.ir$") + if (geo) listOf("geosite:category-ir") else emptyList(), "outboundTag" to "direct")
            if (geo) xr += obj("type" to "field", "ip" to listOf("geoip:ir"), "outboundTag" to "direct")
        }
        if (blacklist) xr += obj("type" to "field", "network" to "tcp,udp", "outboundTag" to "direct")
        // placed after the direct rules: only QUIC that would go through the server is blocked, apps then upload over TCP
        else if (st.blockQuic) xr += obj("type" to "field", "network" to "udp", "port" to "443", "outboundTag" to "block")

        val dest = mutableListOf("http", "tls", "quic")
        if (fake) dest += "fakedns"
        val listen = if (st.allowLan) "0.0.0.0" else "127.0.0.1"
        val auth = st.proxyUser.isNotEmpty()

        val inbounds = mutableListOf<Any>(obj(
            "tag" to "socks-in", "listen" to listen, "port" to port, "protocol" to "socks",
            "settings" to obj("udp" to st.socksUdp, "ip" to "127.0.0.1", "auth" to if (auth) "password" else "noauth",
                "accounts" to if (auth) listOf(obj("user" to st.proxyUser, "pass" to st.proxyPass)) else null),
            "sniffing" to obj("enabled" to st.sniffing, "destOverride" to dest, "routeOnly" to st.routeOnly),
        ))
        if (st.httpProxyInVpn && !auth) inbounds += obj("tag" to "http-in", "listen" to "127.0.0.1", "port" to port + 1,
            "protocol" to "http", "settings" to obj("allowTransparent" to false))

        val direct = n.proto == "direct"
        val outbounds = mutableListOf<Any>(
            if (direct) obj("tag" to "proxy", "protocol" to "freedom",
                "settings" to obj("fragment" to directFragment(st),
                    // junk datagrams before real UDP ones, so that filters lose track of the flow
                    "noises" to if (st.directNoise) listOf(obj("type" to "rand", "packet" to "10-20", "delay" to "5-10")) else null),
                "streamSettings" to obj("sockopt" to (obj("tcpNoDelay" to true, "domainStrategy" to if (st.ipv6) "UseIP" else "UseIPv4") + radioSockopt(st))))
            else outbound(n, ip, st),
            obj("tag" to "direct", "protocol" to "freedom", "streamSettings" to obj("sockopt" to (obj("domainStrategy" to "UseIP") + radioSockopt(st)))),
            obj("tag" to "block", "protocol" to "blackhole"),
            obj("tag" to "dns-out", "protocol" to "dns"),
        )
        if (st.fragment && (n.security == "tls" || n.security == "reality")) outbounds += obj(
            "tag" to "fragment", "protocol" to "freedom",
            "settings" to obj("fragment" to obj("packets" to st.fragPackets, "length" to st.fragLength,
                "interval" to st.fragInterval, "maxSplit" to s(st.fragMaxSplit))),
            "streamSettings" to obj("sockopt" to (obj("tcpNoDelay" to true) + radioSockopt(st))),
        )

        val query = if (!st.ipv6) "UseIPv4" else if (st.preferIpv6) "UseIPv6" else "UseIP"
        val cfg = obj(
            // access "none": by default Xray prints a line for every connection, and the app stores and shows each one
            "log" to obj("loglevel" to st.logLevel, "access" to "none"),
            "dns" to obj("servers" to dnsServers, "queryStrategy" to query, "enableParallelQuery" to true,
                // an expired answer is used at once and refreshed in the background (up to 1 hour old)
                "serveStale" to st.smartDnsCache, "serveExpiredTTL" to 3600, "disableCache" to !st.smartDnsCache, "hosts" to hosts.ifEmpty { null }),
            "fakedns" to if (fake) listOf(obj("ipPool" to "198.18.0.0/15", "poolSize" to 65535)) else null,
            // connIdle 30 min: at 5 min, quiet connections that carry notifications were cut
            // bufferSize (KB per connection): Xray's own default on phones is 4 KB (arm64) or 0 (arm32), which throttles uploads
            "policy" to obj("levels" to obj("0" to obj("handshake" to 8, "connIdle" to 1800, "uplinkOnly" to 2, "downlinkOnly" to 5,
                "bufferSize" to if (!st.bigBuffer) 64 else if (android.os.Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()) 512 else 128))),
            "inbounds" to inbounds,
            "outbounds" to outbounds,
            "routing" to obj("domainStrategy" to st.domainStrategy, "rules" to xr),
        )
        return gson.toJson(cfg)
    }
}

object Rules {
    val PRIVATE = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8", "169.254.0.0/16", "100.64.0.0/10")
}

/** Which core can run which node; used to pick (or auto-switch) the core. */
object Engines {
    private val xrayProto = setOf("vless", "vmess", "trojan", "ss", "socks", "http")
    private val xrayNet = setOf("tcp", "ws", "grpc", "httpupgrade", "xhttp", "kcp")   // h2 was removed from Xray
    private val sbProto = setOf("vless", "vmess", "trojan", "ss", "socks", "http", "hysteria2", "tuic", "wireguard")
    private val sbNet = setOf("tcp", "ws", "grpc", "http", "httpupgrade")
    val udpProtos = setOf("hysteria2", "tuic", "wireguard")

    // sing-box cannot do VLESS encryption (ML-KEM) nor Xray-style certificate pinning (pcs/vcn)
    private fun xrayOnly(n: Node) = n.xv("enc").isNotEmpty() || n.xv("pcs").isNotEmpty() || n.xv("vcn").isNotEmpty()

    fun supports(engine: String, n: Node): Boolean =
        if (n.proto == "direct") engine == "xray" else if (engine == "xray") n.proto in xrayProto && n.net in xrayNet else n.proto in sbProto && n.net in sbNet && !xrayOnly(n)

    /** The preferred core if it can run the node, otherwise the other one (null if neither can). */
    fun pick(n: Node, preferred: String): String? =
        if (supports(preferred, n)) preferred else listOf("xray", "singbox").firstOrNull { it != preferred && supports(it, n) }
}
