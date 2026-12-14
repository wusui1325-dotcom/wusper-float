package com.wusper.floatpet.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.wusper.floatpet.WusperFloatApp
import com.wusper.floatpet.model.TriggerType

class FloatAccessibilityService : AccessibilityService() {

    private var lastPackage: String = ""

    val overlayWindowManager: WindowManager
        get() = getSystemService(WINDOW_SERVICE) as WindowManager

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == lastPackage) return
        lastPackage = pkg
        val app = WusperFloatApp.instance
        app.repository.updateForegroundPackage(pkg)
        app.logicEngine.onTrigger(TriggerType.APP_OPENED, param = pkg)
    }

    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isRunning = true
        // Upgrade active overlays to TYPE_ACCESSIBILITY_OVERLAY (exempt from Android 12+ passthrough dimming)
        PetOverlayService.sync(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        isRunning = false
        PetOverlayService.sync(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        isRunning = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var instance: FloatAccessibilityService? = null
            private set
    }
}
