import math
import unittest

from bridge.input_mapping import ControllerState, MotionFusion, Vector3, apply_deadzone


class InputMappingTests(unittest.TestCase):
    def test_deadzone_rescales_values_outside_deadzone(self) -> None:
        self.assertEqual(apply_deadzone(0.05), 0.0)
        self.assertAlmostEqual(apply_deadzone(1.0), 1.0)
        self.assertAlmostEqual(apply_deadzone(-1.0), -1.0)

    def test_aliases_and_axes_are_normalized(self) -> None:
        state = ControllerState()
        state.update_button("start", 1.0)
        state.update_button("left_x", -1.0)
        self.assertEqual(state.buttons["plus"], 1.0)
        self.assertEqual(state.axes["left_x"], -1.0)

    def test_motion_fusion_keeps_quaternion_normalized(self) -> None:
        fusion = MotionFusion()
        output = fusion.update(
            Vector3(0.0, 0.0, 0.0),
            Vector3(0.0, 0.0, 9.81),
            timestamp=0.0,
        )
        length = math.sqrt(sum(value * value for value in output.quaternion))
        self.assertAlmostEqual(length, 1.0, places=6)
        self.assertTrue(all(math.isfinite(value) for value in output.orientation.__dict__.values()))


if __name__ == "__main__":
    unittest.main()
