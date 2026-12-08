package com.fire17.callrec.livepilot

import android.content.Context
import computer.iroh.Connection
import computer.iroh.Endpoint
import computer.iroh.EndpointOptions
import computer.iroh.presetN0
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.json.JSONObject

/** The proven Genie Link handshake/frame pattern, on this app's OWN ALPN and binding.
 * This channel carries SDP/events only; captured PCM goes on the WebRTC audio track. */
object PilotLink {
    val ALPN = "callrec-live-pilot/1".toByteArray()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var endpoint: Endpoint? = null
    @Volatile private var current: Peer? = null
    @Volatile var epoch = 0L; private set
    @Volatile var online = false; private set
    val connected: Boolean get() = current != null
    @Volatile var onLost: (() -> Unit)? = null
    @Volatile var onFrame: ((JSONObject) -> Unit)? = null
    private class Peer(val conn: Connection, val out: Channel<JSONObject>, val genie: String)
    @Synchronized fun start(ctx: Context) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        val generation = ListenerEvidence.begin()
        job = scope.launch {
            var ep: Endpoint? = null
            try {
                val bound = Endpoint.bind(EndpointOptions(preset = presetN0(), secretKey = Binding.secretKey(app).toBytes(), alpns = listOf(ALPN)))
                ep = bound; endpoint = bound; online = true; ListenerEvidence.listening(generation)
                while (isActive) { val incoming = bound.acceptNext() ?: continue
                    ListenerEvidence.incoming(generation)
                    launch { try { serve(app, withTimeout(20_000) { incoming.accept().connect() }, generation) } catch (_: Exception) { ListenerEvidence.handshakeFailed(generation) } }
                }
            } catch (c: CancellationException) { throw c
            } catch (_: Throwable) { ListenerEvidence.failed(generation)
            } finally { online = false; if (endpoint === ep) endpoint = null; runCatching { ep?.close() } }
        }
    }
    @Synchronized fun stop() {
        val old = current; current = null; epoch++
        old?.out?.close(); runCatching { old?.conn?.close(0L, byteArrayOf()) }
        job?.cancel(); job = null
        val ep = endpoint; endpoint = null; scope.launch { runCatching { ep?.close() } }
        online = false; ListenerEvidence.stop(); onLost?.invoke()
    }
    fun send(frame: JSONObject): Boolean = current?.out?.trySend(JSONObject(frame.toString()))?.isSuccess == true
    private suspend fun serve(ctx: Context, conn: Connection, generation: Long) {
        var mine: Peer? = null
        try {
            if (!conn.alpn().contentEquals(ALPN)) return
            val bi = withTimeout(20_000) { conn.acceptBi() }; val recv = bi.recv(); val send = bi.send()
            suspend fun read() = JSONObject(String(recv.readExact(FrameCodec.length(recv.readExact(4u)).toUInt()), Charsets.UTF_8))
            suspend fun write(o: JSONObject) = send.writeAll(FrameCodec.phoneFrame(o.toString()))
            val hello = withTimeout(20_000) { read() }; val who = hello.optString("genie")
            if (!Regex("agent:[a-z0-9][a-z0-9_-]{0,40}").matches(who)) { write(JSONObject().put("error", "genie")); return }
            when (val auth = Binding.authenticate(ctx, hello.optString("auth"), who)) {
                is Binding.Auth.Refused -> { ListenerEvidence.handshakeFailed(generation); write(JSONObject().put("error", auth.error)); return }
                is Binding.Auth.Ok -> {
                    if (auth.genie != who) { ListenerEvidence.handshakeFailed(generation); write(JSONObject().put("error", "genie_mismatch")); return }
                    val reply = JSONObject().put("ok", true).put("app", "callrec-live-pilot").put("version", BuildConfig.VERSION_NAME)
                    if (auth.newToken != null) reply.put("paired", true).put("token", auth.newToken)
                    write(reply); ListenerEvidence.authenticated(generation)
                }
            }
            coroutineScope {
                val peer = Peer(conn, Channel(16), who); mine = peer
                synchronized(this@PilotLink) {
                    val old = current
                    if (old != null) { old.out.close(); runCatching { old.conn.close(0L, byteArrayOf()) }; onLost?.invoke() }
                    epoch++; current = peer
                }
                val writer = launch { for (o in peer.out) write(o) }
                try {
                    while (isActive && current === peer && Binding.isBound(ctx) && Binding.genie(ctx) == who) {
                        val frame = read()
                        if (current !== peer || !Binding.isBound(ctx) || Binding.genie(ctx) != who) break
                        when (frame.optString("op")) {
                            "ping" -> peer.out.send(JSONObject().put("op", "pong"))
                            "answer", "closed", "error", "event" -> onFrame?.invoke(frame)
                        }
                    }
                } finally { peer.out.close(); writer.cancel() }
            }
        } finally {
            synchronized(this@PilotLink) { if (current === mine) { current = null; epoch++; onLost?.invoke() } }
            runCatching { conn.close(0L, byteArrayOf()) }
        }
    }
}
