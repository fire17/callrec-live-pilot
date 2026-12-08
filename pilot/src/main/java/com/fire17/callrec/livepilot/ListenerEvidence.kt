package com.fire17.callrec.livepilot

enum class ListenerPhase { STOPPED, BINDING, LISTENING, FAILED }
data class ListenerSnapshot(val generation: Long = 0, val phase: ListenerPhase = ListenerPhase.STOPPED,
    val incoming: Long = 0, val authenticated: Long = 0, val lastEvent: String = "not_started")

/** Fixed, public lifecycle counters only: never identities, codes, tokens, frame bodies or call content. */
object ListenerEvidence {
    @Volatile var snapshot = ListenerSnapshot(); private set
    @Synchronized fun begin(): Long {
        val generation = snapshot.generation + 1
        snapshot = ListenerSnapshot(generation, ListenerPhase.BINDING, lastEvent = "endpoint_bind_started")
        return generation
    }
    @Synchronized fun listening(generation: Long) { update(generation) { it.copy(phase = ListenerPhase.LISTENING, lastEvent = "endpoint_listening") } }
    @Synchronized fun incoming(generation: Long) { update(generation) { it.copy(incoming = it.incoming + 1, lastEvent = "incoming_transport") } }
    @Synchronized fun authenticated(generation: Long) { update(generation) { it.copy(authenticated = it.authenticated + 1, lastEvent = "hello_accepted") } }
    @Synchronized fun handshakeFailed(generation: Long) { update(generation) { it.copy(lastEvent = "handshake_failed_or_refused") } }
    @Synchronized fun failed(generation: Long) { update(generation) { it.copy(phase = ListenerPhase.FAILED, lastEvent = "endpoint_bind_or_accept_failed") } }
    @Synchronized fun stop() { snapshot = snapshot.copy(generation = snapshot.generation + 1, phase = ListenerPhase.STOPPED, lastEvent = "owner_or_service_stop") }
    private fun update(generation: Long, change: (ListenerSnapshot) -> ListenerSnapshot) {
        if (snapshot.generation == generation && snapshot.phase != ListenerPhase.STOPPED) snapshot = change(snapshot)
    }
}
