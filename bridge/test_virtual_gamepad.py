import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from input_mapping import ControllerState
from virtual_gamepad import (
    ABS_HAT0X, ABS_HAT0Y, ABS_RZ, ABS_X, BTN_A, BTN_LEFT, BTN_RIGHT, BTN_START,
    EV_ABS, EV_KEY, EV_REL, EV_SYN, REL_WHEEL, REL_X, REL_Y, VirtualGamepad, VirtualMouse,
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


if __name__ == "__main__":
    unittest.main()
