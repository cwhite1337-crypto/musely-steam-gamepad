# Secondary display capture

The first secondary-screen feature targets a real desktop window created by a
game, launcher, guide, or utility. The gamepad app displays that window while
the main game remains on the primary display.

## Behavior

1. The bridge detects the active Steam game.
2. The user selects a visible secondary window the first time.
3. The bridge stores a capture rule for that game, using a stable window
   identifier when available and a title/class fallback when necessary.
4. When the matching window appears again, the bridge requests a Wayland
   ScreenCast stream and sends the video to the connected phone.
5. The phone can show, hide, pause, or maximize the captured window.

Capture requires user approval through the desktop's ScreenCast portal. The
bridge must not silently capture unrelated windows.

## Platform strategy

- Wayland: XDG Desktop Portal ScreenCast plus PipeWire.
- X11 fallback: compositor/window capture through the available desktop
  capture backend.
- Hyprland: use its portal backend for the selection flow and compositor
  metadata for matching.

The first implementation exposes a low-latency MJPEG stream for simple client
integration. Input remains separate from video so controller events do not
wait behind video frames. A hardware-encoded H.264 path can replace MJPEG
after the end-to-end behavior is proven.

## Not generic

If a game draws its map or inventory inside its main framebuffer, it is not a
separate window and cannot be extracted generically. That case belongs to a
future region-capture mode or a game-specific integration.
