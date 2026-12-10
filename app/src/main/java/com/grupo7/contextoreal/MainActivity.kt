package com.grupo7.contextoreal

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showSplashScreen()
    }

    private fun showSplashScreen() {
        val splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F2347"))
            setPadding(64, 64, 64, 64)
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(260, 260).apply {
                bottomMargin = 36
            }
        }

        val appName = TextView(this).apply {
            text = "Contexto Real"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val tagline = TextView(this).apply {
            text = "Verifica antes de creer"
            textSize = 15f
            setTextColor(Color.parseColor("#5EEAD4"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 0)
        }

        splash.addView(logo)
        splash.addView(appName)
        splash.addView(tagline)
        setContentView(splash)

        Handler(Looper.getMainLooper()).postDelayed({
            showHomeScreen()
        }, 1800)
    }

    private fun showHomeScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F0F6FF"))
            setPadding(64, 64, 64, 64)
        }

        val logoSmall = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(150, 150).apply {
                bottomMargin = 24
            }
        }

        val badge = TextView(this).apply {
            text = "✓ CONTEXTO REAL · GRUPO 7"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D9488"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val title = TextView(this).apply {
            text = "Verificación rápida\nsobre tus redes sociales"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }

        val subtitle = TextView(this).apply {
            text = "Activa la burbuja flotante para analizar traducción fiel, jerga local, autenticidad de voz y fuente primaria encima de TikTok o Reels."
            textSize = 15f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 48)
        }

        val btnStart = Button(this).apply {
            text = "ACTIVAR BURBUJA FLOTANTE"
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 15f
            setPadding(52, 36, 52, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F2347"))
                cornerRadius = 36f
            }
            setOnClickListener { checkOverlayAndStart() }
        }

        val btnStop = Button(this).apply {
            text = "Detener burbuja"
            setTextColor(Color.parseColor("#0F2347"))
            textSize = 14f
            setPadding(48, 24, 48, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DCEBFF"))
                cornerRadius = 36f
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 28 }
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingBubbleService::class.java))
                Toast.makeText(this@MainActivity, "Burbuja desactivada", Toast.LENGTH_SHORT).show()
            }
        }

        root.addView(logoSmall)
        root.addView(badge)
        root.addView(title)
        root.addView(subtitle)
        root.addView(btnStart)
        root.addView(btnStop)

        setContentView(root)
    }

    private fun checkOverlayAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Activa el permiso 'Mostrar sobre otras apps'", Toast.LENGTH_LONG).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } else {
            val serviceIntent = Intent(this, FloatingBubbleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            Toast.makeText(this, "¡Burbuja activa! Abre TikTok o Reels", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        }
    }
}
