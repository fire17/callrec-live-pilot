# CallRec Live Pilot

An isolated Android experiment: **CallRec native PCM → WebAudio MediaStream track → NewLive WebRTC signalling → Live1.1 (`gpt-live-1.1-codex`)**.

## Versions and evidence

- **0.1.0-probe** was an offline capture diagnostic only. Its CI APK/tests passed; it has no live-agent integration.
- **0.2.0-live11** adds the actual media adapter and its own Genie Link pairing. Compilation, adapter tests, real pairing and model hearing must each be verified separately. Read [BUILDS.md](BUILDS.md) for the dated build evidence; do not infer a runtime connection from source being present.

## Audio and lifecycle

- Native `AudioRecord`: voice-recognition source first, microphone fallback, PCM16 mono at 48/16 kHz, no AEC or second browser `getUserMedia`.
- Raw samples become an `AudioBuffer` at the actual source sample rate and are scheduled into a `MediaStreamAudioDestinationNode`. Its track goes on the same WebRTC/SDP path used by New Live.
- The phone listens on its own `callrec-live-pilot/1` ALPN. The selected genie dials and authenticates using this app's one-time code, then token. No provider token is in the APK.
- Link signalling carries offers, answers and selected display events—not PCM. WebRTC carries audio to Live1.1; it is **not** the old batch/live transcription route.
- User taps Start, explicitly confirms sharing with Live1.1/OpenAI and grants microphone/notification permissions. Paired alone never starts capture. Visible foreground notification + Stop; no boot/sticky restart.
- Stop/link loss/failed media stops capture and invalidates session epochs. Sequence/session checks and bounded queues reject old/duplicate frames and bound audio backlog.
- Listen-only defaults to muted model playback. This is not proof that the engine never synthesises, and no speech injection into cellular/WhatsApp uplink exists.

## Existing host reuse (Mac only)

`controller/live11_host.py` is a thin adapter around the **existing** NewLive `bridge/genie_host.py` and loopback bridge; it does not copy its private stores, start a replacement bridge or create another provider login.

Prerequisites: verified existing NewLive bridge/runtime, approved access to its secret **file path**, owner-installed pilot and an owner-sent `CALLREC-LIVE <node>:<code>` line. Pair only in the owner's 1:1 context; never publish that line, a token, SDP, or device config. The pilot's host store is separate (`~/.callrec-live-pilot/host/phone.json`, private permissions enforced by reused helpers). Always use `agent:callrec` for this pilot.

The adapter requires explicit `--newlive-root` and the reviewed `--genie-host-sha256` pin, and on `run`, `--bridge-secret-file`; these are local operator paths, not secret values to send in chat. Pairing reads the one-time owner line from protected stdin, never from process command-line arguments. Do not run until the shared-service owner confirms the boundary. No pairing or live host has been started by merely building this repository.

## Limits

- Not a dialer replacement, IVR classifier, caller-identity service or automatic call handler.
- Remote caller audio is unverified separately for cellular and WhatsApp. Local signal/amplitude is not speech, human-answer or far-end evidence.
- Optional accessibility context reads no window content and performs no actions. It requires a deliberate phone-side permission, does not guarantee call capture, and is not a claim of Play accessibility-tool eligibility.
- No local audio recording, no PCM/transcript diagnostic logs. Selected conversation events are bounded display data, never action authority. The model/provider may retain content under its own account policy; retention has **not** been verified here. A specific sharing consent is required before real audio.
- The app is distinct (`com.fire17.callrec.livepilot`); do not run it beside the established CallRec recorder due to microphone contention.
- No device install, real call, model hearing or speech injection is proved by CI.

## CI

Application builds run only in GitHub Actions. Independent `tests` and `apk` jobs; test failure does not block APK creation and is reported separately. The test job runs synthetic JS/Python adapter tests, Kotlin JVM tests and Android lint. The APK job checks package, permission boundary, signature, and SHA-256. Debug signing is runner-generated, unrelated to the established app, and not guaranteed stable across runs. No automatic installation, releases/tags or recording.

Source map: `Capture.kt`, `Session.kt`, `PilotLive.kt`, `PilotLink.kt`, `Binding.kt`, `FrameCodec.kt`, `CaptureService.kt`, `MainActivity.kt`, `assets/live-media.js`, `controller/live11_host.py`. Provenance and boundaries: [PROVENANCE.md](PROVENANCE.md), [SAFETY.md](SAFETY.md).
