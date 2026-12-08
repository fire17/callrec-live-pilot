package com.fire17.callrec.livepilot

/** Storage Genie frame layout; independent of Android for exact byte-level unit tests. */
object FrameCodec {
    const val MAX = 1_000_000
    fun length(h: ByteArray): Int {
        require(h.size == 4) { "header size" }
        val n = ((h[0].toInt() and 255) shl 24) or ((h[1].toInt() and 255) shl 16) or
            ((h[2].toInt() and 255) shl 8) or (h[3].toInt() and 255)
        require(n in 1..MAX) { "frame size" }
        return n
    }
    fun phoneFrame(json: String): ByteArray {
        val payload = byteArrayOf(0) + json.toByteArray(Charsets.UTF_8)
        val n = payload.size
        require(n in 1..MAX) { "frame size" }
        return byteArrayOf((n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()) + payload
    }
}
