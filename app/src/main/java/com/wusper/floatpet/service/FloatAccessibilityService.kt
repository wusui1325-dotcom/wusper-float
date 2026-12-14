package com.wusper.floatpet.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.wusper.floatpet.WusperFloatApp
import com.wusper.floatpet.model.TriggerType

class FloatAccessibilityService : AccessibilityService() {

    private var lastPackage: String = ""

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
        isRunning = true
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRunning: Boolean = false
            private set
    }
}
