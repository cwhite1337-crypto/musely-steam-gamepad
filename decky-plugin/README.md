# Musely Gamepad Decky plugin

This optional Steam Deck integration adds Musely to Steam's Quick Access menu.
It starts the existing Musely bridge when Decky loads with Steam, stops the
bridge when the plugin unloads, and displays the pairing code. It does not
install a persistent system service or replace Steam, Sunshine, Moonlight, or
the Steam streaming path.

The release packaging step copies `bridge/` into the plugin bundle so the
plugin uses the same bridge implementation as the standalone Linux client.

This is a Decky Loader plugin, not an official Steam client plugin. Decky
Loader and its plugins may require updates after SteamOS updates.
