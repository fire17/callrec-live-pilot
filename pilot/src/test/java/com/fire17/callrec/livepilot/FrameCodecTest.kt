package com.fire17.callrec.livepilot

import org.junit.Assert.*
import org.junit.Test

class FrameCodecTest {
    @Test fun headerCountsTheReplyTypeByte() {
        val bytes = FrameCodec.phoneFrame("{}")
        assertEquals(3, FrameCodec.length(bytes.copyOfRange(0,4)))
        assertEquals(0, bytes[4].toInt()); assertEquals("{}", String(bytes.copyOfRange(5,bytes.size)))
    }
    @Test fun zeroOrOverlargeFrameRejected() {
        for (h in listOf(byteArrayOf(0,0,0,0),byteArrayOf(127,0,0,0))) {
            try { FrameCodec.length(h); fail("invalid length accepted") } catch (_: IllegalArgumentException) {}
        }
    }
}
