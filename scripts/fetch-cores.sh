#!/usr/bin/env bash
# Downloads the newest stable sing-box and a tested Xray-core version (falls back to v26.11.9) for every
# supported ABI and stores them as libsingbox.so / libxray.so so Android extracts them into
# nativeLibraryDir (executable). Also copies geoip.dat / geosite.dat into the app assets.
# No GitHub API / jq needed: release assets follow a fixed naming scheme.
set -uo pipefail
APP="$(cd "$(dirname "$0")/.." && pwd)/app/src/main"
ROOT="$APP/jniLibs"
ASSETS="$APP/assets"
TMP="$(mktemp -d)"
C=(curl -fsSL --http1.1 --retry 3 --retry-delay 2)
SB="https://github.com/SagerNet/sing-box/releases/download"
# Xray is pinned: new releases remove config options and would silently break every server.
# Before raising it, check that the app's generated config passes `xray run -test`.
XRAY_VERSION="${XRAY_VERSION:-v26.12.22}"
XRAY_FALLBACK="${XRAY_FALLBACK:-v26.11.9}"
mkdir -p "$ASSETS"

# ---- sing-box: newest stable (GitHub "latest" redirect), then fall back to 1.14.x / 1.13.x / 1.12.x ----
latest="$(curl -fsSIL --http1.1 --retry 3 -o /dev/null -w '%{url_effective}' https://github.com/SagerNet/sing-box/releases/latest | sed -n 's#.*/tag/v\(.*\)#\1#p')"
SB_VER=""
for v in $latest $(seq 30 -1 0 | sed 's/^/1.14./') $(seq 30 -1 0 | sed 's/^/1.13./') $(seq 30 -1 0 | sed 's/^/1.12./'); do
  [ -n "$v" ] || continue
  if "${C[@]}" -r 0-0 -o /dev/null "$SB/v$v/sing-box-$v-linux-arm64.tar.gz"; then SB_VER="$v"; break; fi
done
[ -n "$SB_VER" ] || { echo "no sing-box release found"; exit 1; }
echo "sing-box release used: v$SB_VER (latest tag: ${latest:-unknown})"
echo "xray: $XRAY_VERSION (fallback $XRAY_FALLBACK)"

# fetch_abi <abi> <sing-box arch name> <xray zip names...>
fetch_abi() {
  local abi="$1" arch="$2"; shift 2
  local out="$ROOT/$abi"; mkdir -p "$out"
  local d="$TMP/$abi"; mkdir -p "$d/sb" "$d/x"

  echo "== $abi: sing-box =="
  local os
  for os in android linux; do
    if "${C[@]}" -o "$d/sb.tgz" "$SB/v$SB_VER/sing-box-$SB_VER-$os-$arch.tar.gz" && tar xzf "$d/sb.tgz" -C "$d/sb"; then
      cp "$(find "$d/sb" -type f -name sing-box | head -1)" "$out/libsingbox.so" && echo "ok: $os-$arch" && break
    fi
  done
  [ -f "$out/libsingbox.so" ] || echo "WARN: sing-box missing for $abi"

  echo "== $abi: xray =="
  local x base
  for x in "$@"; do
    for base in "https://github.com/XTLS/Xray-core/releases/download/$XRAY_VERSION" "https://github.com/XTLS/Xray-core/releases/download/$XRAY_FALLBACK"; do
      if "${C[@]}" -o "$d/x.zip" "$base/$x" && unzip -o -q "$d/x.zip" -d "$d/x" && [ -f "$d/x/xray" ]; then
        cp "$d/x/xray" "$out/libxray.so" && echo "ok: $base/$x"
        [ -f "$d/x/geoip.dat" ] && [ ! -f "$ASSETS/geoip.dat" ] && cp "$d/x/geoip.dat" "$d/x/geosite.dat" "$ASSETS/" 2>/dev/null
        break 2
      fi
    done
  done
  [ -f "$out/libxray.so" ] || echo "WARN: xray missing for $abi"
  chmod 755 "$out"/libsingbox.so "$out"/libxray.so 2>/dev/null || true
}

fetch_abi arm64-v8a   arm64 Xray-android-arm64-v8a.zip Xray-linux-arm64-v8a.zip
fetch_abi armeabi-v7a armv7 Xray-linux-arm32-v7a.zip
fetch_abi x86_64      amd64 Xray-linux-64.zip

# the main ABI must be complete
[ -f "$ROOT/arm64-v8a/libsingbox.so" ] && [ -f "$ROOT/arm64-v8a/libxray.so" ] || { echo "arm64 cores missing - aborting"; exit 1; }
ls -la "$ROOT"/* "$ASSETS" 2>/dev/null
