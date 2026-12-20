#!/usr/bin/env bash
# Replaces the small bundled country flags with sharp 640 px ones from flagcdn.com (free to use).
# Usage: scripts/fetch-flags.sh <flags directory>
# It NEVER fails the build: a flag that cannot be downloaded simply keeps the bundled picture.
dir="${1:-}"
[ -d "$dir" ] || { echo "flags dir not found: $dir"; exit 0; }

one() {
  f="$1"; cc="$(basename "$f" .webp)"
  tmp="$(mktemp)"
  if curl -fsSL --retry 2 --connect-timeout 10 --max-time 40 -o "$tmp" "https://flagcdn.com/w640/$cc.webp" \
     && [ "$(wc -c < "$tmp")" -gt 400 ] && [ "$(head -c 4 "$tmp")" = "RIFF" ]; then
    chmod 644 "$tmp"; mv "$tmp" "$f"; echo "sharp $cc"
  else
    rm -f "$tmp"; echo "kept  $cc"
  fi
}
export -f one

ls "$dir"/*.webp 2>/dev/null | xargs -P 8 -I{} bash -c 'one {}' || true
echo "--- flags: $(grep -c . <(ls "$dir"/*.webp 2>/dev/null)) files, $(du -sh "$dir" | cut -f1) ---"
exit 0
