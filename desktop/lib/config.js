// Config builders for Xray-core and sing-box (1.12+ DNS format). Ported from the Android app.
const isIp = (h) => /^[\d.]+$/.test(h) || h.includes(':');
const csv = (x) => { const a = (x || '').split(',').map((s) => s.trim()).filter(Boolean); return a.length ? a : undefined; };
const items = (t) => (t || '').split(/[\s,;]+/).filter(Boolean);
const s = (x) => (x ? x : undefined);
const xv = (n, k) => (n.x && n.x[k]) || '';
const PRIVATE = ['10.0.0.0/8', '172.16.0.0/12', '192.168.0.0/16', '127.0.0.0/8', '169.254.0.0/16', '100.64.0.0/10'];

const XRAY_PROTO = new Set(['vless', 'vmess', 'trojan', 'ss', 'socks', 'http']);
const XRAY_NET = new Set(['tcp', 'ws', 'grpc', 'httpupgrade', 'xhttp', 'kcp']);   // h2 was removed from Xray
const SB_PROTO = new Set(['vless', 'vmess', 'trojan', 'ss', 'socks', 'http', 'hysteria2', 'tuic', 'wireguard']);
const SB_NET = new Set(['tcp', 'ws', 'grpc', 'http', 'httpupgrade']);
const UDP_PROTOS = new Set(['hysteria2', 'tuic', 'wireguard']);

// sing-box cannot do VLESS encryption (ML-KEM) nor Xray-style certificate pinning (pcs/vcn).
const xrayOnly = (n) => !!(xv(n, 'enc') || xv(n, 'pcs') || xv(n, 'vcn'));
const supports = (engine, n) => (engine === 'xray' ? XRAY_PROTO.has(n.proto) && XRAY_NET.has(n.net) : SB_PROTO.has(n.proto) && SB_NET.has(n.net) && !xrayOnly(n));
const pick = (n, preferred) => (supports(preferred, n) ? preferred : ['xray', 'singbox'].find((e) => e !== preferred && supports(e, n)) || null);

function parseDns(raw) {
  const v = (raw || '').trim();
  const m = v.match(/^(https|h3|tls|quic|tcp|udp):\/\/(\[[^\]]+\]|[^\/:]+)(?::(\d+))?(\/.*)?$/i);
  if (m) {
    const type = m[1].toLowerCase();
    return { type, server: m[2].replace(/^\[|\]$/g, ''), port: m[3] ? +m[3] : undefined, path: type === 'https' || type === 'h3' ? m[4] || '/dns-query' : undefined };
  }
  return { type: 'udp', server: v };
}

function hostsMap(t) {
  const o = {};
  (t || '').split(/[,\n]/).forEach((p) => { const i = p.indexOf(':'); if (i > 0) { const k = p.slice(0, i).trim(), v = p.slice(i + 1).trim(); if (k && v) o[k] = v; } });
  return o;
}

function portParts(t) {
  const ports = [], ranges = [];
  items(t).forEach((p) => { if (p.includes('-')) ranges.push(p.replace('-', ':')); else if (/^\d+$/.test(p)) ports.push(+p); });
  return [ports, ranges];
}

// ================= sing-box =================
const sbTls = (n, st) => {
  if (n.security !== 'tls' && n.security !== 'reality') return undefined;
  const fp = n.fp || (n.security === 'reality' ? 'chrome' : '');
  return {
    enabled: true, server_name: n.sni || n.hostHeader || n.host, insecure: !!n.insecure, alpn: csv(n.alpn),
    utls: fp ? { enabled: true, fingerprint: fp } : undefined,
    reality: n.security === 'reality' ? { enabled: true, public_key: n.pbk, short_id: n.sid } : undefined,
    fragment: st.fragment ? true : undefined,
  };
};

const sbTransport = (n) => {
  const h = n.hostHeader || n.host;
  switch (n.net) {
    case 'ws': return { type: 'ws', path: n.path || '/', headers: { Host: h } };
    case 'grpc': return { type: 'grpc', service_name: n.service };
    case 'http': return { type: 'http', host: [h], path: n.path || '/' };
    case 'httpupgrade': return { type: 'httpupgrade', host: h, path: n.path || '/' };
    default: return undefined;
  }
};

function sbOutbound(n, ip, st) {
  const common = { tag: 'proxy', server: ip, server_port: n.port };
  switch (n.proto) {
    case 'vless': return { type: 'vless', ...common, uuid: n.secret, flow: s(n.flow), packet_encoding: 'xudp', tls: sbTls(n, st), transport: sbTransport(n) };
    case 'vmess': return { type: 'vmess', ...common, uuid: n.secret, security: n.scy, alter_id: n.aid, tls: sbTls(n, st), transport: sbTransport(n) };
    case 'trojan': return { type: 'trojan', ...common, password: n.secret, tls: sbTls(n, st), transport: sbTransport(n) };
    case 'socks': return { type: 'socks', ...common, version: '5', username: s(xv(n, 'user')), password: s(n.secret) };
    case 'http': return { type: 'http', ...common, username: s(xv(n, 'user')), password: s(n.secret), tls: sbTls(n, st) };
    case 'hysteria2': return {
      type: 'hysteria2', ...common, password: n.secret,
      obfs: xv(n, 'obfs') ? { type: xv(n, 'obfs'), password: xv(n, 'obfsPw') } : undefined,
      tls: { enabled: true, server_name: n.sni || n.host, insecure: !!n.insecure, alpn: csv(n.alpn) || ['h3'] },
    };
    case 'tuic': return {
      type: 'tuic', ...common, uuid: n.secret, password: xv(n, 'pw'), congestion_control: xv(n, 'cc') || 'bbr', udp_relay_mode: s(xv(n, 'udp')),
      tls: { enabled: true, server_name: n.sni || n.host, insecure: !!n.insecure, alpn: csv(n.alpn) || ['h3'] },
    };
    default: return { type: 'shadowsocks', ...common, method: n.method, password: n.secret };
  }
}

// sing-box waits 5 minutes before its first keepalive; many networks drop quiet connections sooner
const sbKeepAlive = (n, o) => (UDP_PROTOS.has(n.proto) ? o : { ...o, tcp_keep_alive: '1m', tcp_keep_alive_interval: '30s' });

const sbEndpoint = (n, ip) => ({
  type: 'wireguard', tag: 'proxy', address: csv(xv(n, 'addr')) || ['10.0.0.2/32'], private_key: n.secret, mtu: parseInt(xv(n, 'mtu'), 10) || undefined,
  peers: [{
    address: ip, port: n.port, public_key: xv(n, 'pub'), pre_shared_key: s(xv(n, 'psk')), allowed_ips: ['0.0.0.0/0', '::/0'],
    reserved: (csv(xv(n, 'reserved')) || []).map((v) => parseInt(v, 10)).filter((v) => !isNaN(v)).length ? csv(xv(n, 'reserved')).map((v) => parseInt(v, 10)) : undefined,
  }],
});

function sbMatch(r, domainsOnly) {
  const full = [], suffix = [], kw = [], rx = [], cidr = [];
  items(r.domain).forEach((d) => {
    if (d.startsWith('full:')) full.push(d.slice(5));
    else if (d.startsWith('keyword:')) kw.push(d.slice(8));
    else if (d.startsWith('regexp:')) rx.push(d.slice(7));
    else if (d.startsWith('geosite:') || d.startsWith('ext:')) { /* Xray only */ } else suffix.push(d.replace(/^domain:/, '').replace(/^\*?\./, ''));
  });
  if (!domainsOnly) items(r.ip).forEach((i) => { if (!i.startsWith('geoip:') && !i.startsWith('ext:')) cidr.push(i.includes('/') ? i : i.includes(':') ? i + '/128' : i + '/32'); });
  const [ports, ranges] = domainsOnly ? [[], []] : portParts(r.port);
  const m = {
    domain: full.length ? full : undefined, domain_suffix: suffix.length ? suffix : undefined, domain_keyword: kw.length ? kw : undefined,
    domain_regex: rx.length ? rx : undefined, ip_cidr: cidr.length ? cidr : undefined, port: ports.length ? ports : undefined,
    port_range: ranges.length ? ranges : undefined, network: domainsOnly ? undefined : s(r.network), protocol: domainsOnly ? undefined : csv(r.protocol),
  };
  return Object.values(m).some((v) => v !== undefined) ? m : null;
}

function dnsServerSb(tag, spec, detour) {
  const web = spec.type === 'https' || spec.type === 'h3';
  return { type: spec.type, tag, server: spec.server, server_port: spec.port, path: web ? spec.path : undefined, detour, domain_resolver: !isIp(spec.server) ? 'bootstrap' : undefined };
}

function buildSingBox(n, ip, st, rules, port, tun) {
  const active = rules.filter((r) => r.enabled !== false);
  const hosts = hostsMap(st.dnsHosts);
  const blacklist = st.route === 'blacklist';
  // sing-box asks one remote resolver only, and servers behind Cloudflare workers cannot reach 1.1.1.1
  const remote = st.remoteDns === 'https://1.1.1.1/dns-query' ? 'https://8.8.8.8/dns-query' : st.remoteDns;
  const servers = [dnsServerSb('remote', parseDns(remote), 'proxy'), dnsServerSb('direct', parseDns(st.directDns)), { type: 'udp', tag: 'bootstrap', server: '8.8.8.8' }];
  if (Object.keys(hosts).length) servers.push({ type: 'hosts', tag: 'hosts', predefined: hosts });
  const dnsRules = [];
  if (Object.keys(hosts).length) dnsRules.push({ domain: Object.keys(hosts), server: 'hosts' });
  active.forEach((r) => {
    const m = sbMatch(r, true); if (!m) return;
    if (r.outbound === 'block') dnsRules.push({ ...m, action: 'reject' });
    else dnsRules.push({ ...m, server: r.outbound === 'direct' ? 'direct' : 'remote' });
  });
  if (st.route === 'bypass_ir') dnsRules.push({ domain_suffix: ['ir'], server: 'direct' });

  const route = [{ action: 'sniff' }, { protocol: 'dns', action: 'hijack-dns' }];
  if (st.blockWebrtc !== false) route.push({ protocol: 'stun', action: 'reject' }, { network: 'udp', port: [3478, 5349], action: 'reject' }, { network: 'udp', port_range: ['19302:19309'], action: 'reject' });   // WebRTC/STUN would reveal the real IP
  if (st.bypassLan !== false) route.push({ ip_is_private: true, outbound: 'direct' });
  active.forEach((r) => {
    const m = sbMatch(r, false); if (!m) return;
    route.push(r.outbound === 'block' ? { ...m, action: 'reject' } : { ...m, outbound: r.outbound });
  });
  if (st.route === 'bypass_ir') route.push({ domain_suffix: ['ir'], outbound: 'direct' });
  // hysteria2 / tuic / wireguard are UDP tunnels and carry QUIC well; TCP based protocols don't (slow uploads)
  if (st.blockQuic === true && !blacklist && !UDP_PROTOS.has(n.proto)) route.push({ network: 'udp', port: [443], action: 'reject' });

  const level = { warning: 'warn', none: 'panic' }[st.logLevel] || st.logLevel;
  const inbounds = [{ type: 'mixed', tag: 'mixed-in', listen: st.allowLan ? '0.0.0.0' : '127.0.0.1', listen_port: port }];
  // IPv4 only: with strict_route Windows then refuses IPv6 at once, so apps use IPv4 and nothing leaks.
  // An IPv6 address here sent apps' IPv6 connections to servers that often have none.
  if (tun) inbounds.unshift({ type: 'tun', tag: 'tun-in', interface_name: 'AmiricNG', address: ['172.19.0.1/30'], auto_route: true, strict_route: !st.shareHotspot, stack: st.shareHotspot ? 'gvisor' : 'mixed', mtu: 9000 });
  const wgNode = n.proto === 'wireguard';
  return JSON.stringify({
    log: { level, timestamp: true },
    experimental: { clash_api: { external_controller: '127.0.0.1:19090' } },
    dns: { servers, rules: dnsRules, final: blacklist ? 'direct' : 'remote', strategy: 'ipv4_only' },
    inbounds,
    outbounds: wgNode ? [{ type: 'direct', tag: 'direct' }] : [sbKeepAlive(n, sbOutbound(n, ip, st)), { type: 'direct', tag: 'direct' }],
    endpoints: wgNode ? [sbEndpoint(n, ip)] : undefined,
    route: { rules: route, final: blacklist ? 'direct' : 'proxy', default_domain_resolver: 'bootstrap', auto_detect_interface: true },
  }, null, 2);
}

// TUN adapter in front of a running Xray (SOCKS on `port`), for servers sing-box cannot run itself.
function buildBridge(ip, st, port, xrayExe) {
  const rules = [{ action: 'sniff' }, { process_name: [xrayExe], outbound: 'direct' }, { protocol: 'dns', action: 'hijack-dns' }];   // Xray's own traffic must not loop back
  if (/^[\d.]+$/.test(ip)) rules.push({ ip_cidr: [ip + '/32'], outbound: 'direct' });
  if (st.blockWebrtc !== false) rules.push({ protocol: 'stun', action: 'reject' });
  rules.push({ ip_is_private: true, outbound: 'direct' });
  return JSON.stringify({
    log: { level: 'warn' },
    dns: { servers: [{ type: 'https', tag: 'remote', server: '8.8.8.8', detour: 'proxy' }], final: 'remote', strategy: 'ipv4_only' },
    inbounds: [{ type: 'tun', tag: 'tun-in', interface_name: 'AmiricNG', address: ['172.19.0.1/30'], auto_route: true, strict_route: !st.shareHotspot, stack: st.shareHotspot ? 'gvisor' : 'mixed', mtu: 9000 }],
    outbounds: [{ type: 'socks', tag: 'proxy', server: '127.0.0.1', server_port: port }, { type: 'direct', tag: 'direct' }],
    route: { rules, final: 'proxy', auto_detect_interface: true },
  }, null, 2);
}

// ================= Xray =================
function jsonObj(t) { try { return t ? JSON.parse(t) : undefined; } catch (e) { return undefined; } }

const normPin = (t) => (t || '').split(',').map((p) => p.replace(/[:\s]/g, '').toLowerCase()).filter(Boolean).join(',');
function tlsSettings(n, h, fp) {
  const pin = normPin(xv(n, 'pcs'));
  return {
    serverName: n.sni || h,
    // a pinned certificate replaces chain validation; current Xray refuses to start if allowInsecure is present
    alpn: csv(n.alpn), fingerprint: s(fp),
    pinnedPeerCertSha256: s(pin),
    verifyPeerCertByName: s(xv(n, 'vcn')),
    echConfigList: s(xv(n, 'ech')),
  };
}

function xStream(n, st) {
  const h = n.hostHeader || n.host;
  const sec = n.security === 'tls' || n.security === 'reality' ? n.security : 'none';
  const fp = n.fp || (n.security === 'reality' ? 'chrome' : '');
  const net = n.net === 'h2' ? 'http' : n.net;
  const frag = st.fragment && sec !== 'none';
  return {
    network: net, security: sec,
    tlsSettings: sec === 'tls' ? tlsSettings(n, h, fp) : undefined,
    realitySettings: sec === 'reality' ? { serverName: n.sni || h, fingerprint: fp, publicKey: n.pbk, shortId: n.sid, spiderX: s(xv(n, 'spx')) } : undefined,
    tcpSettings: net === 'tcp' && xv(n, 'hdr') === 'http' ? { header: { type: 'http', request: { version: '1.1', method: 'GET', path: [n.path || '/'], headers: { Host: csv(n.hostHeader) || [n.host], Connection: ['keep-alive'] } } } } : undefined,
    wsSettings: net === 'ws' ? { path: n.path || '/', headers: { Host: h } } : undefined,
    grpcSettings: net === 'grpc' ? { serviceName: n.service, multiMode: xv(n, 'xmode') === 'multi', authority: s(xv(n, 'authority')) } : undefined,
    httpupgradeSettings: net === 'httpupgrade' ? { path: n.path || '/', host: h } : undefined,
    httpSettings: net === 'http' ? { host: [h], path: n.path || '/' } : undefined,
    xhttpSettings: net === 'xhttp' ? { host: s(n.hostHeader), path: n.path || '/', mode: xv(n, 'xmode') || 'auto', extra: jsonObj(xv(n, 'xextra')) } : undefined,
    kcpSettings: net === 'kcp' ? { mtu: 1350, tti: 50, uplinkCapacity: 12, downlinkCapacity: 100, congestion: false, readBufferSize: 2, writeBufferSize: 2, seed: s(xv(n, 'seed')), header: { type: xv(n, 'hdr') || 'none' } } : undefined,
    sockopt: { tcpNoDelay: true, dialerProxy: frag ? 'fragment' : undefined },
  };
}

function xOutbound(n, ip, st) {
  // flat "settings" format: current Xray no longer reads the old vnext / servers lists
  let settings;
  const server = { address: ip, port: n.port };
  if (n.proto === 'vless') settings = { ...server, id: n.secret, encryption: xv(n, 'enc') || 'none', flow: s(n.flow) };
  else if (n.proto === 'vmess') settings = { ...server, id: n.secret, security: n.scy };
  else if (n.proto === 'trojan') settings = { ...server, password: n.secret };
  else if (n.proto === 'socks' || n.proto === 'http') settings = { ...server, user: s(xv(n, 'user')), pass: s(n.secret) };
  else settings = { ...server, method: n.method, password: n.secret };
  const withStream = ['vless', 'vmess', 'trojan'].includes(n.proto);
  return {
    tag: 'proxy', protocol: n.proto === 'ss' ? 'shadowsocks' : n.proto, settings,
    streamSettings: withStream ? xStream(n, st) : undefined,
    mux: st.mux && !n.flow && withStream ? { enabled: true, concurrency: st.muxTcp || 8, xudpConcurrency: st.muxXudp || 8, xudpProxyUDP443: st.muxQuic || 'reject' } : undefined,
  };
}

function xDomains(t, geo) {
  return items(t).map((d) => {
    if (d.startsWith('geosite:') || d.startsWith('ext:')) return geo ? d : null;
    if (/^(domain|full|keyword|regexp):/.test(d)) return d;
    return 'domain:' + d.replace(/^\*?\./, '');
  }).filter(Boolean);
}
const xIps = (t, geo) => items(t).map((i) => (i.startsWith('geoip:') || i.startsWith('ext:') ? (geo ? i : null) : i)).filter(Boolean);

function buildXray(n, ip, st, rules, port, geo) {
  const active = rules.filter((r) => r.enabled !== false);
  const ir = st.route === 'bypass_ir';
  const blacklist = st.route === 'blacklist';
  const hosts = hostsMap(st.dnsHosts);
  const directDomains = [];
  active.forEach((r) => { if (r.outbound === 'direct') directDomains.push(...xDomains(r.domain, geo)); });
  if (ir) { directDomains.push('regexp:\\.ir$'); if (geo) directDomains.push('geosite:category-ir'); }

  const dnsServers = [];
  if (directDomains.length) dnsServers.push({ address: st.directDns, domains: directDomains, tag: 'dns-direct', skipFallback: true });   // foreign names must never be asked outside the tunnel
  dnsServers.push({ address: st.remoteDns, tag: 'dns-remote' });
  // second resolver for servers that cannot reach 1.1.1.1; a custom DNS is never overridden
  if (st.remoteDns === 'https://1.1.1.1/dns-query') dnsServers.push({ address: 'https://8.8.8.8/dns-query', tag: 'dns-remote' });

  const xr = [];
  if (directDomains.length) xr.push({ type: 'field', inboundTag: ['dns-direct'], outboundTag: 'direct' });
  if (st.blockWebrtc !== false) xr.push({ type: 'field', network: 'udp', port: '3478,5349,19302-19309', outboundTag: 'block' });
  xr.push({ type: 'field', inboundTag: ['dns-remote'], outboundTag: 'proxy' });
  if (st.bypassLan !== false) xr.push({ type: 'field', ip: PRIVATE, outboundTag: 'direct' });
  active.forEach((r) => {
    const d = xDomains(r.domain, geo), i = xIps(r.ip, geo);
    const m = { domain: d.length ? d : undefined, ip: i.length ? i : undefined, port: s(r.port), network: s(r.network), protocol: csv(r.protocol) };
    if (Object.values(m).every((v) => v === undefined)) return;
    xr.push({ type: 'field', ...m, outboundTag: r.outbound });
  });
  if (ir) {
    xr.push({ type: 'field', domain: ['regexp:\\.ir$', ...(geo ? ['geosite:category-ir'] : [])], outboundTag: 'direct' });
    if (geo) xr.push({ type: 'field', ip: ['geoip:ir'], outboundTag: 'direct' });
  }
  if (blacklist) xr.push({ type: 'field', network: 'tcp,udp', outboundTag: 'direct' });
  else if (st.blockQuic === true) xr.push({ type: 'field', network: 'udp', port: '443', outboundTag: 'block' });

  const outbounds = [
    xOutbound(n, ip, st),
    { tag: 'direct', protocol: 'freedom', streamSettings: { sockopt: { domainStrategy: 'UseIP' } } },
    { tag: 'block', protocol: 'blackhole' },
  ];
  if (st.fragment && (n.security === 'tls' || n.security === 'reality')) outbounds.push({
    tag: 'fragment', protocol: 'freedom',
    settings: { fragment: { packets: st.fragPackets || 'tlshello', length: st.fragLength || '50-100', interval: st.fragInterval || '10-20' } },
    streamSettings: { sockopt: { tcpNoDelay: true } },
  });
  return JSON.stringify({
    log: { loglevel: st.logLevel, access: 'none' },
    dns: { servers: dnsServers, enableParallelQuery: true, serveStale: true, serveExpiredTTL: 3600, queryStrategy: 'UseIPv4', hosts: Object.keys(hosts).length ? hosts : undefined },
    policy: { levels: { 0: { handshake: 8, connIdle: 1800, uplinkOnly: 2, downlinkOnly: 5, bufferSize: 512 } } },
    inbounds: [
      { tag: 'socks-in', listen: st.allowLan ? '0.0.0.0' : '127.0.0.1', port, protocol: 'socks', settings: { udp: true, auth: 'noauth', ip: st.allowLan && st.lanIp ? st.lanIp : '127.0.0.1' }, sniffing: { enabled: st.sniffing !== false, destOverride: ['http', 'tls', 'quic'], routeOnly: false } },
      { tag: 'http-in', listen: st.allowLan ? '0.0.0.0' : '127.0.0.1', port: port + 1, protocol: 'http', settings: { allowTransparent: false }, sniffing: { enabled: st.sniffing !== false, destOverride: ['http', 'tls', 'quic'], routeOnly: false } },
    ],
    outbounds,
    routing: { domainStrategy: st.domainStrategy || 'AsIs', rules: xr },
  }, null, 2);
}

module.exports = { buildSingBox, buildBridge, buildXray, supports, pick, UDP_PROTOS, parseDns };
