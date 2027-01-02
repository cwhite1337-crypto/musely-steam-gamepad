# Changelog

## Unreleased

- Game rumble: games' force-feedback now reaches the phone (encrypted bridge-to-phone channel, Options > Game rumble). The virtual pad supports force feedback.
- Virtual controller now identifies as an Xbox Series X|S controller (was Xbox 360) on Linux.
- Fixed the Steam tile/hotkeys not working on Wayland hosts (they now use the virtual keyboard first).
- Fixed mushy sticks: the dead zone was applied twice and per axis; it is now applied once, radially (default 4%).
- Fixed exiting gameplay mode dropping back to the pairing screen.
- Fixed in-app updates leaving a second tray icon/bridge running.
- Hand-drawn Witcher theme icons.
- Gameplay screen: new GYRO on/off tile (saved, and kept in sync with the footer pill and Options), plus a Steam Controller-style layout: a large centred STEAM button on top, the other keys in a compact grid, and a slimmer header with a small EXIT button.
- Settings > About: a link for game developers to submit map data to the [musely-map-packs](https://github.com/cwhite1337-crypto/musely-map-packs) repo.
- Haptic tap on every button and short interface sounds for clicks and page changes (Options > Interface sounds). The sounds are generated in the app, not Valve's own Steam sounds.
- Themed pixel-art icons (24x24, with outline and shading) for the side tabs and gameplay buttons in all 11 game themes.
- Theme dev kit: themes are now plain files (`assets/themes/<id>/theme.json` + `icons.txt`) instead of Java code. `tools/theme_kit.py` scaffolds, checks, previews and pushes themes to a phone, and CI validates every theme. See [docs/themes.md](docs/themes.md). Drop-in test themes load from the app's `files/themes` folder.

## 0.2.5

- Encrypted transport: the API now runs over HTTPS (port 38131) with a certificate the phone pins, and controller/motion packets are AES-256-GCM encrypted with replay protection. Measured overhead is well under a millisecond. Phones must pair again.
- Battery percentage pill (with a charging indicator) in the status bar.
- Linux tray icon: shows and copies the pairing code, and assigns paired phones to Player 1-4 (each gets its own virtual controller). Needs `gir1.2-ayatanaappindicator3-0.1`.
- Fixed "Playing Proton"/"Playing Steam" shown when no game is running.
- Fixed the Achievements and Options tab labels being swapped, and a stale footer message.
- Fixed a bridge crash at startup (zeroconf blocked the event loop), a double-launch race, and an empty log (the pairing code now appears in it).
- Gallery now also lists the clips and Steam (F12) screenshots stored on the PC, so they survive reinstalling the phone app.
- Clearer pairing instructions in the README and Quickstart.
- Power: fallback chain for Sleep/Reboot; playtime no longer exceeds total.

## 0.2.4

- Navigation regrouped into Home, Library, Social, Tools and Device, with a sub-tab strip.
- Home has a Game Overview card: session time, total playtime, last played and news.
- New Messages tab under Social (unread and online friends; chat is still experimental and off by default).
- New Power tab: Wake PC (Wake-on-LAN), Sleep and Reboot, with confirmations.

## 0.2.3

- Home page now has Achievements and Gallery tiles; "Instant Replay" is now "Clips".

## 0.2.2

- Fixed EXIT GAMEPLAY leaving the phone stuck on the gameplay screen.
- The app reopens after an in-app update (a tap-to-open notification on Android 10+).
- Added an optional Venmo support link in Options and the README.

## 0.2.1

- Redesigned interface: rail navigation, Lucide icons, four color themes.
- Per-game notes with tags, a timer, and a Gallery for screenshots and clips.
- Instant Replay using Steam's rolling recording, a TAKE CLIP button, and a list of Steam clips with playback, rename and download.
- Achievements page per game, a progress bar and live toast in gameplay mode.
- Gameplay mode shows CPU and GPU load and temperature, and has an FPS tile that toggles Steam's performance monitor (Ctrl+F10).
- New authenticated bridge endpoints: `/api/achievements`, `/api/clips*`, `/api/replay/*`.
- Windows bridge builds are paused for this release; the Linux bridge is the supported one.
- Screenshots in the docs are now masked with `tools/mask_screenshot.py`.

## 0.2.0

- First public pre-release.
