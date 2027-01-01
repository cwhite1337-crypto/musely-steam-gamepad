#!/usr/bin/env python3
"""Capture one approved Wayland window and expose it as an MJPEG stream."""

from __future__ import annotations

import argparse
from collections import deque
import io
import json
import secrets
import shutil
import subprocess
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import parse_qs, urlparse

import gi

gi.require_version("Gst", "1.0")
from gi.repository import Gio, GLib, Gst
from PIL import Image

import auth
import secure


PORTAL_BUS = "org.freedesktop.portal.Desktop"
PORTAL_PATH = "/org/freedesktop/portal/desktop"
PORTAL_IFACE = "org.freedesktop.portal.ScreenCast"
REQUEST_IFACE = "org.freedesktop.portal.Request"
PROFILE_DIR = Path.home() / ".config" / "musely-gamepad"
PROFILE_FILE = PROFILE_DIR / "capture-profiles.json"


class CaptureError(RuntimeError):
    """Raised when the desktop portal or capture pipeline fails."""


class LatestFrame:
    def __init__(self) -> None:
        self._condition = threading.Condition()
        self._jpeg: bytes | None = None

    def set(self, jpeg: bytes) -> None:
        with self._condition:
            self._jpeg = jpeg
            self._condition.notify_all()

    def get(self) -> bytes | None:
        with self._condition:
            return self._jpeg


class ReplayBuffer:
    """Keep a short JPEG ring and encode requested clips with ffmpeg."""

    def __init__(self, seconds: int = 30, fps: int = 15) -> None:
        self.seconds = seconds
        self.fps = fps
        self._frames: deque[tuple[float, bytes]] = deque(maxlen=seconds * fps)
        self._lock = threading.Lock()
        self._last_frame_at = 0.0
        self._paused = False
        self._position = 0.0

    def add(self, jpeg: bytes) -> None:
        now = time.monotonic()
        with self._lock:
            if now - self._last_frame_at < 1.0 / self.fps:
                return
            self._frames.append((now, jpeg))
            self._last_frame_at = now

    def status(self) -> dict[str, Any]:
        with self._lock:
            duration = 0.0
            if len(self._frames) > 1:
                duration = self._frames[-1][0] - self._frames[0][0]
            return {
                "ready": bool(self._frames),
                "duration": round(duration, 2),
                "max_duration": self.seconds,
                "fps": self.fps,
                "paused": self._paused,
                "position": self._position,
            }

    def set_state(self, paused: bool, position: float | None = None) -> dict[str, Any]:
        with self._lock:
            self._paused = paused
            if position is not None:
                self._position = max(0.0, min(float(position), self.seconds))
        return self.status()

    def export(self, seconds: float | None = None) -> bytes:
        if not shutil.which("ffmpeg"):
            raise RuntimeError("ffmpeg is required for replay export")
        with self._lock:
            frames = list(self._frames)
        if not frames:
            raise RuntimeError("replay buffer is empty")
        requested = max(1.0, min(float(seconds or self.seconds), self.seconds))
        cutoff = frames[-1][0] - requested
        selected = [jpeg for timestamp, jpeg in frames if timestamp >= cutoff]
        if len(selected) < 2:
            raise RuntimeError("replay buffer does not contain enough frames")
        process = subprocess.run(
            [
                "ffmpeg", "-hide_banner", "-loglevel", "error",
                "-f", "image2pipe", "-vcodec", "mjpeg",
                "-framerate", str(self.fps), "-i", "pipe:0",
                "-an", "-c:v", "libx264", "-pix_fmt", "yuv420p",
                "-movflags", "frag_keyframe+empty_moov",
                "-f", "mp4", "pipe:1",
            ],
            input=b"".join(selected),
            capture_output=True,
            timeout=30,
            check=False,
        )
        if process.returncode != 0 or not process.stdout:
            detail = process.stderr.decode(errors="replace").strip()
            raise RuntimeError(detail or "ffmpeg could not encode replay")
        return process.stdout


class StreamHandler(BaseHTTPRequestHandler):
    frame = LatestFrame()
    replay = ReplayBuffer()
    require_pairing = True

    def _authorized(self) -> bool:
        if not self.require_pairing or auth.is_loopback(self.client_address[0]):
            return True
        if auth.is_paired(auth.bearer_token(self.headers)):
            return True
        self._json(401, {"error": "unauthorized"})
        return False

    def _json(self, status: int, payload: dict[str, Any]) -> None:
        body = json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self) -> None:
        if not self._authorized():
            return
        parsed = urlparse(self.path)
        if parsed.path == "/replay/status":
            self._json(200, self.replay.status())
            return
        if parsed.path in ("/replay/playback", "/replay/export"):
            try:
                body = self.replay.export(parse_qs(parsed.query).get("seconds", [None])[0])
            except (RuntimeError, ValueError, subprocess.SubprocessError) as error:
                self._json(404, {"error": "replay_not_available", "detail": str(error)})
                return
            self.send_response(200)
            self.send_header("Content-Type", "video/mp4")
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(body)
            return
        if parsed.path != "/capture.mjpg":
            self.send_error(404)
            return

        self.send_response(200)
        self.send_header("Cache-Control", "no-cache, no-store")
        self.send_header("Pragma", "no-cache")
        self.send_header("Content-Type", "multipart/x-mixed-replace; boundary=frame")
        self.end_headers()

        try:
            while True:
                jpeg = self.frame.get()
                if jpeg is None:
                    time.sleep(0.05)
                    continue
                self.wfile.write(b"--frame\r\n")
                self.wfile.write(b"Content-Type: image/jpeg\r\n")
                self.wfile.write(f"Content-Length: {len(jpeg)}\r\n\r\n".encode())
                self.wfile.write(jpeg)
                self.wfile.write(b"\r\n")
                self.wfile.flush()
                time.sleep(0.04)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_POST(self) -> None:
        if not self._authorized():
            return
        if self.path != "/replay/state":
            self._json(404, {"error": "not_found"})
            return
        try:
            size = min(int(self.headers.get("Content-Length", "0")), 4096)
            request = json.loads(self.rfile.read(size) or b"{}")
            paused = bool(request.get("paused", False))
            position = request.get("position")
            self._json(200, self.replay.set_state(paused, position))
        except (ValueError, TypeError, AttributeError, json.JSONDecodeError):
            self._json(400, {"error": "invalid_request"})

    def log_message(self, format: str, *args: Any) -> None:
        return


class PortalCapture:
    def __init__(self) -> None:
        self.connection = Gio.bus_get_sync(Gio.BusType.SESSION, None)
        self.sender = self.connection.get_unique_name()
        if not self.sender:
            raise CaptureError("Unable to identify the D-Bus session sender")
        self.loop = GLib.MainLoop()
        self._responses: dict[str, tuple[int, dict[str, Any]]] = {}
        self._response_events: dict[str, threading.Event] = {}

    def _token(self) -> str:
        return f"musely_{secrets.token_hex(8)}"

    def _handle_path(self, token: str) -> str:
        sender = self.sender.replace(":", "_").replace(".", "_")
        return f"/org/freedesktop/portal/desktop/request/{sender}/{token}"

    def _wait_response(self, request_path: str) -> dict[str, Any]:
        event = threading.Event()
        self._response_events[request_path] = event

        subscription = self.connection.signal_subscribe(
            PORTAL_BUS,
            REQUEST_IFACE,
            "Response",
            request_path,
            None,
            Gio.DBusSignalFlags.NONE,
            self._on_response,
            None,
        )
        try:
            while not event.wait(0.1):
                while GLib.MainContext.default().pending():
                    GLib.MainContext.default().iteration(False)
            response, results = self._responses.pop(request_path)
            if response != 0:
                raise CaptureError(f"Portal request failed with response {response}")
            return results
        finally:
            self.connection.signal_unsubscribe(subscription)
            self._response_events.pop(request_path, None)

    def _on_response(
        self,
        _connection: Gio.DBusConnection,
        _sender: str,
        object_path: str,
        _interface: str,
        _signal: str,
        parameters: GLib.Variant,
        _user_data: Any,
    ) -> None:
        response, results = parameters.unpack()
        self._responses[object_path] = (response, results)
        event = self._response_events.get(object_path)
        if event:
            event.set()

    def _call_request(
        self,
        method: str,
        signature: str,
        values: tuple[Any, ...],
    ) -> dict[str, Any]:
        proxy = Gio.DBusProxy.new_sync(
            self.connection,
            Gio.DBusProxyFlags.NONE,
            None,
            PORTAL_BUS,
            PORTAL_PATH,
            PORTAL_IFACE,
            None,
        )
        result = proxy.call_sync(
            method,
            GLib.Variant(signature, values),
            Gio.DBusCallFlags.NONE,
            -1,
            None,
        )
        request_path = result.unpack()[0]
        return self._wait_response(request_path)

    def select_window(self) -> tuple[int, dict[str, Any], int]:
        session_token = self._token()
        create_options = {
            "handle_token": GLib.Variant("s", session_token),
        }
        created = self._call_request(
            "CreateSession",
            "(a{sv})",
            (create_options,),
        )
        session_handle = created["session_handle"]

        select_options = {
            "types": GLib.Variant("u", 2),
            "multiple": GLib.Variant("b", False),
            "cursor_mode": GLib.Variant("u", 1),
        }
        self._call_request(
            "SelectSources",
            "(oa{sv})",
            (session_handle, select_options),
        )

        started = self._call_request(
            "Start",
            "(osa{sv})",
            (session_handle, "", {}),
        )
        streams = started.get("streams")
        if not streams:
            raise CaptureError("The portal returned no selected window stream")
        node_id, properties = streams[0]
        return session_handle, properties, int(node_id)

    def open_pipewire(self, session_handle: str) -> int:
        proxy = Gio.DBusProxy.new_sync(
            self.connection,
            Gio.DBusProxyFlags.NONE,
            None,
            PORTAL_BUS,
            PORTAL_PATH,
            PORTAL_IFACE,
            None,
        )
        result, fd_list = proxy.call_with_unix_fd_list_sync(
            "OpenPipeWireRemote",
            GLib.Variant("(oa{sv})", (session_handle, {})),
            Gio.DBusCallFlags.NONE,
            -1,
            None,
        )
        fd_index = result.unpack()[0]
        if fd_list is None:
            raise CaptureError("Portal did not return a PipeWire file descriptor")
        return fd_list.get(fd_index)


def save_profile(game_id: str, properties: dict[str, Any]) -> None:
    PROFILE_DIR.mkdir(parents=True, exist_ok=True)
    profiles: dict[str, Any] = {}
    if PROFILE_FILE.exists():
        profiles = json.loads(PROFILE_FILE.read_text())
    profiles[game_id] = properties
    PROFILE_FILE.write_text(json.dumps(profiles, indent=2, sort_keys=True))


def start_pipeline(
    fd: int, node_id: int, frame: LatestFrame, replay: ReplayBuffer
) -> Gst.Pipeline:
    Gst.init(None)
    pipeline = Gst.parse_launch(
        "pipewiresrc "
        f"fd={fd} target-object={node_id} do-timestamp=true ! "
        "videoconvert ! videoscale ! video/x-raw,format=RGB,width=960,height=540 ! "
        "appsink name=sink emit-signals=true "
        "max-buffers=1 drop=true sync=false"
    )
    sink = pipeline.get_by_name("sink")
    if sink is None:
        raise CaptureError("Unable to create the GStreamer appsink")

    def on_sample(appsink: Gst.Element) -> Gst.FlowReturn:
        sample = appsink.emit("pull-sample")
        if sample is None:
            return Gst.FlowReturn.ERROR
        buffer = sample.get_buffer()
        success, map_info = buffer.map(Gst.MapFlags.READ)
        if success:
            structure = sample.get_caps().get_structure(0)
            width = structure.get_value("width")
            height = structure.get_value("height")
            image = Image.frombytes("RGB", (width, height), bytes(map_info.data))
            output = io.BytesIO()
            image.save(output, format="JPEG", quality=70, optimize=True)
            frame.set(output.getvalue())
            replay.add(output.getvalue())
            buffer.unmap(map_info)
        return Gst.FlowReturn.OK

    sink.connect("new-sample", on_sample)
    if pipeline.set_state(Gst.State.PLAYING) == Gst.StateChangeReturn.FAILURE:
        raise CaptureError("Unable to start the PipeWire capture pipeline")
    return pipeline


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-id", required=True, help="Steam app id or profile name")
    parser.add_argument("--http-host", default="0.0.0.0")
    parser.add_argument("--http-port", type=int, default=38128)
    parser.add_argument("--allow-unpaired", action="store_true")
    return parser.parse_args()


def main() -> None:
    args = parse_args()
    portal = PortalCapture()
    print("Select the secondary window in the desktop picker.")
    session_handle, properties, node_id = portal.select_window()
    save_profile(args.game_id, {"node_id": node_id, "properties": properties})
    print(f"Saved capture profile for {args.game_id}")

    frame = LatestFrame()
    StreamHandler.frame = frame
    StreamHandler.replay = ReplayBuffer()
    StreamHandler.require_pairing = not args.allow_unpaired
    server = ThreadingHTTPServer((args.http_host, args.http_port), StreamHandler)
    cert_file, key_file = secure.ensure_certificate()
    server.socket = secure.server_context(cert_file, key_file).wrap_socket(
        server.socket, server_side=True, do_handshake_on_connect=False)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    print(f"Capture stream available at https://0.0.0.0:{args.http_port}/capture.mjpg")

    pipeline = start_pipeline(
        portal.open_pipewire(session_handle), node_id, frame, StreamHandler.replay
    )
    try:
        pipeline.get_bus().timed_pop_filtered(
            Gst.CLOCK_TIME_NONE,
            Gst.MessageType.ERROR | Gst.MessageType.EOS,
        )
    finally:
        pipeline.set_state(Gst.State.NULL)
        server.shutdown()


if __name__ == "__main__":
    main()
