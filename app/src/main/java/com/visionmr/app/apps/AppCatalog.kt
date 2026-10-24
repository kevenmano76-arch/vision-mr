package com.visionmr.app.apps

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.Log

/** Um aplicativo instalado no celular (Android), com o ícone já pronto para desenhar. */
data class PhoneApp(val label: String, val packageName: String, val icon: Bitmap)

/**
 * Lista os aplicativos do celular que aparecem no launcher.
 * Carregado em uma thread separada, para não travar a tela.
 */
object AppCatalog {

    @Volatile
    var apps: List<PhoneApp> = emptyList()
        private set

    /** Carrega a lista e chama onReady (em outra thread) quando terminar. */
    fun load(context: Context, onReady: () -> Unit) {
        val appContext = context.applicationContext
        Thread {
            try {
                val pm = appContext.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val list = pm.queryIntentActivities(intent, 0)
                    .filter { it.activityInfo.packageName != appContext.packageName }
                    .distinctBy { it.activityInfo.packageName }
                    .map { info ->
                        PhoneApp(
                            label = info.loadLabel(pm).toString(),
                            packageName = info.activityInfo.packageName,
                            icon = info.loadIcon(pm).toBitmap(ICON_PX),
                        )
                    }
                    .sortedBy { it.label.lowercase() }
                apps = list
            } catch (e: Throwable) {
                Log.e(TAG, "Falha ao listar os aplicativos", e)
            }
            onReady()
        }.start()
    }

    private fun Drawable.toBitmap(size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bitmap
    }

    private const val ICON_PX = 128
    private const val TAG = "AppCatalog"
}
