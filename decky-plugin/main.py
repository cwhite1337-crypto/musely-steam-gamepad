from __future__ import annotations

import asyncio
import json
import subprocess
import sys
import urllib.request
from pathlib import Path

import decky
from update_checker import check_latest


class Plugin:
    def __init__(self) -> None:
        self.bridge: subprocess.Popen[str] | None = None
        self.bridge_root = Path(__file__).resolve().parent / "bridge"
        version_file = Path(__file__).resolve().parent / "VERSION"
        self.version = version_file.read_text().strip() if version_file.exists() else "0.1.6"

    async def _main(self) -> None:
        decky.logger.info("Musely Gamepad plugin loaded")
        status = await self.start_bridge()
        if status.get("running"):
            decky.logger.info("Musely bridge started with Decky")
        else:
            decky.logger.error("Unable to start Musely bridge: %s", status.get("error"))

    async def _unload(self) -> None:
        await self.stop_bridge()

    async def start_bridge(self) -> dict[str, object]:
        if self.bridge and self.bridge.poll() is None:
            return await self.status()
        existing = await self.status()
        if existing.get("running"):
            return existing

        script = self.bridge_root / "server.py"
        if not script.exists():
            return {"running": False, "error": "Bundled bridge is missing"}

        self.bridge = subprocess.Popen(
            [sys.executable, str(script)],
            cwd=str(self.bridge_root.parent),
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            text=True,
        )
        await asyncio.sleep(0.25)
        return await self.status()

    async def stop_bridge(self) -> dict[str, object]:
        if self.bridge and self.bridge.poll() is None:
            self.bridge.terminate()
            try:
                await asyncio.to_thread(self.bridge.wait, 3)
            except subprocess.TimeoutExpired:
                self.bridge.kill()
        self.bridge = None
        return {"running": False}

    async def status(self) -> dict[str, object]:
        process_running = self.bridge is not None and self.bridge.poll() is None
        try:
            response = await asyncio.to_thread(
                urllib.request.urlopen,
                "http://127.0.0.1:38129/api/info",
                1,
            )
            with response:
                info = json.loads(response.read())
            return {"running": True, **info}
        except (OSError, ValueError) as error:
            if process_running:
                return {"running": True, "starting": True, "error": str(error)}
            return {"running": False, "error": str(error)}

    async def check_update(self) -> dict[str, object]:
        try:
            return await asyncio.to_thread(check_latest, self.version)
        except (OSError, ValueError, TypeError) as error:
            return {"current_version": self.version, "error": str(error)}
