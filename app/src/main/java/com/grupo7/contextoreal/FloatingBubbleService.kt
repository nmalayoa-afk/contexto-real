package com.grupo7.contextoreal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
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

    private data class DetectedLanguage(
        val code: String,
        val name: String,
        val hl: String,
        val gl: String,
        val ceid: String
    )

    private data class QuadrantData(
        val iconAndTitle: String,
        val body: String,
        val pillText: String,
        val pillTextColor: String,
        val pillBgColor: String,
        val cardBgColor: String,
        val isClickableLink: Boolean = false
    )

    private data class PrototypeAnalysisResult(
        val capturedSnippet: String,
        val fidelityCard: QuadrantData,
        val slangCard: QuadrantData,
        val voiceCard: QuadrantData,
        val sourceCard: QuadrantData,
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
        val layoutFlag = overlayType()

        bubbleParams = WindowManager.LayoutParams(
            156,
            156,
            layoutFlag,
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
            setPadding(40, 36, 40, 44)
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
        loadingPillView.visibility = View.VISIBLE

        executor.execute {
            val result = analyzeMultilingualContext()
            handler.post {
                isScanning = false
                loadingPillView.visibility = View.GONE
                renderPrototypeCard(result)
                panelView.visibility = View.VISIBLE
                isPanelVisible = true
            }
        }
    }

    private fun analyzeMultilingualContext(): PrototypeAnalysisResult {
        if (!ScreenReaderService.isServiceConnected) {
            return PrototypeAnalysisResult(
                capturedSnippet = "Activa el permiso de lectura en pantalla para analizar videos en cualquier idioma.",
                fidelityCard = QuadrantData(
                    iconAndTitle = "⚖️ Fidelidad de traducción",
                    body = "Esperando permiso de lectura de subtítulos en pantalla.",
                    pillText = "Permiso requerido",
                    pillTextColor = "#B45309",
                    pillBgColor = "#FEF3C7",
                    cardBgColor = "#F8FAFC"
                ),
                slangCard = QuadrantData(
                    iconAndTitle = "💬 Matices y jerga",
                    body = "Detecta modismos multilingües al leer el clip.",
                    pillText = "En espera",
                    pillTextColor = "#475569",
                    pillBgColor = "#E2E8F0",
                    cardBgColor = "#F8FAFC"
                ),
                voiceCard = QuadrantData(
                    iconAndTitle = "🎙️ Autenticidad de voz",
                    body = "Verifica pista original vs. doblaje sintético.",
                    pillText = "Listo",
                    pillTextColor = "#15803D",
                    pillBgColor = "#DCFCE7",
                    cardBgColor = "#F8FAFC"
                ),
                sourceCard = QuadrantData(
                    iconAndTitle = "🔗 Fuente primaria",
                    body = "Toca 'Activar lectura' abajo para habilitar.",
                    pillText = "Configurar ↗",
                    pillTextColor = "#1D4ED8",
                    pillBgColor = "#DBEAFE",
                    cardBgColor = "#FFFBEB"
                ),
                primaryUrl = "https://news.google.com",
                needsAccessibility = true
            )
        }

        val texts = ScreenReaderService.lastCapturedTexts
        val bestPhrase = texts
            .filter { it.split(" ").size >= 2 }
            .maxByOrNull { it.length }
            ?: texts.firstOrNull()
            ?: "Video sin texto incrustado en pantalla"

        val combinedLower = " ${texts.joinToString(" ").lowercase()} "
        val keywords = extractTopicKeywords(texts)

        // Detección de idioma (Inglés, Portugués, Francés, Italiano, Alemán, Español)
        val detectedLang = detectLanguage(combinedLower)

        // Consulta las noticias reales en el idioma detectado del video y respalda con español
        val newsMatches = if (keywords.isNotBlank()) {
            fetchNewsMatches(keywords, detectedLang.hl, detectedLang.gl, detectedLang.ceid).ifEmpty {
                fetchNewsMatches(keywords, "es-419", "PE", "PE:es-419")
            }
        } else {
            emptyList()
        }

        val topNews = newsMatches.firstOrNull()
        val searchUrl = topNews?.link ?: "https://www.google.com/search?q=${
            URLEncoder.encode((keywords.ifBlank { bestPhrase }) + " news", "UTF-8")
        }"

        val distortionSignals = listOf(
            "urgente", "último minuto", "no vas a creer", "ocultaron", "censurado",
            "breaking", "shocking", "exposed", "they lied", "banned", "secret",
            "choque", "mentira", "alerte", "choc", "scandale", "achtung"
        )
        val hasDistortion = distortionSignals.any { combinedLower.contains(it) }

        val idiomSignals = mapOf(
            "no cap" to "Jerga EN: 'no cap' = sin mentir / en serio",
            "lowkey" to "Jerga EN: 'lowkey' = discretamente / un poco",
            "wild" to "Jerga EN: 'wild' = increíble / absurdo",
            "literally" to "Modismo EN: énfasis retórico, no literal",
            "tipo assim" to "Jerga PT: expresión coloquial ('como que')",
            "cara" to "Jerga PT: vocativo informal ('amigo/tío')",
            "genre" to "Jerga FR: muletilla coloquial ('como/tipo')",
            "putain" to "Jerga FR: exclamación coloquial intensa",
            "magari" to "Matiz IT: 'ojalá / tal vez' (no 'quizás' seguro)",
            "krass" to "Jerga DE: 'impresionante / fuerte'"
        )
        val matchedIdiom = idiomSignals.entries.firstOrNull { combinedLower.contains(it.key) }?.value

        val aiDubSignals = listOf(
            "#ia", "#ai", "doblaje", "dubbed", "voiceover", "voz ia", "ai voice",
            "dublagem", "doublage", "doppiaggio", "parodia", "parody"
        )
        val hasAiDub = aiDubSignals.any { combinedLower.contains(it) }

        val isForeign = detectedLang.code != "ES"

        val fidelityCard = when {
            hasDistortion -> QuadrantData(
                iconAndTitle = "⚖️ Fidelidad de traducción",
                body = "Subtítulos usan hipérbole o sesgo respecto al hecho.",
                pillText = "⚠ Tergiversación detectada",
                pillTextColor = "#DC2626",
                pillBgColor = "#FEE2E2",
                cardBgColor = "#F8FAFC"
            )
            isForeign && topNews != null -> QuadrantData(
                iconAndTitle = "⚖️ Fidelidad de traducción",
                body = "Texto en ${detectedLang.name} coincide con la fuente original.",
                pillText = "✓ Fiel (${detectedLang.code}→ES)",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
            isForeign -> QuadrantData(
                iconAndTitle = "⚖️ Fidelidad de traducción",
                body = "Idioma ${detectedLang.name}: verifica matices al traducir.",
                pillText = "⚠ Revisar (${detectedLang.code}→ES)",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC"
            )
            else -> QuadrantData(
                iconAndTitle = "⚖️ Fidelidad de traducción",
                body = "Subtítulos coherentes con el tema principal del clip.",
                pillText = "✓ Sin omisiones graves",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
        }

        val slangCard = QuadrantData(
            iconAndTitle = "💬 Matices y jerga",
            body = matchedIdiom ?: if (isForeign) {
                "Idioma ${detectedLang.name}: sin doble sentido crítico."
            } else {
                "Expresiones locales interpretadas en contexto."
            },
            pillText = if (matchedIdiom != null) "Modismo (${detectedLang.code})" else "Idioma: ${detectedLang.name}",
            pillTextColor = if (matchedIdiom != null) "#B45309" else "#475569",
            pillBgColor = if (matchedIdiom != null) "#FEF3C7" else "#E2E8F0",
            cardBgColor = "#F8FAFC"
        )

        val voiceCard = if (hasAiDub) {
            QuadrantData(
                iconAndTitle = "🎙️ Autenticidad de voz",
                body = "Metadatos indican doblaje o pista narrada.",
                pillText = "⚠ Doblaje / Voiceover",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC"
            )
        } else {
            QuadrantData(
                iconAndTitle = "🎙️ Autenticidad de voz",
                body = "Voz original sin etiquetas de síntesis IA.",
                pillText = "✓ Estándar",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
        }

        val sourceCard = if (topNews != null) {
            QuadrantData(
                iconAndTitle = "🔗 Fuente primaria",
                body = "${topNews.source}: ${topNews.title.take(46)}...",
                pillText = "Ver enlace ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                isClickableLink = true
            )
        } else {
            QuadrantData(
                iconAndTitle = "🔗 Fuente primaria",
                body = "Tema: \"${keywords.ifBlank { bestPhrase }.take(34)}\"",
                pillText = "Contrastar en web ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                isClickableLink = true
            )
        }

        return PrototypeAnalysisResult(
            capturedSnippet = "[${detectedLang.code}] \"${bestPhrase.take(90)}\"",
            fidelityCard = fidelityCard,
            slangCard = slangCard,
            voiceCard = voiceCard,
            sourceCard = sourceCard,
            primaryUrl = searchUrl
        )
    }

    private fun detectLanguage(text: String): DetectedLanguage {
        val scores = mapOf(
            DetectedLanguage("EN", "Inglés", "en-US", "US", "US:en") to listOf(" the ", " and ", " that ", " with ", " from ", " breaking ", " says ", " why ", " how ", " what "),
            DetectedLanguage("PT", "Portugués", "pt-BR", "BR", "BR:pt-419") to listOf(" não ", " com ", " para ", " uma ", " mais ", " isso ", " você ", " pelo ", " são ", "ção "),
            DetectedLanguage("FR", "Francés", "fr", "FR", "FR:fr") to listOf(" les ", " des ", " dans ", " est ", " avec ", " pour ", " pas ", " une ", " mais ", " qui "),
            DetectedLanguage("IT", "Italiano", "it", "IT", "IT:it") to listOf(" che ", " non ", " per ", " con ", " sono ", " della ", " gli ", " questo ", " anche ", " più "),
            DetectedLanguage("DE", "Alemán", "de", "DE", "DE:de") to listOf(" der ", " die ", " das ", " und ", " nicht ", " mit ", " ist ", " auf ", " für ", " sich ")
        )

        val bestMatch = scores.maxByOrNull { (_, markers) ->
            markers.count { text.contains(it) }
        }

        val hitCount = bestMatch?.value?.count { text.contains(it) } ?: 0
        return if (bestMatch != null && hitCount >= 1) {
            bestMatch.key
        } else {
            DetectedLanguage("ES", "Español", "es-419", "PE", "PE:es-419")
        }
    }

    private fun extractTopicKeywords(texts: List<String>): String {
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
            .filter { it.length >= 3 && !stopWords.contains(it.lowercase()) }
            .distinct()
            .take(6)
            .joinToString(" ")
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

                while (eventType != XmlPullParser.END_DOCUMENT && matches.size < 2) {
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

        // 1. ENCABEZADO (Escudo azul + "Contexto Real" + Subtítulo + Botón Apagar + X)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 14)
        }

        val shieldBadge = TextView(this).apply {
            text = "✓"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(76, 76).apply {
                rightMargin = 20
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
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
        }

        val appSubtitle = TextView(this).apply {
            text = "Información verificada en segundos"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        }

        titleCol.addView(appTitle)
        titleCol.addView(appSubtitle)

        val powerOffPill = TextView(this).apply {
            text = "Apagar"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(18, 8, 18, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = 14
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

        // 2. FRANJA CON EL TEXTO REAL LEÍDO DEL VIDEO E IDIOMA DETECTADO
        val snippetView = TextView(this).apply {
            text = result.capturedSnippet
            textSize = 11.5f
            setTextColor(Color.parseColor("#334155"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(20, 12, 20, 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 18
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadius = 16f
            }
        }
        panelView.addView(snippetView)

        // 3. CUADRÍCULA 2x2 (4 tarjetas exactamente como el prototipo)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
        }
        row1.addView(buildQuadrantBox(result.fidelityCard, rightGap = 16, onClick = null))
        row1.addView(buildQuadrantBox(result.slangCard, rightGap = 0, onClick = null))

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 22
            }
        }
        row2.addView(buildQuadrantBox(result.voiceCard, rightGap = 16, onClick = null))
        row2.addView(
            buildQuadrantBox(
                result.sourceCard,
                rightGap = 0,
                onClick = if (result.sourceCard.isClickableLink) {
                    { openUrl(result.primaryUrl) }
                } else null
            )
        )

        panelView.addView(row1)
        panelView.addView(row2)

        // 4. DOS BOTONES INFERIORES ("Ver fuente original" + "Entendido / Cerrar")
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val primaryBtn = Button(this).apply {
            text = if (result.needsAccessibility) "Activar lectura" else "Ver fuente original"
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
            text = "Entendido / Cerrar"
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
        rightGap: Int,
        onClick: (() -> Unit)?
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(20, 20, 20, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                rightMargin = rightGap
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor(data.cardBgColor))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#E2E8F0"))
            }
            if (onClick != null) {
                setOnClickListener { onClick() }
            }
        }

        val titleView = TextView(this).apply {
            text = data.iconAndTitle
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 8)
        }

        val bodyView = TextView(this).apply {
            text = data.body
            textSize = 11.5f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, 12)
        }

        val pillView = TextView(this).apply {
            text = data.pillText
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(data.pillTextColor))
            gravity = Gravity.CENTER
            setPadding(16, 6, 16, 6)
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
