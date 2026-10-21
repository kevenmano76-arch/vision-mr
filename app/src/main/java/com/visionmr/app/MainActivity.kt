package com.visionmr.app

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import com.google.cardboard.sdk.CardboardView

/**
 * Activity principal. Usa o Google Cardboard SDK (open source) para mostrar
 * a cena em estéreo e rastrear os movimentos da cabeça.
 */
class MainActivity : Activity() {

    private lateinit var cardboardView: CardboardView
    private lateinit var renderer: VrRenderer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        renderer = VrRenderer()
        cardboardView = CardboardView(this).apply {
            setRenderer(renderer)
            setStereoRenderMode(true)
            // O botão do viewer Cardboard envia um toque na tela: usamos como "clicar".
            setOnTriggerEvent(Runnable { renderer.onTrigger() })
        }
        setContentView(cardboardView)
    }

    override fun onResume() {
        super.onResume()
        cardboardView.onResume()
    }

    override fun onPause() {
        cardboardView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        cardboardView.onDestroy()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Modo imersivo: esconde barras de status e navegação.
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }
}
