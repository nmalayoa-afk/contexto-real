package com.grupo7.contextoreal

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F0F6FF"))
            setPadding(64, 64, 64, 64)
        }

        val badge = TextView(this).apply {
            text = "✓ CONTEXTO REAL · GRUPO 7"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D9488"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val title = TextView(this).apply {
            text = "Verificación rápida\nsobre tus redes sociales"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val subtitle = TextView(this).apply {
            text = "Activa la burbuja flotante para analizar traducción fiel, jerga local, autenticidad de voz y fuente primaria encima de TikTok o Reels."
            textSize = 15f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 56)
        }

        val btnStart = Button(this).apply {
            text = "ACTIVAR BURBUJA FLOTANTE"
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            textSize = 15f
            setPadding(48, 36, 48, 36)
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
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 28 }
            layoutParams = params
            setOnClickListener {
                stopService(Intent(this@MainActivity, FloatingBubbleService::class.java))
                Toast.makeText(this@MainActivity, "Burbuja desactivada", Toast.LENGTH_SHORT).show()
            }
        }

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
