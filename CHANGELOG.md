# Changelog

## Unreleased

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
