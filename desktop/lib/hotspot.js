// Sharing the tunnel with other devices: either Windows "Mobile hotspot", or a LAN cable into a second modem / router.
// Windows gives those devices the Wi-Fi / cable connection, not the VPN, so Internet Connection Sharing has to be pointed
// at the tunnel adapter. Done again after every reconnect, because the adapter is new each time. The app already runs as
// administrator, which this needs. Windows can feed only one of the two at a time.
const fs = require('fs');

const TUN_NAME = 'AmiricNG';
const q = (t) => "'" + String(t).replace(/'/g, "''") + "'";

const head = [
  "$ProgressPreference = 'SilentlyContinue'",
  "$ErrorActionPreference = 'Stop'",
  '[Console]::OutputEncoding = [Text.Encoding]::UTF8',
  'try {',
  '  $m = New-Object -ComObject HNetCfg.HNetShare',
  '  function props($c) { $m.NetConnectionProps.Invoke($c) }',
  '  function conf($c) { $m.INetSharingConfigurationForINetConnection.Invoke($c) }',
  '  function conn($n) { foreach ($c in @($m.EnumEveryConnection)) { if ((props $c).Name -eq $n) { return $c } } }',
];
const tail = ['} catch {', "  Write-Output ('error=' + $_.Exception.Message)", '  exit 1', '}'];

// An adapter with its own default route is where the computer gets its internet: sharing *to* it would cut that off.
const ownInternet = "  if (@(Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue | Where-Object { $_.InterfaceAlias -eq $hs }).Count) { throw 'lan-has-internet' }";

const onScript = (hotspot, lan = false) => head.concat([
  `  $hs = ${q(hotspot)}`,
  lan ? ownInternet : '',
  '  $pub = $null',
  `  for ($i = 0; $i -lt 12 -and -not $pub; $i++) { $pub = conn ${q(TUN_NAME)}; if (-not $pub) { Start-Sleep -Milliseconds 700 } }`,
  "  if (-not $pub) { throw 'the AmiricNG adapter was not found' }",
  '  $priv = conn $hs',
  `  if (-not $priv) { throw '${lan ? 'lan-missing' : 'the hotspot adapter was not found'}' }`,
  "  $before = ''",
  '  foreach ($c in @($m.EnumEveryConnection)) {',
  '    $cfg = conf $c',
  '    if ($cfg.SharingEnabled) { if ($cfg.SharingConnectionType -eq 0) { $before = (props $c).Name }; $cfg.DisableSharing() }',
  '  }',
  '  (conf $pub).EnableSharing(0)',
  '  (conf $priv).EnableSharing(1)',
  "  Write-Output ('before=' + $before)",
]).concat(tail).join('\n');

// LAN cable: sharing is simply switched off, so the second modem never gets the internet without the VPN.
const lanOffScript = () => head.concat([
  '  foreach ($c in @($m.EnumEveryConnection)) { $cfg = conf $c; if ($cfg.SharingEnabled) { $cfg.DisableSharing() } }',
]).concat(tail).join('\n');

// gives the hotspot back the connection it had (or, if that is unknown, the one that carries the default route)
const offScript = (before, hotspot) => head.concat([
  `  $hs = ${q(hotspot)}`,
  `  $before = ${q(before)}`,
  '  foreach ($c in @($m.EnumEveryConnection)) { $cfg = conf $c; if ($cfg.SharingEnabled) { $cfg.DisableSharing() } }',
  `  if (-not $before -or $before -eq ${q(TUN_NAME)}) {`,
  `    $before = (Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue | Where-Object { $_.InterfaceAlias -ne ${q(TUN_NAME)} } | Sort-Object RouteMetric | Select-Object -First 1).InterfaceAlias`,
  '  }',
  '  $pub = conn $before',
  '  $priv = conn $hs',
  '  if ($pub -and $priv) { (conf $pub).EnableSharing(0); (conf $priv).EnableSharing(1) }',
]).concat(tail).join('\n');

const listScript = () => [
  "$ProgressPreference = 'SilentlyContinue'",
  '[Console]::OutputEncoding = [Text.Encoding]::UTF8',
  `$def = @(Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue | Where-Object { $_.InterfaceAlias -ne ${q(TUN_NAME)} } | ForEach-Object { $_.InterfaceAlias })`,
  "Get-NetAdapter -Physical -ErrorAction SilentlyContinue | Where-Object { $_.MediaType -eq '802.3' -and $_.PhysicalMediaType -ne 'BlueTooth' } |",
  '  ForEach-Object { \'nic=\' + $_.Name + "`t" + $_.InterfaceDescription + "`t" + $_.Status + "`t" + [int]($def -contains $_.Name) }',
].join('\n');

const parseList = (out) => String(out).split(/\r?\n/).filter((l) => l.startsWith('nic=')).map((l) => {
  const [name, desc, st, internet] = l.slice(4).split('\t');
  return { name, desc: desc || '', up: st === 'Up', internet: (internet || '').trim() === '1' };
});

/**
 * run(script) -> Promise<{ ok, out }>; interfaces() -> os.networkInterfaces(); flagFile remembers that sharing was changed,
 * so that it is put back even after a crash. lan() is the chosen cable adapter, or '' for the Windows hotspot.
 */
function createHotspot({ run, interfaces, flagFile, lan = () => '', onStatus = () => {}, log = () => {}, interval = 4000 }) {
  let wanted = false, timer = null, applied = '', attempts = 0, misses = 0, chain = Promise.resolve(), busy = false;
  let status = { state: 'off', error: '' };
  const set = (state, error = '') => { if (status.state !== state || status.error !== error) { status = { state, error }; onStatus(status); } };
  // cable: the chosen adapter, listed only while the cable is in and the other end is powered.
  // hotspot: its own address range, which exists only while "Mobile hotspot" is switched on.
  const adapter = () => {
    const ifs = interfaces(), cable = lan();
    if (cable) return (ifs[cable] || []).length ? cable : '';
    return (Object.entries(ifs).find(([name, list]) => name !== TUN_NAME && (list || []).some((i) => i.family === 'IPv4' && i.address.startsWith('192.168.137.'))) || [''])[0];
  };
  const readFlag = () => { try { return JSON.parse(fs.readFileSync(flagFile, 'utf8')); } catch (e) { return null; } };
  const writeFlag = (v) => { try { fs.writeFileSync(flagFile, JSON.stringify(v)); } catch (e) { log('hotspot: ' + e.message); } };

  async function apply(name) {
    attempts++; set('applying');
    const prev = readFlag(), cable = !!lan();
    writeFlag({ before: (prev && prev.before) || '', hotspot: name, lan: cable });
    const r = await run(onScript(name, cable));
    if (r.ok) {
      const before = ((/before=([^\r\n]*)/.exec(r.out) || [])[1] || '').trim();
      writeFlag({ before: (prev && prev.before) || (before === TUN_NAME ? '' : before), hotspot: name, lan: cable });
      applied = name;
      log('hotspot: "' + name + '" now goes through the VPN');
      if (wanted) set('on');
    } else {
      const why = ((/error=([^\r\n]*)/.exec(r.out) || [])[1] || 'PowerShell failed').trim();
      log('hotspot: ' + why);
      if (why === 'lan-has-internet' && !(prev && prev.before)) fs.rmSync(flagFile, { force: true });   // nothing was changed
      if (wanted) set('error', why);
    }
  }

  function tick() {
    if (!wanted || busy) return chain;
    const name = adapter();
    if (!name) {
      // not a single miss: the address blinks while sharing is being changed
      if (!applied || ++misses >= 2) { applied = ''; attempts = 0; set('waiting'); }
      return chain;
    }
    misses = 0;
    if (applied === name || attempts >= 3) return chain;
    busy = true;
    chain = apply(name).catch((e) => log('hotspot: ' + e.message)).finally(() => { busy = false; });
    return chain;
  }

  /** Stop watching, without giving sharing back: used between two servers, so hotspot clients never go around the VPN. */
  function pause() {
    wanted = false; clearInterval(timer); timer = null; applied = ''; attempts = 0; misses = 0;
    set('off');
  }

  return {
    start() { pause(); wanted = true; set('waiting'); timer = setInterval(tick, interval); return tick(); },
    retry() { applied = ''; attempts = 0; return tick(); },
    pause,
    async stop() {
      pause();
      await chain;
      const f = readFlag();
      if (!f) return;
      const r = await run(f.lan ? lanOffScript() : offScript(f.before || '', f.hotspot || ''));
      if (!r.ok) log('hotspot: could not restore sharing; switch it off in Windows network connections');
      fs.rmSync(flagFile, { force: true });
    },
    status: () => ({ ...status }),
    adapter,
  };
}

module.exports = { createHotspot, onScript, offScript, lanOffScript, listScript, parseList };
