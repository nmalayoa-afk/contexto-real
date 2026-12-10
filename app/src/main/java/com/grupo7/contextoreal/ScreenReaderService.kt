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
        val pkg = event?.packageName?.toString() ?: ""
        if (pkg.isNotBlank() && !pkg.contains("contextoreal") && !pkg.contains("systemui")) {
            currentAppPackage = pkg
        }

        val extracted = mutableListOf<String>()
        collectRealVideoTexts(rootNode, extracted)

        val cleaned = extracted
            .map { cleanText(it) }
            .filter { it.length >= 6 && !isSocialUiNoise(it) }
            .distinct()

        if (cleaned.isNotEmpty()) {
            lastCapturedTexts = cleaned
        }
    }

    private fun collectRealVideoTexts(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return

        // Solo leemos node.text (subtítulos, descripción del post/video y barra de tema),
        // ignorando contentDescription donde TikTok, IG, YouTube y X guardan etiquetas de botones.
        val rawText = node.text?.toString()?.trim()
        if (!rawText.isNullOrBlank()) {
            out.add(rawText)
        }

        for (i in 0 until node.childCount) {
            collectRealVideoTexts(node.getChild(i), out)
        }
    }

    private fun cleanText(input: String): String {
        return input
            .replace(Regex("^Búsqueda:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^Search:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isSocialUiNoise(text: String): Boolean {
        val lower = text.lowercase()

        // Botones exactos de TikTok, Instagram, YouTube y X (en español e inglés)
        val exactNoise = setOf(
            // Navegación general
            "buscar", "inicio", "perfil", "amigos", "bandeja de entrada", "notificaciones",
            "siguiendo", "para ti", "explorar", "tienda", "crear", "mensajes", "actividad",
            "home", "search", "explore", "notifications", "messages", "profile", "create",
            "for you", "following", "friends", "inbox", "shop",
            // TikTok
            "compartir", "comentar", "favoritos", "guardar", "más", "ver más",
            "ver traducción", "ver original", "sonido original", "original sound",
            "follow", "share", "comment", "save", "see translation", "see original",
            // Instagram
            "reels", "historias", "stories", "enviar", "send", "audio original",
            "original audio", "ver los comentarios", "view comments", "seguir",
            // YouTube / Shorts
            "shorts", "suscripciones", "subscriptions", "suscribirse", "suscrito",
            "subscribe", "subscribed", "no me gusta", "dislike", "remix", "remixe",
            "en vivo", "live", "principal", "tú", "you", "biblioteca", "library",
            // X (Twitter)
            "postear", "post", "repostear", "repost", "retweet", "citar", "quote",
            "responder", "reply", "grok", "comunidades", "communities", "tendencias",
            "trending", "mostrar más", "show more", "traducir post", "translate post"
        )
        if (exactNoise.contains(lower)) return true

        // Prefijos de interfaz de TikTok, IG, YouTube y X
        val blockedPrefixes = listOf(
            "perfil de ", "seguir a ", "follow ", "dar me gusta", "me gusta",
            "sonido original", "original sound", "audio original", "original audio",
            "buscar contenido", "search ", "añadir comentario", "add a comment",
            "agrega un comentario", "ver los ", "view all ", "suscribirse a ",
            "subscribe to ", "reposteado por", "reposted by", "en respuesta a",
            "replying to ", "mostrar este hilo", "show this thread"
        )
        if (blockedPrefixes.any { lower.startsWith(it) }) return true

        // Descarta contadores de likes/vistas/comentarios ("662,7 mil", "12.4K", "1.2 M de vistas", "6779")
        if (lower.matches(Regex("^[0-9.,:\\s]+(mil|k|m|b)?(\\s*(de\\s+)?(vistas|views|me gusta|likes|respuestas|replies))?$"))) {
            return true
        }

        // Descarta fechas relativas sueltas ("hace 2 h", "2h", "3d", "14 min")
        if (lower.matches(Regex("^(hace\\s+)?[0-9]+\\s*(s|m|min|h|d|sem|w|mes|y|año|años)$"))) {
            return true
        }

        // Descarta @usuarios sueltos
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
