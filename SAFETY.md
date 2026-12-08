# Safety and proof boundaries

- Start is an explicit owner action; live mode additionally names Live1.1/OpenAI and the exact paired genie before sharing. Provider/account retention is not verified; it is never promised zero.
- Microphone + visible notifications required; foreground microphone service has Stop, no sticky or boot restart. Denied permission, source failure, no signal, and client-silenced are distinct.
- INTERNET and ACCESS_NETWORK_STATE support owned iroh/WebRTC integration only. No call log, phone state, calls, overlay, contacts or storage permissions. Optional accessibility reads no window content, makes no clicks and starts no recording.
- No PCM files or diagnostic transcript logs. Pairing tokens, bridge secret, SDP and private stores never go into this repository or a message.
- Distinct ALPN, preference file and controller store; one binding; constant-time token comparison; codes expire/rotate. Forget is phone-side only. Host validates the exact pilot prefix and origin, not another app's line.
- Native PCM sends only inside an active user-started capture/session. Current capture id, unique media epoch, paired-link epoch and monotonic sequence must agree. Link loss/Stop/failure invalidates the session. Bounded native/WebAudio queues, explicit drops; no re-sending captured audio after reconnect.
- Only a locally constructed, trusted packaged WebView document has the native interface. External navigation, file/content access, subresources and frames blocked; no browser microphone or AEC.
- Display events are selected, call-id scoped and bounded; incoming conversation/model text cannot authorise actions. No phone action commands, IVR/DTMF tools or file uploads in the pilot adapter.
- Listen-only mutes remote playback; it does not claim engine synthesis is disabled. No speech-uplink injection exists.
- Existing NewLive source is imported by the local thin host adapter only; no shared host/bridge/private files are replaced and no service is started by CI.
- Real-call tests require explicit consent and prior notice; no third-party calls. Device hearing and remote-party audio are separate proofs from synthetic tests.
- GitHub Actions only for application builds. Tests and APK are independent; source/export privacy check still gates publication. No install/release follows a successful build automatically.
