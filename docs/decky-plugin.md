# Steam Deck integration

Musely includes an optional Decky Loader plugin for Steam Deck and SteamOS.
It adds a Quick Access panel that can:

- launch the bridge automatically with Steam/Decky;
- start and stop the existing Musely bridge;
- show the current pairing code;
- report bridge startup errors and service ports; and
- restart the bridge without touching Sunshine or Moonlight.
- check GitHub for a newer Musely release.

The plugin is intentionally a host-control layer. Sunshine remains responsible
for the game stream, Moonlight remains responsible for the remote-streaming
session, and Musely's capture service remains a separate user-approved
secondary-window stream.

The bridge is not registered as a systemd service. Decky owns its process
lifecycle, so Musely is active only while the Decky plugin is loaded with
Steam. If the bridge was started separately, the plugin detects it and reuses
the existing instance without taking ownership of it.

## Build

The plugin follows the official Decky TypeScript/Python layout:

```bash
cd decky-plugin
pnpm install
pnpm build
cd ..
chmod +x packaging/build-decky-plugin.sh
packaging/build-decky-plugin.sh
```

The resulting ZIP can be installed through Decky Loader's manual plugin
installation flow. The packaging script copies the same bridge implementation
used by the standalone Linux client, avoiding a second controller or gyro
implementation.

Decky Loader is the supported update path for a published plugin. The plugin
also performs a read-only GitHub release check. Steam does not expose an
official cross-platform plugin API, so Musely never edits Steam's installation
or performs an unsafe binary replacement inside Steam.

The Quick Access design is inspired by VoidLink's customizable overlay and
toolbox experience. Musely does not copy VoidLink or Moonlight iOS source code;
see [`../THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).
