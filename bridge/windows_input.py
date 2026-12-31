"""Windows output devices for the virtual gamepad, mouse and keyboard.

The Linux bridge emits evdev-style (type, code, value) events. These adapters
accept the same events so the shared VirtualGamepad/VirtualMouse/VirtualKeyboard
logic works unchanged: mouse and keyboard go through SendInput, and the gamepad
is an Xbox 360 pad provided by the ViGEmBus driver through ``vgamepad``.
"""

from __future__ import annotations

from typing import Any, Protocol

from virtual_gamepad import (
    ABS_HAT0X, ABS_HAT0Y, ABS_RX, ABS_RY, ABS_RZ, ABS_X, ABS_Y, ABS_Z, BTN_A, BTN_B,
    BTN_LEFT, BTN_MIDDLE, BTN_MODE, BTN_RIGHT, BTN_SELECT, BTN_START, BTN_THUMBL,
    BTN_THUMBR, BTN_TL, BTN_TR, BTN_X, BTN_Y, EV_ABS, EV_KEY, EV_REL, EV_SYN, KEYMAP,
    REL_WHEEL, REL_X, REL_Y,
)

VK = {"esc": 0x1B, "minus": 0xBD, "equal": 0xBB, "backspace": 0x08, "tab": 0x09,
      "lbracket": 0xDB, "rbracket": 0xDD, "enter": 0x0D, "ctrl": 0x11,
      "semicolon": 0xBA, "apostrophe": 0xDE, "grave": 0xC0, "shift": 0x10,
      "backslash": 0xDC, "comma": 0xBC, "period": 0xBE, "slash": 0xBF, "alt": 0x12,
      "space": 0x20, "capslock": 0x14, "home": 0x24, "up": 0x26, "pageup": 0x21,
      "left": 0x25, "right": 0x27, "end": 0x23, "down": 0x28, "pagedown": 0x22,
      "insert": 0x2D, "delete": 0x2E, "super": 0x5B}
for _char in "abcdefghijklmnopqrstuvwxyz0123456789":
    VK[_char] = ord(_char.upper())
for _number in range(1, 13):
    VK[f"f{_number}"] = 0x6F + _number

EXTENDED = {VK[name] for name in (
    "home", "up", "pageup", "left", "right", "end", "down", "pagedown",
    "insert", "delete", "super")}
VK_BY_EVDEV = {code: VK[name] for name, code in KEYMAP.items() if name in VK}


class Sender(Protocol):
    def mouse_move(self, dx: int, dy: int) -> None: ...
    def mouse_button(self, name: str, down: bool) -> None: ...
    def wheel(self, steps: int) -> None: ...
    def key(self, vk: int, down: bool) -> None: ...


class _WinSender:
    """Real SendInput implementation (Windows only)."""

    def __init__(self) -> None:
        import ctypes
        from ctypes import wintypes

        self._ctypes = ctypes
        pointer = ctypes.c_size_t

        class MouseInput(ctypes.Structure):
            _fields_ = [("dx", wintypes.LONG), ("dy", wintypes.LONG),
                        ("mouseData", wintypes.DWORD), ("dwFlags", wintypes.DWORD),
                        ("time", wintypes.DWORD), ("dwExtraInfo", pointer)]

        class KeybdInput(ctypes.Structure):
            _fields_ = [("wVk", wintypes.WORD), ("wScan", wintypes.WORD),
                        ("dwFlags", wintypes.DWORD), ("time", wintypes.DWORD),
                        ("dwExtraInfo", pointer)]

        class HardwareInput(ctypes.Structure):
            _fields_ = [("uMsg", wintypes.DWORD), ("wParamL", wintypes.WORD),
                        ("wParamH", wintypes.WORD)]

        class Union(ctypes.Union):
            _fields_ = [("mi", MouseInput), ("ki", KeybdInput), ("hi", HardwareInput)]

        class Input(ctypes.Structure):
            _fields_ = [("type", wintypes.DWORD), ("u", Union)]

        self._mouse, self._keybd, self._input = MouseInput, KeybdInput, Input
        self._user32 = ctypes.windll.user32

    def _send(self, kind: int, **fields: int) -> None:
        item = self._input()
        item.type = kind
        target = item.u.mi if kind == 0 else item.u.ki
        for name, value in fields.items():
            setattr(target, name, value)
        self._user32.SendInput(1, self._ctypes.byref(item), self._ctypes.sizeof(item))

    def mouse_move(self, dx: int, dy: int) -> None:
        self._send(0, dx=dx, dy=dy, dwFlags=0x0001)

    def mouse_button(self, name: str, down: bool) -> None:
        flags = {"left": (0x0002, 0x0004), "right": (0x0008, 0x0010),
                 "middle": (0x0020, 0x0040)}[name]
        self._send(0, dwFlags=flags[0] if down else flags[1])

    def wheel(self, steps: int) -> None:
        self._send(0, mouseData=(steps * 120) & 0xFFFFFFFF, dwFlags=0x0800)

    def key(self, vk: int, down: bool) -> None:
        scan = self._user32.MapVirtualKeyW(vk, 0)
        flags = 0x0008 | (0x0001 if vk in EXTENDED else 0) | (0 if down else 0x0002)
        self._send(1, wScan=scan, dwFlags=flags)


class SendInputDevice:
    """Translate evdev-style mouse and keyboard events into SendInput calls."""

    BUTTONS = {BTN_LEFT: "left", BTN_RIGHT: "right", BTN_MIDDLE: "middle"}

    def __init__(self, sender: Sender | None = None) -> None:
        self._sender = sender or _WinSender()

    def emit(self, event_type: int, code: int, value: int) -> None:
        if event_type == EV_REL:
            if code == REL_X:
                self._sender.mouse_move(value, 0)
            elif code == REL_Y:
                self._sender.mouse_move(0, value)
            elif code == REL_WHEEL:
                self._sender.wheel(value)
        elif event_type == EV_KEY:
            if code in self.BUTTONS:
                self._sender.mouse_button(self.BUTTONS[code], value != 0)
            elif code in VK_BY_EVDEV:
                self._sender.key(VK_BY_EVDEV[code], value != 0)

    def close(self) -> None:
        pass


class ViGEmDevice:
    """Xbox 360 pad through ViGEmBus; raises OSError when the driver is missing."""

    def __init__(self, module: Any = None) -> None:
        try:
            vg = module or __import__("vgamepad")
            self._pad = vg.VX360Gamepad()
        except Exception as error:
            raise OSError(
                "ViGEmBus driver or the vgamepad package is not installed") from error
        buttons = vg.XUSB_BUTTON
        self._buttons = {
            BTN_A: buttons.XUSB_GAMEPAD_A, BTN_B: buttons.XUSB_GAMEPAD_B,
            BTN_X: buttons.XUSB_GAMEPAD_X, BTN_Y: buttons.XUSB_GAMEPAD_Y,
            BTN_TL: buttons.XUSB_GAMEPAD_LEFT_SHOULDER,
            BTN_TR: buttons.XUSB_GAMEPAD_RIGHT_SHOULDER,
            BTN_SELECT: buttons.XUSB_GAMEPAD_BACK, BTN_START: buttons.XUSB_GAMEPAD_START,
            BTN_MODE: buttons.XUSB_GAMEPAD_GUIDE,
            BTN_THUMBL: buttons.XUSB_GAMEPAD_LEFT_THUMB,
            BTN_THUMBR: buttons.XUSB_GAMEPAD_RIGHT_THUMB,
        }
        self._hat = {
            (ABS_HAT0X, -1): buttons.XUSB_GAMEPAD_DPAD_LEFT,
            (ABS_HAT0X, 1): buttons.XUSB_GAMEPAD_DPAD_RIGHT,
            (ABS_HAT0Y, -1): buttons.XUSB_GAMEPAD_DPAD_UP,
            (ABS_HAT0Y, 1): buttons.XUSB_GAMEPAD_DPAD_DOWN,
        }
        self._sticks = {ABS_X: 0, ABS_Y: 0, ABS_RX: 0, ABS_RY: 0}
        self._dirty = False

    def emit(self, event_type: int, code: int, value: int) -> None:
        if event_type == EV_KEY and code in self._buttons:
            action = self._pad.press_button if value else self._pad.release_button
            action(button=self._buttons[code])
        elif event_type == EV_ABS:
            if code in self._sticks:
                self._sticks[code] = value
            elif code == ABS_Z:
                self._pad.left_trigger(value=max(0, min(255, value)))
            elif code == ABS_RZ:
                self._pad.right_trigger(value=max(0, min(255, value)))
            elif code in (ABS_HAT0X, ABS_HAT0Y):
                for direction in (-1, 1):
                    button = self._hat[(code, direction)]
                    if value == direction:
                        self._pad.press_button(button=button)
                    else:
                        self._pad.release_button(button=button)
        elif event_type == EV_SYN:
            # XInput's Y axis points up; evdev's points down.
            self._pad.left_joystick(x_value=self._sticks[ABS_X],
                                    y_value=self._invert(self._sticks[ABS_Y]))
            self._pad.right_joystick(x_value=self._sticks[ABS_RX],
                                     y_value=self._invert(self._sticks[ABS_RY]))
            self._pad.update()

    @staticmethod
    def _invert(value: int) -> int:
        return max(-32768, min(32767, -value))

    def close(self) -> None:
        try:
            self._pad.reset()
            self._pad.update()
        except Exception:
            pass
