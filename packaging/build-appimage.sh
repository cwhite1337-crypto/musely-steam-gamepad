#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
version="$(cat "$root/VERSION")"
appdir="$root/build/MuselyGamepad.AppDir"
rm -rf "$appdir"
mkdir -p "$appdir/usr/bin" "$appdir/usr/share/applications"

cp "$root/linux-client/musely_client.py" "$appdir/usr/bin/musely-gamepad"
chmod +x "$appdir/usr/bin/musely-gamepad"
cp "$root/linux-client/MuselyGamepad.desktop" \
  "$appdir/usr/share/applications/MuselyGamepad.desktop"
cp "$root/linux-client/MuselyGamepad.desktop" "$appdir/MuselyGamepad.desktop"
sed -i "s#Exec=musely-gamepad#Exec=musely-gamepad#" \
  "$appdir/MuselyGamepad.desktop"

cat > "$appdir/AppRun" <<'EOF'
#!/usr/bin/env bash
exec python3 "$APPDIR/usr/bin/musely-gamepad" "$@"
EOF
chmod +x "$appdir/AppRun"

if ! command -v appimagetool >/dev/null 2>&1; then
  echo "appimagetool is required to finish the AppImage build." >&2
  echo "The AppDir was created at: $appdir" >&2
  exit 1
fi

appimagetool "$appdir" "$root/build/MuselyGamepad-x86_64-v${version}.AppImage"
