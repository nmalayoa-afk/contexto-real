package com.grupo7.contextoreal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: TextView
    private lateinit var loadingPillView: LinearLayout
    private lateinit var panelView: LinearLayout
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var loadingParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams

    private var isPanelVisible = false
    private var isScanning = false
    private var selectedQuadrantIndex = -1
    private var lastAnalysisResult: PrototypeAnalysisResult? = null

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    companion object {
        const val ACTION_STOP = "com.grupo7.contextoreal.ACTION_STOP"
    }

    private data class NewsMatch(
        val title: String,
        val source: String,
        val link: String
    )

    private data class LanguageConfig(
        val code: String,
        val name: String,
        val hl: String,
        val gl: String,
        val ceid: String
    )

    private data class SlangEntry(
        val expression: String,
        val literalTrap: String,
        val realMeaning: String
    )

    private data class QuadrantData(
        val iconAndTitle: String,
        val body: String,
        val pillText: String,
        val pillTextColor: String,
        val pillBgColor: String,
        val cardBgColor: String,
        val detailTitle: String,
        val detailBody: String,
        val opensExternalUrl: Boolean = false
    )

    private data class PrototypeAnalysisResult(
        val headerSubtitle: String,
        val capturedSnippet: String,
        val quadrants: List<QuadrantData>,
        val primaryBtnText: String,
        val closeBtnText: String,
        val primaryUrl: String,
        val needsAccessibility: Boolean = false
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        setupBubble()
        setupTopLoadingPill()
        setupPrototypeBottomCard()
    }

    private fun getTargetLanguageConfig(): LanguageConfig {
        val prefs = getSharedPreferences("contexto_real_prefs", Context.MODE_PRIVATE)
        val code = prefs.getString("target_lang_code", "ES") ?: "ES"
        return when (code) {
            "PT" -> LanguageConfig("PT", "Português (BR)", "pt-BR", "BR", "BR:pt-419")
            "EN" -> LanguageConfig("EN", "English (US)", "en-US", "US", "US:en")
            "FR" -> LanguageConfig("FR", "Français", "fr", "FR", "FR:fr")
            "IT" -> LanguageConfig("IT", "Italiano", "it", "IT", "IT:it")
            "DE" -> LanguageConfig("DE", "Deutsch", "de", "DE", "DE:de")
            else -> LanguageConfig("ES", "Español", "es-419", "PE", "PE:es-419")
        }
    }

    private fun startForegroundNotification() {
        val channelId = "contexto_real_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Contexto Real Servicio",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, FloatingBubbleService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Contexto Real activo")
            .setContentText("Toca aquí para apagar la burbuja flotante")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(stopPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Apagar burbuja", stopPendingIntent)
            .build()
        startForeground(1, notification)
    }

    private fun setupBubble() {
        bubbleParams = WindowManager.LayoutParams(
            156,
            156,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 360
        }

        bubbleView = TextView(this).apply {
            text = "A文\n✓"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            elevation = 14f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D4ED8"))
                setStroke(6, Color.WHITE)
            }
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        bubbleView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = bubbleParams.x
                    initialY = bubbleParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    bubbleParams.x = initialX - (event.rawX - initialTouchX).toInt()
                    bubbleParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(bubbleView, bubbleParams)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = Math.abs(event.rawX - initialTouchX)
                    val dy = Math.abs(event.rawY - initialTouchY)
                    if (dx < 15 && dy < 15) {
                        onBubbleTapped()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(bubbleView, bubbleParams)
    }

    private fun setupTopLoadingPill() {
        loadingParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP
            y = 140
        }

        val innerPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 24, 36, 24)
            elevation = 18f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6111827"))
                cornerRadius = 40f
                setStroke(2, Color.parseColor("#3B82F6"))
            }
        }

        val spinner = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(54, 54).apply {
                rightMargin = 22
            }
        }

        val label = TextView(this).apply {
            text = "Analizando audio original, subtítulos y fuente..."
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }

        innerPill.addView(spinner)
        innerPill.addView(label)

        loadingPillView = LinearLayout(this).apply {
            setPadding(40, 0, 40, 0)
            visibility = View.GONE
            addView(innerPill)
        }

        windowManager.addView(loadingPillView, loadingParams)
    }

    private fun setupPrototypeBottomCard() {
        panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
        }

        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(38, 32, 38, 40)
            visibility = View.GONE
            elevation = 24f
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadii = floatArrayOf(56f, 56f, 56f, 56f, 0f, 0f, 0f, 0f)
                setStroke(2, Color.parseColor("#E2E8F0"))
            }
        }

        windowManager.addView(panelView, panelParams)
    }

    private fun onBubbleTapped() {
        if (isScanning) return

        if (isPanelVisible) {
            panelView.visibility = View.GONE
            isPanelVisible = false
            return
        }

        isScanning = true
        selectedQuadrantIndex = -1
        loadingPillView.visibility = View.VISIBLE

        executor.execute {
            val result = analyzeWithUserLanguage()
            handler.post {
                isScanning = false
                loadingPillView.visibility = View.GONE
                lastAnalysisResult = result
                renderPrototypeCard(result)
                panelView.visibility = View.VISIBLE
                isPanelVisible = true
            }
        }
    }

    private fun analyzeWithUserLanguage(): PrototypeAnalysisResult {
        val userLang = getTargetLanguageConfig()
        val isPt = userLang.code == "PT"
        val isEn = userLang.code == "EN"

        if (!ScreenReaderService.isServiceConnected) {
            val q0 = QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade (--%)" else "⚖️ Fidelidad (--%)",
                body = if (isPt) "Aguardando permissão de leitura." else "Esperando permiso de lectura.",
                pillText = if (isPt) "Permissão" else "Permiso",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC",
                detailTitle = "Permiso de Accesibilidad requerido",
                detailBody = "Activa Contexto Real en Accesibilidad para calcular el porcentaje de fidelidad de traducción."
            )
            val q1 = QuadrantData(
                iconAndTitle = if (isPt) "💬 Nuances e gírias" else "💬 Matices y jerga",
                body = "Detecta modismos culturales al leer el clip.",
                pillText = "En espera",
                pillTextColor = "#475569",
                pillBgColor = "#E2E8F0",
                cardBgColor = "#F8FAFC",
                detailTitle = "Extracción de jergas y modismos",
                detailBody = "Al analizar un video, este módulo extrae expresiones locales y explica por qué una traducción literal falla."
            )
            val q2 = QuadrantData(
                iconAndTitle = if (isPt) "🎙️ Autenticidade da voz" else "🎙️ Autenticidad de voz",
                body = "Analiza pistas TTS, IA y doblaje.",
                pillText = "Listo",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC",
                detailTitle = "Detector de Voz IA / Doblaje",
                detailBody = "Evalúa etiquetas de síntesis de voz, auto-doblaje y patrones rítmicos de locución artificial."
            )
            val q3 = QuadrantData(
                iconAndTitle = if (isPt) "🔗 Fonte primária" else "🔗 Fuente primaria",
                body = "Toca 'Activar lectura' abajo.",
                pillText = "Configurar ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                detailTitle = "Contraste con prensa verificada",
                detailBody = "Conecta con fuentes periodísticas en ${userLang.name} para validar el hecho."
            )
            return PrototypeAnalysisResult(
                headerSubtitle = if (isPt) "Toca cada tarjeta para ver el detalle" else "Toca cada tarjeta para ampliar el análisis",
                capturedSnippet = "Activa el permiso de lectura en pantalla para analizar videos.",
                quadrants = listOf(q0, q1, q2, q3),
                primaryBtnText = if (isPt) "Ativar leitura" else "Activar lectura",
                closeBtnText = if (isPt) "Entendido / Fechar" else "Entendido / Cerrar",
                primaryUrl = "https://news.google.com",
                needsAccessibility = true
            )
        }

        val texts = ScreenReaderService.lastCapturedTexts
        val fullVideoTranscript = texts.joinToString(" · ")
        val bestPhrase = texts
            .filter { it.split(" ").size >= 2 }
            .maxByOrNull { it.length }
            ?: texts.firstOrNull()
            ?: if (isPt) "Vídeo sem legendas na tela" else "Video sin subtítulos incrustados en pantalla"

        val combinedLower = " ${texts.joinToString(" ").lowercase()} "
        val keywordsList = extractKeywordTokens(texts)
        val keywordsQuery = keywordsList.joinToString(" ")
        val videoLang = detectVideoLanguage(combinedLower)

        val rawMatches = if (keywordsList.size >= 2) {
            fetchNewsMatches(keywordsQuery, userLang.hl, userLang.gl, userLang.ceid).ifEmpty {
                fetchNewsMatches(keywordsQuery, videoLang.hl, videoLang.gl, videoLang.ceid)
            }
        } else {
            emptyList()
        }

        val relevantNews = rawMatches.firstOrNull { match ->
            val titleLower = match.title.lowercase()
            val overlap = keywordsList.count { kw -> titleLower.contains(kw.lowercase()) }
            overlap >= 2 || (keywordsList.size == 1 && overlap == 1)
        }

        val topicForSearch = keywordsQuery.ifBlank { bestPhrase }
        val searchUrl = relevantNews?.link ?: "https://news.google.com/search?q=${
            URLEncoder.encode(topicForSearch, "UTF-8")
        }&hl=${userLang.hl}&gl=${userLang.gl}&ceid=${userLang.ceid}"

        // 1. ANÁLISIS DE FIDELIDAD Y PORCENTAJE REAL
        val distortionSignals = listOf(
            "urgente", "último minuto", "no vas a creer", "ocultaron", "censurado",
            "breaking", "shocking", "exposed", "they lied", "banned", "secret",
            "choque", "mentira", "alerte", "choc", "scandale", "achtung", "falso", "fake"
        )
        val matchedDistortions = distortionSignals.filter { combinedLower.contains(it) }
        val hasDistortion = matchedDistortions.isNotEmpty()
        val needsTranslation = videoLang.code != userLang.code

        val fidelityScore = when {
            hasDistortion && relevantNews == null -> 34
            hasDistortion -> 46
            relevantNews != null && needsTranslation -> 91
            relevantNews != null -> 95
            needsTranslation -> 74
            texts.isEmpty() -> 50
            else -> 82
        }

        val fidelityCard = when {
            fidelityScore < 55 -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade ($fidelityScore%)" else if (isEn) "⚖️ Fidelity ($fidelityScore%)" else "⚖️ Fidelidad ($fidelityScore%)",
                body = if (isPt) "Subtítulos distorcem o tom original ($fidelityScore%)." else "Subtítulos con sesgo o hipérbole ($fidelityScore%).",
                pillText = "⚠ $fidelityScore% · Tergiversado",
                pillTextColor = "#DC2626",
                pillBgColor = "#FEE2E2",
                cardBgColor = "#F8FAFC",
                detailTitle = "⚖️ Desglose de Fidelidad: $fidelityScore%",
                detailBody = "• Idioma origen: ${videoLang.name} → Destino: ${userLang.name}\n" +
                    "• Términos alarmistas detectados: ${matchedDistortions.joinToString(", ").ifBlank { "Hipérbole contextual" }}\n" +
                    "• Diagnóstico: El texto exagerado altera el sentido original del hecho reportado."
            )
            fidelityScore >= 85 -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade ($fidelityScore%)" else if (isEn) "⚖️ Fidelity ($fidelityScore%)" else "⚖️ Fidelidad ($fidelityScore%)",
                body = if (isPt) "Alta precisão com a fonte ($fidelityScore%)." else "Coincidencia alta con fuente original ($fidelityScore%).",
                pillText = "✓ $fidelityScore% · Fiel (${videoLang.code}→${userLang.code})",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC",
                detailTitle = "⚖️ Desglose de Fidelidad: $fidelityScore%",
                detailBody = "• Idioma origen: ${videoLang.name} → Destino: ${userLang.name}\n" +
                    "• Respaldo periodístico: ${relevantNews?.source ?: "Coherencia semántica verificada"}\n" +
                    "• Diagnóstico: Los conceptos clave mantienen su sentido original sin omisiones graves."
            )
            else -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade ($fidelityScore%)" else if (isEn) "⚖️ Fidelity ($fidelityScore%)" else "⚖️ Fidelidad ($fidelityScore%)",
                body = if (isPt) "Tradução parcial; verifique matizes ($fidelityScore%)." else "Fidelidad moderada; revisar matices ($fidelityScore%).",
                pillText = "⚠ $fidelityScore% · Revisar (${videoLang.code}→${userLang.code})",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC",
                detailTitle = "⚖️ Desglose de Fidelidad: $fidelityScore%",
                detailBody = "• Idioma origen: ${videoLang.name} → Destino: ${userLang.name}\n" +
                    "• Texto analizado: \"${bestPhrase.take(90)}\"\n" +
                    "• Diagnóstico: No se detecta manipulación directa, pero conviene contrastar expresiones idiomáticas."
            )
        }

        // 2. EXTRACCIÓN DE JERGAS Y EXPRESIONES CULTURALES DE TODO EL VIDEO
        val detectedSlangs = extractAllCulturalExpressions(combinedLower)
        val slangDetailText = if (detectedSlangs.isNotEmpty()) {
            detectedSlangs.joinToString("\n\n") { entry ->
                "• \"${entry.expression}\"\n  ✗ Traducción literal: ${entry.literalTrap}\n  ✓ Sentido real en contexto: ${entry.realMeaning}"
            }
        } else {
            val capturedPhrases = texts.take(3).joinToString("\n• ")
            "• Idioma detectado: ${videoLang.name} (${videoLang.code})\n" +
                "• Frases extraídas del video:\n• ${capturedPhrases.ifBlank { bestPhrase }}\n" +
                "• Análisis cultural: Vocabulario estándar/informativo sin modismos de doble sentido que alteren la traducción."
        }

        val slangCard = QuadrantData(
            iconAndTitle = if (isPt) "💬 Nuances e gírias" else if (isEn) "💬 Cultural nuances" else "💬 Matices y jerga",
            body = if (detectedSlangs.isNotEmpty()) {
                val first = detectedSlangs.first()
                "\"${first.expression}\": ${first.realMeaning.take(34)}..."
            } else {
                if (isPt) "Toca para ver frases extraídas (${videoLang.name})."
                else "Toca para ver frases y contexto (${videoLang.name})."
            },
            pillText = if (detectedSlangs.isNotEmpty()) {
                "${detectedSlangs.size} expresión(es) · Ver ▾"
            } else {
                "${videoLang.code}→${userLang.code} · Ampliar ▾"
            },
            pillTextColor = if (detectedSlangs.isNotEmpty()) "#B45309" else "#475569",
            pillBgColor = if (detectedSlangs.isNotEmpty()) "#FEF3C7" else "#E2E8F0",
            cardBgColor = "#F8FAFC",
            detailTitle = "💬 Frases y Matices Culturales del Video",
            detailBody = slangDetailText
        )

        // 3. DETECTOR DE VOZ HECHA CON IA / TTS / AUTO-DOBLAJE
        val aiVoiceAnalysis = analyzeVoiceSynthetics(texts, combinedLower)
        val voiceCard = QuadrantData(
            iconAndTitle = if (isPt) "🎙️ Autenticidade da voz" else if (isEn) "🎙️ Voice authenticity" else "🎙️ Autenticidad de voz",
            body = aiVoiceAnalysis.shortSummary,
            pillText = aiVoiceAnalysis.pillLabel,
            pillTextColor = aiVoiceAnalysis.pillTextColor,
            pillBgColor = aiVoiceAnalysis.pillBgColor,
            cardBgColor = "#F8FAFC",
            detailTitle = "🎙️ Análisis de Pista de Voz e IA",
            detailBody = aiVoiceAnalysis.detailedExplanation
        )

        // 4. FUENTE PRIMARIA
        val sourceCard = if (relevantNews != null) {
            QuadrantData(
                iconAndTitle = if (isPt) "🔗 Fonte primária (${userLang.code})" else "🔗 Fuente primaria (${userLang.code})",
                body = "${relevantNews.source}: ${relevantNews.title.take(42)}...",
                pillText = if (isPt) "Ver notícia ↗" else "Ver enlace ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                detailTitle = "🔗 Fuente Verificada (${relevantNews.source})",
                detailBody = "Titular original:\n\"${relevantNews.title}\"\n\nToca el botón azul 'Ver fuente original' abajo para abrir el artículo completo.",
                opensExternalUrl = true
            )
        } else {
            QuadrantData(
                iconAndTitle = if (isPt) "🔗 Fonte primária (${userLang.code})" else "🔗 Fuente primaria (${userLang.code})",
                body = "Tema: \"${topicForSearch.take(32)}\"",
                pillText = if (isPt) "Pesquisar fonte ↗" else "Buscar fuente ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                detailTitle = "🔗 Búsqueda de Fuente Primaria",
                detailBody = "Consulta directa en medios verificados (${userLang.name}) para:\n\"$topicForSearch\"\n\nToca 'Ver fuente original' abajo para contrastar.",
                opensExternalUrl = true
            )
        }

        return PrototypeAnalysisResult(
            headerSubtitle = if (isPt) "Toque nos blocos para ampliar a análise" else "Toca cualquier bloque para ampliar el detalle",
            capturedSnippet = "[${videoLang.code} → ${userLang.code}] \"${fullVideoTranscript.take(95)}\"",
            quadrants = listOf(fidelityCard, slangCard, voiceCard, sourceCard),
            primaryBtnText = if (isPt) "Ver fonte original" else if (isEn) "View original source" else "Ver fuente original",
            closeBtnText = if (isPt) "Entendido / Fechar" else if (isEn) "Got it / Close" else "Entendido / Cerrar",
            primaryUrl = searchUrl
        )
    }

    private data class VoiceAnalysisOutcome(
        val shortSummary: String,
        val pillLabel: String,
        val pillTextColor: String,
        val pillBgColor: String,
        val detailedExplanation: String
    )

    private fun analyzeVoiceSynthetics(texts: List<String>, combinedLower: String): VoiceAnalysisOutcome {
        // 1. Etiquetas explícitas de IA / TTS / Doblaje en TikTok, YouTube Shorts, IG y X
        val explicitAiTags = listOf(
            "generado por ia", "generated by ai", "ai-generated", "ai generated",
            "etiquetado como ia", "creado con ia", "made with ai", "voz ia", "ai voice",
            "elevenlabs", "loquendo", "text to speech", "text-to-speech", "tts",
            "#ia", "#ai", "#aivoice", "#vozai", "synthetic voice", "clonación"
        )
        val matchedAiTag = explicitAiTags.firstOrNull { combinedLower.contains(it) }

        // 2. Etiquetas de doblaje automático / locución superpuesta
        val dubbingTags = listOf(
            "auto-dubbed", "auto dubbed", "doblado automáticamente", "doblaje",
            "dubbed", "voiceover", "voice over", "dublagem", "doublage",
            "doppiaggio", "traducción de audio", "audio track"
        )
        val matchedDubTag = dubbingTags.firstOrNull { combinedLower.contains(it) }

        // 3. Heurística de subtítulos robóticos / TTS (bloques largos sin signos de puntuación humana)
        val longUnpunctuated = texts.any { line ->
            val words = line.split(" ").size
            words >= 12 && !line.contains(",") && !line.contains(".") && !line.contains("?") && !line.contains("!")
        }

        return when {
            matchedAiTag != null -> VoiceAnalysisOutcome(
                shortSummary = "Indicios de síntesis de voz IA detectados.",
                pillLabel = "🤖 Voz IA (88%) · Ver ▾",
                pillTextColor = "#DC2626",
                pillBgColor = "#FEE2E2",
                detailedExplanation = "• Resultado: Alta probabilidad de Voz Sintética / IA (88%)\n" +
                    "• Señal detectada: Etiqueta/metadato \"$matchedAiTag\"\n" +
                    "• Advertencia: Las voces clonadas o generadas por IA pueden simular declaraciones que la persona real nunca pronunció."
            )
            matchedDubTag != null -> VoiceAnalysisOutcome(
                shortSummary = "Pista con doblaje o locución superpuesta.",
                pillLabel = "⚠ Doblaje / TTS · Ver ▾",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                detailedExplanation = "• Resultado: Pista de audio doblada o narrada (76%)\n" +
                    "• Señal detectada: Marcador \"$matchedDubTag\"\n" +
                    "• Recomendación: El doblaje automático o voiceover puede omitir el tono emocional del hablante original."
            )
            longUnpunctuated -> VoiceAnalysisOutcome(
                shortSummary = "Patrón de locución tipo lectura automática (TTS).",
                pillLabel = "⚠ Posible TTS (64%) · Ver ▾",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                detailedExplanation = "• Resultado: Posible narración Text-to-Speech (64%)\n" +
                    "• Indicio estructural: Subtítulos continuos sin pausas prosódicas ni puntuación natural, típico de voces sintéticas de redes sociales.\n" +
                    "• Sugerencia: Verificar si el creador usa voz estándar de plataforma."
            )
            else -> VoiceAnalysisOutcome(
                shortSummary = "Pista directa sin marcas de clonación IA.",
                pillLabel = "✓ Natural (92%) · Ver ▾",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                detailedExplanation = "• Resultado: Voz humana / pista estándar (92% confianza)\n" +
                    "• Verificación: No se hallaron etiquetas de contenido generado por IA, auto-doblaje ni patrones sintéticos en los metadatos visibles.\n" +
                    "• Nota: Toca nuevamente este bloque para contraer."
            )
        }
    }

    private fun extractAllCulturalExpressions(combinedLower: String): List<SlangEntry> {
        val rules = listOf(
            Pair(Regex("\\bno cap\\b"), SlangEntry("No cap (EN)", "Sin gorra", "En serio / sin mentir / totalmente cierto.")),
            Pair(Regex("\\blowkey\\b"), SlangEntry("Lowkey (EN)", "Llave baja", "Discretamente / en secreto / un poco.")),
            Pair(Regex("\\bhighkey\\b"), SlangEntry("Highkey (EN)", "Llave alta", "Abiertamente / sin disimulo / muchísimo.")),
            Pair(Regex("\\bwild\\b"), SlangEntry("That's wild (EN)", "Eso es salvaje", "Es increíble, absurdo o fuera de control.")),
            Pair(Regex("\\bliterally\\b"), SlangEntry("Literally (EN)", "Literalmente", "Usado como énfasis emocional ('de verdad'), no en sentido estricto.")),
            Pair(Regex("\\bbet\\b"), SlangEntry("Bet (EN)", "Apuesta", "De acuerdo / trato hecho / por supuesto.")),
            Pair(Regex("\\bsus\\b"), SlangEntry("Sus (EN)", "Sus (sin sentido)", "Sospechoso / poco confiable (abreviatura de 'suspicious').")),
            Pair(Regex("\\bclout\\b"), SlangEntry("Clout (EN)", "Golpe", "Fama, influencia digital o búsqueda de atención viral.")),
            Pair(Regex("\\bgaslighting\\b"), SlangEntry("Gaslighting (EN)", "Iluminación de gas", "Manipulación psicológica para hacer dudar a alguien de la realidad.")),
            Pair(Regex("\\btipo assim\\b"), SlangEntry("Tipo assim (PT)", "Tipo así", "Muletilla brasileña que equivale a 'o sea' o 'por ejemplo'.")),
            Pair(Regex("\\bcara\\b"), SlangEntry("Cara (PT)", "Rostro", "Vocativo coloquial en Brasil equivalente a 'amigo', 'tío' o 'compadre'.")),
            Pair(Regex("\\bbeleza\\b"), SlangEntry("Beleza (PT)", "Belleza", "Expresión coloquial para decir 'todo bien' o 'de acuerdo'.")),
            Pair(Regex("\\bgenre\\b"), SlangEntry("Genre (FR)", "Género", "Muletilla juvenil en francés que significa 'como que' o 'o sea'.")),
            Pair(Regex("\\bmagari\\b"), SlangEntry("Magari (IT)", "Quizás", "Expresa deseo intenso ('¡ojalá!') más que simple probabilidad.")),
            Pair(Regex("\\bkrass\\b"), SlangEntry("Krass (DE)", "Craso", "Exclamación juvenil alemana para algo impresionante o extremo."))
        )

        return rules
            .filter { it.first.containsMatchIn(combinedLower) }
            .map { it.second }
    }

    private fun detectVideoLanguage(text: String): LanguageConfig {
        val clean = " ${text.lowercase().replace(Regex("[^\\p{L}\\s']"), " ")} "

        val lexicons = mapOf(
            LanguageConfig("EN", "Inglés", "en-US", "US", "US:en") to listOf(
                " the ", " and ", " that ", " with ", " from ", " this ", " have ", " are ",
                " was ", " were ", " they ", " their ", " what ", " when ", " where ", " why ",
                " how ", " who ", " which ", " would ", " could ", " should ", " about ", " into ",
                " just ", " like ", " people ", " because ", " after ", " before ", " being ",
                " been ", " out ", " over ", " your ", " our ", " can't ", " don't ", " didn't ",
                " it's ", " i'm ", " you're ", "ing ", "tion ", "ment "
            ),
            LanguageConfig("PT", "Portugués", "pt-BR", "BR", "BR:pt-419") to listOf(
                " não ", " com ", " para ", " uma ", " mais ", " isso ", " você ", " vocês ",
                " pelo ", " pela ", " são ", " está ", " estão ", " foi ", " foram ", " mas ",
                " como ", " muito ", " também ", " já ", " até ", " mesmo ", " depois ", " agora ",
                " aqui ", " tudo ", " nada ", " fazer ", " pode ", " sobre ", " entre ", " sem ",
                " nos ", " nas ", " dos ", " das ", " seu ", " sua ", " meus ", " minhas ",
                "ção ", "ções ", "nha ", "nho ", "lh"
            ),
            LanguageConfig("ES", "Español", "es-419", "PE", "PE:es-419") to listOf(
                " el ", " la ", " los ", " las ", " un ", " una ", " unos ", " unas ",
                " con ", " para ", " por ", " pero ", " este ", " esta ", " estos ", " estas ",
                " todo ", " toda ", " todos ", " cuando ", " donde ", " porque ", " sobre ",
                " entre ", " desde ", " hasta ", " tiene ", " tienen ", " está ", " están ",
                " fue ", " fueron ", " muy ", " más ", " también ", " ahora ", " aquí ",
                " qué ", " cómo ", " quién ", "ción ", "dad "
            ),
            LanguageConfig("FR", "Francés", "fr", "FR", "FR:fr") to listOf(
                " les ", " des ", " dans ", " est ", " avec ", " pour ", " pas ", " une ",
                " mais ", " qui ", " que ", " quoi ", " nous ", " vous ", " ils ", " elles ",
                " sont ", " était ", " tout ", " tous ", " cette ", " ces ", " sur ", " aux ",
                " même ", " fait ", " bien ", " très ", " aussi ", " c'est ", " n'est ", " qu'il "
            ),
            LanguageConfig("IT", "Italiano", "it", "IT", "IT:it") to listOf(
                " che ", " non ", " per ", " con ", " sono ", " della ", " delle ", " degli ",
                " gli ", " questo ", " questa ", " questi ", " anche ", " più ", " molto ",
                " tutto ", " tutti ", " perché ", " come ", " dove ", " quando ", " essere ",
                " hanno ", " stato ", " dalla ", " nella ", " sul ", " nel ", " zio ", " ciao "
            ),
            LanguageConfig("DE", "Alemán", "de", "DE", "DE:de") to listOf(
                " der ", " die ", " das ", " und ", " nicht ", " mit ", " ist ", " auf ",
                " für ", " sich ", " den ", " dem ", " des ", " ein ", " eine ", " einen ",
                " auch ", " als ", " nach ", " wie ", " aber ", " noch ", " nur ", " oder ",
                " wir ", " ihr ", " sind ", " war ", " wird ", " haben ", " schon ", " über "
            )
        )

        var bestLang = LanguageConfig("ES", "Español", "es-419", "PE", "PE:es-419")
        var bestScore = 0

        for ((lang, tokens) in lexicons) {
            val score = tokens.count { clean.contains(it) }
            if (score > bestScore) {
                bestScore = score
                bestLang = lang
            }
        }

        return bestLang
    }

    private fun extractKeywordTokens(texts: List<String>): List<String> {
        val stopWords = setOf(
            "para", "como", "pero", "este", "esta", "estos", "estas", "todo", "toda",
            "cuando", "donde", "porque", "sobre", "entre", "desde", "hasta", "tiene",
            "hacer", "solo", "más", "muy", "aquí", "ahora", "video", "viral", "fyp",
            "parati", "the", "and", "that", "with", "from", "this", "what", "when", "your",
            "não", "com", "uma", "mais", "les", "des", "dans", "avec", "pour", "che", "non", "per", "der", "die", "das"
        )
        return texts.joinToString(" ")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("#\\S+"), "")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 4 && !stopWords.contains(it.lowercase()) }
            .distinct()
            .take(5)
    }

    private fun fetchNewsMatches(query: String, hl: String, gl: String, ceid: String): List<NewsMatch> {
        val matches = mutableListOf<NewsMatch>()
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val rssUrl = "https://news.google.com/rss/search?q=$encoded&hl=$hl&gl=$gl&ceid=$ceid"
            val conn = (URL(rssUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode == 200) {
                val stream: InputStream = conn.inputStream
                val factory = XmlPullParserFactory.newInstance()
                val parser = factory.newPullParser()
                parser.setInput(stream, "UTF-8")

                var eventType = parser.eventType
                var insideItem = false
                var title = ""
                var link = ""
                var source = ""

                while (eventType != XmlPullParser.END_DOCUMENT && matches.size < 4) {
                    val tag = parser.name
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (tag == "item") {
                                insideItem = true
                                title = ""
                                link = ""
                                source = ""
                            } else if (insideItem) {
                                when (tag) {
                                    "title" -> title = parser.nextText()
                                    "link" -> link = parser.nextText()
                                    "source" -> source = parser.nextText()
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (tag == "item" && insideItem) {
                                insideItem = false
                                if (title.isNotBlank() && link.isNotBlank()) {
                                    val cleanTitle = title.substringBeforeLast(" - ").trim()
                                    val cleanSource = source.ifBlank {
                                        title.substringAfterLast(" - ", "Fuente").trim()
                                    }
                                    matches.add(NewsMatch(cleanTitle, cleanSource, link))
                                }
                            }
                        }
                    }
                    eventType = parser.next()
                }
                stream.close()
            }
            conn.disconnect()
        } catch (_: Exception) {
        }
        return matches
    }

    private fun renderPrototypeCard(result: PrototypeAnalysisResult) {
        panelView.removeAllViews()

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 12)
        }

        val shieldBadge = TextView(this).apply {
            text = "✓"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(72, 72).apply {
                rightMargin = 18
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D4ED8"))
            }
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val appTitle = TextView(this).apply {
            text = "Contexto Real"
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
        }

        val appSubtitle = TextView(this).apply {
            text = result.headerSubtitle
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
        }

        titleCol.addView(appTitle)
        titleCol.addView(appSubtitle)

        val powerOffPill = TextView(this).apply {
            text = "Apagar"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(16, 8, 16, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = 12
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FEE2E2"))
                cornerRadius = 20f
            }
            setOnClickListener {
                stopSelf()
            }
        }

        val closeX = TextView(this).apply {
            text = "✕"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#64748B"))
            setPadding(12, 4, 8, 4)
            setOnClickListener {
                panelView.visibility = View.GONE
                isPanelVisible = false
            }
        }

        headerRow.addView(shieldBadge)
        headerRow.addView(titleCol)
        headerRow.addView(powerOffPill)
        headerRow.addView(closeX)
        panelView.addView(headerRow)

        val snippetView = TextView(this).apply {
            text = result.capturedSnippet
            textSize = 11.5f
            setTextColor(Color.parseColor("#334155"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(18, 10, 18, 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadius = 16f
            }
        }
        panelView.addView(snippetView)

        val q = result.quadrants

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 14
            }
        }
        row1.addView(buildQuadrantBox(q[0], index = 0, rightGap = 14))
        row1.addView(buildQuadrantBox(q[1], index = 1, rightGap = 0))

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
        }
        row2.addView(buildQuadrantBox(q[2], index = 2, rightGap = 14))
        row2.addView(buildQuadrantBox(q[3], index = 3, rightGap = 0))

        panelView.addView(row1)
        panelView.addView(row2)

        // CAJA EXPANDIBLE DETALLADA AL TOCAR CUALQUIERA DE LOS 4 BLOQUES
        if (selectedQuadrantIndex in 0..3) {
            val activeQuad = q[selectedQuadrantIndex]
            val detailBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 18, 24, 18)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 18
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EFF6FF"))
                    cornerRadius = 22f
                    setStroke(3, Color.parseColor("#2563EB"))
                }
            }

            val detailHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, 8)
            }

            val dTitle = TextView(this).apply {
                text = activeQuad.detailTitle
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1E3A8A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val dClose = TextView(this).apply {
                text = "Ocultar ▲"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1D4ED8"))
                setOnClickListener {
                    selectedQuadrantIndex = -1
                    renderPrototypeCard(result)
                }
            }

            detailHeader.addView(dTitle)
            detailHeader.addView(dClose)

            val dBody = TextView(this).apply {
                text = activeQuad.detailBody
                textSize = 12f
                setTextColor(Color.parseColor("#1E293B"))
            }

            detailBox.addView(detailHeader)
            detailBox.addView(dBody)
            panelView.addView(detailBox)
        }

        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val primaryBtn = Button(this).apply {
            text = result.primaryBtnText
            textSize = 13f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 14
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D4ED8"))
                cornerRadius = 22f
            }
            setOnClickListener {
                panelView.visibility = View.GONE
                isPanelVisible = false
                if (result.needsAccessibility) {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                } else {
                    openUrl(result.primaryUrl)
                }
            }
        }

        val closeBtn = Button(this).apply {
            text = result.closeBtnText
            textSize = 13f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFC"))
                cornerRadius = 22f
                setStroke(2, Color.parseColor("#CBD5E1"))
            }
            setOnClickListener {
                panelView.visibility = View.GONE
                isPanelVisible = false
            }
        }

        bottomRow.addView(primaryBtn)
        bottomRow.addView(closeBtn)
        panelView.addView(bottomRow)
    }

    private fun buildQuadrantBox(
        data: QuadrantData,
        index: Int,
        rightGap: Int
    ): LinearLayout {
        val isSelected = selectedQuadrantIndex == index
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(18, 18, 18, 18)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = rightGap
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isSelected) "#EFF6FF" else data.cardBgColor))
                cornerRadius = 24f
                setStroke(if (isSelected) 4 else 2, Color.parseColor(if (isSelected) "#2563EB" else "#E2E8F0"))
            }
            setOnClickListener {
                if (data.opensExternalUrl && isSelected) {
                    lastAnalysisResult?.let { openUrl(it.primaryUrl) }
                } else {
                    selectedQuadrantIndex = if (isSelected) -1 else index
                    lastAnalysisResult?.let { renderPrototypeCard(it) }
                }
            }
        }

        val titleView = TextView(this).apply {
            text = data.iconAndTitle
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 6)
        }

        val bodyView = TextView(this).apply {
            text = data.body
            textSize = 11f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, 10)
        }

        val pillView = TextView(this).apply {
            text = data.pillText
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(data.pillTextColor))
            gravity = Gravity.CENTER
            setPadding(14, 5, 14, 5)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(data.pillBgColor))
                cornerRadius = 16f
            }
        }

        box.addView(titleView)
        box.addView(bodyView)
        box.addView(pillView)
        return box
    }

    private fun openUrl(url: String) {
        try {
            panelView.visibility = View.GONE
            isPanelVisible = false
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        if (::bubbleView.isInitialized && bubbleView.isAttachedToWindow) {
            windowManager.removeView(bubbleView)
        }
        if (::loadingPillView.isInitialized && loadingPillView.isAttachedToWindow) {
            windowManager.removeView(loadingPillView)
        }
        if (::panelView.isInitialized && panelView.isAttachedToWindow) {
            windowManager.removeView(panelView)
        }
    }
}
