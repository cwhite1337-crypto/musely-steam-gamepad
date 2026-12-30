#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
version="$(cat "$root/VERSION")"
output="$root/build/MuselyGamepad-Linux-x86_64-v${version}.tar.gz"
staging="$root/build/MuselyGamepad-Linux-x86_64"

rm -rf "$staging"
mkdir -p "$staging"
cp -r "$root/linux-client" "$staging/linux-client"
cp -r "$root/bridge" "$staging/bridge"
cp "$root/README.md" "$root/VERSION" "$staging/"
cp -r "$root/docs" "$staging/docs"
mkdir -p "$staging/packaging"
cp "$root/packaging/ubuntu-packages.txt" "$root/packaging/install-ubuntu.sh" "$staging/packaging/"
chmod +x "$staging/packaging/install-ubuntu.sh"
tar -C "$root/build" -czf "$output" "$(basename "$staging")"
echo "$output"
