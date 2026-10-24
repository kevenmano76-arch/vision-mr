package com.visionmr.app.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.visionmr.app.apps.AppCatalog
import java.net.URLEncoder

private const val YOUTUBE_URL = "https://www.youtube.com"

/**
 * Barra principal, no formato da referência: hora e dia, depois Câmera (cenários),
 * Loja, Navegador, Biblioteca e YouTube. Sem avatar.
 */
class MenuPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Menu",
    cx = 0f,
    cy = -0.62f,
    z = -1.7f,
    width = 1.8f,
    height = 0.2f,
    pxW = 1200,
) {
    override fun layout(c: Canvas) {
        text(c, ui.clockText(), 40f, 82f, 72f, Color.WHITE, bold = true)
        text(c, ui.dateText(), 42f, 124f, 34f, Color.LTGRAY)

        val size = 118f
        val step = 146f
        val top = (pxH - size) / 2f
        var x = 430f

        iconButton(c, x, top, size, COLOR_CAMERA, { ui.open(ui.scenePanel) }) { gx, gy, gs ->
            drawCameraGlyph(c, gx, gy, gs)
        }
        x += step
        iconButton(c, x, top, size, COLOR_STORE, { ui.open(ui.store) }) { gx, gy, gs ->
            drawStoreGlyph(c, gx, gy, gs)
        }
        x += step
        iconButton(c, x, top, size, COLOR_BROWSER, { ui.open(ui.browser) }) { gx, gy, gs ->
            drawGlobeGlyph(c, gx, gy, gs)
        }
        x += step
        iconButton(c, x, top, size, COLOR_LIBRARY, { ui.open(ui.library) }) { gx, gy, gs ->
            drawGridGlyph(c, gx, gy, gs)
        }
        x += step
        iconButton(c, x, top, size, COLOR_YOUTUBE, { ui.openUrl(YOUTUBE_URL) }) { gx, gy, gs ->
            drawPlayGlyph(c, gx, gy, gs, COLOR_YOUTUBE)
        }
    }

    /** Botão quadrado com ícone desenhado (sem texto). */
    private fun iconButton(
        c: Canvas,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        onClick: () -> Unit,
        glyph: (Float, Float, Float) -> Unit,
    ) {
        val index = buttons.size
        val rect = RectF(x / pxW, y / pxH, (x + size) / pxW, (y + size) / pxH)
        paint.style = Paint.Style.FILL
        paint.color = if (index == hoverIndex) lighten(color) else color
        c.drawRoundRect(RectF(x, y, x + size, y + size), size * 0.24f, size * 0.24f, paint)
        glyph(x + size / 2f, y + size / 2f, size)
        buttons.add(Button(rect, onClick))
    }

    private fun drawCameraGlyph(c: Canvas, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(cx - s * 0.32f, cy - s * 0.2f, cx + s * 0.32f, cy + s * 0.2f), s * 0.06f, s * 0.06f, paint)
        c.drawRect(RectF(cx - s * 0.12f, cy - s * 0.27f, cx + s * 0.06f, cy - s * 0.19f), paint)
        paint.color = Color.rgb(40, 50, 90)
        c.drawCircle(cx, cy, s * 0.13f, paint)
        paint.color = Color.WHITE
        c.drawCircle(cx, cy, s * 0.05f, paint)
    }

    private fun drawStoreGlyph(c: Canvas, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(cx - s * 0.25f, cy - s * 0.12f, cx + s * 0.25f, cy + s * 0.27f), s * 0.05f, s * 0.05f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.05f
        c.drawArc(RectF(cx - s * 0.13f, cy - s * 0.3f, cx + s * 0.13f, cy - s * 0.04f), 180f, 180f, false, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawGlobeGlyph(c: Canvas, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.05f
        paint.color = Color.WHITE
        c.drawCircle(cx, cy, s * 0.28f, paint)
        c.drawOval(RectF(cx - s * 0.13f, cy - s * 0.28f, cx + s * 0.13f, cy + s * 0.28f), paint)
        c.drawLine(cx - s * 0.28f, cy, cx + s * 0.28f, cy, paint)
        paint.style = Paint.Style.FILL
    }

    private fun drawGridGlyph(c: Canvas, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        val q = s * 0.2f
        val g = s * 0.04f
        for (row in 0..1) for (col in 0..1) {
            val x = cx - q - g / 2f + col * (q + g)
            val y = cy - q - g / 2f + row * (q + g)
            c.drawRoundRect(RectF(x, y, x + q, y + q), s * 0.03f, s * 0.03f, paint)
        }
    }

    private fun drawPlayGlyph(c: Canvas, cx: Float, cy: Float, s: Float, playColor: Int) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(cx - s * 0.3f, cy - s * 0.2f, cx + s * 0.3f, cy + s * 0.2f), s * 0.07f, s * 0.07f, paint)
        val path = Path().apply {
            moveTo(cx - s * 0.1f, cy - s * 0.11f)
            lineTo(cx - s * 0.1f, cy + s * 0.11f)
            lineTo(cx + s * 0.12f, cy)
            close()
        }
        paint.color = playColor
        c.drawPath(path, paint)
    }

    companion object {
        private val COLOR_CAMERA = Color.rgb(92, 110, 240)
        private val COLOR_STORE = Color.rgb(240, 140, 40)
        private val COLOR_BROWSER = Color.rgb(150, 90, 230)
        private val COLOR_LIBRARY = Color.rgb(230, 90, 150)
        private val COLOR_YOUTUBE = Color.rgb(220, 40, 40)
    }
}

/** Janela de cenários: Espaço, Floresta ou a câmera normal do celular. */
class ScenePanel(ui: Ui) : Panel(
    ui = ui,
    title = "Cenário",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.9f,
    height = 1.0f,
) {
    override fun layout(c: Canvas) {
        text(c, "Cenário", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        val colors = listOf(Color.rgb(25, 30, 70), Color.rgb(30, 90, 50), Color.rgb(60, 70, 85))
        ui.scenes.forEachIndexed { i, name ->
            val x = 0.04f + i * 0.32f
            val label = if (i == ui.sceneIndex) "✓ $name" else name
            button(c, x, 0.25f, 0.29f, 0.45f, label, color = colors[i], textSize = 30f) {
                ui.selectScene(i)
            }
        }
        text(
            c,
            "Câmera normal mostra o que está na frente do celular.",
            40f, 0.86f * pxH, 28f, Color.LTGRAY,
        )
    }
}

/** Calculadora simples: operações em sequência (da esquerda para a direita). */
class CalculatorPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Calculadora",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.2f,
    height = 1.6f,
) {
    private var display = "0"
    private var acc: Double? = null
    private var op: Char? = null
    private var fresh = true

    override fun layout(c: Canvas) {
        text(c, "Calculadora", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(28, 34, 46)
        c.drawRoundRect(RectF(0.04f * pxW, 0.12f * pxH, 0.96f * pxW, 0.28f * pxH), 24f, 24f, paint)
        text(c, display, 0.93f * pxW, 0.25f * pxH, 96f, Color.WHITE, Paint.Align.RIGHT)

        val opColor = Color.rgb(230, 140, 40)
        val clearColor = Color.rgb(120, 40, 40)
        val numColor = Color.rgb(44, 52, 68)

        key(c, 0, 0, "C", clearColor) { clear() }
        key(c, 1, 0, "÷", opColor) { setOperator('÷') }
        key(c, 2, 0, "×", opColor) { setOperator('×') }
        key(c, 3, 0, "⌫", clearColor) { backspace() }

        key(c, 0, 1, "7", numColor) { digit("7") }
        key(c, 1, 1, "8", numColor) { digit("8") }
        key(c, 2, 1, "9", numColor) { digit("9") }
        key(c, 3, 1, "−", opColor) { setOperator('−') }

        key(c, 0, 2, "4", numColor) { digit("4") }
        key(c, 1, 2, "5", numColor) { digit("5") }
        key(c, 2, 2, "6", numColor) { digit("6") }
        key(c, 3, 2, "+", opColor) { setOperator('+') }

        key(c, 0, 3, "1", numColor) { digit("1") }
        key(c, 1, 3, "2", numColor) { digit("2") }
        key(c, 2, 3, "3", numColor) { digit("3") }
        key(c, 3, 3, "=", Color.rgb(30, 110, 160)) { equals() }

        key(c, 0, 4, "0", numColor, span = 2) { digit("0") }
        key(c, 2, 4, ",", numColor) { dot() }
    }

    /** Desenha uma tecla numa grade 4 colunas x 5 linhas. */
    private fun key(
        c: Canvas,
        col: Int,
        row: Int,
        label: String,
        color: Int,
        span: Int = 1,
        action: () -> Unit,
    ) {
        val x = 0.04f + col * 0.235f
        val y = 0.34f + row * 0.12f
        val w = 0.22f + (span - 1) * 0.235f
        button(c, x, y, w, 0.10f, label, color = color, textSize = 44f) {
            action()
            dirty = true
        }
    }

    private fun digit(d: String) {
        if (fresh || display == "0") {
            display = d
            fresh = false
        } else if (display.length < 14) {
            display += d
        }
    }

    private fun dot() {
        if (fresh) {
            display = "0."
            fresh = false
        } else if (!display.contains('.')) {
            display += "."
        }
    }

    private fun setOperator(o: Char) {
        val current = display.toDoubleOrNull() ?: 0.0
        val a = acc
        val pending = op
        if (a != null && pending != null && !fresh) {
            val r = calc(a, current, pending)
            acc = r
            display = format(r)
        } else {
            acc = current
        }
        op = o
        fresh = true
    }

    private fun equals() {
        val a = acc
        val pending = op ?: return
        if (a == null) return
        val r = calc(a, display.toDoubleOrNull() ?: 0.0, pending)
        display = format(r)
        acc = null
        op = null
        fresh = true
    }

    private fun clear() {
        display = "0"
        acc = null
        op = null
        fresh = true
    }

    private fun backspace() {
        display = if (fresh) "0" else display.dropLast(1).ifEmpty { "0" }
        if (display.isEmpty()) display = "0"
    }

    private fun calc(a: Double, b: Double, o: Char): Double = when (o) {
        '+' -> a + b
        '−' -> a - b
        '×' -> a * b
        '÷' -> if (b == 0.0) Double.NaN else a / b
        else -> b
    }

    private fun format(r: Double): String {
        if (r.isNaN() || r.isInfinite()) return "Erro"
        if (r == Math.floor(r) && Math.abs(r) < 1e15) return r.toLong().toString()
        return String.format(java.util.Locale.US, "%.8f", r).trimEnd('0').trimEnd('.')
    }
}

/** Lista de todos os aplicativos do celular. Tocar em um abre o app Android em outra tela. */
class PhoneAppsPanel(ui: Ui) : Panel(
    ui = ui,
    title = "Apps do celular",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 2.6f,
    height = 1.7f,
    pxW = 1600,
) {
    private var page = 0
    private val cols = 6
    private val rows = 4

    override fun layout(c: Canvas) {
        val apps = AppCatalog.apps
        val perPage = cols * rows
        val pages = maxOf(1, (apps.size + perPage - 1) / perPage)
        if (page >= pages) page = pages - 1

        text(c, "Aplicativos do celular", 40f, 70f, 42f, Color.WHITE, bold = true)
        button(c, 0.92f, 0.02f, 0.06f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        if (apps.isEmpty()) {
            text(c, "Carregando aplicativos...", pxW / 2f, pxH * 0.5f, 42f, Color.LTGRAY, Paint.Align.CENTER)
        }

        val marginX = 40f
        val top = 110f
        val cellW = (pxW - 2 * marginX) / cols
        val cellH = 185f
        val start = page * perPage
        for (i in 0 until perPage) {
            val index = start + i
            if (index >= apps.size) break
            val app = apps[index]
            val col = i % cols
            val row = i / cols
            val x = marginX + col * cellW
            val y = top + row * cellH
            drawAppCell(c, x, y, cellW, cellH, app)
        }

        // Navegação entre páginas
        val navY = 0.86f
        button(c, 0.04f, navY, 0.12f, 0.085f, "◀", textSize = 36f) {
            if (page > 0) page--
            dirty = true
        }
        text(
            c,
            "Página ${page + 1} de $pages",
            0.5f * pxW, navY * pxH + 0.055f * pxH, 32f, Color.LTGRAY, Paint.Align.CENTER,
        )
        button(c, 0.84f, navY, 0.12f, 0.085f, "▶", textSize = 36f) {
            if (page < pages - 1) page++
            dirty = true
        }
    }

    private fun drawAppCell(c: Canvas, x: Float, y: Float, w: Float, h: Float, app: com.visionmr.app.apps.PhoneApp) {
        val index = buttons.size
        val rect = RectF(x / pxW, y / pxH, (x + w) / pxW, (y + h) / pxH)
        paint.style = Paint.Style.FILL
        paint.color = if (index == hoverIndex) Color.rgb(60, 70, 90) else Color.rgb(28, 34, 46)
        c.drawRoundRect(RectF(x + 8f, y + 6f, x + w - 8f, y + h - 6f), 28f, 28f, paint)

        val cx = x + w / 2f
        val iconSize = 96f
        val iconTop = y + 14f
        c.drawBitmap(app.icon, null, RectF(cx - iconSize / 2f, iconTop, cx + iconSize / 2f, iconTop + iconSize), paint)

        val label = if (app.label.length > 18) app.label.take(17) + "…" else app.label
        text(c, label, cx, y + 150f, 26f, Color.WHITE, Paint.Align.CENTER)

        buttons.add(Button(rect) { ui.openApp(app.packageName) })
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

/** Loja: calculadora e a lista de apps do celular. Atualizações aparecem aqui no futuro. */
class StorePanel(ui: Ui) : Panel(
    ui = ui,
    title = "Loja",
    cx = 0f,
    cy = 0.3f,
    z = Ui.WINDOW_Z,
    width = 1.9f,
    height = 1.1f,
) {
    override fun layout(c: Canvas) {
        text(c, "Loja", 40f, 70f, 40f, Color.WHITE, bold = true)
        button(c, 0.9f, 0.02f, 0.08f, 0.08f, "X", color = Color.rgb(120, 40, 40), textSize = 34f) {
            ui.close(this)
        }

        button(c, 0.04f, 0.2f, 0.44f, 0.5f, "Calculadora", color = Color.rgb(30, 110, 160), textSize = 40f) {
            ui.open(ui.calculator)
        }

        // Cartão do celular: ícone de celular + texto
        val px0 = 0.52f
        button(c, px0, 0.2f, 0.44f, 0.5f, "", color = Color.rgb(60, 70, 90)) { ui.open(ui.phoneApps) }
        val cx = (px0 + 0.22f) * pxW
        val cy = (0.2f + 0.2f) * pxH
        drawPhoneGlyph(c, cx, cy, 170f)
        text(c, "Apps do celular", cx, (0.2f + 0.45f) * pxH, 36f, Color.WHITE, Paint.Align.CENTER)

        text(c, "Atualizações", 60f, 0.8f * pxH, 36f, Color.WHITE, bold = true)
        text(c, "Em breve", 60f, 0.88f * pxH, 30f, Color.LTGRAY)
    }

    private fun drawPhoneGlyph(c: Canvas, cx: Float, cy: Float, s: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(cx - s * 0.2f, cy - s * 0.32f, cx + s * 0.2f, cy + s * 0.32f), s * 0.06f, s * 0.06f, paint)
        paint.color = Color.rgb(60, 70, 90)
        c.drawRoundRect(RectF(cx - s * 0.15f, cy - s * 0.24f, cx + s * 0.15f, cy + s * 0.24f), s * 0.02f, s * 0.02f, paint)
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
