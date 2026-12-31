#!/usr/bin/env bash
# Remove the Musely bridge installed by install-linux.sh.
set -euo pipefail

systemctl --user disable --now musely-bridge.service 2>/dev/null || true
rm -f "${HOME}/.config/systemd/user/musely-bridge.service"
kill "$(cat "${HOME}/.local/state/musely/bridge.pid" 2>/dev/null)" 2>/dev/null || true
rm -f "${HOME}/.config/autostart/musely-steam-bridge.desktop" \
      "${HOME}/.local/bin/musely-steam-bridge"
rm -rf "${HOME}/.local/share/musely-gamepad"
echo "Musely bridge removed. Pairing data and logs remain in ~/.local/state/musely and ~/.config/musely-gamepad."
echo "To also remove the uinput rule: sudo rm /etc/udev/rules.d/60-musely-uinput.rules /etc/modules-load.d/musely-uinput.conf"
