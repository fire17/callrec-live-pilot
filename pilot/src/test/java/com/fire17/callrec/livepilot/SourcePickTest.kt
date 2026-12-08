package com.fire17.callrec.livepilot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcePickTest {
    /** 60 s envelope @100 ms: noise floor + talk bursts covering [talk] of the timeline at amplitude [amp]. */
    private fun env(talk: Double, amp: Int, floor: Int = 80, n: Int = 600) =
        IntArray(n) { i -> if ((i % 100) < talk * 100) amp else floor }

    @Test fun bothSidesBeatsOneSide() {
        val vr = Scorer.score(Src.VR, env(0.7, 6000))        // his voice + speaker leak of the far side
        val comm = Scorer.score(Src.COMM, env(0.35, 6000))   // echo-cancelled: far side stripped
        assertEquals(Src.VR, Scorer.pick(listOf(comm, vr))!!.source)
    }

    @Test fun silentAndZeroTracksAreDead() {
        assertTrue(Scorer.score(Src.VOICE_CALL, IntArray(600)).dead)
        assertTrue(Scorer.score(Src.CAMCORDER, IntArray(600) { 12 }).dead)
        assertTrue(Scorer.score(Src.MIC, IntArray(0)).dead)
        assertFalse(Scorer.score(Src.MIC, env(0.5, 3000)).dead)
        assertNull(Scorer.pick(listOf(Scorer.score(Src.VR, IntArray(50)))))
    }

    @Test fun clippingLoses() {
        val clipped = Scorer.score(Src.UNPROCESSED, env(0.7, 32_767))
        val clean = Scorer.score(Src.MIC, env(0.6, 8000))
        assertEquals(Src.MIC, Scorer.pick(listOf(clipped, clean))!!.source)
    }

    @Test fun louderWinsAtEqualActivity_andPreferredBreaksTies() {
        val quiet = Scorer.score(Src.CAMCORDER, env(0.5, 900))
        val loud = Scorer.score(Src.MIC, env(0.5, 9000))
        assertEquals(Src.MIC, Scorer.pick(listOf(quiet, loud))!!.source)
        val a = Scorer.score(Src.VR, env(0.5, 5000)); val b = Scorer.score(Src.MIC, env(0.5, 5000))
        assertEquals(Src.MIC, Scorer.pick(listOf(a, b), preferred = Src.MIC)!!.source)
        assertEquals(Src.VR, Scorer.pick(listOf(b, a), preferred = Src.VR)!!.source)
    }

    @Test fun constantNoiseIsNotSpeech() {
        val hum = Scorer.score(Src.UNPROCESSED, IntArray(600) { 2000 })   // steady hum: no bursts above its own floor
        val talk = Scorer.score(Src.VR, env(0.4, 4000))
        assertEquals(0.0, hum.active, 1e-9)
        assertEquals(Src.VR, Scorer.pick(listOf(hum, talk))!!.source)
    }

    @Test fun planB_blockedOnlyWhenAnotherHasSignal() {
        val sig = env(0.5, 4000).copyOf(30)
        assertEquals(setOf(Src.VOICE_CALL, Src.CAMCORDER),
            Plan.blocked(mapOf(Src.VR to sig, Src.VOICE_CALL to null, Src.CAMCORDER to IntArray(30))).toSet())
        // everyone silent (nobody talking yet): only refusals count, not zeros
        assertEquals(listOf(Src.VOICE_CALL), Plan.blocked(mapOf(Src.VR to IntArray(30), Src.VOICE_CALL to null)))
        assertTrue(Plan.blocked(mapOf(Src.VR to sig, Src.MIC to sig)).isEmpty())
    }

    @Test fun planB_rotationOncePerSource() {
        assertEquals(listOf(Src.VOICE_CALL, Src.CAMCORDER), Plan.rotation(setOf(Src.CAMCORDER, Src.VOICE_CALL), emptySet()))
        assertEquals(listOf(Src.CAMCORDER), Plan.rotation(setOf(Src.CAMCORDER, Src.VOICE_CALL), setOf(Src.VOICE_CALL)))
        assertTrue(Plan.rotation(setOf(Src.CAMCORDER), setOf(Src.CAMCORDER)).isEmpty())
    }

    @Test fun sources_orderAndUnprocessed() {
        assertEquals(listOf(Src.VR, Src.MIC, Src.COMM, Src.CAMCORDER, Src.VOICE_CALL), Src.all(false))
        assertTrue(Src.UNPROCESSED in Src.all(true))
        assertEquals(Src.COMM, Src.order(Src.all(false), Src.COMM).first())
        assertEquals(5, Src.order(Src.all(false), Src.COMM).size)
        assertEquals(Src.all(false), Src.order(Src.all(false), Src.UNPROCESSED))   // remembered source not available: unchanged
        assertEquals("Voice recognition", Src.nameOfTag(Src.tag(Src.VR)))   // logs only
        assertEquals("זיהוי קולי", Src.heOfTag(Src.tag(Src.VR)))           // on screen (vc127): Hebrew, never the English name
        for (s in Src.all(true)) assertTrue(Src.he(s), Src.he(s).any { it in 'א'..'ת' } && Src.he(s).none { it in 'A'..'z' })
        assertEquals("מקור אחר", Src.heOfTag("s99"))
    }

}
