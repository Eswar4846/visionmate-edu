package com.visionmate.edu.accessibility

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager

object TalkBackState {
    fun isExploreByTouchEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        if (!manager.isEnabled) return false
        val services = manager.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_SPOKEN
        )
        return manager.isTouchExplorationEnabled || services.isNotEmpty()
    }

    fun announce(context: Context, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return
        if (!manager.isEnabled) return
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT).apply {
            className = TalkBackState::class.java.name
            packageName = context.packageName
            this.text.add(trimmed)
        }
        manager.sendAccessibilityEvent(event)
    }
}
