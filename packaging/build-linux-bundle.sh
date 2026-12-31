#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
version="$(cat "$root/VERSION")"
output="$root/build/MuselyBridge-Linux-x86_64-v${version}.tar.gz"
staging="$root/build/MuselyBridge-Linux-x86_64"

rm -rf "$staging"
mkdir -p "$staging/packaging"
cp -r "$root/linux-client" "$staging/linux-client"
cp -r "$root/bridge" "$staging/bridge"
cp -r "$root/docs" "$staging/docs"
rm -rf "$staging/docs/images"
cp "$root/README.md" "$root/VERSION" "$staging/"
cp "$root/packaging/install-linux.sh" "$root/packaging/install-ubuntu.sh" \
   "$root/packaging/uninstall-linux.sh" "$staging/packaging/"
cp "$root/docs/quickstart.md" "$staging/QUICKSTART.md"
chmod +x "$staging"/packaging/*.sh
find "$staging" -name __pycache__ -type d -prune -exec rm -rf {} +
tar -C "$root/build" -czf "$output" "$(basename "$staging")"
echo "$output"
