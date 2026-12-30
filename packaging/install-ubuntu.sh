#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INSTALL_DIR="${HOME}/.local/share/musely-gamepad"
STATE_DIR="${HOME}/.local/state/musely"
VENV="${INSTALL_DIR}/.venv"

if [[ ! -f "$ROOT/packaging/ubuntu-packages.txt" ]]; then
  echo "Run this script from the extracted Musely bundle." >&2
  exit 1
fi

sudo apt-get update
sudo xargs -a "$ROOT/packaging/ubuntu-packages.txt" apt-get install -y

mkdir -p "$INSTALL_DIR" "$STATE_DIR" "${HOME}/.local/bin" "${HOME}/.config/autostart"
rm -rf "$INSTALL_DIR/bridge" "$INSTALL_DIR/linux-client" "$INSTALL_DIR/docs"
cp -a "$ROOT/bridge" "$ROOT/linux-client" "$ROOT/docs" "$INSTALL_DIR/"
cp "$ROOT/README.md" "$ROOT/VERSION" "$INSTALL_DIR/"

python3 -m venv --system-site-packages "$VENV"
"$VENV/bin/python" -m pip install --upgrade pip
"$VENV/bin/python" -m pip install -r "$INSTALL_DIR/bridge/requirements.txt"

cat > "${HOME}/.local/bin/musely-steam-bridge" <<EOF
#!/usr/bin/env bash
set -euo pipefail
APP="$INSTALL_DIR"
PYTHON="$VENV/bin/python"
LOG="$STATE_DIR/bridge.log"
PIDFILE="$STATE_DIR/bridge.pid"
mkdir -p "$STATE_DIR"
while pgrep -u "\$USER" -f "steamrt64/steam|steam.sh|/usr/bin/steam" >/dev/null 2>&1; do
  if [[ ! -f "\$PIDFILE" ]] || ! kill -0 "\$(cat "\$PIDFILE")" 2>/dev/null; then
    XDG_RUNTIME_DIR="\${XDG_RUNTIME_DIR:-/run/user/\$(id -u)}" \
    WAYLAND_DISPLAY="\${WAYLAND_DISPLAY:-wayland-0}" \
      "\$PYTHON" "\$APP/bridge/server.py" >>"\$LOG" 2>&1 &
    echo \$! >"\$PIDFILE"
  fi
  sleep 10
done
if [[ -f "\$PIDFILE" ]]; then
  kill "\$(cat "\$PIDFILE")" 2>/dev/null || true
  rm -f "\$PIDFILE"
fi
EOF
chmod +x "${HOME}/.local/bin/musely-steam-bridge"

cat > "${HOME}/.config/autostart/musely-steam-bridge.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Musely Steam Bridge
Comment=Start Musely while Steam is running
Exec=$HOME/.local/bin/musely-steam-bridge
Terminal=false
X-GNOME-Autostart-enabled=true
EOF

sudo ufw allow from 192.168.10.0/24 to any port 38127 proto udp
sudo ufw allow from 192.168.10.0/24 to any port 38128 proto tcp
sudo ufw allow from 192.168.10.0/24 to any port 38129 proto tcp
sudo ufw allow from 192.168.10.0/24 to any port 38130 proto udp

echo "Musely Ubuntu host installed at $INSTALL_DIR"
echo "Log in again or run: nohup \"$HOME/.local/bin/musely-steam-bridge\" >/dev/null 2>&1 &"
