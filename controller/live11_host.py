#!/usr/bin/env python3
"""Isolated adapter to the EXISTING NewLive paired host + Live1.1 bridge, not a new voice service.
No tokens/provider credentials are shipped. Pair from the owner's own message; run only on the verified Mac.
The selected NewLive source is imported locally at runtime, never copied with its private stores.
"""
from __future__ import annotations
import argparse
import asyncio
import hashlib
import importlib
import sys
import re
from pathlib import Path

ALPN = b"callrec-live-pilot/1"
GENIE = "agent:callrec"

class DisabledMedia:
    def handle(self, frame):
        return {"op": "media_error", "error": "media_disabled"}
    def close(self):
        pass

def client_id(node: str, genie: str) -> str:
    if genie != GENIE or len(node) != 64 or any(c not in "0123456789abcdef" for c in node):
        raise ValueError("invalid pilot identity")
    return "callrec-pilot-" + hashlib.sha256((node + "|" + genie).encode("ascii")).hexdigest()

def parse_pilot_line(line: str):
    m = re.fullmatch(r"CALLREC-LIVE\s+([0-9a-fA-F]{64}):([ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6})", line.strip(), re.IGNORECASE)
    if not m:
        raise ValueError("owner pilot pairing line required")
    return m.group(1).lower(), m.group(2).upper()

def runtime(root: Path):
    bridge = root.resolve() / "bridge"
    if not (bridge / "genie_host.py").is_file():
        raise ValueError("verified NewLive host source required")
    sys.path.insert(0, str(bridge))
    host = importlib.import_module("genie_host")
    host.ALPN = ALPN
    host.LINE_PREFIX = "CALLREC-LIVE"
    host.parse_line = parse_pilot_line  # Existing parser recognises NEWLIVE literally; do not consume another app's code.
    return host

async def run(host, phone_file: Path, secret_file: Path, port: int):
    cfg = host.load_phone(phone_file)
    if cfg.get("genie") != GENIE:
        raise ValueError("not this pilot's genie")
    identifier = client_id(cfg["node"], GENIE)
    # Reuse the existing loopback client, session cancellation, SDP/event protocol and liveness.
    # No shared host restart, listener, phone state store, media directory or provider login is created.
    bridge = host.Bridge(port, secret_path=secret_file, client_id=identifier, genie=GENIE)
    host.read_secret(secret_file)  # reads at runtime without displaying its value
    connect = host.make_connect(phone_file, expected_node=cfg["node"], expected_genie=GENIE)
    await host.run_forever(connect, bridge, session_kw={"media": DisabledMedia()})

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("command", choices=["pair", "run"])
    p.add_argument("--newlive-root", type=Path, required=True)
    p.add_argument("--pairing-line", help="one-time line sent by the owner; never log it")
    p.add_argument("--bridge-secret-file", type=Path)
    p.add_argument("--bridge-port", type=int, default=8790)
    p.add_argument("--store", type=Path, default=Path.home() / ".callrec-live-pilot" / "host" / "phone.json")
    a = p.parse_args()
    if not 1 <= a.bridge_port <= 65535:
        p.error("invalid bridge port")
    try:
        host = runtime(a.newlive_root)
        if a.command == "pair":
            if not a.pairing_line:
                p.error("owner pairing line required")
            asyncio.run(host.do_pair(a.pairing_line, phone_file=a.store, genie=GENIE))
        else:
            if a.bridge_secret_file is None:
                p.error("existing verified bridge secret FILE path required; never pass a secret value")
            asyncio.run(run(host, a.store, a.bridge_secret_file, a.bridge_port))
    except KeyboardInterrupt:
        return
    except Exception as e:
        print("pilot host failed: " + type(e).__name__, file=sys.stderr)
        raise SystemExit(1)

if __name__ == "__main__":
    main()
