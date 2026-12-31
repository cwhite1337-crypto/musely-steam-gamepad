#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
version="$(cat "$root/VERSION")"
name="MuselyCompanion-SteamDeck-v${version}"
staging="$root/build/$name"

rm -rf "$staging"
mkdir -p "$staging"
cp -r "$root/linux-client" "$staging/linux-client"
cp "$root/packaging/steamdeck/install.sh" "$staging/install.sh"
cp "$root/assets/branding/musely-logo.png" "$staging/musely-logo.png"
cp "$root/docs/quickstart.md" "$staging/QUICKSTART.md"
chmod +x "$staging/install.sh"
tar -C "$root/build" -czf "$root/build/$name.tar.gz" "$name"
echo "$root/build/$name.tar.gz"
