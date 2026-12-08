package com.fire17.callrec.livepilot

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean

/** Adapted from CallRec Recorder.open: VR first, MIC fallback, 48/16k PCM16 mono, no AEC.
 * Provisional source emits immediately, not after the established recorder's 20-second winner window.
 * No files, network or concurrent source probing; this first probe measures one source at a time. */
class Capture(private val session: Session) {
    private val running = AtomicBoolean(false)
    @Volatile private var record: AudioRecord? = null
    @Volatile private var id = ""
    @Volatile private var worker: Thread? = null

    @Synchronized fun start() {
        if (worker?.isAlive == true) return
        id = session.begin(); val mine = id; running.set(true)
        worker = Thread({ run(mine) }, "pilot-capture").also { it.start() }
    }
    fun stop() {
        running.set(false)
        session.stop(id)
        runCatching { record?.stop() }
        worker?.interrupt()
    }
    @SuppressLint("MissingPermission")
    private fun open(source: Int, hz: Int): AudioRecord? {
        var ar: AudioRecord? = null
        return try {
            val minimum = AudioRecord.getMinBufferSize(hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (minimum <= 0) return null
            val format = AudioFormat.Builder().setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            val builder = AudioRecord.Builder().setAudioSource(source).setAudioFormat(format)
                .setBufferSizeInBytes(maxOf(minimum * 4, hz))
            if (Build.VERSION.SDK_INT >= 30) builder.setPrivacySensitive(false)
            val input = builder.build(); ar = input
            if (input.state != AudioRecord.STATE_INITIALIZED) { input.release(); return null }
            input.startRecording()
            if (input.recordingState != AudioRecord.RECORDSTATE_RECORDING) { input.release(); return null }
            input
        } catch (_: Throwable) { runCatching { ar?.release() }; null }
    }
    private fun run(mine: String) {
        var ar: AudioRecord? = null
        try {
            var source = Src.VR; var hz = 48_000
            outer@ for (candidate in listOf(Src.VR, Src.MIC)) {
                for (rate in listOf(48_000, 16_000)) {
                    if (!running.get()) return
                    ar = open(candidate, rate)
                    if (ar != null) { source = candidate; hz = rate; break@outer }
                }
            }
            val input = ar ?: run { session.fail(mine, "audio_source_refused"); return }
            record = input
            val samples = ShortArray(hz / 10)
            var seq = 0L
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val n = input.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                if (!running.get()) break
                if (n <= 0) { session.fail(mine, "audio_read_error_$n"); break }
                val silenced = runCatching { input.activeRecordingConfiguration?.isClientSilenced }.getOrNull()
                val frame = PcmFrame(mine, seq++, SystemClock.elapsedRealtimeNanos(), hz, source, samples.copyOf(n))
                if (session.frame(frame, silenced)) PilotLive.pcm(frame, silenced)
            }
        } catch (_: SecurityException) { session.fail(mine, "microphone_permission_denied") }
        catch (_: Throwable) { if (running.get()) session.fail(mine, "capture_failed") }
        finally {
            runCatching { ar?.stop() }; runCatching { ar?.release() }
            if (record === ar) record = null
            running.set(false)
            android.os.Handler(android.os.Looper.getMainLooper()).post { PilotLive.captureEnded(mine) }
        }
    }
}
