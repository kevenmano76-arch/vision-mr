package com.visionmr.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.cardboard.sdk.CardboardView
import com.visionmr.app.apps.AppCatalog
import com.visionmr.app.hand.HandTracker
import com.visionmr.app.ui.Ui
import java.util.concurrent.Executors

/**
 * Activity principal: mostra a cena estéreo no Cardboard e usa a câmera traseira
 * para detectar as mãos (esqueleto + linha branca + pinça para clicar).
 */
class MainActivity : ComponentActivity() {

    private lateinit var cardboardView: CardboardView
    private lateinit var renderer: VrRenderer
    private lateinit var ui: Ui

    private var tracker: HandTracker? = null

    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startCamera()
        } else {
            toast("Sem permissão de câmera, as mãos não serão detectadas.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            startApp()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro ao iniciar", t)
            showFatal(t)
        }
    }

    /** Mostra o erro completo na tela, em vez de fechar o app. */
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
        CrashReporter.showPendingReport(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        ui = Ui(launchPackage = { pkg -> openPhoneApp(pkg) }, launchUrl = { url ->
            // Abre o navegador do sistema (sempre na thread principal)
            mainHandler.post {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: Exception) {
                    Log.e(TAG, "Não foi possível abrir $url", e)
                    toast("Não foi possível abrir o site.")
                }
            }
        })
        renderer = VrRenderer(ui)
        AppCatalog.load(this) { ui.phoneApps.dirty = true }

        cardboardView = CardboardView(this).apply {
            setRenderer(renderer)
            setStereoRenderMode(true)
            // Botão do viewer Cardboard = clique no que está no centro do olhar
            setOnTriggerEvent(Runnable { renderer.requestViewerClick() })
        }
        setContentView(cardboardView)

        try {
            tracker = HandTracker(this) { hands -> renderer.latestHands = hands }
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao carregar o modelo de mãos", e)
            toast("Modelo de mãos ausente. Rode scripts/setup-cardboard-sdk.sh.")
        }

        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    /** Abre um app instalado no celular, em outra tela. */
    private fun openPhoneApp(packageName: String) {
        mainHandler.post {
            try {
                val intent = packageManager.getLaunchIntentForPackage(packageName)
                if (intent != null) {
                    startActivity(intent)
                } else {
                    toast("Não foi possível abrir este app.")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Não foi possível abrir $packageName", e)
                toast("Não foi possível abrir este app.")
            }
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetResolution(Size(640, 480))
                    .build()
                analysis.setAnalyzer(analysisExecutor) { proxy -> processFrame(proxy) }

                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, analysis)
            } catch (e: Exception) {
                Log.e(TAG, "Falha ao iniciar a câmera", e)
                toast("Não foi possível iniciar a câmera.")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Roda na thread de análise. O frame é girado para ficar em pé, igual ao que o usuário vê. */
    private fun processFrame(proxy: ImageProxy) {
        try {
            val raw = proxy.toBitmap()
            val rotation = proxy.imageInfo.rotationDegrees
            val frame: Bitmap = if (rotation == 0) {
                raw
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            }
            renderer.frameAspect = frame.width.toFloat() / frame.height
            renderer.latestFrame = frame
            tracker?.detectAsync(frame, SystemClock.uptimeMillis())
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao processar frame", e)
        } finally {
            proxy.close()
        }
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
        tracker?.close()
        analysisExecutor.shutdown()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // Modo imersivo: esconde barras de status e navegação
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        }
    }

    private fun toast(message: String) {
        mainHandler.post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
