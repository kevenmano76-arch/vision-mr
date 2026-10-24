package com.visionmr.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** Botão de um painel. O retângulo é normalizado (0..1), com origem no canto superior esquerdo. */
class Button(val rect: RectF, val onClick: () -> Unit)

/** Resultado de um raio que atingiu um painel. u/v vão de 0 a 1 (esquerda→direita, topo→base). */
class Hit(val panel: Panel, val u: Float, val v: Float, val point: FloatArray, val t: Float)

/**
 * Janela de VR. O conteúdo é desenhado num Bitmap com Canvas e enviado como textura.
 * A barra branca embaixo (handle) serve para arrastar a janela. Também dá para arrastar
 * pinçando em qualquer parte da janela que não seja botão.
 */
abstract class Panel(
    protected val ui: Ui,
    val title: String,
    var cx: Float,
    var cy: Float,
    var z: Float,
    val width: Float,
    val height: Float,
    val pxW: Int = 1024,
) {
    val pxH = (pxW * height / width).toInt()
    val bitmap: Bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)

    val buttons = ArrayList<Button>()

    /** Marcado como volátil porque a lista de apps pode pedir redesenho de outra thread. */
    @Volatile
    var dirty = true
    var texture = 0
    var hoverIndex = -1

    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Índice do botão sob o cursor (-1 se nenhum). Não considera a barra de arraste. */
    fun hitTestButton(u: Float, v: Float): Int {
        if (v >= HANDLE_V) return -1
        return buttons.indexOfFirst { it.rect.contains(u, v) }
    }

    fun setHover(index: Int) {
        if (index != hoverIndex) {
            hoverIndex = index
            dirty = true
        }
    }

    fun render() {
        buttons.clear()
        val c = Canvas(bitmap)
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(236, 16, 20, 28)
        c.drawRoundRect(RectF(0f, 0f, pxW.toFloat(), pxH.toFloat()), 40f, 40f, paint)

        layout(c)

        // Barra branca de arraste (handle)
        paint.color = Color.WHITE
        c.drawRoundRect(
            RectF(pxW * 0.35f, pxH * 0.955f, pxW * 0.65f, pxH * 0.985f),
            12f, 12f, paint
        )
        dirty = false
    }

    /** Desenha o conteúdo e registra os botões com add(). */
    protected abstract fun layout(c: Canvas)

    protected fun button(
        c: Canvas,
        x: Float, y: Float, w: Float, h: Float,
        label: String,
        color: Int = BUTTON_COLOR,
        textSize: Float = 30f,
        onClick: () -> Unit,
    ) {
        val index = buttons.size
        val rect = RectF(x, y, x + w, y + h)
        val px = RectF(rect.left * pxW, rect.top * pxH, rect.right * pxW, rect.bottom * pxH)
        paint.style = Paint.Style.FILL
        paint.color = if (index == hoverIndex) lighten(color) else color
        c.drawRoundRect(px, 28f, 28f, paint)
        if (label.isNotEmpty()) {
            text(c, label, px.centerX(), px.centerY() + textSize * 0.35f, textSize, Color.WHITE, Paint.Align.CENTER)
        }
        buttons.add(Button(rect, onClick))
    }

    protected fun text(
        c: Canvas,
        s: String,
        x: Float,
        y: Float,
        size: Float,
        color: Int = Color.WHITE,
        align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.textAlign = align
        paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(s, x, y, paint)
    }

    protected fun lighten(color: Int): Int {
        val r = minOf(255, Color.red(color) + 45)
        val g = minOf(255, Color.green(color) + 45)
        val b = minOf(255, Color.blue(color) + 45)
        return Color.rgb(r, g, b)
    }

    companion object {
        const val HANDLE_V = 0.93f
        const val BUTTON_COLOR = 0xFF2C3444.toInt()
    }
}

/** Gerencia painéis, janelas abertas e o raycast das mãos. */
class Ui(
    private val launchUrl: (String) -> Unit,
    private val launchPackage: (String) -> Unit,
) {

    val menu = MenuPanel(this)
    val browser = BrowserPanel(this)
    val library = LibraryPanel(this)
    val store = StorePanel(this)
    val scenePanel = ScenePanel(this)
    val calculator = CalculatorPanel(this)
    val phoneApps = PhoneAppsPanel(this)

    /** Janelas abertas. A última da lista é a que está na frente. */
    private val windows = ArrayList<Panel>()
    private val slots = listOf(-1.15f to 0.25f, 0f to 0.3f, 1.15f to 0.25f)

    /** Cenários. A ordem precisa bater com SCENE_* abaixo. */
    val scenes = listOf("Espaço", "Floresta", "Câmera normal")
    var sceneIndex = SCENE_SPACE
        private set

    val sceneName: String get() = scenes[sceneIndex]

    private var lastSecond = -1L

    fun allPanels(): List<Panel> = listOf(menu) + windows

    fun open(panel: Panel) {
        if (windows.contains(panel)) {
            bringToFront(panel)
            return
        }
        if (windows.size >= slots.size) windows.removeAt(0)
        val slot = slots[windows.size]
        panel.cx = slot.first
        panel.cy = slot.second
        panel.z = WINDOW_Z
        panel.dirty = true
        windows.add(panel)
    }

    fun close(panel: Panel) {
        windows.remove(panel)
    }

    fun bringToFront(panel: Panel) {
        if (windows.remove(panel)) windows.add(panel)
    }

    fun selectScene(index: Int) {
        sceneIndex = index.coerceIn(0, scenes.size - 1)
        menu.dirty = true
        scenePanel.dirty = true
    }

    fun openUrl(url: String) = launchUrl(url)

    fun openApp(packageName: String) = launchPackage(packageName)

    /** Atualiza o relógio do menu uma vez por segundo. */
    fun update(nowMs: Long) {
        val second = nowMs / 1000L
        if (second != lastSecond) {
            lastSecond = second
            menu.dirty = true
        }
    }

    fun resetHover() {
        for (p in allPanels()) p.setHover(-1)
    }

    /** Intersecção de um raio (origem o, direção d, ambos no mundo) com todos os painéis. */
    fun raycast(o: FloatArray, d: FloatArray): Hit? {
        var best: Hit? = null
        for (p in allPanels()) {
            val hit = intersect(p, o, d) ?: continue
            if (best == null || hit.t < best.t) best = hit
        }
        return best
    }

    fun intersect(p: Panel, o: FloatArray, d: FloatArray): Hit? {
        if (abs(d[2]) < 1e-6f) return null
        val t = (p.z - o[2]) / d[2]
        if (t <= 0f) return null
        val x = o[0] + t * d[0]
        val y = o[1] + t * d[1]
        val u = (x - (p.cx - p.width / 2f)) / p.width
        val v = ((p.cy + p.height / 2f) - y) / p.height
        if (u < 0f || u > 1f || v < 0f || v > 1f) return null
        return Hit(p, u, v, floatArrayOf(x, y, p.z), t)
    }

    fun clockText(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    fun dateText(): String = SimpleDateFormat("EEE, dd MMM", Locale("pt", "BR")).format(Date())

    companion object {
        const val WINDOW_Z = -2.3f
        const val SCENE_SPACE = 0
        const val SCENE_FOREST = 1
        const val SCENE_CAMERA = 2
    }
}
