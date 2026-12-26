# Controller mapping compatibility

Musely uses one normalized control vocabulary across Android, iOS, and Linux:
buttons such as `a`, `b`, `x`, `y`, `l`, `r`, `zl`, `zr`, `plus`, and `minus`,
and axes named `left_x`, `left_y`, `right_x`, and `right_y`.

## SDL Game Controller Database

The best open-source compatibility source for physical controllers is
[SDL_GameControllerDB](https://github.com/mdqinc/SDL_GameControllerDB). It is
a community-maintained database of controller GUIDs and standard SDL mappings,
covering Linux, Windows, macOS, Android, and iOS. The database is distributed
under the zlib license.

When Musely adds native Linux controller input, the preferred implementation
is to use SDL3's Gamepad API and load the current SDL mapping database rather
than creating a second proprietary mapping table. This also matches the
approach used by Cemu's SDL input provider.

The mapping database should be treated as an updateable data dependency, not
copied permanently into the bridge. That keeps new GameSir, Backbone, 8BitDo,
Xbox, PlayStation, and other controller mappings available without rebuilding
the application.

## Other useful references

- **SDL3 Gamepad API:** cross-platform normalized buttons, axes, sensors, and
  rumble with a zlib license.
- **Cemu SDL provider:** demonstrates enabling SDL sensors, normalizing axes,
  and forwarding accelerometer/gyro samples into motion fusion.
- **Cemu DSU provider:** useful reference for an optional Cemuhook/DSU output
  mode, but it is not a general Steam mapping layer.

Musely's current bridge-side aliases, deadzones, and motion fusion are
implemented independently in [`bridge/input_mapping.py`](../bridge/input_mapping.py).
