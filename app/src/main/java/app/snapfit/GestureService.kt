package app.snapfit

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class GestureService : AccessibilityService() {
    companion object { @Volatile var inst: GestureService? = null }
    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
