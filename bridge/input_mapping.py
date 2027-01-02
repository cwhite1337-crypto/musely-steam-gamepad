"""Controller normalization and motion fusion for the Musely bridge.

The fusion structure is adapted from Cemu's ``MahonySensorFusion`` in
``src/input/motion/Mahony.h``. Cemu is distributed under MPL-2.0; see
``THIRD_PARTY_NOTICES.md``. This module is an independent Python
implementation and does not depend on Cemu.
"""

from __future__ import annotations

import math
import time
from dataclasses import dataclass, field


@dataclass(frozen=True)
class Vector3:
    x: float
    y: float
    z: float

    def length(self) -> float:
        return math.sqrt(self.x * self.x + self.y * self.y + self.z * self.z)

    def normalized(self) -> "Vector3":
        length = self.length()
        if length <= 1e-6:
            return self
        return Vector3(self.x / length, self.y / length, self.z / length)

    def __sub__(self, other: "Vector3") -> "Vector3":
        return Vector3(self.x - other.x, self.y - other.y, self.z - other.z)

    def __add__(self, other: "Vector3") -> "Vector3":
        return Vector3(self.x + other.x, self.y + other.y, self.z + other.z)

    def __mul__(self, scalar: float) -> "Vector3":
        return Vector3(self.x * scalar, self.y * scalar, self.z * scalar)

    def cross(self, other: "Vector3") -> "Vector3":
        return Vector3(
            self.y * other.z - self.z * other.y,
            self.z * other.x - self.x * other.z,
            self.x * other.y - self.y * other.x,
        )


@dataclass(frozen=True)
class MotionOutput:
    gyro: Vector3
    accel: Vector3
    orientation: Vector3
    quaternion: tuple[float, float, float, float]


class MotionFusion:
    """Integrate radians/sec gyro data with accelerometer gravity."""

    def __init__(self) -> None:
        root_half = math.sqrt(0.5)
        self._q = (root_half, root_half, 0.0, 0.0)
        self._bias = Vector3(0.0, 0.0, 0.0)
        self._bias_sum = Vector3(0.0, 0.0, 0.0)
        self._bias_samples = 0
        self._last_timestamp: float | None = None
        self._angles = Vector3(0.0, 0.0, 0.0)

    def update(
        self,
        gyro: Vector3,
        accel: Vector3,
        timestamp: float | None = None,
    ) -> MotionOutput:
        now = time.monotonic() if timestamp is None else timestamp
        delta = 1.0 / 60.0 if self._last_timestamp is None else now - self._last_timestamp
        self._last_timestamp = now
        delta = min(0.2, max(0.0, delta))

        self._update_bias(gyro)
        corrected = gyro - self._bias
        corrected = Vector3(
            0.0 if abs(corrected.x) < 0.015 else corrected.x,
            0.0 if abs(corrected.y) < 0.015 else corrected.y,
            0.0 if abs(corrected.z) < 0.015 else corrected.z,
        )

        normalized_accel = accel.normalized()
        if normalized_accel.length() > 1e-6:
            gravity = self._rotate(Vector3(0.0, 0.0, 1.0)) * 0.5
            corrected = corrected - gravity.cross(normalized_accel)

        self._q = self._normalize(self._integrate(self._q, corrected, delta))
        self._angles = self._orientation(self._q)
        return MotionOutput(corrected, accel, self._angles, self._q)

    def _update_bias(self, gyro: Vector3) -> None:
        if max(abs(gyro.x), abs(gyro.y), abs(gyro.z)) >= 0.35:
            return
        self._bias_sum = self._bias_sum + gyro
        self._bias_samples += 1
        if self._bias_samples >= 200:
            self._bias = self._bias_sum * (1.0 / self._bias_samples)

    def _rotate(self, vector: Vector3) -> Vector3:
        w, x, y, z = self._q
        return Vector3(
            (1 - 2 * (y * y + z * z)) * vector.x
            + 2 * (x * y - z * w) * vector.y
            + 2 * (x * z + y * w) * vector.z,
            2 * (x * y + z * w) * vector.x
            + (1 - 2 * (x * x + z * z)) * vector.y
            + 2 * (y * z - x * w) * vector.z,
            2 * (x * z - y * w) * vector.x
            + 2 * (y * z + x * w) * vector.y
            + (1 - 2 * (x * x + y * y)) * vector.z,
        )

    @staticmethod
    def _integrate(
        quaternion: tuple[float, float, float, float],
        gyro: Vector3,
        delta: float,
    ) -> tuple[float, float, float, float]:
        w, x, y, z = quaternion
        half_delta = 0.5 * delta
        dw = -x * gyro.x - y * gyro.y - z * gyro.z
        dx = w * gyro.x + y * gyro.z - z * gyro.y
        dy = w * gyro.y - x * gyro.z + z * gyro.x
        dz = w * gyro.z + x * gyro.y - y * gyro.x
        return (
            w + dw * half_delta,
            x + dx * half_delta,
            y + dy * half_delta,
            z + dz * half_delta,
        )

    @staticmethod
    def _normalize(
        quaternion: tuple[float, float, float, float],
    ) -> tuple[float, float, float, float]:
        length = math.sqrt(sum(value * value for value in quaternion))
        if length <= 1e-9:
            return (1.0, 0.0, 0.0, 0.0)
        return tuple(value / length for value in quaternion)

    @staticmethod
    def _orientation(
        quaternion: tuple[float, float, float, float],
    ) -> Vector3:
        w, x, y, z = quaternion
        roll = math.atan2(2 * (z * w + x * y), 1 - 2 * (w * w + x * x))
        pitch_value = 2 * (z * x - y * w)
        pitch = math.copysign(math.pi / 2, pitch_value) if abs(pitch_value) >= 1 else math.asin(pitch_value)
        yaw = math.atan2(2 * (z * y + w * x), 1 - 2 * (x * x + y * y))
        return Vector3(roll, pitch, yaw)


ALIASES = {
    "lb": "l",
    "rb": "r",
    "lt": "zl",
    "rt": "zr",
    "start": "plus",
    "select": "minus",
}


def apply_deadzone(value: float, deadzone: float = 0.08) -> float:
    value = max(-1.0, min(1.0, value))
    if abs(value) <= deadzone:
        return 0.0
    sign = -1.0 if value < 0 else 1.0
    return sign * (abs(value) - deadzone) / (1.0 - deadzone)


@dataclass
class ControllerState:
    buttons: dict[str, float] = field(default_factory=dict)
    axes: dict[str, float] = field(default_factory=dict)
    motion: MotionOutput | None = None
    fusion: MotionFusion = field(default_factory=MotionFusion)

    def update_button(self, control: str, value: float) -> None:
        canonical = ALIASES.get(control, control)
        if canonical in {"left_x", "left_y", "right_x", "right_y"}:
            # The phone already applies the user's dead zone; a second one made sticks feel mushy.
            self.axes[canonical] = max(-1.0, min(1.0, float(value)))
        else:
            self.buttons[canonical] = max(0.0, min(1.0, float(value)))

    def update_motion(
        self,
        gyro: Vector3,
        accel: Vector3,
        timestamp: float | None = None,
    ) -> MotionOutput:
        self.motion = self.fusion.update(gyro, accel, timestamp)
        return self.motion
