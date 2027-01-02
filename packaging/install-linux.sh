#!/usr/bin/env bash
# Musely bridge installer for Linux: Ubuntu/Debian, SteamOS, CachyOS/Arch,
# Fedora/Bazzite/Nobara and openSUSE. Run it as your normal user (not root).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
INSTALL_DIR="${HOME}/.local/share/musely-gamepad"
STATE_DIR="${HOME}/.local/state/musely"
VENV="${INSTALL_DIR}/.venv"
PORTS_UDP=(38127 38130)
PORTS_TCP=(38128 38129 38131)
PRIVATE_NETS=(192.168.0.0/16 10.0.0.0/8 172.16.0.0/12)

say() { printf '\n==> %s\n' "$*"; }
warn() { printf 'warning: %s\n' "$*" >&2; }

if [[ "$(id -u)" -eq 0 ]]; then
  echo "Run this installer as your normal user; it asks for sudo when needed." >&2
  exit 1
fi
if [[ ! -d "$ROOT/bridge" ]]; then
  echo "Run this script from the extracted Musely bundle." >&2
  exit 1
fi

# --- detect the distribution family -------------------------------------
family="unknown"
if [[ -r /etc/os-release ]]; then
  # shellcheck disable=SC1091
  . /etc/os-release
  ids=" ${ID:-} ${ID_LIKE:-} "
  case "$ids" in
    *" steamos "*|*" holo "*) family="steamos" ;;
    *" arch "*|*" cachyos "*|*" manjaro "*|*" endeavouros "*) family="arch" ;;
    *" debian "*|*" ubuntu "*) family="debian" ;;
    *" fedora "*|*" rhel "*|*" bazzite "*|*" nobara "*) family="fedora" ;;
    *" suse "*|*" opensuse "*) family="suse" ;;
  esac
fi
say "Detected: ${PRETTY_NAME:-unknown Linux} (family: $family)"

# --- system packages -----------------------------------------------------
install_packages() {
  case "$family" in
    debian)
      sudo apt-get update
      sudo apt-get install -y ca-certificates procps python3 python3-pip python3-venv
      sudo apt-get install -y python3-gi gir1.2-gtk-3.0 gir1.2-ayatanaappindicator3-0.1 wtype xdotool ffmpeg ||
        warn "some optional packages were not installed"
      ;;
    arch)
      sudo pacman -S --needed --noconfirm python python-pip procps-ng
      sudo pacman -S --needed --noconfirm python-gobject gtk3 wtype xdotool ffmpeg ||
        warn "some optional packages were not installed"
      ;;
    fedora)
      sudo dnf install -y python3 python3-pip procps-ng
      sudo dnf install -y python3-gobject gtk3 wtype xdotool ffmpeg-free ||
        warn "some optional packages were not installed"
      ;;
    suse)
      sudo zypper --non-interactive install python3 python3-pip procps
      sudo zypper --non-interactive install python3-gobject gtk3 wtype xdotool ffmpeg ||
        warn "some optional packages were not installed"
      ;;
    steamos)
      echo "SteamOS has a read-only system image; using Python from the system and a user venv."
      ;;
    *)
      warn "Unknown distribution: install python3, pip, venv and (optionally) xdotool/wtype yourself."
      ;;
  esac
}
if [[ "${MUSELY_SKIP_PACKAGES:-0}" != "1" ]]; then
  say "Installing system packages"
  install_packages
fi

command -v python3 >/dev/null || { echo "python3 is required." >&2; exit 1; }

# --- application files ---------------------------------------------------
say "Installing Musely to $INSTALL_DIR"
mkdir -p "$INSTALL_DIR" "$STATE_DIR" "${HOME}/.local/bin" "${HOME}/.config/autostart"
rm -rf "$INSTALL_DIR/bridge" "$INSTALL_DIR/linux-client" "$INSTALL_DIR/docs"
cp -a "$ROOT/bridge" "$INSTALL_DIR/"
[[ -d "$ROOT/linux-client" ]] && cp -a "$ROOT/linux-client" "$INSTALL_DIR/"
[[ -d "$ROOT/docs" ]] && cp -a "$ROOT/docs" "$INSTALL_DIR/"
cp "$ROOT/README.md" "$ROOT/VERSION" "$INSTALL_DIR/" 2>/dev/null || true

python3 -m venv --system-site-packages "$VENV"
"$VENV/bin/python" -m pip install --upgrade pip
"$VENV/bin/python" -m pip install -r "$INSTALL_DIR/bridge/requirements.txt"

# --- launcher: runs the bridge while Steam is running --------------------
cat > "${HOME}/.local/bin/musely-steam-bridge.new" <<EOF
#!/usr/bin/env bash
set -u
APP="$INSTALL_DIR"
PYTHON="$VENV/bin/python"
LOG="$STATE_DIR/bridge.log"
PIDFILE="$STATE_DIR/bridge.pid"
mkdir -p "$STATE_DIR"
# Autostart, the user service and the installer may all launch this; only one may run.
exec 9>"$STATE_DIR/launcher.lock"
flock -n 9 || exit 0
steam_running() { pgrep -u "\$USER" -x steam >/dev/null 2>&1 || pgrep -u "\$USER" -f "steamwebhelper|steamrt64/steam" >/dev/null 2>&1; }
while true; do
  if steam_running; then
    if [[ ! -f "\$PIDFILE" ]] || ! kill -0 "\$(cat "\$PIDFILE")" 2>/dev/null; then
      XDG_RUNTIME_DIR="\${XDG_RUNTIME_DIR:-/run/user/\$(id -u)}" \\
      WAYLAND_DISPLAY="\${WAYLAND_DISPLAY:-wayland-0}" \\
        "\$PYTHON" "\$APP/bridge/server.py" >>"\$LOG" 2>&1 &
      echo \$! >"\$PIDFILE"
    fi
  elif [[ -f "\$PIDFILE" ]]; then
    kill "\$(cat "\$PIDFILE")" 2>/dev/null || true
    rm -f "\$PIDFILE"
  fi
  sleep 10
done
EOF
chmod +x "${HOME}/.local/bin/musely-steam-bridge.new"
# Swap in place: the old launcher may be running, and editing a live script corrupts it.
mv -f "${HOME}/.local/bin/musely-steam-bridge.new" "${HOME}/.local/bin/musely-steam-bridge"

cat > "${HOME}/.config/autostart/musely-steam-bridge.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Musely Steam Bridge
Comment=Start the Musely bridge while Steam is running
Exec=${HOME}/.local/bin/musely-steam-bridge
Terminal=false
X-GNOME-Autostart-enabled=true
EOF

# A user service also covers SteamOS Game Mode, where desktop autostart is skipped.
if command -v systemctl >/dev/null && systemctl --user show-environment >/dev/null 2>&1; then
  mkdir -p "${HOME}/.config/systemd/user"
  cat > "${HOME}/.config/systemd/user/musely-bridge.service" <<EOF
[Unit]
Description=Musely Steam bridge

[Service]
ExecStart=${HOME}/.local/bin/musely-steam-bridge
Restart=on-failure

[Install]
WantedBy=default.target
EOF
  systemctl --user daemon-reload
  systemctl --user enable --now musely-bridge.service ||
    warn "could not enable the user service; the autostart entry will start it at login"
fi

# Updates run without a terminal and the permissions below already exist.
if [[ "${MUSELY_UPDATE:-0}" != "1" ]]; then
# --- virtual gamepad, mouse and keyboard need /dev/uinput ----------------
say "Granting access to /dev/uinput (virtual gamepad, mouse, keyboard)"
sudo tee /etc/modules-load.d/musely-uinput.conf >/dev/null <<< "uinput"
sudo tee /etc/udev/rules.d/60-musely-uinput.rules >/dev/null <<'EOF'
KERNEL=="uinput", SUBSYSTEM=="misc", TAG+="uaccess", OPTIONS+="static_node=uinput"
EOF
sudo modprobe uinput || warn "could not load the uinput kernel module"
sudo udevadm control --reload-rules || true
sudo udevadm trigger --name-match=uinput || true
if [[ ! -w /dev/uinput ]] && command -v setfacl >/dev/null; then
  sudo setfacl -m "u:${USER}:rw" /dev/uinput || true
fi
[[ -w /dev/uinput ]] || warn "/dev/uinput is not writable yet; log out and back in, then run: musely-steam-bridge"

# --- firewall: allow the LAN only ----------------------------------------
open_firewall() {
  if command -v ufw >/dev/null && sudo ufw status 2>/dev/null | grep -q "Status: active"; then
    for net in "${PRIVATE_NETS[@]}"; do
      for port in "${PORTS_UDP[@]}"; do sudo ufw allow from "$net" to any port "$port" proto udp; done
      for port in "${PORTS_TCP[@]}"; do sudo ufw allow from "$net" to any port "$port" proto tcp; done
    done
  elif command -v firewall-cmd >/dev/null && sudo firewall-cmd --state >/dev/null 2>&1; then
    for net in "${PRIVATE_NETS[@]}"; do
      for port in "${PORTS_UDP[@]}"; do
        sudo firewall-cmd --permanent --add-rich-rule="rule family=ipv4 source address=$net port port=$port protocol=udp accept"
      done
      for port in "${PORTS_TCP[@]}"; do
        sudo firewall-cmd --permanent --add-rich-rule="rule family=ipv4 source address=$net port port=$port protocol=tcp accept"
      done
    done
    sudo firewall-cmd --reload
  else
    echo "No active ufw or firewalld found; nothing to open."
  fi
}
say "Opening LAN ports 38127-38130"
open_firewall || warn "firewall setup failed; open UDP 38127/38130 and TCP 38128/38129/38131 for your LAN"
fi

if [[ "${MUSELY_UPDATE:-0}" == "1" && -f "$STATE_DIR/bridge.pid" ]]; then
  # The launcher loop starts the new code within ten seconds.
  kill "$(cat "$STATE_DIR/bridge.pid")" 2>/dev/null || true
  # Older bridges left their tray icon behind when stopped.
  sleep 1
  pkill -u "$USER" -f "bridge/tray.py" 2>/dev/null || true
fi
if ! pgrep -u "$USER" -f "bridge/server.py" >/dev/null; then
  nohup "${HOME}/.local/bin/musely-steam-bridge" >/dev/null 2>&1 &
fi

say "Musely bridge installed"
echo "Pairing code and logs: $STATE_DIR/bridge.log"
echo "Next: install the Android companion and pair with that code (see docs/quickstart.md)."
