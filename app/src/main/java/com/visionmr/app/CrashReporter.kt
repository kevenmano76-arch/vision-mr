package com.visionmr.app

import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.text.method.ScrollingMovementMethod
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Guarda o erro que fechou o app em um arquivo e mostra esse erro na próxima abertura,
 * para podermos ver a causa sem precisar de computador.
 */
object CrashReporter {

    private const val FILE_NAME = "crash.txt"

    private fun crashFile(context: Context): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, FILE_NAME)
    }

    /** Instala o gerenciador de erros. Chame logo no início de MainActivity.onCreate. */
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val trace = StringWriter()
                error.printStackTrace(PrintWriter(trace))
                val time = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
                val report = buildString {
                    append("Data: ").append(time).append('\n')
                    append("Aparelho: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                    append(" | Android ").append(Build.VERSION.RELEASE)
                    append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                    append("Thread: ").append(thread.name).append("\n\n")
                    append(trace.toString())
                }
                crashFile(appContext).writeText(report)
            } catch (ignored: Throwable) {
                // Se até o registro falhar, seguimos com o comportamento padrão.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Se houve um erro na execução anterior, mostra o relatório e apaga o arquivo ao fechar. */
    fun showPendingReport(activity: android.app.Activity) {
        val file = crashFile(activity)
        if (!file.exists()) return

        val text = try {
            file.readText()
        } catch (ignored: Throwable) {
            return
        }

        val view = TextView(activity).apply {
            this.text = text
            textSize = 11f
            setPadding(32, 32, 32, 32)
            setTextIsSelectable(true)
            movementMethod = ScrollingMovementMethod.getInstance()
        }
        val scroll = ScrollView(activity).apply { addView(view) }

        AlertDialog.Builder(activity)
            .setTitle("Erro na execução anterior")
            .setView(scroll)
            .setPositiveButton("Fechar") { dialog, _ ->
                file.delete()
                dialog.dismiss()
            }
            .setCancelable(false)
            .show()
    }
}
