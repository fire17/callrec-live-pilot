package com.fire17.callrec.livepilot

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/** Optional CallRec-style accessibility context. Never reads window content or starts a capture. */
class CaptureAccess : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
