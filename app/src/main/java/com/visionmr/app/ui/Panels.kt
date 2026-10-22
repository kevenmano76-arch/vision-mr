package com.visionmr.app.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import java.net.URLEncoder

private const val YOUTUBE_URL = "https://www.youtube.com"

/** Barra principal (Universal Menu): hora, navegador, cenário, loja, biblioteca e YouTube. */
class MenuPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Menu",
    cx = 0f,
    cy = -0.62f,
    z = -1.7f,
    width = 2.2f,
    height = 0.22f,
) {
    override fun layout(c: Canvas) {
        text(c, ui.clockText(), 40f, 100f, 80f, Color.WHITE, bold = true)
        text(c, "${ui.dateText()}  ·  ${ui.sceneName}", 40f, 160f, 30f, Color.LTGRAY)

        val y = 0.16f
        val h = 0.6f
        val w = 0.14f
        val gap = 0.01f
        var x = 0.25f

        button(c, x, y, w, h, "Navegador", textSize = 26f) { ui.open(ui.browser) }
        x += w + gap
        button(c, x, y, w, h, "", onClick = { ui.cycleScene() })
        drawCameraIcon(c, x, y, w, h)
        x += w + gap
        button(c, x, y, w, h, "Loja", textSize = 28f) { ui.open(ui.store) }
        x += w + gap
        button(c, x, y, w, h, "Biblioteca", textSize = 26f) { ui.open(ui.library) }
        x += w + gap
        button(c, x, y, w, h, "YouTube", color = Color.rgb(160, 20, 20), textSize = 26f) {
            ui.openUrl(YOUTUBE_URL)
        }
    }

    private fun drawCameraIcon(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        val cx = (x + w / 2f) * pxW
        val cy = (y + h / 2f) * pxH
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(cx - 60f, cy - 40f, cx + 60f, cy + 40f), 14f, 14f, paint)
        paint.color = 0xFF2C3444.toInt()
        c.drawCircle(cx, cy, 26f, paint)
        paint.color = Color.WHITE
        c.drawCircle(cx, cy, 14f, paint)
    }
}

/** Navegador: abre o DuckDuckGo (privado) com a pesquisa digitada num teclado virtual. */
class BrowserPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Navegador",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.7f,
    height = 1.15f,
) {
    private var query = ""

    override fun layout(c: Canvas) {
        text(c, "Navegador privado · DuckDuckGo", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        // Campo de pesquisa (somente exibição)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(28, 34, 46)
        c.drawRoundRect(RectF(0.03f * pxW, 0.12f * pxH, 0.97f * pxW, 0.22f * pxH), 24f, 24f, paint)
        if (query.isEmpty()) {
            text(c, "Digite sua pesquisa", 50f, 0.12f * pxH + 60f, 38f, Color.GRAY)
        } else {
            text(c, query, 50f, 0.12f * pxH + 60f, 38f, Color.WHITE)
        }

        val unit = 0.094f
        val keyH = 0.085f
        val rows = listOf(
            "1234567890",
            "qwertyuiop",
            "asdfghjklç",
            "zxcvbnm",
        )
        var y = 0.27f
        for (row in rows) {
            val start = (10 - row.length) / 2f
            var x = 0.03f + start * unit
            for (ch in row) {
                val key = ch.toString()
                button(c, x, y, unit - 0.008f, keyH, key, textSize = 34f) {
                    query += key
                    dirty = true
                }
                x += unit
            }
            y += 0.1f
        }

        // Linha de controles: apagar, espaço e pesquisar
        var x = 0.03f
        button(c, x, y, unit * 2 - 0.008f, keyH, "Apagar", color = Color.rgb(90, 50, 50), textSize = 26f) {
            if (query.isNotEmpty()) query = query.dropLast(1)
            dirty = true
        }
        x += unit * 2
        button(c, x, y, unit * 5 - 0.008f, keyH, "espaço", textSize = 30f) {
            query += " "
            dirty = true
        }
        x += unit * 5
        button(c, x, y, unit * 3 - 0.008f, keyH, "Pesquisar", color = Color.rgb(30, 110, 160), textSize = 30f) {
            val q = query.trim()
            if (q.isNotEmpty()) {
                ui.openUrl("https://duckduckgo.com/?q=" + URLEncoder.encode(q, "UTF-8"))
            }
        }
    }
}

/** Biblioteca: apps como cartões grandes. Apps que não são nativos abrem o site no navegador. */
class LibraryPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Biblioteca",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.9f,
    height = 1.05f,
) {
    private data class App(val name: String, val url: String, val color: Int)

    private val apps = listOf(
        App("WhatsApp", "https://web.whatsapp.com", Color.rgb(37, 211, 102)),
        App("YouTube", YOUTUBE_URL, Color.rgb(200, 20, 20)),
        App("Discord", "https://discord.com/app", Color.rgb(88, 101, 242)),
        App("Instagram", "https://www.instagram.com", Color.rgb(193, 53, 132)),
        App("TikTok", "https://www.tiktok.com", Color.rgb(17, 17, 17)),
    )

    override fun layout(c: Canvas) {
        text(c, "Biblioteca de aplicativos", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        val cardW = 0.30f
        val cardH = 0.36f
        apps.forEachIndexed { i, app ->
            val col = i % 3
            val row = i / 3
            val x = 0.04f + col * 0.32f
            val y = 0.16f + row * 0.4f
            button(c, x, y, cardW, cardH, "", color = app.color) { ui.openUrl(app.url) }
            val px = (x + cardW / 2f) * pxW
            val top = y * pxH
            text(c, app.name.first().toString(), px, top + 0.2f * pxH, 110f, Color.WHITE, Paint.Align.CENTER, bold = true)
            text(c, app.name, px, top + 0.33f * pxH, 40f, Color.WHITE, Paint.Align.CENTER)
        }

        // Card da loja
        val x = 0.04f + 2 * 0.32f
        val y = 0.16f + 0.4f
        button(c, x, y, cardW, cardH, "", color = Color.rgb(60, 70, 90)) { ui.open(ui.store) }
        val px = (x + cardW / 2f) * pxW
        text(c, "+", px, y * pxH + 0.22f * pxH, 110f, Color.WHITE, Paint.Align.CENTER, bold = true)
        text(c, "Loja", px, y * pxH + 0.33f * pxH, 40f, Color.WHITE, Paint.Align.CENTER)
    }
}

/** Loja de aplicativos: por enquanto sem apps. Atualizações aparecem aqui no futuro. */
class StorePanel(ui: Ui) : Panel(
    ui = ui,
    title = "Loja",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.7f,
    height = 1.0f,
) {
    override fun layout(c: Canvas) {
        text(c, "Loja de aplicativos", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }
        text(c, "Nenhum aplicativo disponível por enquanto", 0.5f * pxW, 0.36f * pxH, 36f, Color.WHITE, Paint.Align.CENTER)
        text(c, "Atualizações", 60f, 0.6f * pxH, 40f, Color.WHITE, bold = true)
        text(c, "Em breve", 60f, 0.68f * pxH, 32f, Color.LTGRAY)
    }
}
