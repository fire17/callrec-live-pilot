# Source provenance

Created 2026-12-08 as an isolated experiment, on the owner's request. Public repository and Actions builds expressly requested by the owner in the project's WhatsApp group; this does not authorise disclosure of old project data or live call capture.

- `SourcePick.kt`: selected pure source ids and amplitude-envelope scoring from the established CallRec source. Package renamed only.
- `SourcePickTest.kt`: selected source-scoring/order/concurrency-plan tests from that file's original test suite. File-naming and DSP tests are not ported because their modules are not included.
- `Capture.kt`: bounded adaptation of `Recorder.open`'s AudioRecord setup. This probe deliberately opens only VR then MIC, instead of a complete multi-source scorer, emits immediately and never writes PCM to disk.
- `gradlew`, `gradlew.bat`, `gradle/wrapper/*`: existing Gradle 8.11.1 tool wrapper, copied as build infrastructure. No local Gradle invocation performed.
- Session/UI/service/boundary tests and Actions workflow: new pilot code, not a copy of existing app state or private history.

0.2.0 source reuse: `Binding.kt` is copied from Storage Genie's proven binding source, with package/preference/pairing prefix renamed. `FrameCodec.kt` is copied from NewLive's pure frame codec. `PilotLink.kt` adapts the existing authenticated iroh endpoint/frame pattern on its own ALPN, without any phone/private state. `live-media.js`/`PilotLive.kt` are new raw-PCM→WebRTC adapters, replacing browser microphone acquisition; they are not an unchanged proven NewLive media path. `controller/live11_host.py` imports the already-installed NewLive host source locally and applies pilot ALPN/prefix/origin/store options, not a copy of its login/private directory. No credentials, media, live provider responses or device store are copied. No main CallRec signing identity is reused. A debug artifact is not evidence of real-device capture, far-end voice, pairing or a model hearing audio.
