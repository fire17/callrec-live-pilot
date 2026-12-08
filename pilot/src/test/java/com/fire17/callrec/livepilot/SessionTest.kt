package com.fire17.callrec.livepilot

import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private fun frame(id: String, seq: Long = 0, time: Long = 1, samples: ShortArray = shortArrayOf(0, 1000)) =
        PcmFrame(id, seq, time, 16_000, Src.VR, samples)
    @Test fun beginsBeforeTheFirstPcm() {
        val s = Session(); val id = s.begin()
        assertTrue(id.isNotBlank()); assertEquals(Phase.CAPTURING, s.snapshot.phase); assertEquals(0L, s.snapshot.frames)
    }
    @Test fun signalIsNotCalledSpeechOrFarEnd() {
        val s = Session(); val id = s.begin(); assertTrue(s.frame(frame(id), false))
        assertEquals(Phase.SIGNAL, s.snapshot.phase); assertEquals("pcm_observed", s.snapshot.detail)
    }
    @Test fun zeroPcmIsNotAssumedToBeAnOsSilencing() {
        val s = Session(); val id = s.begin(); s.frame(frame(id, samples = shortArrayOf(0, 0)), null)
        assertEquals(Phase.NO_SIGNAL, s.snapshot.phase); assertNull(s.snapshot.silenced)
    }
    @Test fun clientSilencedIsSeparateFromQuietInput() {
        val s = Session(); val id = s.begin(); s.frame(frame(id), true)
        assertEquals(Phase.SILENCED, s.snapshot.phase)
    }
    @Test fun staleSessionIsRefused() {
        val s = Session(); val old = s.begin(); val fresh = s.begin()
        assertFalse(s.frame(frame(old), false)); assertEquals(fresh, s.snapshot.sessionId)
    }
    @Test fun stoppedSessionRejectsLateFrames() {
        val s = Session(); val id = s.begin(); s.stop(id)
        assertFalse(s.frame(frame(id), false)); assertEquals(Phase.STOPPED, s.snapshot.phase)
    }
    @Test fun outOfOrderOrDuplicateFramesAreRefused() {
        val s = Session(); val id = s.begin(); s.frame(frame(id, 3, 10), false)
        assertFalse(s.frame(frame(id, 3, 11), false)); assertFalse(s.frame(frame(id, 4, 9), false))
        assertTrue(s.frame(frame(id, 4, 12), false))
    }
    @Test fun negativeFullScaleDoesNotOverflow() {
        val s = Session(); val id = s.begin(); s.frame(frame(id, samples = shortArrayOf(Short.MIN_VALUE)), false)
        assertEquals(32768, s.snapshot.peak)
    }
    @Test fun failureIsNotSilence() {
        val s = Session(); val id = s.begin(); s.fail(id, "audio_source_refused")
        assertEquals(Phase.ERROR, s.snapshot.phase); assertFalse(s.frame(frame(id), false))
    }
    @Test fun oldFailureCannotEndANewSession() {
        val s = Session(); val old = s.begin(); s.begin(); s.fail(old, "old_failure")
        assertEquals(Phase.CAPTURING, s.snapshot.phase)
    }
    @Test fun sourceChangeIsExplicit() {
        val s = Session(); val id = s.begin(); s.frame(frame(id).copy(discontinuity = true), false)
        assertEquals("source_changed", s.snapshot.detail)
    }
    @Test fun demoIsAlwaysClearlySynthetic() {
        assertTrue(SyntheticDemo.run().detail.startsWith("SYNTHETIC"))
    }
}
