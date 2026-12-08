package com.fire17.callrec.livepilot

import kotlin.math.log10

/** Audio-source ids (the MediaRecorder.AudioSource values, inlined so this file stays JVM-testable). */
object Src {
    const val MIC = 1
    const val VOICE_CALL = 4
    const val CAMCORDER = 5
    const val VR = 6
    const val COMM = 7
    const val UNPROCESSED = 9

    /** Every source Plan A opens, in default order (UNPROCESSED only where the phone reports support). */
    fun all(unprocessed: Boolean) = listOfNotNull(VR, MIC, COMM, CAMCORDER, VOICE_CALL, if (unprocessed) UNPROCESSED else null)

    fun tag(s: Int) = when (s) {
        VR -> "vr"; MIC -> "mic"; COMM -> "comm"; CAMCORDER -> "cam"; VOICE_CALL -> "call"; UNPROCESSED -> "raw"; else -> "s$s"
    }

    fun name(s: Int) = when (s) {
        VR -> "Voice recognition"; MIC -> "Microphone"; COMM -> "Voice communication"; CAMCORDER -> "Camcorder"
        VOICE_CALL -> "Voice call"; UNPROCESSED -> "Unprocessed"; else -> "Source $s"
    }

    fun nameOfTag(t: String) = listOf(VR, MIC, COMM, CAMCORDER, VOICE_CALL, UNPROCESSED).firstOrNull { tag(it) == t }?.let(::name) ?: t

    /** On-screen (Hebrew) name: the player card, the source chip and the home status line (vc127, MIND 2c25c529). */
    fun he(s: Int) = when (s) {
        VR -> "זיהוי קולי"; MIC -> "מיקרופון"; COMM -> "תקשורת"; CAMCORDER -> "מצלמה"; VOICE_CALL -> "שמע שיחה"; UNPROCESSED -> "גולמי"; else -> "מקור אחר"
    }

    fun heOfTag(t: String) = listOf(VR, MIC, COMM, CAMCORDER, VOICE_CALL, UNPROCESSED).firstOrNull { tag(it) == t }?.let(::he) ?: "מקור אחר"

    /** Remembered winner first (opening order can decide who gets the mic), the rest after. */
    fun order(candidates: List<Int>, best: Int?) =
        if (best != null && best in candidates) listOf(best) + (candidates - best) else candidates
}

data class TrackScore(val source: Int, val score: Double, val active: Double, val levelDb: Double, val dead: Boolean)

/**
 * Scores one track from its amplitude envelope (MediaRecorder.getMaxAmplitude every 100 ms, 0..32767).
 * - active: share of the timeline that stands ~10 dB above the track's own noise floor. Both sides talking
 *   fill more of the timeline than one side alone, so this is the "is the other side in here" proxy:
 *   an echo-cancelled source that strips the speaker leak scores lower.
 * - level: loudness of the active parts (quiet-but-clean beats almost-inaudible).
 * - clipping is penalised hard; an all-zero / near-zero track is dead (silenced by the OS).
 */
object Scorer {
    private const val CLIP = 32_000
    const val DEAD_MAX = 30
    private const val MIN_THR = 300

    fun score(source: Int, amps: IntArray, n: Int = amps.size): TrackScore {
        if (n <= 0) return TrackScore(source, -1.0, 0.0, -90.0, true)
        val sorted = amps.copyOf(n).also { it.sort() }
        if (sorted[n - 1] < DEAD_MAX) return TrackScore(source, -1.0, 0.0, -90.0, true)
        val thr = maxOf(sorted[n / 5] * 3, MIN_THR)
        var act = 0; var clip = 0; var sumDb = 0.0
        for (i in 0 until n) {
            val a = amps[i]
            if (a > thr) { act++; sumDb += 20 * log10(a / 32_767.0) }
            if (a >= CLIP) clip++
        }
        val active = act.toDouble() / n
        val level = if (act > 0) sumDb / act else -90.0
        val levelPts = ((level + 50) / 40).coerceIn(0.0, 1.0) * 20      // -50 dBFS → 0 … -10 dBFS → 20
        val s = active * 100 + levelPts - clip.toDouble() / n * 300
        return TrackScore(source, s, active, level, false)
    }

    /** Best live track; the remembered winner gets a small tie-break bonus. Null if every track is dead. */
    fun pick(scores: List<TrackScore>, preferred: Int? = null): TrackScore? =
        scores.filter { !it.dead }.maxByOrNull { it.score + if (it.source == preferred) 2.0 else 0.0 }
}

/** Plan B decisions: which sources can't share the mic, and which of those still need a solo test on this phone. */
object Plan {
    /**
     * After the probe window. [tracks]: source → amplitudes (null = refused to open).
     * Blocked = refused to open, or dead (near-zero) while another source had signal.
     * If every open source is silent this isn't a concurrency problem (nothing to compare), so only refusals count.
     */
    fun blocked(tracks: Map<Int, IntArray?>): List<Int> {
        fun dead(a: IntArray) = a.all { it < Scorer.DEAD_MAX }
        val anySignal = tracks.values.any { a -> a != null && !dead(a) }
        return tracks.filter { (_, a) -> a == null || (anySignal && dead(a)) }.keys.toList()
    }

    /** Sources to rotate solo (~10 s each): known-blocked ones this phone hasn't solo-tested yet. */
    fun rotation(blocked: Set<Int>, tested: Set<Int>): List<Int> = blocked.filter { it !in tested }.sorted()
}
