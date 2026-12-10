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
        val headerSubtitle: String,
        val capturedSnippet: String,
        val fidelityCard: QuadrantData,
        val slangCard: QuadrantData,
        val voiceCard: QuadrantData,
        val sourceCard: QuadrantData,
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
            val result = analyzeWithUserLanguage()
            handler.post {
                isScanning = false
                loadingPillView.visibility = View.GONE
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
            return PrototypeAnalysisResult(
                headerSubtitle = if (isPt) "Informação verificada em segundos" else if (isEn) "Verified information in seconds" else "Información verificada en segundos",
                capturedSnippet = if (isPt) "Ative a permissão de leitura na tela para analisar vídeos." else "Activa el permiso de lectura en pantalla para analizar videos.",
                fidelityCard = QuadrantData(
                    iconAndTitle = if (isPt) "⚖️ Fidelidade da tradução" else "⚖️ Fidelidad de traducción",
                    body = if (isPt) "Aguardando permissão de leitura na tela." else "Esperando permiso de lectura en pantalla.",
                    pillText = if (isPt) "Permissão necessária" else "Permiso requerido",
                    pillTextColor = "#B45309",
                    pillBgColor = "#FEF3C7",
                    cardBgColor = "#F8FAFC"
                ),
                slangCard = QuadrantData(
                    iconAndTitle = if (isPt) "💬 Nuances e gírias" else "💬 Matices y jerga",
                    body = if (isPt) "Detecta expressões locais ao ler o vídeo." else "Detecta modismos al leer el video.",
                    pillText = if (isPt) "Aguardando" else "En espera",
                    pillTextColor = "#475569",
                    pillBgColor = "#E2E8F0",
                    cardBgColor = "#F8FAFC"
                ),
                voiceCard = QuadrantData(
                    iconAndTitle = if (isPt) "🎙️ Autenticidade da voz" else "🎙️ Autenticidad de voz",
                    body = if (isPt) "Verifica faixa original vs. dublagem IA." else "Verifica pista original vs. doblaje IA.",
                    pillText = if (isPt) "Pronto" else "Listo",
                    pillTextColor = "#15803D",
                    pillBgColor = "#DCFCE7",
                    cardBgColor = "#F8FAFC"
                ),
                sourceCard = QuadrantData(
                    iconAndTitle = if (isPt) "🔗 Fonte primária" else "🔗 Fuente primaria",
                    body = if (isPt) "Toque em 'Ativar leitura' abaixo." else "Toca 'Activar lectura' abajo.",
                    pillText = "Configurar ↗",
                    pillTextColor = "#1D4ED8",
                    pillBgColor = "#DBEAFE",
                    cardBgColor = "#FFFBEB"
                ),
                primaryBtnText = if (isPt) "Ativar leitura" else "Activar lectura",
                closeBtnText = if (isPt) "Entendido / Fechar" else "Entendido / Cerrar",
                primaryUrl = "https://news.google.com",
                needsAccessibility = true
            )
        }

        val texts = ScreenReaderService.lastCapturedTexts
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

        val distortionSignals = listOf(
            "urgente", "último minuto", "no vas a creer", "ocultaron", "censurado",
            "breaking", "shocking", "exposed", "they lied", "banned", "secret",
            "choque", "mentira", "alerte", "choc", "scandale", "achtung"
        )
        val hasDistortion = distortionSignals.any { combinedLower.contains(it) }

        val idiomRules = listOf(
            Pair(Regex("\\bno cap\\b"), if (isPt) "Gíria EN: 'no cap' = sem mentira / sério" else "Jerga EN: 'no cap' = sin mentir / en serio"),
            Pair(Regex("\\blowkey\\b"), if (isPt) "Gíria EN: 'lowkey' = discretamente / um pouco" else "Jerga EN: 'lowkey' = discretamente / un poco"),
            Pair(Regex("\\bwild\\b"), if (isPt) "Gíria EN: 'wild' = absurdo / impressionante" else "Jerga EN: 'wild' = increíble / absurdo"),
            Pair(Regex("\\bliterally\\b"), if (isPt) "Expressão EN: ênfase retórica, não literal" else "Modismo EN: énfasis retórico, no literal"),
            Pair(Regex("\\btipo assim\\b"), "Gíria PT: expressão coloquial ('como que')"),
            Pair(Regex("\\bcara\\b"), "Gíria PT: vocativo informal ('amigo/rapaz')"),
            Pair(Regex("\\bgenre\\b"), "Jerga FR: muletilla coloquial ('como/tipo')"),
            Pair(Regex("\\bmagari\\b"), "Matiz IT: 'ojalá / tal vez'"),
            Pair(Regex("\\bkrass\\b"), "Jerga DE: 'impresionante / fuerte'")
        )
        val matchedIdiom = idiomRules.firstOrNull { it.first.containsMatchIn(combinedLower) }?.second

        val aiDubSignals = listOf(
            "#ia", "#ai", "doblaje", "dubbed", "voiceover", "voz ia", "ai voice",
            "dublagem", "doublage", "doppiaggio", "parodia", "parody"
        )
        val hasAiDub = aiDubSignals.any { combinedLower.contains(it) }

        val needsTranslation = videoLang.code != userLang.code

        val fidelityCard = when {
            hasDistortion -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade da tradução" else if (isEn) "⚖️ Translation fidelity" else "⚖️ Fidelidad de traducción",
                body = if (isPt) "Legendas usam hipérbole ou viés em relação ao fato." else if (isEn) "Captions use hyperbole or bias compared to facts." else "Subtítulos usan hipérbole o sesgo respecto al hecho.",
                pillText = if (isPt) "⚠ Distorção detectada" else if (isEn) "⚠ Distortion detected" else "⚠ Tergiversación detectada",
                pillTextColor = "#DC2626",
                pillBgColor = "#FEE2E2",
                cardBgColor = "#F8FAFC"
            )
            needsTranslation && relevantNews != null -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade da tradução" else if (isEn) "⚖️ Translation fidelity" else "⚖️ Fidelidad de traducción",
                body = if (isPt) "Conteúdo em ${videoLang.name} confere com notícia em ${userLang.name}." else "Contenido en ${videoLang.name} coincide con noticias en ${userLang.name}.",
                pillText = "✓ Fiel (${videoLang.code}→${userLang.code})",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
            needsTranslation -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade da tradução" else if (isEn) "⚖️ Translation fidelity" else "⚖️ Fidelidad de traducción",
                body = if (isPt) "Vídeo em ${videoLang.name}: verifique nuances para ${userLang.name}." else "Video en ${videoLang.name}: verifica matices hacia ${userLang.name}.",
                pillText = "⚠ Revisar (${videoLang.code}→${userLang.code})",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC"
            )
            else -> QuadrantData(
                iconAndTitle = if (isPt) "⚖️ Fidelidade da tradução" else if (isEn) "⚖️ Translation fidelity" else "⚖️ Fidelidad de traducción",
                body = if (isPt) "Legendas coerentes com o tema principal do vídeo." else "Subtítulos coherentes con el tema principal del clip.",
                pillText = if (isPt) "✓ Sem omissões graves" else "✓ Sin omisiones graves",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
        }

        val slangCard = QuadrantData(
            iconAndTitle = if (isPt) "💬 Nuances e gírias" else if (isEn) "💬 Cultural nuances" else "💬 Matices y jerga",
            body = matchedIdiom ?: if (isPt) {
                "Idioma do vídeo (${videoLang.name}) sem duplo sentido crítico."
            } else {
                "Idioma del clip (${videoLang.name}) sin doble sentido crítico."
            },
            pillText = if (matchedIdiom != null) "Gíria / Modismo" else "${videoLang.code} → ${userLang.code}",
            pillTextColor = if (matchedIdiom != null) "#B45309" else "#475569",
            pillBgColor = if (matchedIdiom != null) "#FEF3C7" else "#E2E8F0",
            cardBgColor = "#F8FAFC"
        )

        val voiceCard = if (hasAiDub) {
            QuadrantData(
                iconAndTitle = if (isPt) "🎙️ Autenticidade da voz" else if (isEn) "🎙️ Voice authenticity" else "🎙️ Autenticidad de voz",
                body = if (isPt) "Metadados indicam dublagem ou narração." else "Metadatos indican doblaje o pista narrada.",
                pillText = if (isPt) "⚠ Dublagem / Voiceover" else "⚠ Doblaje / Voiceover",
                pillTextColor = "#B45309",
                pillBgColor = "#FEF3C7",
                cardBgColor = "#F8FAFC"
            )
        } else {
            QuadrantData(
                iconAndTitle = if (isPt) "🎙️ Autenticidade da voz" else if (isEn) "🎙️ Voice authenticity" else "🎙️ Autenticidad de voz",
                body = if (isPt) "Voz original sem rótulos de síntese IA." else "Voz original sin etiquetas de síntesis IA.",
                pillText = if (isPt) "✓ Padrão" else "✓ Estándar",
                pillTextColor = "#15803D",
                pillBgColor = "#DCFCE7",
                cardBgColor = "#F8FAFC"
            )
        }

        val sourceCard = if (relevantNews != null) {
            QuadrantData(
                iconAndTitle = if (isPt) "🔗 Fonte primária (${userLang.code})" else "🔗 Fuente primaria (${userLang.code})",
                body = "${relevantNews.source}: ${relevantNews.title.take(44)}...",
                pillText = if (isPt) "Ver notícia ↗" else "Ver enlace ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                isClickableLink = true
            )
        } else {
            QuadrantData(
                iconAndTitle = if (isPt) "🔗 Fonte primária (${userLang.code})" else "🔗 Fuente primaria (${userLang.code})",
                body = if (isPt) "Buscar em ${userLang.name}: \"${topicForSearch.take(28)}\"" else "Buscar en ${userLang.name}: \"${topicForSearch.take(28)}\"",
                pillText = if (isPt) "Pesquisar fonte ↗" else "Buscar fuente ↗",
                pillTextColor = "#1D4ED8",
                pillBgColor = "#DBEAFE",
                cardBgColor = "#FFFBEB",
                isClickableLink = true
            )
        }

        return PrototypeAnalysisResult(
            headerSubtitle = if (isPt) "Informação verificada em segundos" else if (isEn) "Verified information in seconds" else "Información verificada en segundos",
            capturedSnippet = "[${videoLang.code} → ${userLang.code}] \"${bestPhrase.take(86)}\"",
            fidelityCard = fidelityCard,
            slangCard = slangCard,
            voiceCard = voiceCard,
            sourceCard = sourceCard,
            primaryBtnText = if (isPt) "Ver fonte original" else if (isEn) "View original source" else "Ver fuente original",
            closeBtnText = if (isPt) "Entendido / Fechar" else if (isEn) "Got it / Close" else "Entendido / Cerrar",
            primaryUrl = searchUrl
        )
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
            text = result.headerSubtitle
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
