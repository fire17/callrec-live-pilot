# Build evidence

## 0.2.0-live11 — 2026-12-08

- Built source: `5000ca45b66758d9a1ee567f55df3a10e731cd92`.
- [GitHub Actions 48066996337](https://github.com/fire17/callrec-live-pilot/actions/runs/48066996337): independent APK and test/lint jobs **passed**.
- Downloaded XML: **26 JVM tests**, 0 failures/errors/skipped. Separate synthetic adapter step passed: **8 Python tests** and Node's raw-media suite (seven test cases in source). These are fakes, not a real model audio session.
- Downloaded APK: **19,050,706 bytes**; SHA-256 **`7b218079d26a4d77208731bf0b27223b8a23ed1af4cd6a7ecf0d635b5d1994ba`**, matched to CI checksum.
- Package `com.fire17.callrec.livepilot`, version code 2, `0.2.0-live11`, ARM64.
- Permissions: RECORD_AUDIO, INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE. No call log, phone state or call placement.
- Actual implementation: native PCM → WebAudio MediaStreamDestination → NewLive WebRTC/SDP signalling/Live1.1 path; separate iroh binding + thin existing-host adapter. Not the old transcription pipeline.
- **NOT yet proven:** installation, accessibility grant, own pairing/link, WebRTC call acceptance, model hearing the captured audio, remote caller audio on cellular/WhatsApp, or speech into uplink. No shared bridge restart/live host/call occurred for this build.
- Host start has a reviewed narrow boundary but still requires owner phone pairing/sharing consent and fresh hash/readiness checks.
- CI-generated debug signing is not stable across runs. An older pilot install may reject update-over. Do not uninstall automatically or assume its local state is disposable; explain package/state implications and let the owner choose. Never remove the established CallRec app.

First adapter build `02f7945` / Actions 48066071875 also passed independent APK/test jobs, but the newer run above includes queued-media epoch checks, actual bridge `sessionId` event binding, secret-safe stdin pairing and mandatory imported host source pin. Prefer the newer artifact.

## 0.1.0-probe — 2026-12-08

- Source `7c7055ec80a6f4c78cd7b0380a2b6e13b49b9794`; [Actions 48060947998](https://github.com/fire17/callrec-live-pilot/actions/runs/48060947998).
- Independent jobs: **23 JVM tests, 0 failures/errors/skipped**, lint and APK checks passed.
- APK 2,583,221 bytes, SHA-256 `6f5a4497f0f14d081b85a38903e98439de6cc466c928c6913bece2eaf5723f22`, verified from downloaded artifact.
- Offline capture diagnostic only; NO live-agent integration. Owner correctly requested the actual Live1.1 path afterwards. This probe is not completion of that request.

First run48060530821 failed in SDK setup before compile/tests due to removed Google SDK package `tools`; fixed by explicit `platform-tools`. No artifact from that run.

CI warnings: deprecated action/Node version lines executed successfully; maintenance remains, not a capability proof. No local application build was run.
