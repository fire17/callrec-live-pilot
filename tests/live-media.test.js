'use strict';
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
function fixture() {
  const offers = [], sources = [], buffers = [], events = [];
  class Context {
    constructor() { this.currentTime = 0; this.state = 'running'; }
    resume() { return Promise.resolve(); }
    close() { this.closed = true; return Promise.resolve(); }
    createMediaStreamDestination() { return {stream: {getAudioTracks: () => [{}], getTracks: () => [{stop() {}}]}}; }
    createBuffer(channels, length, rate) {
      const data = new Float32Array(length), b = {getChannelData: () => data, rate, data}; buffers.push(b); return b;
    }
    createBufferSource() { const s = {connect() {}, start(at) {this.at = at;}, stop() {this.stopped = true;}}; sources.push(s); return s; }
  }
  class Peer {
    constructor() { this.iceGatheringState = 'complete'; }
    addTrack(t) { this.track = t; }
    createOffer() { return Promise.resolve({type: 'offer', sdp: 'v=0 synthetic-offer'}); }
    setLocalDescription(o) { this.localDescription = o; return Promise.resolve(); }
    setRemoteDescription(o) { this.remoteDescription = o; return Promise.resolve(); }
    close() { this.closed = true; }
  }
  const root = {AudioContext: Context, RTCPeerConnection: Peer, setTimeout, clearTimeout,
    atob: value => Buffer.from(value, 'base64').toString('binary'),
    document: {getElementById: () => ({muted: true})},
    PilotNative: {offer: (id,sdp) => offers.push({id,sdp}), status: s => events.push(s), failed: id => events.push('failed:'+id), ready() {}}};
  vm.runInNewContext(fs.readFileSync('pilot/src/main/assets/live-media.js', 'utf8'), root);
  return {media: root.PilotMedia, offers, sources, buffers, events};
}
const pcm = samples => { const b=Buffer.alloc(samples.length*2);samples.forEach((n,i)=>b.writeInt16LE(n,2*i));return b.toString('base64'); };
test('offers a real-shaped WebRTC track without browser getUserMedia', async () => {
  const f=fixture();await f.media.start('a');assert.equal(f.offers.length,1);assert.equal(f.offers[0].id,'a');
});
test('decodes signed little-endian PCM at actual source sample rate',async()=>{
  const f=fixture();await f.media.start('a');assert.equal(f.media.push('a',0,16000,pcm([-32768,0,16384])),true);
  assert.equal(f.buffers[0].rate,16000);assert.deepEqual(Array.from(f.buffers[0].data),[-1,0,0.5]);
});
test('stale session and duplicate sequences cannot supply audio',async()=>{
  const f=fixture();await f.media.start('a');await f.media.start('b');
  assert.equal(f.media.push('a',0,16000,pcm([1])),false);assert.equal(f.media.push('b',0,16000,pcm([1])),true);
  assert.equal(f.media.push('b',0,16000,pcm([2])),false);
});
test('stop clears tracks and rejects future frames',async()=>{
  const f=fixture();await f.media.start('a');f.media.push('a',0,16000,pcm([1]));f.media.stop();
  assert.equal(f.sources[0].stopped,true);assert.equal(f.media.push('a',1,16000,pcm([1])),false);
});
test('buffer is bounded and overload is visible',async()=>{
  const f=fixture();await f.media.start('a');const chunk=pcm(new Array(1600).fill(1));
  for(let i=0;i<30;i++)f.media.push('a',i,16000,chunk);
  assert.ok(f.sources.length<=8);assert.ok(f.events.some(x=>x.includes('dropped')));
});
test('unsupported or oversized PCM and wrong-answer session are refused',async()=>{
  const f=fixture();await f.media.start('a');assert.equal(f.media.push('a',0,44100,pcm([1])),false);
  assert.equal(f.media.push('a',0,16000,pcm(new Array(1601).fill(1))),false);
  assert.equal(await f.media.answer('b','v=0 answer'),false);
  assert.equal(await f.media.answer('a','not SDP'),false);
  assert.equal(await f.media.answer('a','v=0 answer'),true);
});
test('native capture is never replaced by a second browser microphone',()=>{
  const s=fs.readFileSync('pilot/src/main/assets/live-media.js','utf8');assert.ok(!s.includes('navigator.mediaDevices'));
  assert.ok(s.includes('audio.muted = true'));assert.ok(!s.includes('ctx.destination'));
});
