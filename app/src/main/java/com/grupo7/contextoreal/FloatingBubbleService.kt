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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var bubbleView: TextView
    private lateinit var panelView: LinearLayout
    private lateinit var bubbleParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams
    private var isPanelVisible = false
    private var scanIndex = 0
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val ACTION_STOP = "com.grupo7.contextoreal.ACTION_STOP"
    }

    private data class VerificationResult(
        val badgeText: String,
        val badgeColor: String,
        val scoreText: String,
        val bullets: List<String>
    )

    private val demoScenarios = listOf(
        VerificationResult(
            badgeText = "✓ CONTEXTO REAL · VERIFICADO (96%)",
            badgeColor = "#5EEAD4",
            scoreText = "Nivel de confianza: Alto · Sin manipulación detectada",
            bullets = listOf(
                "• Traducción y subtítulos: Coincidencia fiel con el audio original.",
                "• Jerga y modismos: Contexto cultural local preservado.",
                "• Autenticidad de voz: Espectro vocal humano natural (sin síntesis IA).",
                "• Trazabilidad: Clip coincide con fuente primaria publicada."
            )
        ),
        VerificationResult(
            badgeText = "⚠ ALERTA CONTEXTUAL · DOBLAJE IA DETECTADO",
            badgeColor = "#FBBF24",
            scoreText = "Nivel de confianza: Medio · Alteración en pista de audio",
            bullets = listOf(
                "• Voz sintética: Patrones de clonación vocal detectados en pista español.",
                "• Subtítulos alterados: Se omitieron 2 frases clave del discurso original.",
                "• Jerga local: Traducción literal pierde el sentido irónico original.",
                "• Recomendación: Contrastar con el video en idioma original."
            )
        ),
        VerificationResult(
            badgeText = "✕ FUERA DE CONTEXTO · CLIP RECORTADO",
            badgeColor = "#F87171",
            scoreText = "Nivel de confianza: Bajo · Contenido descontextualizado",
            bullets = listOf(
                "• Fecha real: Metraje original grabado en 2022, resubido como actual.",
                "• Subtítulos superpuestos: Texto en pantalla no corresponde al audio.",
                "• Modismos regionales: Expresión sacada de contexto fuera de su país.",
                "• Fuente primaria: Video original pertenece a otro evento público."
            )
        )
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
            .setContentText("Toca aquí para cerrar la burbuja flotante")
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
                        togglePanelWithScan()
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
            setPadding(48, 44, 48, 52)
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F20F2347"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
                setStroke(3, Color.parseColor("#14B8A6"))
            }
        }

        windowManager.addView(panelView, panelParams)
    }

    private fun togglePanelWithScan() {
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
            text = "Analizando audio, subtítulos y contexto en vivo..."
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#5EEAD4"))
        }

        scanningRow.addView(spinner)
        scanningRow.addView(scanningText)
        panelView.addView(scanningRow)
        panelView.visibility = View.VISIBLE

        val currentScenario = demoScenarios[scanIndex % demoScenarios.size]
        scanIndex++

        handler.postDelayed({
            if (isPanelVisible) {
                renderResult(currentScenario)
            }
        }, 1400)
    }

    private fun renderResult(result: VerificationResult) {
        panelView.removeAllViews()

        val titleView = TextView(this).apply {
            text = result.badgeText
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(result.badgeColor))
            setPadding(0, 0, 0, 8)
        }

        val scoreView = TextView(this).apply {
            text = result.scoreText
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, 20)
        }

        panelView.addView(titleView)
        panelView.addView(scoreView)

        for (bullet in result.bullets) {
            val itemView = TextView(this).apply {
                text = bullet
                textSize = 14f
                setTextColor(Color.WHITE)
                setPadding(0, 6, 0, 6)
            }
            panelView.addView(itemView)
        }

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }

        val reanalyzeBtn = Button(this).apply {
            text = "Re-analizar"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 12
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E3A8A"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#5EEAD4"))
            }
            setOnClickListener {
                isPanelVisible = false
                togglePanelWithScan()
            }
        }

        val hidePanelBtn = Button(this).apply {
            text = "Ocultar"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 12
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
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius = 24f
            }
            setOnClickListener {
                stopSelf()
            }
        }

        actionsRow.addView(reanalyzeBtn)
        actionsRow.addView(hidePanelBtn)
        actionsRow.addView(stopBubbleBtn)
        panelView.addView(actionsRow)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (::bubbleView.isInitialized && bubbleView.isAttachedToWindow) {
            windowManager.removeView(bubbleView)
        }
        if (::panelView.isInitialized && panelView.isAttachedToWindow) {
            windowManager.removeView(panelView)
        }
    }
}
