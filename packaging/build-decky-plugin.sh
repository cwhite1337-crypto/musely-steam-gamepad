#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT/build"
STAGE="$OUT/musely-gamepad-decky"

rm -rf "$STAGE"
mkdir -p "$STAGE/bridge"
cp "$ROOT/decky-plugin/plugin.json" "$ROOT/decky-plugin/main.py" "$STAGE/"
cp -R "$ROOT/decky-plugin/dist" "$STAGE/"
cp "$ROOT/VERSION" "$STAGE/"
cp "$ROOT/bridge/"*.py "$STAGE/bridge/"

if [[ ! -f "$STAGE/dist/index.js" ]]; then
  echo "Build decky-plugin first with pnpm install && pnpm build" >&2
  exit 1
fi

mkdir -p "$OUT"
(cd "$STAGE" && zip -qr "$OUT/MuselyGamepad-Decky.zip" .)
echo "Created $OUT/MuselyGamepad-Decky.zip"
