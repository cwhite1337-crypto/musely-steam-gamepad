"""Virtual Xbox Series X style gamepad backed by /dev/uinput.

The phone forwards the physical controller state over UDP; this module replays
that state as a real gamepad on the host so Steam Input and games see it. It
uses ``fcntl``/``struct`` directly so no extra Python packages are required.
"""

from __future__ import annotations

import os
import select
import struct
import sys
import threading
import time
from dataclasses import dataclass, field
from typing import Callable, Protocol

try:
    import fcntl
except ImportError:  # Windows has no ioctl; windows_input provides the devices.
    fcntl = None  # type: ignore[assignment]

EV_SYN, EV_KEY, EV_REL, EV_ABS = 0x00, 0x01, 0x02, 0x03
BTN_LEFT, BTN_RIGHT, BTN_MIDDLE = 0x110, 0x111, 0x112
REL_X, REL_Y, REL_WHEEL = 0x00, 0x01, 0x08

BTN_A, BTN_B, BTN_X, BTN_Y = 0x130, 0x131, 0x133, 0x134
BTN_TL, BTN_TR = 0x136, 0x137
BTN_SELECT, BTN_START, BTN_MODE = 0x13A, 0x13B, 0x13C
BTN_THUMBL, BTN_THUMBR = 0x13D, 0x13E

ABS_X, ABS_Y, ABS_Z, ABS_RX, ABS_RY, ABS_RZ = 0x00, 0x01, 0x02, 0x03, 0x04, 0x05
ABS_HAT0X, ABS_HAT0Y = 0x10, 0x11

# Control names arrive normalized by input_mapping.ALIASES (lt -> zl, etc.).
BUTTONS = {
    "a": BTN_A, "b": BTN_B, "x": BTN_X, "y": BTN_Y,
    "l": BTN_TL, "r": BTN_TR,
    "minus": BTN_SELECT, "plus": BTN_START, "home": BTN_MODE, "guide": BTN_MODE,
    "ls": BTN_THUMBL, "rs": BTN_THUMBR,
}
STICKS = {"left_x": ABS_X, "left_y": ABS_Y, "right_x": ABS_RX, "right_y": ABS_RY}
TRIGGERS = {"zl": ABS_Z, "zr": ABS_RZ}
DPAD = {"dpad_left": (ABS_HAT0X, -1), "dpad_right": (ABS_HAT0X, 1),
        "dpad_up": (ABS_HAT0Y, -1), "dpad_down": (ABS_HAT0Y, 1)}

STICK_MAX = 32767
TRIGGER_MAX = 255

UI_SET_EVBIT = 0x40045564
UI_SET_KEYBIT = 0x40045565
UI_SET_RELBIT = 0x40045566
UI_SET_ABSBIT = 0x40045567
UI_SET_FFBIT = 0x4004556B
UI_BEGIN_FF_UPLOAD = 0xC06855C8
UI_END_FF_UPLOAD = 0x406855C9
UI_BEGIN_FF_ERASE = 0xC00C55CA
UI_END_FF_ERASE = 0x400C55CB
EV_FF, EV_UINPUT = 0x15, 0x0101
UI_FF_UPLOAD, UI_FF_ERASE = 1, 2
FF_RUMBLE, FF_GAIN = 0x50, 0x60
FF_EFFECTS_MAX = 16
UI_DEV_CREATE = 0x5501
UI_DEV_DESTROY = 0x5502


class Device(Protocol):
    def emit(self, event_type: int, code: int, value: int) -> None: ...
    def close(self) -> None: ...


@dataclass(frozen=True)
class DeviceSpec:
    name: str
    vendor: int
    product: int
    version: int
    keys: tuple[int, ...]
    rels: tuple[int, ...] = ()
    ranges: dict[int, tuple[int, int, int, int]] = field(default_factory=dict)


def _gamepad_ranges() -> dict[int, tuple[int, int, int, int]]:
    ranges = {ABS_HAT0X: (-1, 1, 0, 0), ABS_HAT0Y: (-1, 1, 0, 0)}
    for code in STICKS.values():
        ranges[code] = (-STICK_MAX - 1, STICK_MAX, 16, 128)
    for code in TRIGGERS.values():
        ranges[code] = (0, TRIGGER_MAX, 0, 0)
    return ranges


GAMEPAD_SPEC = DeviceSpec(
    "Microsoft Xbox Series X|S Controller (Musely)", 0x045E, 0x0B12, 0x0517,
    tuple(BUTTONS.values()), ranges=_gamepad_ranges())
MOUSE_SPEC = DeviceSpec(
    "Musely Trackpad", 0x1209, 0x6D75, 0x0001,
    (BTN_LEFT, BTN_RIGHT, BTN_MIDDLE), rels=(REL_X, REL_Y, REL_WHEEL))


class RumbleTracker:
    """Follow the rumble effects a game uploads and plays on the virtual pad.

    Games upload an effect (strong and weak motor strength plus a length), then
    start and stop it by id. level() is what the motors should do right now.
    """

    def __init__(self, clock: Callable[[], float] = time.monotonic) -> None:
        self._clock = clock
        self._effects: dict[int, tuple[float, float, float]] = {}
        self._playing: dict[int, float] = {}
        self._gain = 1.0

    def upload(self, effect_id: int, strong: int, weak: int, length_ms: int) -> None:
        self._effects[effect_id] = (strong / 65535.0, weak / 65535.0, length_ms / 1000.0)

    def erase(self, effect_id: int) -> None:
        self._effects.pop(effect_id, None)
        self._playing.pop(effect_id, None)

    def play(self, effect_id: int, count: int) -> None:
        if count <= 0 or effect_id not in self._effects:
            self._playing.pop(effect_id, None)
            return
        length = self._effects[effect_id][2]
        self._playing[effect_id] = self._clock() + length if length > 0 else float("inf")

    def set_gain(self, gain: int) -> None:
        self._gain = max(0.0, min(1.0, gain / 65535.0))

    def level(self) -> tuple[float, float, int]:
        """Strongest motor values now, and how many milliseconds are left (0 = open ended)."""
        now = self._clock()
        strong = weak = 0.0
        remaining = 0.0
        for effect_id, until in list(self._playing.items()):
            if until <= now:
                del self._playing[effect_id]
                continue
            effect = self._effects[effect_id]
            strong, weak = max(strong, effect[0]), max(weak, effect[1])
            if until != float("inf"):
                remaining = max(remaining, until - now)
        return strong * self._gain, weak * self._gain, int(remaining * 1000)


class UinputDevice:
    """Minimal uinput device described by a DeviceSpec."""

    def __init__(self, spec: DeviceSpec, path: str = "/dev/uinput", rumble: bool = False) -> None:
        self._spec = spec
        self._rumble = rumble
        self._stop = threading.Event()
        self._fd = os.open(path, (os.O_RDWR if rumble else os.O_WRONLY) | os.O_NONBLOCK)
        try:
            self._setup()
        except OSError:
            os.close(self._fd)
            raise

    def _setup(self) -> None:
        spec = self._spec
        fcntl.ioctl(self._fd, UI_SET_EVBIT, EV_SYN)
        fcntl.ioctl(self._fd, UI_SET_EVBIT, EV_KEY)
        for code in spec.keys:
            fcntl.ioctl(self._fd, UI_SET_KEYBIT, code)
        if spec.ranges:
            fcntl.ioctl(self._fd, UI_SET_EVBIT, EV_ABS)
        if spec.rels:
            fcntl.ioctl(self._fd, UI_SET_EVBIT, EV_REL)
        for code in spec.rels:
            fcntl.ioctl(self._fd, UI_SET_RELBIT, code)
        absmin, absmax = [0] * 64, [0] * 64
        absfuzz, absflat = [0] * 64, [0] * 64
        for code, (low, high, fuzz, flat) in spec.ranges.items():
            fcntl.ioctl(self._fd, UI_SET_ABSBIT, code)
            absmin[code], absmax[code] = low, high
            absfuzz[code], absflat[code] = fuzz, flat
        name = spec.name.encode().ljust(80, b"\0")
        if self._rumble:
            fcntl.ioctl(self._fd, UI_SET_EVBIT, EV_FF)
            fcntl.ioctl(self._fd, UI_SET_FFBIT, FF_RUMBLE)
            fcntl.ioctl(self._fd, UI_SET_FFBIT, FF_GAIN)
        header = struct.pack("80sHHHHi", name, 0x03, spec.vendor, spec.product, spec.version,
                             FF_EFFECTS_MAX if self._rumble else 0)
        body = struct.pack("64i64i64i64i", *absmax, *absmin, *absfuzz, *absflat)
        os.write(self._fd, header + body)
        fcntl.ioctl(self._fd, UI_DEV_CREATE)

    def emit(self, event_type: int, code: int, value: int) -> None:
        now = time.time()
        seconds = int(now)
        micros = int((now - seconds) * 1_000_000)
        os.write(self._fd, struct.pack("llHHi", seconds, micros, event_type, code, value))

    def start_rumble(self, handler: Callable[[float, float, int], None]) -> None:
        """Report the motor levels games ask for; the handler runs on a worker thread."""
        if self._rumble:
            threading.Thread(target=self._rumble_loop, args=(handler,), daemon=True,
                             name="rumble").start()

    def _handle_request(self, code: int, request_id: int, tracker: RumbleTracker) -> None:
        if code == UI_FF_UPLOAD:
            upload = bytearray(struct.pack("Ii", request_id, 0) + bytes(96))
            fcntl.ioctl(self._fd, UI_BEGIN_FF_UPLOAD, upload, True)
            effect_type, effect_id = struct.unpack_from("Hh", upload, 8)
            length = struct.unpack_from("H", upload, 18)[0]
            strong, weak = struct.unpack_from("HH", upload, 24)
            if effect_type == FF_RUMBLE:
                tracker.upload(effect_id, strong, weak, length)
            struct.pack_into("i", upload, 4, 0)
            fcntl.ioctl(self._fd, UI_END_FF_UPLOAD, upload)
        elif code == UI_FF_ERASE:
            erase = bytearray(struct.pack("IiI", request_id, 0, 0))
            fcntl.ioctl(self._fd, UI_BEGIN_FF_ERASE, erase, True)
            tracker.erase(struct.unpack_from("I", erase, 8)[0])
            struct.pack_into("i", erase, 4, 0)
            fcntl.ioctl(self._fd, UI_END_FF_ERASE, erase)

    def _rumble_loop(self, handler: Callable[[float, float, int], None]) -> None:
        tracker = RumbleTracker()
        last = (0.0, 0.0)
        resent = 0.0
        while not self._stop.is_set():
            try:
                ready, _, _ = select.select([self._fd], [], [], 0.05)
                while ready:
                    data = os.read(self._fd, 24 * 16)
                    for offset in range(0, len(data) - 23, 24):
                        _, _, kind, code, value = struct.unpack_from("llHHi", data, offset)
                        if kind == EV_UINPUT:
                            self._handle_request(code, value, tracker)
                        elif kind == EV_FF and code == FF_GAIN:
                            tracker.set_gain(value)
                        elif kind == EV_FF:
                            tracker.play(code, value)
                    ready, _, _ = select.select([self._fd], [], [], 0)
            except BlockingIOError:
                pass
            except OSError:
                return
            strong, weak, remaining = tracker.level()
            now = time.monotonic()
            # Repeat while playing so one lost packet cannot leave the motors stuck.
            if (strong, weak) != last or ((strong or weak) and now - resent > 0.5):
                last = (strong, weak)
                resent = now
                handler(strong, weak, remaining)

    def close(self) -> None:
        self._stop.set()
        try:
            fcntl.ioctl(self._fd, UI_DEV_DESTROY)
        finally:
            os.close(self._fd)


class VirtualGamepad:
    """Diff controller state against what was last emitted and send changes."""

    def __init__(self, factory: Callable[[], Device] | None = None) -> None:
        self._factory = factory or (lambda: UinputDevice(GAMEPAD_SPEC, rumble=True))
        self._device: Device | None = None
        self._failed = False
        self._sent: dict[tuple[int, int], int] = {}
        self.on_rumble: Callable[[float, float, int], None] | None = None

    def _forward_rumble(self, strong: float, weak: float, remaining_ms: int) -> None:
        callback = self.on_rumble
        if callback is not None:
            callback(strong, weak, remaining_ms)

    @property
    def available(self) -> bool:
        return self._device is not None

    def _open(self) -> Device | None:
        if self._device is None and not self._failed:
            try:
                self._device = self._factory()
                start = getattr(self._device, "start_rumble", None)
                if start is not None:
                    start(self._forward_rumble)
            except OSError as error:
                self._failed = True
                print(f"Virtual gamepad unavailable: {error}", flush=True)
        return self._device

    @staticmethod
    def _targets(buttons: dict[str, float], axes: dict[str, float]) -> dict[tuple[int, int], int]:
        wanted: dict[tuple[int, int], int] = {}
        for name, code in BUTTONS.items():
            wanted[(EV_KEY, code)] = 1 if buttons.get(name, 0.0) >= 0.5 else 0
        for name, code in STICKS.items():
            value = max(-1.0, min(1.0, axes.get(name, 0.0)))
            wanted[(EV_ABS, code)] = int(round(value * STICK_MAX))
        for name, code in TRIGGERS.items():
            value = max(0.0, min(1.0, buttons.get(name, 0.0)))
            wanted[(EV_ABS, code)] = int(round(value * TRIGGER_MAX))
        for axis in (ABS_HAT0X, ABS_HAT0Y):
            wanted[(EV_ABS, axis)] = 0
        for name, (axis, direction) in DPAD.items():
            if buttons.get(name, 0.0) >= 0.5:
                wanted[(EV_ABS, axis)] = direction
        return wanted

    def sync(self, buttons: dict[str, float], axes: dict[str, float]) -> None:
        device = self._open()
        if device is None:
            return
        changed = False
        try:
            for key, value in self._targets(buttons, axes).items():
                if self._sent.get(key, 0) != value:
                    device.emit(key[0], key[1], value)
                    self._sent[key] = value
                    changed = True
            if changed:
                device.emit(EV_SYN, 0, 0)
        except OSError as error:
            print(f"Virtual gamepad write failed: {error}", flush=True)

    def release_all(self) -> None:
        self.sync({}, {})

    def close(self) -> None:
        if self._device is not None:
            self.release_all()
            self._device.close()
            self._device = None


class VirtualMouse:
    """Touch trackpad output: relative motion, scroll wheel and two buttons."""

    MAX_STEP = 300
    MAX_SCROLL = 10

    def __init__(self, factory: Callable[[], Device] | None = None) -> None:
        self._factory = factory or (lambda: UinputDevice(MOUSE_SPEC))
        self._device: Device | None = None
        self._failed = False
        self._residue = [0.0, 0.0]

    def _open(self) -> Device | None:
        if self._device is None and not self._failed:
            try:
                self._device = self._factory()
            except OSError as error:
                self._failed = True
                print(f"Virtual mouse unavailable: {error}", flush=True)
        return self._device

    def _emit(self, events: list[tuple[int, int, int]]) -> None:
        device = self._open()
        if device is None or not events:
            return
        try:
            for event in events:
                device.emit(*event)
            device.emit(EV_SYN, 0, 0)
        except OSError as error:
            print(f"Virtual mouse write failed: {error}", flush=True)

    def move(self, dx: float, dy: float) -> None:
        limit = float(self.MAX_STEP)
        self._residue[0] += max(-limit, min(limit, dx))
        self._residue[1] += max(-limit, min(limit, dy))
        step_x, step_y = int(self._residue[0]), int(self._residue[1])
        self._residue[0] -= step_x
        self._residue[1] -= step_y
        events = []
        if step_x:
            events.append((EV_REL, REL_X, step_x))
        if step_y:
            events.append((EV_REL, REL_Y, step_y))
        self._emit(events)

    def scroll(self, steps: int) -> None:
        steps = max(-self.MAX_SCROLL, min(self.MAX_SCROLL, steps))
        if steps:
            # Natural scrolling: dragging down (positive) scrolls the page up.
            self._emit([(EV_REL, REL_WHEEL, steps)])

    def click(self, button: str, pressed: bool) -> None:
        code = {"left": BTN_LEFT, "right": BTN_RIGHT, "middle": BTN_MIDDLE}.get(button)
        if code is not None:
            self._emit([(EV_KEY, code, 1 if pressed else 0)])

    def close(self) -> None:
        if self._device is not None:
            self._device.close()
            self._device = None


def _build_keymap() -> dict[str, int]:
    keymap = {"esc": 1, "minus": 12, "equal": 13, "backspace": 14, "tab": 15,
              "lbracket": 26, "rbracket": 27, "enter": 28, "ctrl": 29,
              "semicolon": 39, "apostrophe": 40, "grave": 41, "shift": 42,
              "backslash": 43, "comma": 51, "period": 52, "slash": 53,
              "alt": 56, "space": 57, "capslock": 58, "f11": 87, "f12": 88,
              "home": 102, "up": 103, "pageup": 104, "left": 105, "right": 106,
              "end": 107, "down": 108, "pagedown": 109, "insert": 110,
              "delete": 111, "super": 125}
    for offset, char in enumerate("1234567890"):
        keymap[char] = 2 + offset
    for codes, row in ((16, "qwertyuiop"), (30, "asdfghjkl"), (44, "zxcvbnm")):
        for offset, char in enumerate(row):
            keymap[char] = codes + offset
    for number in range(1, 11):
        keymap[f"f{number}"] = 58 + number
    return keymap


KEYMAP = _build_keymap()
MODIFIERS = ("ctrl", "shift", "alt", "super")
KEYBOARD_SPEC = DeviceSpec(
    "Musely Keyboard", 0x1209, 0x6D76, 0x0001, tuple(sorted(set(KEYMAP.values()))))


class VirtualKeyboard:
    """On-screen keyboard output: key taps with optional modifiers, or raw presses."""

    def __init__(self, factory: Callable[[], Device] | None = None) -> None:
        self._factory = factory or (lambda: UinputDevice(KEYBOARD_SPEC))
        self._device: Device | None = None
        self._failed = False
        self._held: set[int] = set()

    def _open(self) -> Device | None:
        if self._device is None and not self._failed:
            try:
                self._device = self._factory()
            except OSError as error:
                self._failed = True
                print(f"Virtual keyboard unavailable: {error}", flush=True)
        return self._device

    def _emit(self, events: list[tuple[int, int, int]]) -> None:
        device = self._open()
        if device is None or not events:
            return
        try:
            for event in events:
                device.emit(*event)
                device.emit(EV_SYN, 0, 0)
        except OSError as error:
            print(f"Virtual keyboard write failed: {error}", flush=True)

    def tap(self, key: str, modifiers: list[str] | None = None) -> None:
        code = KEYMAP.get(key)
        if code is None:
            return
        mods = [KEYMAP[name] for name in (modifiers or []) if name in MODIFIERS]
        events = [(EV_KEY, mod, 1) for mod in mods]
        events += [(EV_KEY, code, 1), (EV_KEY, code, 0)]
        events += [(EV_KEY, mod, 0) for mod in reversed(mods)]
        self._emit(events)

    def set_key(self, key: str, pressed: bool) -> None:
        code = KEYMAP.get(key)
        if code is None:
            return
        if pressed:
            self._held.add(code)
        else:
            self._held.discard(code)
        self._emit([(EV_KEY, code, 1 if pressed else 0)])

    def release_all(self) -> None:
        held, self._held = self._held, set()
        self._emit([(EV_KEY, code, 0) for code in held])

    def close(self) -> None:
        if self._device is not None:
            self.release_all()
            self._device.close()
            self._device = None


def create_gamepad() -> VirtualGamepad:
    """One more virtual controller, for the second to fourth player."""
    if sys.platform == "win32":
        import windows_input

        return VirtualGamepad(windows_input.ViGEmDevice)
    return VirtualGamepad()


def create_virtual_devices() -> tuple[VirtualGamepad, VirtualMouse, VirtualKeyboard]:
    """Build the platform's gamepad, mouse and keyboard outputs."""
    if sys.platform == "win32":
        import windows_input

        return (VirtualGamepad(windows_input.ViGEmDevice),
                VirtualMouse(windows_input.SendInputDevice),
                VirtualKeyboard(windows_input.SendInputDevice))
    return VirtualGamepad(), VirtualMouse(), VirtualKeyboard()
