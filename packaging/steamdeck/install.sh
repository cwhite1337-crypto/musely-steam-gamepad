#!/usr/bin/env bash
# Install the Musely companion on a Steam Deck (Desktop Mode).
# The Deck then works as a second screen for a Steam PC running the Musely bridge.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="${HOME}/.local/share/musely-companion"
ICON_DIR="${HOME}/.local/share/icons/hicolor/256x256/apps"
APPS_DIR="${HOME}/.local/share/applications"

if [[ ! -f "$ROOT/linux-client/musely_client.py" ]]; then
  echo "Run this script from the extracted Musely Steam Deck companion folder." >&2
  exit 1
fi
if ! python3 -c "import gi; gi.require_version('Gtk', '3.0')" 2>/dev/null; then
  echo "Python GTK 3 bindings (PyGObject) are missing. Update SteamOS and try again." >&2
  exit 1
fi

mkdir -p "$APP_DIR" "$ICON_DIR" "$APPS_DIR"
rm -rf "$APP_DIR/linux-client"
cp -a "$ROOT/linux-client" "$APP_DIR/"
[[ -f "$ROOT/musely-logo.png" ]] && cp "$ROOT/musely-logo.png" "$ICON_DIR/musely-gamepad.png"

cat > "$APPS_DIR/musely-companion.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Musely Companion
Comment=Second screen and controller for a Steam PC running the Musely bridge
Exec=python3 ${APP_DIR}/linux-client/musely_client.py
Icon=musely-gamepad
Categories=Game;Utility;
Terminal=false
EOF
chmod +x "$APPS_DIR/musely-companion.desktop"
update-desktop-database "$APPS_DIR" 2>/dev/null || true

echo "Musely Companion installed."
echo "Open it from the application menu, or in Steam: Add a Non-Steam Game > Musely Companion."
echo "Then enter your PC's IP address and the pairing code from the bridge log."
