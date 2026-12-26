#!/usr/bin/env python3
"""Start the paired Musely bridge."""

import importlib.util
from pathlib import Path
import sys


daemon_path = Path(__file__).with_name("daemon.py")
spec = importlib.util.spec_from_file_location("musely_bridge_daemon", daemon_path)
if spec is None or spec.loader is None:
    raise RuntimeError(f"Unable to load bridge daemon from {daemon_path}")
daemon = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = daemon
spec.loader.exec_module(daemon)


if __name__ == "__main__":
    daemon.main()
