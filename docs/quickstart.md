# Quickstart

Five minutes, one Wi-Fi network, no accounts. By the end your phone will be a
second screen for Steam and a Wi-Fi controller for your PC.

> Musely is a **v0.2.6 pre-release**. It works on the hardware listed in
> [Tested on](../README.md#tested-on), and it needs more testing everywhere
> else. Please read [security.md](security.md) once before you start.

## What you need

- A PC, SteamOS machine or Steam Deck that runs Steam. This is the **host**.
- An Android phone (Android 8.1 or newer) on the **same Wi-Fi network** as the host.
- Optional: any controller that plugs into or pairs with the phone.

## 1. Install the bridge on the host

The bridge is a small background service on the machine running Steam. It
receives input from the phone and shows your Steam profile, games and stats.

Grab the right file from the
[latest release](https://github.com/cwhite1337-crypto/musely-steam-gamepad/releases)
and verify it against `SHA256SUMS.txt`.

**Ubuntu, Debian, Fedora, Arch, CachyOS, SteamOS (desktop mode) and other Linux**

```bash
tar xzf MuselyBridge-Linux-x86_64-v*.tar.gz
cd MuselyBridge-Linux-x86_64
./packaging/install-linux.sh
```

The installer detects your distribution, installs what it needs, sets up
virtual-controller permission (`uinput`, which asks for `sudo` once) and starts
the bridge at login. On Ubuntu you can also run `./packaging/install-ubuntu.sh`. To
remove everything later, run `./packaging/uninstall-linux.sh`.

On SteamOS, switch to Desktop Mode first. SteamOS has a read-only root
filesystem, so the installer keeps everything in your home folder.

**Windows 10 and 11**

Run `MuselyBridge-Windows-Setup-v*.exe`. It installs the bridge, adds a
startup entry, opens the firewall ports on private networks, and installs the
ViGEmBus driver that lets Windows see a virtual Xbox controller.
The Windows build has not been tested on real hardware yet; reports are very
welcome.

## 2. Install the app on your phone

Download `MuselyCompanion-Android-v*.apk` from the same release page and open
it. Android will ask you to allow installs from your browser or files app, which
is normal for apps that are not from the Play Store.

The app updates itself afterwards: **Options -> Check for updates**.

## 3. Pair your phone

Pairing links one phone to the bridge. You do it once per phone. Both devices
must be on the same Wi-Fi network.

**On the PC**

1. Find the Musely icon in the system tray (the row of small icons by the
   clock). On Windows the tray icon is not available yet; use the bridge window.
2. Right-click it and look at the top line: **Pairing code: 123456**. Click that
   line to show the code in a large window, or choose **Copy pairing code**.

**On the phone**

3. Open Musely and tap **FIND BRIDGE**. Your PC's name appears and its address
   is filled in. If it is not found, type the PC's IP address yourself.
4. Type the six-digit code and tap **PAIR**.
5. The Home screen opens. The **BRIDGE** pill at the bottom turns green. You are
   done.

Good to know:

- The code changes whenever the bridge restarts, so always read the current one.
- **No tray icon?** On Ubuntu and Debian run
  `sudo apt install gir1.2-ayatanaappindicator3-0.1` and log out and in again
  (or run `systemctl --user restart musely-bridge`). On GNOME you also need the
  "AppIndicator" extension. Without a tray, read the code from
  `~/.local/state/musely/bridge.log` (Linux) or the bridge window (Windows).
- **Several phones?** Pair each one the same way. Then right-click the tray
  icon, open **Controllers** and choose Player 1-4 for each phone. Each player
  gets their own virtual controller in Steam.
- **Phone not found or "Wrong code"?** Check both devices are on the same
  network, that the bridge is running (`systemctl --user status musely-bridge` on
  Linux), that the firewall allows ports 38127-38131, and that you typed the
  newest code.

## 4. Use it

- **Home** has the Steam menu, screenshots, instant replay and guides.
- **Games** lists what is installed on the host, with the art Steam already
  downloaded. Tap a game to launch it.
- **Performance** shows live temperatures and load. For FPS see
  [performance.md](performance.md).
- **Gameplay** (the green button) turns the phone into a controller surface:
  - a **STEAM** button for the Steam menu, an **OVERLAY** toggle, an on-screen
    **keyboard**, screenshots, guides, replay and a performance strip;
  - **mouse** and **scroll** trackpads (tap to click, tap and hold to drag);
  - plug a controller into the phone and it drives a virtual Xbox pad on the
    host, so Steam Input sees it as a normal controller.
- **Options** (the gear) holds updates, pad speed, dead zone, haptics, which
  quick keys appear, and more.

The navigation bar is hidden for a clean screen. Swipe with **two fingers** to
bring it back for a few seconds.

## Steam Deck companion

If you want a Deck as the second screen, download
`MuselyCompanion-SteamDeck-v*.tar.gz` and run `./install.sh` in Desktop Mode.
It is a lighter GTK client than the Android app.

## Troubleshooting

| Problem | Try this |
| --- | --- |
| Phone cannot find the bridge | Both devices on the same Wi-Fi? Guest networks and "client isolation" block discovery. Type the IP address instead. |
| Pairing code rejected | The code rotates on restart and after repeated wrong tries. Read the newest one from the log. |
| Controller does nothing in games | On Linux, log out and back in once after install so the `uinput` permission applies. |
| Windows firewall prompt | Allow it on **private** networks. |
| FPS shows a dash | Expected without MangoHud. See [performance.md](performance.md). |
| App will not update | Updates need the same signing key. If you installed a build from somewhere other than the releases page, uninstall it first. |

Still stuck? [Open an issue](https://github.com/cwhite1337-crypto/musely-steam-gamepad/issues)
with your host OS, phone model and the last lines of the bridge log (remove
anything you would not post publicly).
