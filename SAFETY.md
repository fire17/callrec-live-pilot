# Safety and proof boundaries

- Microphone: capture only after an on-screen Start tap. Denied permission is an error, never interpreted as silence.
- Notifications: required on Android 13+ so capture has a persistent visible Stop control.
- Foreground service/microphone: keeps that user-started capture alive while the screen is away. START_NOT_STICKY; no boot receiver.
- Optional accessibility: no window content retrieval, actions or automatic capture. It is not a declaration that the app qualifies for Play accessibility-tool status.
- No INTERNET, call log, phone-state, call placement, overlay or storage permissions.
- No PCM, transcript or caller identities written to logs/files. Signal counters and error codes only.
- Synthetic demo is labelled synthetic. No level/quiet/music state is called speech, a human answer, remote audio, or agent understanding.
- NewLive's browser mic currently enables AEC/NS, which can erase the far-side leakage CallRec tries to preserve. A future native PCM→WebRTC adapter needs its own source identity, consent, authentication and cancellation proofs; a browser getUserMedia call is not that adapter.
- No TTS/playback-uplink claim: hearing local speaker audio does not prove the remote party hears it.
- Real-call tests require explicit consent and an announcement before dialing. This repository contains no call test recordings.
- GitHub Actions is the only application build path for this pilot. Tests and artifacts have independent jobs and evidence; tests do not gate the APK. A privacy/source-export scan still gates uploading source. Report test failures honestly alongside any built artifact. No release/publishing/install action follows a build automatically.
