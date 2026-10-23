package com.visionmr.app

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity

/**
 * TESTE DE ISOLAMENTO: tela mínima, sem Cardboard, câmera ou detecção de mãos.
 * A versão completa está guardada em MainActivity.full.kt.txt (no histórico do Git).
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply {
            text = "Vision MR - teste de inicialização OK"
            textSize = 22f
            setPadding(48, 48, 48, 48)
        }
        setContentView(view)
    }
}
