# Sunshine and Moonlight compatibility

Musely is designed to run alongside Sunshine and Moonlight. It does not
replace, proxy, or modify the remote-streaming session.

## Network separation

Musely's default ports are separate from Sunshine's standard ports:

| Service | Default ports |
| --- | --- |
| Musely controller UDP | `38127/udp` |
| Musely capture HTTP | `38128/tcp` |
| Musely pairing HTTP | `38129/tcp` |
| Sunshine streaming/control | `47984-48010` range, including `47989`, `47990`, and `48010` |

The bridge, capture server, and Sunshine can therefore run on the same Ubuntu
or SteamOS host without a port collision. Keep the Musely ports reachable only
on the trusted LAN, just like the Sunshine web interface.

## Capture behavior

Musely's capture service uses the desktop ScreenCast portal and captures only
the window explicitly selected by the user. When prompted, select the
secondary game window intended for the phone or controller display. Do not
select the Sunshine desktop stream, the Moonlight client window, or the main
game window unless that is intentionally what should appear on the companion
screen.

Musely's MJPEG stream is sent directly to the companion client; it is not
added to or re-encoded into the Sunshine stream. Closing Musely or losing its
capture connection does not stop the Moonlight game stream.

The bridge does not print individual controller or gyro packets. This avoids
high-rate input traffic creating unnecessary terminal I/O or CPU contention
with Sunshine's encoder. `--verbose` is available for a once-per-second packet
rate when diagnosing input, but it remains rate-limited.

## Input behavior

Release 0.1 sends paired controller and gyro packets to the Musely bridge. It
does not create a virtual controller or intercept Sunshine/Moonlight input.
The existing Moonlight controller path remains independent. Future Steam Input
or `uinput` support must use a separate named virtual device so it cannot
replace or duplicate the Moonlight device accidentally.

## Recommended setup

1. Start Sunshine and verify the normal Moonlight game stream first.
2. Start the Musely bridge on the same host.
3. Pair the phone or Linux test client using the Musely code.
4. Start the capture service and select only the intended secondary window.
5. Connect Moonlight to the game and Musely to the bridge.

If a custom Sunshine configuration uses ports outside its defaults, Musely's
bridge ports can be changed with `--port` and `--http-port`, and the capture
service port can be changed with its `--http-port` option. Clients in release
0.1 expect the documented defaults.
