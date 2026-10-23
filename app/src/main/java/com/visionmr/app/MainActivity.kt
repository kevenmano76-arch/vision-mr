package com.visionmr.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.google.cardboard.sdk.CardboardView
import com.visionmr.app.ui.Ui

/**
 * TESTE DE ISOLAMENTO 2: Cardboard + renderização, SEM câmera e SEM detecção de mãos.
 */
class MainActivity : ComponentActivity() {

    private lateinit var cardboardView: CardboardView
    private lateinit var renderer: VrRenderer
    private lateinit var ui: Ui
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            startApp()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro ao iniciar", t)
            showFatal(t)
        }
    }

    private fun showFatal(t: Throwable) {
        val trace = java.io.StringWriter().also { t.printStackTrace(java.io.PrintWriter(it)) }.toString()
        val textView = android.widget.TextView(this).apply {
            text = "ERRO AO INICIAR O APP\n\n$trace"
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(32, 32, 32, 32)
            setTextColor(android.graphics.Color.WHITE)
            setBackgroundColor(android.graphics.Color.rgb(20, 20, 30))
        }
        setContentView(android.widget.ScrollView(this).apply { addView(textView) })
    }

    private fun startApp() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        ui = Ui(launchUrl = { url ->
            mainHandler.post {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    Log.e(TAG, "Não foi possível abrir $url", e)
                    Toast.makeText(this, "Não foi possível abrir o site.", Toast.LENGTH_LONG).show()
                }
            }
        })
        renderer = VrRenderer(ui)

        cardboardView = CardboardView(this).apply {
            setRenderer(renderer)
            setStereoRenderMode(true)
            setOnTriggerEvent(Runnable { renderer.requestViewerClick() })
        }
        setContentView(cardboardView)
    }

    override fun onResume() {
        super.onResume()
        if (::cardboardView.isInitialized) cardboardView.onResume()
    }

    override fun onPause() {
        if (::cardboardView.isInitialized) cardboardView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::cardboardView.isInitialized) cardboardView.onDestroy()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
