#!/usr/bin/env python3
"""Developer tool: find a game's player-position floats by differential memory scanning.

Read-only (never writes to the game). Used to add a position plugin for a new game or patch.

  memscan.py pid                       print the game pid (override with --pid / MEMSCAN_EXE)
  memscan.py snap NAME                 snapshot all private writable memory
  memscan.py cand STILL1 STILL2 MOVED  floats unchanged between the two still snapshots, changed in MOVED
  memscan.py traj N1 N2 ...            floats that change smoothly at every step (snapshots taken while moving)
  memscan.py filt still|moved          re-read candidates live and keep the unchanged/changed ones
  memscan.py show [N]                  print candidates, grouped into x,y,z triples when possible
  memscan.py watch ADDR                live x,y,z (hex address) at 10 Hz

Workflow: stand still -> snap a; (wait) -> snap b; move -> snap c; cand a b c; then repeat
filt still / filt moved while you stand still / walk until few candidates remain.
"""
import json
import os
import struct
import subprocess
import sys
import time

import numpy as np

STATE = os.environ.get("MEMSCAN_DIR", "/tmp/memscan")
EXE = os.environ.get("MEMSCAN_EXE", "ff7remake_.exe")
CHUNK = 64 << 20


def game_pid():
    out = subprocess.run(["ps", "-eo", "pid,comm"], capture_output=True, text=True).stdout
    for line in out.splitlines()[1:]:
        pid, comm = line.split(None, 1)
        if comm.strip() == EXE[:15]:
            return int(pid)
    sys.exit(f"{EXE} is not running")


def regions(pid):
    for line in open(f"/proc/{pid}/maps"):
        parts = line.split()
        if parts[1] != "rw-p":
            continue
        a, b = (int(x, 16) for x in parts[0].split("-"))
        if 0x1000 <= b - a <= (1 << 30):
            yield a, b


def read_region(mem, a, b):
    out = bytearray()
    pos = a
    while pos < b:
        size = min(CHUNK, b - pos)
        try:
            mem.seek(pos)
            out += mem.read(size)
        except (OSError, ValueError):
            return None
        pos += size
    return bytes(out)


def cmd_snap(name):
    pid = game_pid()
    os.makedirs(STATE, exist_ok=True)
    index, total = [], 0
    with open(f"/proc/{pid}/mem", "rb", 0) as mem, open(f"{STATE}/{name}.bin", "wb") as out:
        for a, b in regions(pid):
            data = read_region(mem, a, b)
            if data is None:
                continue
            index.append((a, len(data)))
            out.write(data)
            total += len(data)
    json.dump(index, open(f"{STATE}/{name}.json", "w"))
    print(f"{name}: {len(index)} regions, {total >> 20} MB")


def load_snap(name):
    index = json.load(open(f"{STATE}/{name}.json"))
    blob = np.memmap(f"{STATE}/{name}.bin", dtype=np.uint8, mode="r")
    out, pos = {}, 0
    for a, n in index:
        out[a] = blob[pos:pos + n]
        pos += n
    return out


def cmd_cand(s1, s2, s3):
    a, b, c = load_snap(s1), load_snap(s2), load_snap(s3)
    addrs, vals = [], []
    for start, ra in a.items():
        rb, rc = b.get(start), c.get(start)
        if rb is None or rc is None:
            continue
        n = min(len(ra), len(rb), len(rc)) & ~3
        fa = np.frombuffer(ra[:n], dtype="<f4")
        fb = np.frombuffer(rb[:n], dtype="<f4")
        fc = np.frombuffer(rc[:n], dtype="<f4")
        with np.errstate(invalid="ignore"):
            keep = ((fa == fb) & (fc != fa) & np.isfinite(fc) & (np.abs(fc) < 1e7)
                    & (np.abs(fc - fa) > 0.05) & (np.abs(fc - fa) < 20000) & (np.abs(fa) > 1e-3))
        idx = np.nonzero(keep)[0]
        addrs.append(start + idx.astype(np.int64) * 4)
        vals.append(fc[idx])
    addrs, vals = np.concatenate(addrs), np.concatenate(vals)
    np.savez(f"{STATE}/cands.npz", addrs=addrs, vals=vals)
    print(len(addrs), "candidates")


def cmd_traj(names):
    """Keeps floats that change smoothly (every step, by a bounded amount) across snapshots."""
    snaps = [load_snap(n) for n in names]
    addrs, vals = [], []
    for start, first in snaps[0].items():
        if any(start not in s for s in snaps):
            continue
        n = min(len(s[start]) for s in snaps) & ~3
        arr = np.stack([np.frombuffer(s[start][:n], dtype="<f4") for s in snaps])
        with np.errstate(invalid="ignore", over="ignore"):
            steps = np.abs(np.diff(arr.astype(np.float64), axis=0))
            keep = (np.isfinite(arr).all(0) & (steps.min(0) > 0.5) & (steps.max(0) < 4000)
                    & (np.abs(arr).max(0) > 100) & (np.abs(arr).max(0) < 1e6))
        idx = np.nonzero(keep)[0]
        addrs.append(start + idx.astype(np.int64) * 4)
        vals.append(arr[-1][idx])
    addrs, vals = np.concatenate(addrs), np.concatenate(vals)
    np.savez(f"{STATE}/cands.npz", addrs=addrs, vals=vals)
    print(len(addrs), "smoothly changing candidates")


def read_floats(mem, addrs):
    """Reads float32 values at many addresses, one 1 MB block at a time."""
    out = np.full(len(addrs), np.nan, dtype=np.float32)
    blocks = addrs >> 20
    order = np.argsort(blocks, kind="stable")
    sorted_blocks = blocks[order]
    bounds = np.nonzero(np.diff(sorted_blocks))[0] + 1
    for group in np.split(order, bounds):
        base = int(blocks[group[0]]) << 20
        try:
            mem.seek(base)
            data = mem.read((1 << 20) + 4)
        except (OSError, ValueError):
            continue
        offs = addrs[group] - base
        ok = offs + 4 <= len(data)
        buf = np.frombuffer(data, dtype=np.uint8)
        for i, off in zip(group[ok], offs[ok]):
            out[i] = buf[off:off + 4].view("<f4")[0]
    return out


def cmd_filt(mode):
    pid = game_pid()
    data = np.load(f"{STATE}/cands.npz")
    addrs, old = data["addrs"], data["vals"]
    with open(f"/proc/{pid}/mem", "rb", 0) as mem:
        new = read_floats(mem, addrs)
    with np.errstate(invalid="ignore"):
        same = new == old
        keep = same if mode == "still" else (~same & np.isfinite(new) & (np.abs(new - old) > 0.05))
    np.savez(f"{STATE}/cands.npz", addrs=addrs[keep], vals=new[keep])
    print(int(keep.sum()), "candidates left")


def cmd_show(limit):
    data = np.load(f"{STATE}/cands.npz")
    addrs, vals = data["addrs"], data["vals"]
    have = {int(a): float(v) for a, v in zip(addrs, vals)}
    rows = []
    for a in sorted(have):
        if a + 4 in have or a + 8 in have:
            rows.append(a)
    print(len(addrs), "candidates;", len(rows), "with a neighbour")
    for a in (rows or [int(x) for x in addrs])[:limit]:
        print(hex(a), round(have[a], 2))


def cmd_watch(addr):
    pid = game_pid()
    base = int(addr, 16)
    with open(f"/proc/{pid}/mem", "rb", 0) as mem:
        while True:
            mem.seek(base)
            print("%.2f %.2f %.2f" % struct.unpack("<fff", mem.read(12)), end="\r", flush=True)
            time.sleep(0.1)


def main():
    args = sys.argv[1:]
    global EXE
    if not args:
        sys.exit(__doc__)
    cmd, rest = args[0], args[1:]
    if cmd == "pid":
        print(game_pid())
    elif cmd == "snap":
        cmd_snap(rest[0])
    elif cmd == "cand":
        cmd_cand(*rest)
    elif cmd == "traj":
        cmd_traj(rest)
    elif cmd == "filt":
        cmd_filt(rest[0])
    elif cmd == "show":
        cmd_show(int(rest[0]) if rest else 40)
    elif cmd == "watch":
        cmd_watch(rest[0])
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
