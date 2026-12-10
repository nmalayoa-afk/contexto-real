package com.grupo7.contextoreal

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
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
        val pkg = event?.packageName?.toString() ?: ""
        if (pkg.isNotBlank() && !pkg.contains("contextoreal") && !pkg.contains("systemui")) {
            currentAppPackage = pkg
        }
        captureCurrentScreen()
    }

    fun captureCurrentScreen() {
        val rootNode = rootInActiveWindow ?: return
        val extracted = mutableListOf<String>()
        collectVisibleScreenTexts(rootNode, extracted)

        val cleaned = extracted
            .map { cleanText(it) }
            .filter { it.length >= 4 && !isNoiseOrBio(it) }
            .distinct()

        lastCapturedTexts = cleaned
    }

    private fun collectVisibleScreenTexts(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return

        if (node.isVisibleToUser) {
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.width() > 0 && bounds.height() > 0) {
                val rawText = node.text?.toString()?.trim()
                if (!rawText.isNullOrBlank()) {
                    out.add(rawText)
                }
            }
        }

        for (i in 0 until node.childCount) {
            collectVisibleScreenTexts(node.getChild(i), out)
        }
    }

    private fun cleanText(input: String): String {
        return input
            .replace(Regex("^Búsqueda:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^Search:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isNoiseOrBio(text: String): Boolean {
        val lower = text.lowercase()

        if (lower.contains("@") && (lower.contains(".com") || lower.contains(".mx") || lower.contains(".pe") || lower.contains(".es"))) {
            return true
        }
        if (lower.contains("contacto comercial") || lower.contains("business inquiries") || lower.contains("collab")) {
            return true
        }

        val exactNoise = setOf(
            "buscar", "inicio", "perfil", "amigos", "bandeja de entrada", "notificaciones",
            "siguiendo", "para ti", "explorar", "tienda", "crear", "mensajes", "actividad",
            "home", "search", "explore", "notifications", "messages", "profile", "create",
            "for you", "following", "friends", "inbox", "shop",
            "compartir", "comentar", "favoritos", "guardar", "más", "ver más",
            "ver traducción", "ver original", "sonido original", "original sound",
            "follow", "share", "comment", "save", "see translation", "see original",
            "reels", "historias", "stories", "enviar", "send", "audio original",
            "original audio", "ver los comentarios", "view comments", "seguir",
            "shorts", "suscripciones", "subscriptions", "suscribirse", "suscrito",
            "subscribe", "subscribed", "no me gusta", "dislike", "remix", "remixe",
            "en vivo", "live", "principal", "tú", "you", "biblioteca", "library",
            "postear", "post", "repostear", "repost", "retweet", "citar", "quote",
            "responder", "reply", "grok", "comunidades", "communities", "tendencias",
            "trending", "mostrar más", "show more", "traducir post", "translate post"
        )
        if (exactNoise.contains(lower)) return true

        val blockedPrefixes = listOf(
            "perfil de ", "seguir a ", "follow ", "dar me gusta", "me gusta",
            "sonido original", "original sound", "audio original", "original audio",
            "buscar contenido", "search ", "añadir comentario", "add a comment",
            "agrega un comentario", "ver los ", "view all ", "suscribirse a ",
            "subscribe to ", "reposteado por", "reposted by", "en respuesta a",
            "replying to ", "mostrar este hilo", "show this thread"
        )
        if (blockedPrefixes.any { lower.startsWith(it) }) return true

        if (lower.matches(Regex("^[0-9.,:\\s]+(mil|k|m|b)?(\\s*(de\\s+)?(vistas|views|me gusta|likes|respuestas|replies))?$"))) {
            return true
        }
        if (lower.matches(Regex("^(hace\\s+)?[0-9]+\\s*(s|m|min|h|d|sem|w|mes|y|año|años)$"))) {
            return true
        }
        if (lower.startsWith("@") && !lower.contains(" ")) return true

        return false
    }

    override fun onInterrupt() {
        isServiceConnected = false
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
    }
}
