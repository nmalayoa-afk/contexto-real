package com.grupo7.contextoreal

import android.app.NotificationChannel
import android.app.NotificationManager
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
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var loadingView: View? = null
    private var cardView: View? = null
    private var scenarioIndex = 0

    data class Scenario(
        val badge: String,
        val fidelityTitle: String,
        val fidelityStatus: String,
        val slangTitle: String,
        val slangStatus: String,
        val voiceTitle: String,
        val voiceStatus: String,
        val sourceTitle: String,
        val sourceUrl: String
    )

    private val scenarios = listOf(
        Scenario(
            badge = "Caso 1 · Video viral con subtítulos alterados",
            fidelityTitle = "Los subtítulos omiten parte del discurso original.",
            fidelityStatus = "⚠ Omisiones detectadas",
            slangTitle = "Usa expresión coloquial local ('no manches').",
            slangStatus = "ℹ Matiz aclarado",
            voiceTitle = "Voz humana original (sin clonación IA).",
            voiceStatus = "✓ Coincide",
            sourceTitle = "Publicado: 24/11/2025 · Lugar: México",
            sourceUrl = "https://www.youtube.com"
        ),
        Scenario(
            badge = "Caso 2 · Resguardo ético en lengua originaria",
            fidelityTitle = "Audio en Quechua Chanka sobre cultivo comunitario.",
            fidelityStatus = "✓ Lengua originaria respetada",
            slangTitle = "Término cultural 'Ayni' (reciprocidad andina).",
            slangStatus = "ℹ Contexto cultural",
            voiceTitle = "Voz natural sin alteración sintética.",
            voiceStatus = "✓ Coincide",
            sourceTitle = "Publicado: 18/10/2025 · Cusco, Perú",
            sourceUrl = "https://www.youtube.com"
        )
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        showFloatingBubble()
    }

    private fun startForegroundNotification() {
        val channelId = "contexto_real_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Contexto Real Activo",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Contexto Real activo")
            .setContentText("Toca la burbuja flotante sobre cualquier video")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        startForeground(101, notification)
    }

    private fun overlayType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun showFloatingBubble() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F2347"))
                setStroke(6, Color.parseColor("#14B8A6"))
            }
            elevation = 16f
        }

        val iconText = TextView(this).apply {
            text = "A文\n✓"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        container.addView(iconText)

        val params = WindowManager.LayoutParams(
            150,
            150,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 32
            y = 320
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (initialTouchX - event.rawX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (Math.abs(dx) > 10 || Math.abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) startMultimodalAnalysis()
                    true
                }
                else -> false
            }
        }

        bubbleView = container
        windowManager.addView(container, params)
    }

    private fun startMultimodalAnalysis() {
        removeAuxViews()

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(40, 28, 40, 28)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60F2347"))
                cornerRadius = 48f
                setStroke(3, Color.parseColor("#14B8A6"))
            }
        }

        val txt = TextView(this).apply {
            text = "◉ Analizando audio original, subtítulos y fuente..."
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
        }
        bar.addView(txt)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 180
        }

        loadingView = bar
        windowManager.addView(bar, params)

        Handler(Looper.getMainLooper()).postDelayed({
            removeAuxViews()
            showContextCard()
        }, 1600)
    }

    private fun showContextCard() {
        val data = scenarios[scenarioIndex]

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 36, 40, 40)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F4F8FF"))
                cornerRadii = floatArrayOf(48f, 48f, 48f, 48f, 0f, 0f, 0f, 0f)
                setStroke(4, Color.parseColor("#BAE6FD"))
            }
            elevation = 24f
        }

        // Cabecera
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }

        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        titleBox.addView(TextView(this).apply {
            text = "✓ Contexto Real"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
        })

        titleBox.addView(TextView(this).apply {
            text = "Información verificada en segundos · ${data.badge}"
            textSize = 12f
            setTextColor(Color.parseColor("#0D9488"))
        })

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.parseColor("#0F2347"))
            setPadding(24, 8, 24, 8)
            setOnClickListener { removeAuxViews() }
        }

        header.addView(titleBox)
        header.addView(closeBtn)
        card.addView(header)

        // Grilla 2x2 de los 4 bloques del boceto
        val grid = GridLayout(this).apply {
            columnCount = 2
            rowCount = 2
        }

        grid.addView(createBlock("⚖ Fidelidad de traducción", data.fidelityTitle, data.fidelityStatus, "#FEF3C7", "#B45309"))
        grid.addView(createBlock("🌐 Matices y jerga", data.slangTitle, data.slangStatus, "#E0F2FE", "#0369A1"))
        grid.addView(createBlock("🎙 Autenticidad de voz", data.voiceTitle, data.voiceStatus, "#CCFBF1", "#0F766E"))
        grid.addView(createBlock("🔗 Fuente primaria", data.sourceTitle, "Ver enlace ↗", "#E0E7FF", "#1E3A8A"))

        card.addView(grid)

        // Botones inferiores
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 24, 0, 0)
        }

        val btnSource = Button(this).apply {
            text = "Ver fuente original"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F2347"))
                cornerRadius = 24f
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnClickListener {
                val browser = Intent(Intent.ACTION_VIEW, Uri.parse(data.sourceUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(browser)
            }
        }

        val btnClose = Button(this).apply {
            text = "Entendido / Cerrar"
            setTextColor(Color.parseColor("#0F2347"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DBEAFE"))
                cornerRadius = 24f
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12
            }
            setOnClickListener {
                scenarioIndex = (scenarioIndex + 1) % scenarios.size
                removeAuxViews()
            }
        }

        btnRow.addView(btnSource)
        btnRow.addView(btnClose)
        card.addView(btnRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
        }

        cardView = card
        windowManager.addView(card, params)
    }

    private fun createBlock(title: String, desc: String, pill: String, pillBg: String, pillColor: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 28f
                setStroke(2, Color.parseColor("#E2E8F0"))
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(10, 10, 10, 10)
            }
            layoutParams = lp
        }

        box.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
        })

        box.addView(TextView(this).apply {
            text = desc
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, 8, 0, 12)
        })

        box.addView(TextView(this).apply {
            text = pill
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(pillColor))
            setPadding(16, 6, 16, 6)
            background = GradientDrawable().apply {
                setColor(Color.parseColor(pillBg))
                cornerRadius = 16f
            }
        })

        return box
    }

    private fun removeAuxViews() {
        loadingView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            loadingView = null
        }
        cardView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            cardView = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        removeAuxViews()
        bubbleView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            bubbleView = null
        }
    }
}
