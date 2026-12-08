'use strict';
// Native PCM replaces getUserMedia: AudioBuffer(sampleRate) is resampled by WebAudio into the WebRTC track.
(function (root) {
  let epoch = 0, session = '', ctx = null, pc = null, destination = null, nextAt = 0;
  let sequence = -1, pending = new Set(), dropped = 0;
  const status = text => root.PilotNative.status(String(text).slice(0, 160));
  function stop() {
    ++epoch; session = ''; sequence = -1; nextAt = 0;
    for (const source of pending) { try { source.stop(); } catch (_) {} }
    pending.clear();
    if (pc) { pc.ontrack = null; pc.onconnectionstatechange = null; pc.close(); }
    if (destination) destination.stream.getTracks().forEach(t => t.stop());
    if (ctx) ctx.close().catch(() => {});
    pc = ctx = destination = null;
    const audio = root.document && root.document.getElementById('remote');
    if (audio) audio.srcObject = null;
  }
  async function start(id) {
    stop(); const generation = epoch; session = id; dropped = 0;
    try {
      const AudioContext = root.AudioContext || root.webkitAudioContext;
      ctx = new AudioContext(); await ctx.resume();
      if (generation !== epoch) return;
      destination = ctx.createMediaStreamDestination();
      pc = new root.RTCPeerConnection(); const connection = pc;
      destination.stream.getAudioTracks().forEach(t => connection.addTrack(t, destination.stream));
      connection.ontrack = ev => {
        if (generation !== epoch) return;
        const audio = root.document.getElementById('remote');
        audio.muted = true; // Listen-only playback policy. Not proof that the engine never synthesises.
        audio.srcObject = ev.streams[0] || new root.MediaStream([ev.track]);
      };
      connection.onconnectionstatechange = () => {
        if (generation !== epoch) return;
        status('WebRTC: ' + connection.connectionState + ' (model hearing unverified)');
        if (['failed', 'closed', 'disconnected'].includes(connection.connectionState)) root.PilotNative.failed(id);
      };
      await connection.setLocalDescription(await connection.createOffer());
      if (generation !== epoch) return;
      await new Promise(resolve => {
        if (connection.iceGatheringState === 'complete') return resolve();
        const timeout = setTimeout(resolve, 1500);
        connection.onicegatheringstatechange = () => { if (connection.iceGatheringState === 'complete') { clearTimeout(timeout); resolve(); } };
      });
      if (generation !== epoch) return;
      root.PilotNative.offer(id, connection.localDescription.sdp);
      status('SDP offered; waiting for Live1.1 answer');
    } catch (_) { if (generation === epoch) root.PilotNative.failed(id); }
  }
  function push(id, seq, sampleRate, encoded) {
    if (id !== session || !ctx || !destination || seq <= sequence) return false;
    if (![16000, 48000].includes(sampleRate) || typeof encoded !== 'string' || encoded.length > 16000) return false;
    const bytes = root.atob(encoded);
    if (!bytes.length || bytes.length % 2 || bytes.length > sampleRate / 5) return false; // at most 100ms mono
    sequence = seq;
    if (nextAt - ctx.currentTime > 0.6 || pending.size >= 8) { dropped++; status('PCM backlog dropped: ' + dropped); return false; }
    const buffer = ctx.createBuffer(1, bytes.length / 2, sampleRate), data = buffer.getChannelData(0);
    for (let i = 0; i < data.length; i++) {
      let value = bytes.charCodeAt(2 * i) | bytes.charCodeAt(2 * i + 1) << 8;
      if (value >= 32768) value -= 65536;
      data[i] = value / 32768;
    }
    const source = ctx.createBufferSource(); source.buffer = buffer; source.connect(destination);
    source.onended = () => pending.delete(source); pending.add(source);
    nextAt = Math.max(nextAt, ctx.currentTime + 0.04); source.start(nextAt); nextAt += data.length / sampleRate;
    return true;
  }
  async function answer(id, sdp) {
    if (id !== session || !pc || typeof sdp !== 'string' || !sdp.startsWith('v=0')) return false;
    const generation = epoch;
    try { await pc.setRemoteDescription({type: 'answer', sdp}); return generation === epoch; }
    catch (_) { if (generation === epoch) root.PilotNative.failed(id); return false; }
  }
  root.PilotMedia = {start, stop, push, answer};
  if (root.PilotNative.ready) root.PilotNative.ready();
})(globalThis);
