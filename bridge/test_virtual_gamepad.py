import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from input_mapping import ControllerState
from virtual_gamepad import (
    ABS_HAT0X, ABS_HAT0Y, ABS_RZ, ABS_X, BTN_A, BTN_LEFT, BTN_RIGHT, BTN_START,
    EV_ABS, EV_KEY, EV_REL, EV_SYN, REL_WHEEL, REL_X, REL_Y, VirtualGamepad, VirtualKeyboard,
    VirtualMouse,
)


class FakeDevice:
    def __init__(self):
        self.events = []
        self.closed = False

    def emit(self, event_type, code, value):
        self.events.append((event_type, code, value))

    def close(self):
        self.closed = True


class VirtualGamepadTests(unittest.TestCase):
    def setUp(self):
        self.device = FakeDevice()
        self.pad = VirtualGamepad(lambda: self.device)
        self.state = ControllerState()

    def press(self, control, value):
        self.state.update_button(control, value)
        self.pad.sync(self.state.buttons, self.state.axes)

    def test_button_press_and_release_emit_once_with_sync(self):
        self.press("a", 1.0)
        self.press("a", 1.0)
        self.press("a", 0.0)
        self.assertEqual(self.device.events, [
            (EV_KEY, BTN_A, 1), (EV_SYN, 0, 0),
            (EV_KEY, BTN_A, 0), (EV_SYN, 0, 0),
        ])

    def test_aliases_stick_trigger_and_dpad(self):
        self.press("start", 1.0)
        self.press("rt", 0.5)
        self.press("left_x", 1.0)
        self.press("dpad_up", 1.0)
        events = set(self.device.events)
        self.assertIn((EV_KEY, BTN_START, 1), events)
        self.assertIn((EV_ABS, ABS_RZ, 128), events)
        self.assertIn((EV_ABS, ABS_X, 32767), events)
        self.assertIn((EV_ABS, ABS_HAT0Y, -1), events)
        self.assertNotIn((EV_ABS, ABS_HAT0X, 1), events)

    def test_release_all_clears_held_inputs(self):
        self.press("a", 1.0)
        self.press("dpad_up", 1.0)
        self.device.events.clear()
        self.pad.release_all()
        self.assertIn((EV_KEY, BTN_A, 0), self.device.events)
        self.assertIn((EV_ABS, ABS_HAT0Y, 0), self.device.events)

    def test_unavailable_device_is_ignored(self):
        def broken():
            raise OSError("no uinput")

        pad = VirtualGamepad(broken)
        pad.sync({"a": 1.0}, {})
        pad.sync({"a": 0.0}, {})
        self.assertFalse(pad.available)


class RumbleTrackerTests(unittest.TestCase):
    def setUp(self) -> None:
        self.now = 100.0
        from virtual_gamepad import RumbleTracker
        self.tracker = RumbleTracker(lambda: self.now)

    def test_plays_until_the_effect_length_runs_out(self) -> None:
        self.tracker.upload(0, 65535, 0, 500)
        self.tracker.play(0, 1)
        strong, weak, remaining = self.tracker.level()
        self.assertEqual((strong, weak, remaining), (1.0, 0.0, 500))
        self.now += 0.6
        self.assertEqual(self.tracker.level(), (0.0, 0.0, 0))

    def test_open_ended_effect_stops_on_request_and_gain_scales_it(self) -> None:
        self.tracker.upload(1, 0, 32768, 0)
        self.tracker.set_gain(32768)
        self.tracker.play(1, 1)
        strong, weak, remaining = self.tracker.level()
        self.assertAlmostEqual(weak, 0.25, places=2)
        self.assertEqual(remaining, 0)
        self.tracker.play(1, 0)
        self.assertEqual(self.tracker.level(), (0.0, 0.0, 0))

    def test_strongest_of_overlapping_effects_wins(self) -> None:
        self.tracker.upload(0, 10000, 0, 0)
        self.tracker.upload(1, 40000, 20000, 0)
        self.tracker.play(0, 1)
        self.tracker.play(1, 1)
        strong, weak, _ = self.tracker.level()
        self.assertAlmostEqual(strong, 40000 / 65535)
        self.assertAlmostEqual(weak, 20000 / 65535)


class VirtualMouseTests(unittest.TestCase):
    def setUp(self):
        self.device = FakeDevice()
        self.mouse = VirtualMouse(lambda: self.device)

    def test_fractional_motion_accumulates(self):
        self.mouse.move(0.6, 0.0)
        self.assertEqual(self.device.events, [])
        self.mouse.move(0.6, -2.0)
        self.assertEqual(self.device.events, [
            (EV_REL, REL_X, 1), (EV_REL, REL_Y, -2), (EV_SYN, 0, 0)])

    def test_huge_motion_is_clamped(self):
        self.mouse.move(100000, 0)
        self.assertEqual(self.device.events[0], (EV_REL, REL_X, VirtualMouse.MAX_STEP))

    def test_scroll_and_clicks(self):
        self.mouse.scroll(3)
        self.mouse.click("right", True)
        self.mouse.click("bogus", True)
        self.assertEqual(self.device.events, [
            (EV_REL, REL_WHEEL, 3), (EV_SYN, 0, 0),
            (EV_KEY, BTN_RIGHT, 1), (EV_SYN, 0, 0)])


class PointerPacketTests(unittest.TestCase):
    def test_packets_drive_mouse(self):
        import daemon

        device = FakeDevice()
        config = daemon.BridgeConfig("127.0.0.1", 0, 0, "t", False, False)
        protocol = daemon.PacketProtocol(
            daemon.PairingStore(), config, None, VirtualMouse(lambda: device))
        for packet in (
            {"type": "pointer", "dx": 4, "dy": 2},
            {"type": "scroll", "steps": 1},
            {"type": "click", "button": "left", "value": 1},
        ):
            protocol.datagram_received(json.dumps(packet).encode(), ("127.0.0.1", 1))
        self.assertIn((EV_REL, REL_X, 4), device.events)
        self.assertIn((EV_REL, REL_WHEEL, 1), device.events)
        self.assertIn((EV_KEY, BTN_LEFT, 1), device.events)


class VirtualKeyboardTests(unittest.TestCase):
    def setUp(self):
        self.device = FakeDevice()
        self.keyboard = VirtualKeyboard(lambda: self.device)

    def test_tap_wraps_key_in_modifiers(self):
        self.keyboard.tap("a", ["ctrl", "shift", "bogus"])
        keys = [(code, value) for kind, code, value in self.device.events if kind == EV_KEY]
        self.assertEqual(keys, [(29, 1), (42, 1), (30, 1), (30, 0), (42, 0), (29, 0)])

    def test_unknown_key_ignored_and_release_all(self):
        self.keyboard.tap("nonsense")
        self.assertEqual(self.device.events, [])
        self.keyboard.set_key("w", True)
        self.keyboard.release_all()
        self.assertIn((EV_KEY, 17, 0), self.device.events)

    def test_key_packets(self):
        import daemon

        config = daemon.BridgeConfig("127.0.0.1", 0, 0, "t", False, False)
        protocol = daemon.PacketProtocol(
            daemon.PairingStore(), config, None, None, self.keyboard)
        for packet in ({"type": "key", "key": "enter"},
                       {"type": "key", "key": "space", "value": 1}):
            protocol.datagram_received(json.dumps(packet).encode(), ("127.0.0.1", 1))
        self.assertIn((EV_KEY, 28, 1), self.device.events)
        self.assertIn((EV_KEY, 57, 1), self.device.events)


class WindowsAdapterTests(unittest.TestCase):
    def test_send_input_translates_mouse_and_keyboard(self):
        import windows_input

        calls = []

        class Sender:
            def mouse_move(self, dx, dy): calls.append(("move", dx, dy))
            def mouse_button(self, name, down): calls.append(("button", name, down))
            def wheel(self, steps): calls.append(("wheel", steps))
            def key(self, vk, down): calls.append(("key", vk, down))

        mouse = VirtualMouse(lambda: windows_input.SendInputDevice(Sender()))
        keyboard = VirtualKeyboard(lambda: windows_input.SendInputDevice(Sender()))
        mouse.move(3, -2)
        mouse.scroll(2)
        mouse.click("right", True)
        keyboard.tap("tab", ["shift"])
        self.assertEqual(calls, [
            ("move", 3, 0), ("move", 0, -2), ("wheel", 2), ("button", "right", True),
            ("key", 0x10, True), ("key", 0x09, True), ("key", 0x09, False),
            ("key", 0x10, False)])

    def test_vigem_pad_maps_buttons_sticks_and_triggers(self):
        import windows_input

        class Buttons:
            def __getattr__(self, name):
                return name

        class Pad:
            def __init__(self): self.log = []
            def press_button(self, button): self.log.append(("press", button))
            def release_button(self, button): self.log.append(("release", button))
            def left_trigger(self, value): self.log.append(("lt", value))
            def right_trigger(self, value): self.log.append(("rt", value))
            def left_joystick(self, x_value, y_value): self.log.append(("ls", x_value, y_value))
            def right_joystick(self, x_value, y_value): self.log.append(("rs", x_value, y_value))
            def update(self): self.log.append(("update",))

        pad = Pad()
        module = type("vg", (), {"VX360Gamepad": lambda: pad, "XUSB_BUTTON": Buttons()})
        gamepad = VirtualGamepad(lambda: windows_input.ViGEmDevice(module))
        gamepad.sync({"a": 1.0, "zr": 1.0}, {"left_y": 1.0})
        self.assertIn(("press", "XUSB_GAMEPAD_A"), pad.log)
        self.assertIn(("rt", 255), pad.log)
        self.assertIn(("ls", 0, -32767), pad.log)
        self.assertEqual(pad.log[-1], ("update",))

    def test_missing_driver_is_reported_as_oserror(self):
        import windows_input

        with self.assertRaises(OSError):
            windows_input.ViGEmDevice(object())


if __name__ == "__main__":
    unittest.main()
