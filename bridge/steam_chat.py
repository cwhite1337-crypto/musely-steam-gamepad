"""Friend status, chat history and sending through the Steam client's local debug port.

Steam exposes a Chrome DevTools endpoint on localhost:8080 when the
`.cef-enable-remote-debugging` file exists in the Steam folder. The bridge talks
to the already signed-in client UI over it, so no Steam credentials are needed.
"""

from __future__ import annotations

import base64
import json
import os
import socket
import struct
import urllib.request
from typing import Any

DEBUG_URL = "http://127.0.0.1:8080/json"
TIMEOUT = 8.0
MAX_MESSAGE_CHARS = 500
PERSONA_STATES = {0: "offline", 1: "online", 2: "busy", 3: "away", 4: "snooze",
                  5: "trade", 6: "play"}


class ChatUnavailable(Exception):
    """Steam is not running with its debug port enabled."""


class _WebSocket:
    """Minimal RFC 6455 client: text frames only, enough for DevTools."""

    def __init__(self, url: str) -> None:
        rest = url.removeprefix("ws://")
        host_port, _, path = rest.partition("/")
        host, _, port = host_port.partition(":")
        self.sock = socket.create_connection((host, int(port or 80)), timeout=TIMEOUT)
        key = base64.b64encode(os.urandom(16)).decode()
        self.sock.sendall((
            f"GET /{path} HTTP/1.1\r\nHost: {host_port}\r\nUpgrade: websocket\r\n"
            f"Connection: Upgrade\r\nSec-WebSocket-Key: {key}\r\n"
            "Sec-WebSocket-Version: 13\r\n\r\n").encode())
        response = b""
        while b"\r\n\r\n" not in response:
            chunk = self.sock.recv(4096)
            if not chunk:
                raise ChatUnavailable("handshake closed")
            response += chunk
        if b" 101 " not in response.split(b"\r\n", 1)[0]:
            raise ChatUnavailable("handshake refused")
        self.buffer = response.split(b"\r\n\r\n", 1)[1]

    def _read(self, size: int) -> bytes:
        while len(self.buffer) < size:
            chunk = self.sock.recv(65536)
            if not chunk:
                raise ChatUnavailable("connection closed")
            self.buffer += chunk
        data, self.buffer = self.buffer[:size], self.buffer[size:]
        return data

    def send(self, text: str) -> None:
        payload = text.encode()
        header = bytearray([0x81])
        if len(payload) < 126:
            header.append(0x80 | len(payload))
        elif len(payload) < 65536:
            header += bytes([0x80 | 126]) + struct.pack(">H", len(payload))
        else:
            header += bytes([0x80 | 127]) + struct.pack(">Q", len(payload))
        mask = os.urandom(4)
        masked = bytes(byte ^ mask[index % 4] for index, byte in enumerate(payload))
        self.sock.sendall(bytes(header) + mask + masked)

    def receive(self) -> str:
        message = b""
        while True:
            first, second = self._read(2)
            length = second & 0x7F
            if length == 126:
                length = struct.unpack(">H", self._read(2))[0]
            elif length == 127:
                length = struct.unpack(">Q", self._read(8))[0]
            payload = self._read(length)
            opcode = first & 0x0F
            if opcode == 8:
                raise ChatUnavailable("connection closed")
            if opcode in (0, 1, 2):
                message += payload
                if first & 0x80:
                    return message.decode()

    def close(self) -> None:
        self.sock.close()


def _evaluate(expression: str) -> Any:
    try:
        targets = json.load(urllib.request.urlopen(DEBUG_URL, timeout=TIMEOUT))
        url = next(t["webSocketDebuggerUrl"] for t in targets
                   if t.get("title") == "SharedJSContext")
        socket_ = _WebSocket(url)
    except (OSError, ValueError, StopIteration, KeyError) as error:
        raise ChatUnavailable(str(error)) from error
    try:
        socket_.send(json.dumps({"id": 1, "method": "Runtime.evaluate", "params": {
            "expression": expression, "returnByValue": True, "awaitPromise": True}}))
        while True:
            message = json.loads(socket_.receive())
            if message.get("id") != 1:
                continue
            if "exceptionDetails" in message.get("result", {}):
                raise ChatUnavailable("steam script error")
            return message["result"]["result"].get("value")
    except (OSError, ValueError) as error:
        raise ChatUnavailable(str(error)) from error
    finally:
        socket_.close()


def _script(steam_id: str, body: str) -> str:
    if not steam_id.isdigit():
        raise ValueError("steam_id must be digits")
    return (
        "(async()=>{const a=window.g_FriendsUIApp;"
        f"const c=a.m_ChatStore.GetFriendChat('{steam_id}');"
        f"{body}}})()"
    )


def statuses() -> dict[str, dict[str, Any]]:
    value = _evaluate(
        "JSON.stringify(window.g_FriendsUIApp.m_FriendStore.all_friends.map(f=>({"
        "id:f.persona.m_steamid.ConvertTo64BitString(),state:f.persona.m_ePersonaState,"
        "game:f.persona.m_strGameExtraInfo||f.current_game_name||'',"
        "unread:window.g_FriendsUIApp.m_ChatStore.GetFriendChat("
        "f.persona.m_steamid.ConvertTo64BitString()).unread_message_count||0})))")
    return {
        entry["id"]: {
            "status": PERSONA_STATES.get(entry["state"], "offline"),
            "game": entry["game"],
            "unread": entry["unread"],
        }
        for entry in json.loads(value or "[]")
    }


def messages(steam_id: str) -> list[dict[str, Any]]:
    value = _evaluate(_script(steam_id, (
        "const me=c.self.accountid;"
        "let history=[];"
        "try{history=(await c.GetMessagesFromTimeRange(0,0,0,0,'bridge')).messages}catch(e){}"
        "const seen=new Set();const out=[];"
        "for(const m of history.concat(c.m_rgChatMessages||[])){"
        "const key=m.rtTimestamp+'|'+m.unAccountID+'|'+m.strMessage;"
        "if(seen.has(key))continue;seen.add(key);"
        "out.push({mine:m.unAccountID===me,time:m.rtTimestamp,text:m.strMessage})}"
        "out.sort((x,y)=>x.time-y.time);"
        "return JSON.stringify(out.slice(-100))")))
    return json.loads(value or "[]")


def send(steam_id: str, text: str) -> dict[str, Any]:
    text = text.strip()
    if not text or len(text) > MAX_MESSAGE_CHARS:
        return {"ok": False, "error": "invalid_message"}
    _evaluate(_script(steam_id, f"await c.SendChatMessage({json.dumps(text)});return 'sent'"))
    return {"ok": True}
