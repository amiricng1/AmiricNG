// Downloads a tested Xray-core version and the newest sing-box (Windows x64) into core/ so the installer bundles them,
// Runs in CI (and locally) before electron-builder.
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');

const root = path.join(__dirname, '..');
const core = path.join(root, 'core');
const H = { 'User-Agent': 'amiric-vpn-build' };

async function dl(url, dest) {
  const r = await fetch(url, { headers: H, redirect: 'follow' });
  if (!r.ok) throw new Error(`HTTP ${r.status} ${url}`);
  fs.writeFileSync(dest, Buffer.from(await r.arrayBuffer()));
}
// Use the Windows bsdtar explicitly: GNU tar (from Git) may come first on PATH and cannot read .zip files.
const BSDTAR = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
function unzip(zip, out) {
  fs.mkdirSync(out, { recursive: true });
  const attempts = process.platform === 'win32'
    ? [
        // bsdtar ships with Windows 10+ and every GitHub runner; it reads .zip natively.
        () => execFileSync(BSDTAR, ['-xf', zip, '-C', out], { stdio: 'inherit' }),
        // 2-argument .NET overload (the 3-argument one breaks inside PowerShell 7's Archive module on new runners).
        () => execFileSync('powershell.exe', ['-NoProfile', '-Command', `Add-Type -AssemblyName System.IO.Compression.FileSystem; [System.IO.Compression.ZipFile]::ExtractToDirectory('${zip}', '${out}')`], { stdio: 'inherit' }),
        () => execFileSync('7z', ['x', '-y', `-o${out}`, zip], { stdio: 'inherit' }),
      ]
    : [() => execFileSync('unzip', ['-o', '-q', zip, '-d', out], { stdio: 'inherit' })];
  let last;
  for (const f of attempts) { try { f(); return; } catch (e) { last = e; } }
  throw last;
}
function findDir(dir, name) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const f = path.join(dir, e.name);
    if (e.isDirectory()) { const r = findDir(f, name); if (r) return r; } else if (e.name === name) return dir;
  }
  return null;
}
async function install(url, name, exe) {
  const tmp = path.join(core, '_tmp');
  fs.rmSync(tmp, { recursive: true, force: true });
  fs.mkdirSync(tmp, { recursive: true });
  const zip = path.join(tmp, 'c.zip');
  await dl(url, zip);
  unzip(zip, path.join(tmp, 'x'));
  const src = findDir(path.join(tmp, 'x'), exe);
  if (!src) throw new Error(`${exe} not found in archive`);
  const dst = path.join(core, name);
  fs.rmSync(dst, { recursive: true, force: true });
  fs.cpSync(src, dst, { recursive: true });
  fs.rmSync(tmp, { recursive: true, force: true });
}

(async () => {
  fs.mkdirSync(core, { recursive: true });

  // ---- Xray: a tested version (new releases remove config options), then an older fallback ----
  if (!fs.existsSync(path.join(core, 'xray', 'xray.exe'))) {
    const bases = [process.env.XRAY_VERSION || 'v26.12.22', 'v26.11.9'].map((v) => `https://github.com/XTLS/Xray-core/releases/download/${v}`);
    let ok = false;
    for (const b of bases) {
      try { await install(`${b}/Xray-windows-64.zip`, 'xray', 'xray.exe'); console.log('xray ok:', b); ok = true; break; } catch (e) { console.log('xray failed:', e.message); }
    }
    if (!ok) throw new Error('Xray download failed');
  }

  // ---- sing-box: newest stable (GitHub "latest" redirect), then 1.14.x / 1.13.x / 1.12.x ----
  if (!fs.existsSync(path.join(core, 'singbox', 'sing-box.exe'))) {
    let latest = '';
    try { const r = await fetch('https://github.com/SagerNet/sing-box/releases/latest', { headers: H }); const m = /\/tag\/v([\d.]+)$/.exec(r.url); latest = m ? m[1] : ''; } catch (e) { /* ignore */ }
    const cands = [latest, ...Array.from({ length: 31 }, (_, i) => '1.14.' + (30 - i)), ...Array.from({ length: 31 }, (_, i) => '1.13.' + (30 - i)), ...Array.from({ length: 31 }, (_, i) => '1.12.' + (30 - i))].filter(Boolean);
    let ok = false;
    for (const v of cands) {
      try { await install(`https://github.com/SagerNet/sing-box/releases/download/v${v}/sing-box-${v}-windows-amd64.zip`, 'singbox', 'sing-box.exe'); console.log('sing-box ok:', v); ok = true; break; } catch (e) { /* try older */ }
    }
    if (!ok) throw new Error('sing-box download failed');
  }
  // ---- wintun.dll: the virtual-adapter driver TUN needs. Without it no "AmiricNG" adapter appears in Network Connections. ----
  const sbDir = path.join(core, 'singbox');
  if (!fs.existsSync(path.join(sbDir, 'wintun.dll'))) {
    try {
      const tmp = path.join(core, '_wt');
      fs.rmSync(tmp, { recursive: true, force: true }); fs.mkdirSync(tmp, { recursive: true });
      await dl('https://www.wintun.net/builds/wintun-0.14.1.zip', path.join(tmp, 'w.zip'));
      unzip(path.join(tmp, 'w.zip'), path.join(tmp, 'x'));
      const dir = path.join(tmp, 'x', 'wintun', 'bin', 'amd64');
      fs.copyFileSync(path.join(dir, 'wintun.dll'), path.join(sbDir, 'wintun.dll'));
      fs.rmSync(tmp, { recursive: true, force: true });
      console.log('wintun ok');
    } catch (e) { console.log('wintun download failed (the app will try again at run time):', e.message); }
  }
})().catch((e) => { console.error('fetch-core failed:', e.message); process.exit(1); });
