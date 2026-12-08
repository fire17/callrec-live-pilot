package com.fire17.callrec.livepilot

import java.util.UUID
import kotlin.math.abs

enum class Phase { IDLE, CAPTURING, SIGNAL, NO_SIGNAL, SILENCED, ERROR, STOPPED }
data class PcmFrame(val sessionId: String, val sequence: Long, val timestampNanos: Long,
    val sampleRate: Int, val source: Int, val samples: ShortArray, val discontinuity: Boolean = false)
data class Snapshot(val sessionId: String = "", val phase: Phase = Phase.IDLE, val frames: Long = 0,
    val peak: Int = 0, val sampleRate: Int = 0, val source: Int = 0, val silenced: Boolean? = null,
    val detail: String = "", val timestampNanos: Long = 0)

/** PCM is consumed in memory only. A signal is never evidence of speech, a remote voice or a human answering. */
class Session {
    @Volatile var snapshot = Snapshot(); private set
    @Synchronized fun begin(): String {
        val id = UUID.randomUUID().toString()
        snapshot = Snapshot(id, Phase.CAPTURING, detail = "capture_started")
        return id
    }
    @Synchronized fun frame(frame: PcmFrame, silenced: Boolean?): Boolean {
        val s = snapshot
        if (frame.sessionId != s.sessionId || s.phase in setOf(Phase.STOPPED, Phase.ERROR, Phase.IDLE)) return false
        require(frame.sampleRate > 0)
        if (frame.sequence < s.frames || frame.timestampNanos < s.timestampNanos) return false
        val peak = frame.samples.maxOfOrNull { abs(it.toInt()) } ?: 0
        val phase = when { silenced == true -> Phase.SILENCED; peak < Scorer.DEAD_MAX -> Phase.NO_SIGNAL; else -> Phase.SIGNAL }
        snapshot = s.copy(phase = phase, frames = frame.sequence + 1, peak = peak,
            sampleRate = frame.sampleRate, source = frame.source, silenced = silenced,
            detail = if (frame.discontinuity) "source_changed" else "pcm_observed", timestampNanos = frame.timestampNanos)
        return true
    }
    @Synchronized fun fail(id: String, reason: String) {
        if (id == snapshot.sessionId && snapshot.phase != Phase.STOPPED) snapshot = snapshot.copy(phase = Phase.ERROR, detail = reason)
    }
    @Synchronized fun stop(id: String) {
        if (id == snapshot.sessionId && snapshot.phase != Phase.ERROR) snapshot = snapshot.copy(phase = Phase.STOPPED, detail = "capture_ended")
    }
}

/** Explicit synthetic fixture. No transcript text is inferred from amplitude and no connection is fabricated. */
object SyntheticDemo {
    fun run(): Snapshot {
        val session = Session(); val id = session.begin()
        session.frame(PcmFrame(id, 0, 1, 16_000, Src.VR, shortArrayOf(0, 1200, -1200)), false)
        return session.snapshot.copy(detail = "SYNTHETIC fixture, not call audio or agent analysis")
    }
}
object PilotState { val session = Session() }
