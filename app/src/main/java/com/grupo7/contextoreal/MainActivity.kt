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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F2347"))
            setPadding(64, 64, 64, 64)
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(280, 280).apply {
                bottomMargin = 40
            }
        }

        val title = TextView(this).apply {
            text = "Contexto Real"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Verificación en tiempo real"
            textSize = 15f
            setTextColor(Color.parseColor("#5EEAD4"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 0)
        }

        root.addView(logo)
        root.addView(title)
        root.addView(subtitle)
        setContentView(root)

        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) {
                showMainScreen()
            }
        }, 1800)
    }

    private fun showMainScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(64, 64, 64, 64)
        }

        val badge = TextView(this).apply {
            text = "A文 ✓  CONTEXTO REAL"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F766E"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val heading = TextView(this).apply {
            text = "Verifica cualquier video o publicación al instante"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F2347"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }

        val description = TextView(this).apply {
            text = "Activa la burbuja flotante para analizar subtítulos, jerga local y señales de audio sintético sobre tus redes sociales."
            textSize = 15f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 56)
        }

        val btnActivate = Button(this).apply {
            text = "ACTIVAR BURBUJA FLOTANTE"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(48, 36, 48, 36)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F2347"))
                cornerRadius = 28f
            }
            setOnClickListener {
                checkOverlayAndStart()
            }
        }

        root.addView(badge)
        root.addView(heading)
        root.addView(description)
        root.addView(btnActivate)
        setContentView(root)
    }

    private fun checkOverlayAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Activa 'Mostrar sobre otras apps' para Contexto Real", Toast.LENGTH_LONG).show()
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
            Toast.makeText(this, "Burbuja Contexto Real activada", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        }
    }
}
