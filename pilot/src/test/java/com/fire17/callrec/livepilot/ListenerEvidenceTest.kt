package com.fire17.callrec.livepilot

import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class ListenerEvidenceTest {
    @Before fun reset() { ListenerEvidence.stop() }
    @Test fun listeningIncomingAndAuthenticatedAreSeparateCounters() {
        val g = ListenerEvidence.begin()
        assertEquals(ListenerPhase.BINDING, ListenerEvidence.snapshot.phase)
        ListenerEvidence.listening(g); ListenerEvidence.incoming(g); ListenerEvidence.handshakeFailed(g)
        val s = ListenerEvidence.snapshot
        assertEquals(ListenerPhase.LISTENING, s.phase); assertEquals(1, s.incoming); assertEquals(0, s.authenticated)
        assertEquals("handshake_failed_or_refused", s.lastEvent)
    }
    @Test fun staleGenerationCannotChangeANewListener() {
        val old = ListenerEvidence.begin(); val fresh = ListenerEvidence.begin()
        ListenerEvidence.incoming(old); ListenerEvidence.authenticated(old)
        val s = ListenerEvidence.snapshot
        assertEquals(fresh, s.generation); assertEquals(0, s.incoming); assertEquals(0, s.authenticated)
    }
    @Test fun stoppedListenerIgnoresLateEvents() {
        val g = ListenerEvidence.begin(); ListenerEvidence.listening(g); ListenerEvidence.stop()
        ListenerEvidence.incoming(g)
        assertEquals(ListenerPhase.STOPPED, ListenerEvidence.snapshot.phase); assertEquals(0, ListenerEvidence.snapshot.incoming)
    }
    @Test fun evidenceVocabularyCarriesNoIdentityOrSecretFields() {
        val project = requireNotNull(System.getProperty("pilot.project"))
        val code = File(project, "src/main/java/com/fire17/callrec/livepilot/ListenerEvidence.kt").readLines()
            .filterNot { it.trimStart().startsWith("/**") || it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        for (forbidden in listOf("nodeId", "token", "pairingLine", "code(", "secretKey", "auth\"")) assertFalse(forbidden, code.contains(forbidden))
    }
    @Test fun linkServiceIsOwnerStartedVisibleAndNotSticky() {
        val root = File(requireNotNull(System.getProperty("pilot.project")))
        val svc = File(root, "src/main/java/com/fire17/callrec/livepilot/PilotLinkService.kt").readText()
        assertTrue(svc.contains("startForeground")); assertTrue(svc.contains("עצור")); assertFalse(svc.contains("START_STICKY"))
        assertFalse(svc.contains("CaptureService.START")) // pairing never starts audio capture
        val manifest = File(root, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("PilotLinkService\" android:exported=\"false\""))
        assertFalse(manifest.contains("RECEIVE_BOOT_COMPLETED"))
        val ui = File(root, "src/main/java/com/fire17/callrec/livepilot/MainActivity.kt").readText()
        assertTrue(ui.contains("PilotLinkService.startFromTap")); assertFalse(ui.contains("PilotLink.start(this)"))
    }
}
