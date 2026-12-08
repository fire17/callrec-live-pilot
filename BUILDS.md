# Build evidence

## 0.1.0-probe — 2026-12-08

- Source commit: `7c7055ec80a6f4c78cd7b0380a2b6e13b49b9794`.
- [GitHub Actions run 48060947998](https://github.com/fire17/callrec-live-pilot/actions/runs/48060947998).
- Independent `tests` job: **23 JVM tests, 0 failures, 0 errors, 0 skipped**, Android lint passed. Counts verified from downloaded test XML, not inferred from a green workflow.
- Independent `apk` job: debug APK built; package/permissions/signature checks passed.
- APK: `pilot-debug.apk`, **2,583,221 bytes**.
- SHA-256: `6f5a4497f0f14d081b85a38903e98439de6cc466c928c6913bece2eaf5723f22` (downloaded artifact hash equals the CI checksum).
- Package: `com.fire17.callrec.livepilot`.
- Requested permissions: RECORD_AUDIO, POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE. No INTERNET, call-log, phone-state or call-placement permission.
- **Not tested:** device installation, real capture, far-end voice, phone/WhatsApp call behaviour, accessibility grant, agent pairing, Live1.1 integration or speech injection.
- This is an offline capture diagnostic, not the completed live-agent app.

The first run, 48060530821, failed in Android SDK setup before compilation/tests because the setup action requested Google's removed `tools` package. The corrected run explicitly requests `platform-tools`. No APK was produced by that first run.

Non-blocking CI warnings: several actions use deprecated version lines/Node runtimes; the runner completed them successfully. Upgrading those pins is follow-up maintenance, not a capability proof.
