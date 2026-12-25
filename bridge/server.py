#!/usr/bin/env python3
"""Receive and inspect Musely controller packets on Ubuntu."""

from __future__ import annotations

import argparse
import asyncio
import json
from dataclasses import dataclass
from typing import Any


@dataclass
class BridgeConfig:
    host: str
    port: int


class PacketProtocol(asyncio.DatagramProtocol):
    def __init__(self) -> None:
        self.transport: asyncio.DatagramTransport | None = None

    def connection_made(
        self, transport: asyncio.BaseTransport
    ) -> None:
        self.transport = transport  # type: ignore[assignment]
        address = self.transport.get_extra_info("sockname")
        print(f"Listening for Musely packets on {address[0]}:{address[1]}")

    def datagram_received(self, data: bytes, addr: Any) -> None:
        try:
            packet = json.loads(data)
        except (UnicodeDecodeError, json.JSONDecodeError):
            print(f"Ignoring invalid packet from {addr[0]}:{addr[1]}")
            return

        if not isinstance(packet, dict) or not isinstance(packet.get("type"), str):
            print(f"Ignoring malformed packet from {addr[0]}:{addr[1]}")
            return

        print(f"{addr[0]}:{addr[1]} {json.dumps(packet, separators=(',', ':'))}")

    def error_received(self, exc: Exception) -> None:
        print(f"UDP receive error: {exc}")


async def run(config: BridgeConfig) -> None:
    loop = asyncio.get_running_loop()
    transport, _ = await loop.create_datagram_endpoint(
        PacketProtocol,
        local_addr=(config.host, config.port),
    )
    try:
        await asyncio.Future()
    finally:
        transport.close()


def parse_args() -> BridgeConfig:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="0.0.0.0")
    parser.add_argument("--port", type=int, default=38127)
    args = parser.parse_args()
    return BridgeConfig(host=args.host, port=args.port)


if __name__ == "__main__":
    try:
        asyncio.run(run(parse_args()))
    except KeyboardInterrupt:
        pass
