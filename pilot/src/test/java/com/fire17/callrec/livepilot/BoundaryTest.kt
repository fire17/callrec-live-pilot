package com.fire17.callrec.livepilot

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BoundaryTest {
    private val root = File(requireNotNull(System.getProperty("pilot.project")))
    @Test fun noInternetTelephonyBootOrAutomaticCapture() {
        val manifest = File(root, "src/main/AndroidManifest.xml").readText()
        for (permission in listOf("READ_CALL_LOG", "READ_PHONE_STATE", "CALL_PHONE", "RECEIVE_BOOT_COMPLETED"))
            assertFalse(permission, manifest.contains("android.permission.$permission\""))
        assertTrue(manifest.contains("com.fire17") || File(root, "build.gradle.kts").readText().contains("com.fire17.callrec.livepilot"))
        assertTrue(manifest.contains("foregroundServiceType=\"microphone\""))
        assertFalse(manifest.contains("<receiver"))
        assertTrue(manifest.contains("android.permission.INTERNET"))
    }
    @Test fun accessibilityCannotRetrieveWindowContent() {
        assertTrue(File(root, "src/main/res/xml/capture_access.xml").readText().contains("canRetrieveWindowContent=\"false\""))
        val access = File(root, "src/main/java/com/fire17/callrec/livepilot/CaptureAccess.kt").readText()
        assertFalse(access.contains("performGlobalAction")); assertFalse(access.contains("rootInActiveWindow"))
    }
    @Test fun nativeRawAudioUsesTrustedDocumentAndOwnPairing() {
        val src = File(root, "src/main/java/com/fire17/callrec/livepilot/PilotLive.kt").readText()
        assertTrue(src.contains("frame.sessionId != captureSession")); assertTrue(src.contains("linkEpoch != PilotLink.epoch"))
        assertTrue(src.contains("shouldOverrideUrlLoading")); assertTrue(src.contains("allowFileAccess = false"))
        assertTrue(src.contains("queued.incrementAndGet() > 4")); assertFalse(src.contains("getUserMedia"))
        assertTrue(src.contains("session != targetMedia")); assertTrue(src.contains("targetLinkEpoch"))
        assertTrue(src.contains("optString(\"sessionId\""))
        val link = File(root, "src/main/java/com/fire17/callrec/livepilot/PilotLink.kt").readText()
        assertTrue(link.contains("callrec-live-pilot/1")); assertTrue(link.contains("auth.genie != who"))
    }
    @Test fun appIdIsNotTheEstablishedCallRecApp() {
        assertTrue(File(root, "build.gradle.kts").readText().contains("applicationId = \"com.fire17.callrec.livepilot\""))
    }
}
