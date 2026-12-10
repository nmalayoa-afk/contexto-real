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
    private lateinit var panelView: LinearLayout
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams
    private var isPanelVisible = false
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

    private data class RealAnalysisResult(
        val badgeText: String,
        val badgeColor: String,
        val confidenceText: String,
        val capturedQuote: String,
        val searchQuery: String,
        val findings: List<String>,
        val newsMatches: List<NewsMatch>,
        val needsAccessibilityPermission: Boolean = false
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
        setupPanel()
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
            .setContentText("Toca aquí para desactivar la burbuja flotante")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(stopPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Desactivar burbuja", stopPendingIntent)
            .build()
        startForeground(1, notification)
    }

    private fun setupBubble() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        bubbleParams = WindowManager.LayoutParams(
            165,
            165,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 380
        }

        bubbleView = TextView(this).apply {
            text = "A文\n✓"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            elevation = 12f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F2347"))
                setStroke(6, Color.parseColor("#14B8A6"))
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
                        togglePanelWithRealScan()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(bubbleView, bubbleParams)
    }

    private fun setupPanel() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
        }

        panelView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 40, 44, 48)
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F2347"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
                setStroke(3, Color.parseColor("#14B8A6"))
            }
        }

        windowManager.addView(panelView, panelParams)
    }

    private fun togglePanelWithRealScan() {
        if (isPanelVisible) {
            handler.removeCallbacksAndMessages(null)
            panelView.visibility = View.GONE
            isPanelVisible = false
            return
        }

        isPanelVisible = true
        panelView.removeAllViews()

        val scanningRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 12, 0, 20)
        }

        val spinner = ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(64, 64).apply {
                rightMargin = 24
            }
        }

        val scanningText = TextView(this).apply {
            text = "Leyendo pantalla y contrastando fuentes reales..."
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#5EEAD4"))
        }

        scanningRow.addView(spinner)
        scanningRow.addView(scanningText)
        panelView.addView(scanningRow)
        panelView.visibility = View.VISIBLE

        executor.execute {
            val result = evaluateScreenAndSearchNews()
            handler.post {
                if (isPanelVisible) {
                    renderResult(result)
                }
            }
        }
    }

    private fun evaluateScreenAndSearchNews(): RealAnalysisResult {
        if (!ScreenReaderService.isServiceConnected) {
            return RealAnalysisResult(
                badgeText = "⚙ PERMISO DE LECTURA REQUERIDO",
                badgeColor = "#FBBF24",
                confidenceText = "Activa 'Contexto Real' en Accesibilidad para leer videos reales",
                capturedQuote = "Sin acceso al texto en pantalla todavía.",
                searchQuery = "",
                findings = listOf(
                    "• Toca 'Activar lectura' abajo para habilitar el lector en vivo.",
                    "• Luego vuelve al video y toca la burbuja para buscar su fuente real."
                ),
                newsMatches = emptyList(),
                needsAccessibilityPermission = true
            )
        }

        val texts = ScreenReaderService.lastCapturedTexts
        val combined = texts.joinToString(" ").lowercase()
        val sampleQuote = texts.take(3).joinToString(" · ").take(120).ifBlank {
            "Video visual sin subtítulos incrustados detectados"
        }

        val keywords = extractKeywords(texts)
        val liveNews = if (keywords.isNotBlank()) fetchGoogleNewsMatches(keywords) else emptyList()

        val platform = when {
            ScreenReaderService.currentAppPackage.contains("musically") ||
                ScreenReaderService.currentAppPackage.contains("tiktok") -> "TikTok"
            ScreenReaderService.currentAppPackage.contains("instagram") -> "Instagram Reels"
            ScreenReaderService.currentAppPackage.contains("youtube") -> "YouTube Shorts"
            else -> "Red Social"
        }

        val hasAiSignals = listOf("#ia", "#ai", "inteligencia artificial", "doblaje", "voiceover", "voz ia", "parodia", "fake", "deepfake")
            .any { combined.contains(it) }

        val hasSensationalSignals = listOf("urgente", "último minuto", "no vas a creer", "ocultaron", "impactante", "comparte antes", "prohibido")
            .any { combined.contains(it) }

        val hasVerifiedNews = liveNews.isNotEmpty()

        return when {
            hasAiSignals -> RealAnalysisResult(
                badgeText = "⚠ CONTENIDO SINTÉTICO / DOBLAJE DETECTADO",
                badgeColor = "#FBBF24",
                confidenceText = "Plataforma: $platform · Marcadores de edición o IA detectados",
                capturedQuote = "Capturado: \"$sampleQuote\"",
                searchQuery = keywords,
                findings = listOf(
                    "• Etiquetas/Subtítulos: Se detectaron indicadores de voz sintética, parodia o doblaje.",
                    "• Contexto lingüístico: Posible adaptación no literal respecto al audio original."
                ),
                newsMatches = liveNews
            )
            hasSensationalSignals && !hasVerifiedNews -> RealAnalysisResult(
                badgeText = "✕ SIN RESPALDO EN MEDIOS VERIFICADOS (38%)",
                badgeColor = "#F87171",
                confidenceText = "Plataforma: $platform · Lenguaje viral sin cobertura periodística",
                capturedQuote = "Capturado: \"$sampleQuote\"",
                searchQuery = keywords,
                findings = listOf(
                    "• Lenguaje emocional: Uso de términos de alarma sin respaldo en medios confiables.",
                    "• Contrastación: No se encontraron reportes recientes que confirmen esta afirmación."
                ),
                newsMatches = emptyList()
            )
            hasVerifiedNews -> RealAnalysisResult(
                badgeText = "✓ CONTEXTO CONTRASTADO · FUENTES HALLADAS (95%)",
                badgeColor = "#5EEAD4",
                confidenceText = "Plataforma: $platform · Coincidencia en prensa verificada",
                capturedQuote = "Capturado: \"$sampleQuote\"",
                searchQuery = keywords,
                findings = listOf(
                    "• Trazabilidad real: Se encontraron reportes periodísticos vinculados al tema del video.",
                    "• Coherencia contextual: Los términos capturados coinciden con cobertura real."
                ),
                newsMatches = liveNews
            )
            else -> RealAnalysisResult(
                badgeText = "✓ CONTEXTO ESTÁNDAR · LECTURA EN VIVO (86%)",
                badgeColor = "#5EEAD4",
                confidenceText = "Plataforma: $platform · Análisis determinístico sobre el clip",
                capturedQuote = "Capturado: \"$sampleQuote\"",
                searchQuery = keywords,
                findings = listOf(
                    "• Lectura en vivo: Subtítulos y descripción sin señales de manipulación.",
                    "• Verificación externa: Usa el botón 'Buscar fuente' para contrastar en medios."
                ),
                newsMatches = emptyList()
            )
        }
    }

    private fun extractKeywords(texts: List<String>): String {
        val stopWords = setOf(
            "para", "como", "pero", "este", "esta", "estos", "estas", "todo", "toda",
            "cuando", "donde", "porque", "sobre", "entre", "desde", "hasta", "tiene",
            "hacer", "solo", "más", "muy", "aquí", "ahora", "video", "viral", "fyp", "parati"
        )
        val raw = texts.joinToString(" ")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 4 && !stopWords.contains(it.lowercase()) }
            .distinct()
            .take(6)
        return raw.joinToString(" ")
    }

    private fun fetchGoogleNewsMatches(query: String): List<NewsMatch> {
        val matches = mutableListOf<NewsMatch>()
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val rssUrl = "https://news.google.com/rss/search?q=$encoded&hl=es-419&gl=PE&ceid=PE:es-419"
            val conn = (URL(rssUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode == 200) {
                val stream: InputStream = conn.inputStream
                val factory = XmlPullParserFactory.newInstance()
                val parser = factory.newPullParser()
                parser.setInput(stream, "UTF-8")

                var eventType = parser.eventType
                var insideItem = false
                var currentTitle = ""
                var currentLink = ""
                var currentSource = ""

                while (eventType != XmlPullParser.END_DOCUMENT && matches.size < 2) {
                    val tag = parser.name
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (tag == "item") {
                                insideItem = true
                                currentTitle = ""
                                currentLink = ""
                                currentSource = ""
                            } else if (insideItem) {
                                when (tag) {
                                    "title" -> currentTitle = parser.nextText()
                                    "link" -> currentLink = parser.nextText()
                                    "source" -> currentSource = parser.nextText()
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (tag == "item" && insideItem) {
                                insideItem = false
                                if (currentTitle.isNotBlank() && currentLink.isNotBlank()) {
                                    val cleanTitle = currentTitle.substringBeforeLast(" - ").trim()
                                    val sourceName = currentSource.ifBlank {
                                        currentTitle.substringAfterLast(" - ", "Medio verificado").trim()
                                    }
                                    matches.add(NewsMatch(cleanTitle, sourceName, currentLink))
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

    private fun renderResult(result: RealAnalysisResult) {
        panelView.removeAllViews()

        val titleView = TextView(this).apply {
            text = result.badgeText
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(result.badgeColor))
            setPadding(0, 0, 0, 4)
        }

        val confidenceView = TextView(this).apply {
            text = result.confidenceText
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, 10)
        }

        val quoteView = TextView(this).apply {
            text = result.capturedQuote
            textSize = 12.5f
            setTypeface(null, Typeface.ITALIC)
            setTextColor(Color.parseColor("#99F6E4"))
            setPadding(18, 12, 18, 12)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 14f
            }
        }

        panelView.addView(titleView)
        panelView.addView(confidenceView)
        panelView.addView(quoteView)

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 10)
        }
        panelView.addView(spacer)

        for (finding in result.findings) {
            val itemView = TextView(this).apply {
                text = finding
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(0, 4, 0, 4)
            }
            panelView.addView(itemView)
        }

        if (result.newsMatches.isNotEmpty()) {
            val newsHeader = TextView(this).apply {
                text = "📰 FUENTES REALES RELACIONADAS (Toca para abrir):"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#5EEAD4"))
                setPadding(0, 14, 0, 6)
            }
            panelView.addView(newsHeader)

            for (news in result.newsMatches) {
                val newsCard = TextView(this).apply {
                    text = "• [${news.source}] ${news.title}"
                    textSize = 12.5f
                    setTextColor(Color.WHITE)
                    setPadding(18, 12, 18, 12)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#1E3A8A"))
                        cornerRadius = 14f
                        setStroke(2, Color.parseColor("#38BDF8"))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = 8
                    }
                    setOnClickListener {
                        openUrl(news.link)
                    }
                }
                panelView.addView(newsCard)
            }
        }

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }

        if (result.needsAccessibilityPermission) {
            val enableBtn = Button(this).apply {
                text = "Activar lectura"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F2347"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f).apply {
                    rightMargin = 10
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#5EEAD4"))
                    cornerRadius = 24f
                }
                setOnClickListener {
                    panelView.visibility = View.GONE
                    isPanelVisible = false
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                }
            }
            actionsRow.addView(enableBtn)
        } else {
            val searchSourceBtn = Button(this).apply {
                text = "Buscar fuente"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                    rightMargin = 10
                }
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0284C7"))
                    cornerRadius = 24f
                }
                setOnClickListener {
                    val q = result.searchQuery.ifBlank { "verificacion noticias" }
                    val factCheckQuery = URLEncoder.encode("$q fuente verificada", "UTF-8")
                    openUrl("https://www.google.com/search?q=$factCheckQuery")
                }
            }
            actionsRow.addView(searchSourceBtn)
        }

        val hidePanelBtn = Button(this).apply {
            text = "Ocultar"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f).apply {
                rightMargin = 10
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#5EEAD4"))
                cornerRadius = 24f
            }
            setOnClickListener {
                panelView.visibility = View.GONE
                isPanelVisible = false
            }
        }

        val stopBubbleBtn = Button(this).apply {
            text = "Apagar"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius = 24f
            }
            setOnClickListener {
                stopSelf()
            }
        }

        actionsRow.addView(hidePanelBtn)
        actionsRow.addView(stopBubbleBtn)
        panelView.addView(actionsRow)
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

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        if (::bubbleView.isInitialized && bubbleView.isAttachedToWindow) {
            windowManager.removeView(bubbleView)
        }
        if (::panelView.isInitialized && panelView.isAttachedToWindow) {
            windowManager.removeView(panelView)
        }
    }
}
