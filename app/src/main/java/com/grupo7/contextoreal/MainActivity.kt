package com.grupo7.contextoreal

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val languageOptions = listOf(
        "🇪🇸 Español (Latinoamérica)",
        "🇧🇷 Português (Brasil)",
        "🇺🇸 English (US)",
        "🇫🇷 Français (France)",
        "🇮🇹 Italiano (Italia)",
        "🇩🇪 Deutsch (Deutschland)"
    )

    private val languageCodes = listOf("ES", "PT", "EN", "FR", "IT", "DE")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("contexto_real_prefs", Context.MODE_PRIVATE)
        val savedCode = prefs.getString("target_lang_code", "ES") ?: "ES"
        val initialIndex = languageCodes.indexOf(savedCode).coerceAtLeast(0)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(56, 96, 56, 64)
        }

        val badge = TextView(this).apply {
            text = "A文\n✓"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(170, 170).apply {
                bottomMargin = 28
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D4ED8"))
            }
        }

        val title = TextView(this).apply {
            text = "Contexto Real"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Verificación de noticias y traducciones en tiempo real sobre cualquier red social."
            textSize = 14f
            setTextColor(Color.parseColor("#475569"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 44)
        }

        val langCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 32, 36, 32)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 36
            }
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 32f
                setStroke(2, Color.parseColor("#E2E8F0"))
            }
        }

        val langTitle = TextView(this).apply {
            text = "🌐 Idioma de contraste y noticias"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, 0, 0, 8)
        }

        val langDesc = TextView(this).apply {
            text = "Elige tu idioma nativo para mostrar el análisis y buscar fuentes periodísticas:"
            textSize = 12.5f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 0, 0, 20)
        }

        val spinnerWrapper = LinearLayout(this).apply {
            setPadding(20, 8, 20, 8)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadius = 20f
                setStroke(2, Color.parseColor("#CBD5E1"))
            }
        }

        val langSpinner = Spinner(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                languageOptions
            )
            setSelection(initialIndex)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    prefs.edit().putString("target_lang_code", languageCodes[position]).apply()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        spinnerWrapper.addView(langSpinner)
        langCard.addView(langTitle)
        langCard.addView(langDesc)
        langCard.addView(spinnerWrapper)

        val startBtn = Button(this).apply {
            text = "Activar burbuja flotante"
            textSize = 15f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(32, 32, 32, 32)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 20
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D4ED8"))
                cornerRadius = 28f
            }
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this@MainActivity)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } else {
                    val serviceIntent = Intent(this@MainActivity, FloatingBubbleService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(serviceIntent)
                    } else {
                        startService(serviceIntent)
                    }
                    moveTaskToBack(true)
                }
            }
        }

        val accBtn = Button(this).apply {
            text = "Configurar lectura en pantalla (Accesibilidad)"
            textSize = 13.5f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(24, 28, 24, 28)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 28f
                setStroke(2, Color.parseColor("#CBD5E1"))
            }
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        root.addView(badge)
        root.addView(title)
        root.addView(subtitle)
        root.addView(langCard)
        root.addView(startBtn)
        root.addView(accBtn)

        setContentView(root)
    }
}
