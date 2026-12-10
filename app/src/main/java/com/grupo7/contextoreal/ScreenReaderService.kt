package com.grupo7.contextoreal

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class ScreenReaderService : AccessibilityService() {

    companion object {
        @Volatile
        var lastCapturedTexts: List<String> = emptyList()

        @Volatile
        var currentAppPackage: String = ""

        @Volatile
        var isServiceConnected: Boolean = false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val rootNode = rootInActiveWindow ?: return
        currentAppPackage = event?.packageName?.toString() ?: currentAppPackage

        val extracted = mutableListOf<String>()
        collectVisibleTexts(rootNode, extracted)

        val filtered = extracted
            .map { it.trim() }
            .filter { it.length >= 4 && !isSystemUiNoise(it) }
            .distinct()

        if (filtered.isNotEmpty()) {
            lastCapturedTexts = filtered
        }
    }

    private fun collectVisibleTexts(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        val text = node.text?.toString()
        if (!text.isNullOrBlank()) {
            out.add(text)
        }
        val desc = node.contentDescription?.toString()
        if (!desc.isNullOrBlank() && desc.length > 8) {
            out.add(desc)
        }
        for (i in 0 until node.childCount) {
            collectVisibleTexts(node.getChild(i), out)
        }
    }

    private fun isSystemUiNoise(text: String): Boolean {
        val lower = text.lowercase()
        return lower == "buscar" ||
            lower == "inicio" ||
            lower == "perfil" ||
            lower == "amigos" ||
            lower == "bandeja de entrada" ||
            lower.startsWith("buscar contenido") ||
            lower.matches(Regex("^[0-9.,]+\\s*(mil|k|m)?$"))
    }

    override fun onInterrupt() {
        isServiceConnected = false
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
    }
}
