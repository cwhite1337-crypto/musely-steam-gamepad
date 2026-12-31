"""Live performance numbers for the companion's graphs.

Temperatures, load and memory come straight from the OS. Frame rate cannot be
read from outside a game, so it comes from a MangoHud log when one is being
written (see docs/performance.md). Without that, fps is simply reported as null.
"""

from __future__ import annotations

import os
import subprocess
import sys
import threading
import time
from collections import deque
from pathlib import Path
from typing import Any, Callable

HISTORY_SECONDS = 120
IDLE_STOP_SECONDS = 30
FPS_STALE_SECONDS = 5

CPU_SENSORS = ("k10temp", "coretemp", "zenpower", "cpu_thermal")
CPU_TEMP_LABELS = ("Tctl", "Tdie", "Package id 0")


def _read(path: Path) -> str | None:
    try:
        return path.read_text().strip()
    except OSError:
        return None


def _milli(path: Path) -> float | None:
    value = _read(path)
    try:
        return int(value) / 1000 if value else None
    except ValueError:
        return None


def cpu_times(stat: str) -> tuple[int, int]:
    """Return (idle, total) jiffies from the first line of /proc/stat."""
    fields = [int(part) for part in stat.splitlines()[0].split()[1:]]
    return fields[3] + fields[4], sum(fields)


def cpu_percent(before: tuple[int, int], after: tuple[int, int]) -> float:
    total = after[1] - before[1]
    if total <= 0:
        return 0.0
    return round(100 * (1 - (after[0] - before[0]) / total), 1)


def ram_percent(meminfo: str) -> float | None:
    values: dict[str, int] = {}
    for line in meminfo.splitlines():
        name, _, rest = line.partition(":")
        if name in ("MemTotal", "MemAvailable"):
            values[name] = int(rest.split()[0])
    if "MemTotal" not in values or "MemAvailable" not in values:
        return None
    return round(100 * (1 - values["MemAvailable"] / values["MemTotal"]), 1)


def hwmon_cpu_temp(root: Path = Path("/sys/class/hwmon")) -> float | None:
    for hwmon in sorted(root.glob("hwmon*")):
        if _read(hwmon / "name") not in CPU_SENSORS:
            continue
        readings = {}
        for label_file in hwmon.glob("temp*_label"):
            label = _read(label_file)
            value = _milli(hwmon / label_file.name.replace("_label", "_input"))
            if label and value is not None:
                readings[label] = value
        for label in CPU_TEMP_LABELS:
            if label in readings:
                return round(readings[label], 1)
        value = _milli(hwmon / "temp1_input")
        if value is not None:
            return round(value, 1)
    return None


def parse_nvidia_smi(output: str) -> dict[str, float | None]:
    parts = [part.strip() for part in output.strip().splitlines()[0].split(",")]
    temp, load, used, total = (float(part) for part in parts[:4])
    return {"gpu_temp": temp, "gpu": load,
            "vram": round(100 * used / total, 1) if total else None}


def nvidia_gpu() -> dict[str, float | None] | None:
    try:
        output = subprocess.run(
            ["nvidia-smi", "--query-gpu=temperature.gpu,utilization.gpu,memory.used,memory.total",
             "--format=csv,noheader,nounits"],
            capture_output=True, text=True, timeout=3, check=True).stdout
        return parse_nvidia_smi(output)
    except (OSError, subprocess.SubprocessError, ValueError, IndexError):
        return None


def amd_gpu(drm: Path = Path("/sys/class/drm")) -> dict[str, float | None] | None:
    for device in sorted(drm.glob("card[0-9]*/device")):
        busy = _read(device / "gpu_busy_percent")
        if busy is None:
            continue
        temp = None
        for hwmon in device.glob("hwmon/hwmon*"):
            temp = _milli(hwmon / "temp1_input")
        used, total = _read(device / "mem_info_vram_used"), _read(device / "mem_info_vram_total")
        vram = round(100 * int(used) / int(total), 1) if used and total and int(total) else None
        return {"gpu_temp": temp, "gpu": float(busy), "vram": vram}
    return None


def mangohud_dirs() -> list[Path]:
    configured = os.environ.get("MUSELY_MANGOHUD_DIR")
    home = Path.home()
    return ([Path(configured)] if configured else []) + [
        Path("/tmp/MangoHud"), home / "MangoHud", home / ".local/share/MangoHud"]


def mangohud_fps(directories: list[Path] | None = None, now: float | None = None) -> float | None:
    """Latest frame rate from the newest MangoHud CSV that is still being written."""
    now = time.time() if now is None else now
    newest: tuple[float, Path] | None = None
    for directory in directories if directories is not None else mangohud_dirs():
        for path in directory.glob("*.csv"):
            try:
                modified = path.stat().st_mtime
            except OSError:
                continue
            if newest is None or modified > newest[0]:
                newest = (modified, path)
    if newest is None or now - newest[0] > FPS_STALE_SECONDS:
        return None
    try:
        with newest[1].open("rb") as handle:
            head = handle.read(4096).decode(errors="replace").splitlines()
            handle.seek(0, os.SEEK_END)
            size = handle.tell()
            handle.seek(max(0, size - 2048))
            tail = handle.read().decode(errors="replace").splitlines()
    except OSError:
        return None
    header = next((line for line in head if line.startswith("fps,")), None)
    if header is None or not tail or tail[-1] == header:
        return None
    try:
        # The last line may be half-written, so prefer the one before it.
        for line in (tail[-2], tail[-1]) if len(tail) > 1 else (tail[-1],):
            if line.startswith(("fps", "os,")):
                continue
            return round(float(line.split(",")[0]), 1)
    except ValueError:
        return None
    return None


class Sampler:
    """Samples once a second while someone is watching, then goes quiet."""

    def __init__(self, gpu_probe: Callable[[], dict[str, float | None] | None] | None = None,
                 fps_probe: Callable[[], float | None] = mangohud_fps) -> None:
        self._gpu_probe = gpu_probe or self._default_gpu
        self._fps_probe = fps_probe
        self._history: deque[dict[str, Any]] = deque(maxlen=HISTORY_SECONDS)
        self._lock = threading.Lock()
        self._last_request = 0.0
        self._running = False
        self._previous_cpu: tuple[int, int] | None = None

    @staticmethod
    def _default_gpu() -> dict[str, float | None] | None:
        return nvidia_gpu() or amd_gpu()

    def sample(self) -> dict[str, Any]:
        stat = _read(Path("/proc/stat")) if sys.platform.startswith("linux") else None
        cpu = None
        if stat:
            current = cpu_times(stat)
            if self._previous_cpu:
                cpu = cpu_percent(self._previous_cpu, current)
            self._previous_cpu = current
        meminfo = _read(Path("/proc/meminfo"))
        gpu = self._gpu_probe() or {}
        return {
            "t": int(time.time()),
            "fps": self._fps_probe(),
            "cpu": cpu,
            "cpu_temp": hwmon_cpu_temp(),
            "gpu": gpu.get("gpu"),
            "gpu_temp": gpu.get("gpu_temp"),
            "vram": gpu.get("vram"),
            "ram": ram_percent(meminfo) if meminfo else None,
        }

    def _loop(self) -> None:
        while time.time() - self._last_request < IDLE_STOP_SECONDS:
            started = time.time()
            reading = self.sample()
            with self._lock:
                self._history.append(reading)
            time.sleep(max(0.0, 1.0 - (time.time() - started)))
        with self._lock:
            self._running = False

    def snapshot(self, seconds: int = 60) -> list[dict[str, Any]]:
        """History for the last `seconds`; starting the sampler on first use."""
        self._last_request = time.time()
        with self._lock:
            if not self._running:
                self._running = True
                threading.Thread(target=self._loop, daemon=True).start()
            return list(self._history)[-max(1, min(seconds, HISTORY_SECONDS)):]
