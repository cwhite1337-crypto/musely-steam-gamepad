"""Instant replay built from Steam's own background recording (Game Recording).

Steam writes rolling 3-second DASH chunks to
userdata/<account>/gamerecordings/video/bg_<appid>_<date>_<time>/.
The last N chunks of the newest session are joined with ffmpeg into a 1080p H.264 MP4 for the phone. Only the signed-in Steam
account's folder is read.
"""

from __future__ import annotations

import os
import re
import shutil
import subprocess
import tempfile
import threading
import time
from pathlib import Path

import steam_profile

CHUNK_SECONDS = 3
MAX_SECONDS = 120
CHUNK_RE = re.compile(r"^chunk-stream([01])-(\d{5})\.m4s$")
SESSION_RE = re.compile(r"^bg_(\d+)_\d{8}_\d{6}$")
# A session that has not written for this long is treated as a finished game.
STALE_SECONDS = 20

ENCODERS = [
    ["-c:v", "h264_nvenc", "-preset", "p4", "-cq", "24", "-b:v", "0"],
    ["-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-threads", "4"],
]
NICE = ["nice", "-n", "10"] if shutil.which("nice") else []

_lock = threading.Lock()
_cache: dict[tuple, Path] = {}
CACHE_DIR = Path(tempfile.gettempdir()) / f"musely-replay-{os.getuid() if hasattr(os, 'getuid') else 'user'}"


def recordings_dir() -> Path | None:
    user = steam_profile.active_user()
    if not user:
        return None
    path = Path(user["root"]) / "userdata" / user["account_id"] / "gamerecordings"
    return path if path.is_dir() else None


def _sessions(base: Path) -> list[Path]:
    video = base / "video"
    try:
        found = [p for p in video.iterdir() if p.is_dir() and SESSION_RE.match(p.name)]
    except OSError:
        return []
    return sorted(found, key=lambda p: p.stat().st_mtime, reverse=True)


def _complete_chunks(session: Path) -> dict[int, dict[str, Path]]:
    chunks: dict[int, dict[str, Path]] = {}
    for item in session.iterdir():
        match = CHUNK_RE.match(item.name)
        if match:
            chunks.setdefault(int(match.group(2)), {})[match.group(1)] = item
    # Keep only numbers with both audio and video present.
    return {n: s for n, s in chunks.items() if "0" in s and "1" in s}


def status() -> dict:
    """Describe whether Steam's background recording is producing footage."""
    if not shutil.which("ffmpeg"):
        return {"state": "no_ffmpeg", "seconds": 0}
    base = recordings_dir()
    if base is None:
        return {"state": "no_steam", "seconds": 0}
    sessions = _sessions(base)
    if not sessions:
        return {"state": "no_recording", "seconds": 0}
    session = sessions[0]
    try:
        age = time.time() - max(p.stat().st_mtime for p in session.iterdir())
        count = len(_complete_chunks(session))
    except (OSError, ValueError):
        return {"state": "no_recording", "seconds": 0}
    if age > STALE_SECONDS or count == 0:
        return {"state": "idle", "seconds": 0}
    match = SESSION_RE.match(session.name)
    return {"state": "recording", "seconds": count * CHUNK_SECONDS,
            "app_id": match.group(1) if match else ""}


def _encode(session: Path, chunks: dict[int, dict[str, Path]], wanted: list[int],
            out: Path) -> bool:
    """Join the wanted chunks of one session into a phone-friendly MP4."""
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=CACHE_DIR) as work:
        parts = {}
        for stream in ("0", "1"):
            target = Path(work) / f"stream{stream}.mp4"
            try:
                with target.open("wb") as handle:
                    handle.write((session / f"init-stream{stream}.m4s").read_bytes())
                    for number in wanted:
                        handle.write(chunks[number][stream].read_bytes())
            except OSError:
                return False
            parts[stream] = target
        result = None
        # Phones decode H.264 up to 1080p in hardware; Steam records 1440p HEVC.
        for encoder in ENCODERS:
            out.unlink(missing_ok=True)
            result = subprocess.run(
                NICE + ["ffmpeg", "-v", "error", "-y", "-i", str(parts["0"]),
                        "-i", str(parts["1"]), "-map", "0:v:0", "-map", "1:a:0?",
                        "-vf", "scale=-2:'min(1080,ih)'", *encoder, "-c:a", "copy",
                        "-movflags", "+faststart", str(out)],
                capture_output=True, timeout=600, check=False,
            )
            if result.returncode == 0:
                break
    if result is None or result.returncode != 0 or not out.is_file() or out.stat().st_size == 0:
        out.unlink(missing_ok=True)
        return False
    return True


def build_clip(seconds: int) -> Path | None:
    """Return an MP4 of the last `seconds` of the newest recording, or None."""
    seconds = max(CHUNK_SECONDS, min(int(seconds), MAX_SECONDS))
    base = recordings_dir()
    if base is None or not shutil.which("ffmpeg"):
        return None
    sessions = _sessions(base)
    if not sessions:
        return None
    session = sessions[0]
    try:
        chunks = _complete_chunks(session)
    except OSError:
        return None
    # The newest complete chunk may still be settling; drop it for safety.
    numbers = sorted(chunks)[:-1] or sorted(chunks)
    if not numbers:
        return None
    wanted = numbers[-max(1, seconds // CHUNK_SECONDS):]
    key = (session.name, wanted[0], wanted[-1])
    with _lock:
        cached = _cache.get(key)
        if cached and cached.is_file():
            return cached
        CACHE_DIR.mkdir(parents=True, exist_ok=True)
        CACHE_DIR.chmod(0o700)
        for stale in CACHE_DIR.glob("*.mp4"):
            stale.unlink(missing_ok=True)
        _cache.clear()
        out = CACHE_DIR / f"replay_{session.name}_{wanted[0]}_{wanted[-1]}.mp4"
        if not _encode(session, chunks, wanted, out):
            return None
        _cache[key] = out
        return out


CLIP_RE = re.compile(r"^clip_(\d+)_(\d{8})_(\d{6})$")
DURATION_RE = re.compile(r'mediaPresentationDuration="PT(?:(\d+)H)?(?:(\d+)M)?([\d.]+)S"')


def _clip_seconds(clip: Path) -> float:
    total = 0.0
    for mpd in (clip / "video").glob("*/session.mpd"):
        try:
            match = DURATION_RE.search(mpd.read_text(errors="ignore"))
        except OSError:
            continue
        if match:
            total += int(match.group(1) or 0) * 3600 + int(match.group(2) or 0) * 60 + float(match.group(3))
    return total


def list_steam_clips() -> list[dict]:
    """Clips the player saved in Steam (Ctrl+F11), newest first."""
    base = recordings_dir()
    if base is None or not (base / "clips").is_dir():
        return []
    found = []
    for clip in (base / "clips").iterdir():
        match = CLIP_RE.match(clip.name)
        if not match or not clip.is_dir():
            continue
        found.append({"id": clip.name, "app_id": match.group(1),
                      "stamp": match.group(2) + match.group(3),
                      "seconds": round(_clip_seconds(clip), 1)})
    return sorted(found, key=lambda c: c["stamp"], reverse=True)


def steam_clip_dir(clip_id: str) -> Path | None:
    base = recordings_dir()
    if base is None or not CLIP_RE.match(clip_id):
        return None
    path = base / "clips" / clip_id
    return path if path.is_dir() else None


def steam_clip_thumbnail(clip_id: str) -> Path | None:
    clip = steam_clip_dir(clip_id)
    thumb = clip / "thumbnail.jpg" if clip else None
    return thumb if thumb and thumb.is_file() else None


def build_steam_clip(clip_id: str) -> Path | None:
    """Convert one saved Steam clip into a single MP4, cached per clip."""
    clip = steam_clip_dir(clip_id)
    if clip is None or not shutil.which("ffmpeg"):
        return None
    with _lock:
        CACHE_DIR.mkdir(parents=True, exist_ok=True)
        CACHE_DIR.chmod(0o700)
        out = CACHE_DIR / f"steam_{clip_id}.mp4"
        if out.is_file():
            return out
        pieces = []
        try:
            sessions = sorted(p for p in (clip / "video").iterdir()
                              if p.is_dir() and SESSION_RE.match(p.name))
            for index, session in enumerate(sessions):
                chunks = _complete_chunks(session)
                if not chunks:
                    continue
                piece = CACHE_DIR / f"steam_{clip_id}_{index}.mp4"
                if not _encode(session, chunks, sorted(chunks), piece):
                    return None
                pieces.append(piece)
            if not pieces:
                return None
            if len(pieces) == 1:
                pieces[0].replace(out)
                return out
            listing = CACHE_DIR / f"steam_{clip_id}.txt"
            listing.write_text("".join(f"file '{p}'\n" for p in pieces))
            result = subprocess.run(
                ["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i",
                 str(listing), "-c", "copy", "-movflags", "+faststart", str(out)],
                capture_output=True, timeout=600, check=False)
            listing.unlink(missing_ok=True)
            if result.returncode != 0:
                out.unlink(missing_ok=True)
                return None
            return out
        except OSError:
            return None
        finally:
            for piece in pieces:
                piece.unlink(missing_ok=True)
