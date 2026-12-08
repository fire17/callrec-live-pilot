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
import json
import os
import sys
import re
from pathlib import Path

ALPN = b"callrec-live-pilot/1"
GENIE = "agent:callrec"

def failure_category(error: Exception) -> str:
    # Fixed output vocabulary only. Never echo str(error), repr(error), traceback or a code/SDP.
    if isinstance(error, TimeoutError): return "transport_timeout"
    if isinstance(error, PermissionError): return "local_permission"
    if isinstance(error, FileNotFoundError): return "local_file_missing"
    if isinstance(error, FileExistsError): return "existing_pairing_refused"
    if isinstance(error, ModuleNotFoundError): return "runtime_dependency_missing"
    if isinstance(error, (ConnectionError, OSError)): return "transport_or_os_error"
    if type(error).__name__ == "Fatal": return "authentication_or_binding_refused"
    if isinstance(error, ValueError): return "input_or_source_pin_refused"
    if type(error).__name__ == "Fail": return "host_protocol_or_precondition_refused"
    return "operation_failed_unknown"

def diagnostic(stage: str, category: str = ""):
    allowed = {"runtime_checked", "owner_line_validated", "metadata_checked", "transport_dial_started", "transport_authenticated", "pair_saved", "failed", "endpoint_bind_started", "endpoint_bound", "relay_lookup_started", "relay_lookup_done", "connect_started", "transport_connected", "stream_open_started", "stream_opened", "auth_write_started", "auth_written", "hello_read_started", "hello_received"}
    if stage not in allowed: raise ValueError("invalid diagnostic stage")
    print(json.dumps({"pilot_stage": stage, "category": category}), file=sys.stderr, flush=True)

async def diagnostic_dial(host, node, relay_hint, auth, *, genie=GENIE, iro=None):
    """Same pinned iroh_dial protocol/deadlines, with fixed stage labels around awaits.
    This does not run until explicitly passed into ONE reviewed pair attempt.
    """
    if iro is None:
        import iroh as iro
    iro.iroh_ffi.uniffi_set_event_loop(asyncio.get_running_loop())
    diagnostic("endpoint_bind_started")
    ep = await iro.Endpoint.bind(iro.EndpointOptions(preset=iro.preset_n0(), alpns=[ALPN]))
    diagnostic("endpoint_bound")
    try:
        async def go():
            diagnostic("relay_lookup_started")
            relay = await asyncio.to_thread(host.relay_of, node) or relay_hint
            diagnostic("relay_lookup_done")
            direct = [a for a in os.environ.get("NEWLIVE_DIRECT", "").split(",") if a]
            addr = iro.EndpointAddr(iro.EndpointId.from_string(node), relay, direct)
            diagnostic("connect_started")
            conn = await ep.connect(addr, ALPN)
            diagnostic("transport_connected")
            diagnostic("stream_open_started")
            bi = await conn.open_bi()
            diagnostic("stream_opened")
            send, recv = bi.send(), bi.recv()
            hello = {"auth": auth, "genie": genie}
            title = await asyncio.to_thread(host.genie_title, genie)
            if title: hello["title"] = title
            wa = await asyncio.to_thread(host.genie_whatsapp, genie)
            if wa: hello["whatsapp"] = wa
            diagnostic("auth_write_started")
            await host.write_frame(send, hello)
            diagnostic("auth_written")
            diagnostic("hello_read_started")
            reply = await host.read_frame(recv)
            diagnostic("hello_received")
            return host.IrohLink(ep, conn, send, recv, reply, relay)
        link = await asyncio.wait_for(go(), host.DIAL_TIMEOUT)
    except BaseException:
        try: await asyncio.wait_for(ep.close(), 3)
        except Exception: pass
        raise
    try:
        host.check_hello(link.hello)
    except BaseException:
        await link.close()
        raise
    return link

async def pair_once(host, line: str, store: Path, *, dial_impl=diagnostic_dial):
    if store.exists() or store.is_symlink():
        raise FileExistsError("existing pairing retained")
    parse_pilot_line(line)
    diagnostic("owner_line_validated")
    # The existing dial timeout includes optional route/groups lookup (10+15s vs a 15s dial deadline).
    # Warm only this origin's metadata cache first; do not change auth timeout, route or group permissions.
    await asyncio.to_thread(host.genie_title, GENIE)
    diagnostic("metadata_checked")
    async def dial(*args, **kwargs):
        diagnostic("transport_dial_started")
        link = await dial_impl(host, *args, **kwargs)
        diagnostic("transport_authenticated")
        return link
    result = await host.do_pair(line, dial=dial, phone_file=store, genie=GENIE)
    diagnostic("pair_saved")
    return result

class DisabledMedia:
    def handle(self, frame, **_):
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

def runtime(root: Path, expected_sha: str = ""):
    bridge = root.resolve() / "bridge"
    source = bridge / "genie_host.py"
    if not source.is_file():
        raise ValueError("verified NewLive host source required")
    if not re.fullmatch(r"[0-9a-f]{64}", expected_sha) or hashlib.sha256(source.read_bytes()).hexdigest() != expected_sha:
        raise ValueError("NewLive host source pin mismatch; review before running")
    sys.dont_write_bytecode = True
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
    p.add_argument("--genie-host-sha256", required=True, help="reviewed exact SHA256 of existing bridge/genie_host.py")
    p.add_argument("--bridge-secret-file", type=Path)
    p.add_argument("--bridge-port", type=int, default=8790)
    p.add_argument("--store", type=Path, default=Path.home() / ".callrec-live-pilot" / "host" / "phone.json")
    a = p.parse_args()
    if not 1 <= a.bridge_port <= 65535:
        p.error("invalid bridge port")
    try:
        host = runtime(a.newlive_root, a.genie_host_sha256)
        diagnostic("runtime_checked")
        if a.command == "pair":
            # Secret code never appears in process argv. Owner-supplied line comes through protected stdin.
            line = sys.stdin.readline(256).strip()
            asyncio.run(pair_once(host, line, a.store))
        else:
            if a.bridge_secret_file is None:
                p.error("existing verified bridge secret FILE path required; never pass a secret value")
            asyncio.run(run(host, a.store, a.bridge_secret_file, a.bridge_port))
    except KeyboardInterrupt:
        return
    except Exception as e:
        diagnostic("failed", failure_category(e))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
