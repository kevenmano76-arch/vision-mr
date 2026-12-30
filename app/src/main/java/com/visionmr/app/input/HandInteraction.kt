package com.visionmr.app.input

import android.opengl.Matrix
import com.visionmr.app.hand.HandTracker
import com.visionmr.app.ui.Panel
import com.visionmr.app.ui.Ui
import kotlin.math.*

/**
 * Converte as 21 posições de cada mão (da câmera) em:
 *  - um contorno brilhante que segue a silhueta da mão (dedos, vãos e palma);
 *  - uma bolinha: na mão (palma virada para longe) ou sobre a tela (palma virada para o menu);
 *  - clique quando o polegar e o indicador se encontram (pinça);
 *  - arrasto de janelas pinçando fora dos botões.
 *
 * O contorno é o mesmo método do app web (cápsulas nos dedos e na palma, borda extraída por
 * marching squares), portado para Kotlin.
 *
 * Tudo roda na thread de render.
 */
class HandInteraction(private val ui: Ui) {

    /** Uma linha do contorno. Pontos x,y,z no espaço da cabeça. Fechada = dá a volta; aberta = traço (pulso). */
    class Loop(val xyz: FloatArray, val closed: Boolean)

    /** Dados de uma mão para o renderer. */
    class Visual(
        val isLeft: Boolean,
        val outline: List<Loop>,
        val cursor: FloatArray,   // bolinha: na mão ou na tela
        val onScreen: Boolean,    // true quando a bolinha está sobre uma janela
    )

    private class PointerState {
        var pinching = false
        var dragPanel: Panel? = null
        var dragOffX = 0f
        var dragOffY = 0f
        /** Um filtro por coordenada (21 pontos x 2) para o tremor parar quando a mão está parada. */
        val filters = Array(42) { OneEuro() }
    }

    private val states = HashMap<String, PointerState>()
    val visuals = ArrayList<Visual>()

    /** Metade da largura e altura do plano da câmera, à distância PLANE_DISTANCE. Atualizado pelo renderer. */
    private var planeHalfW = PLANE_DISTANCE * HALF_TAN * 4f / 3f
    private var planeHalfH = PLANE_DISTANCE * HALF_TAN

    /** Mesmo retângulo que o renderer usa para desenhar a câmera, para o rastreio ficar alinhado. */
    fun setPlane(halfW: Float, halfH: Float) {
        planeHalfW = halfW
        planeHalfH = halfH
    }

    /**
     * @param hands   mãos detectadas no último frame da câmera
     * @param aspect  largura / altura do frame da câmera (já rotacionado)
     * @param headView matriz de visão da cabeça (mundo -> cabeça), vinda do Cardboard
     * @param invHead  inversa de headView (cabeça -> mundo)
     */
    fun update(hands: List<HandTracker.Hand>, aspect: Float, headView: FloatArray, invHead: FloatArray) {
        visuals.clear()
        ui.resetHover()
        val seen = HashSet<String>()
        val now = System.nanoTime() / 1e9

        for (hand in hands) {
            val key = if (hand.isLeft) "L" else "R"
            seen.add(key)
            val st = states.getOrPut(key) { PointerState() }
            val raw = hand.xy
            // Filtro: coordenadas multiplicadas por 1000 para o filtro trabalhar em escala de pixels
            val xy = FloatArray(42) { i -> st.filters[i].filter(raw[i] * 1000f, now) / 1000f }

            val joints = FloatArray(21 * 3)
            for (j in 0 until 21) {
                toHead(xy[j * 2], xy[j * 2 + 1], joints, j * 3)
            }
            val tip = floatArrayOf(joints[8 * 3], joints[8 * 3 + 1], joints[8 * 3 + 2])

            // Pinça: distância entre polegar (4) e indicador (8), corrigida pelo aspecto da imagem
            val dx = (xy[8 * 2] - xy[4 * 2]) * aspect
            val dy = xy[8 * 2 + 1] - xy[4 * 2 + 1]
            val dist = sqrt(dx * dx + dy * dy)
            val pinchNow = if (st.pinching) dist < PINCH_OFF else dist < PINCH_ON

            // Raio: da cabeça (origem) através da ponta do indicador
            val dirHead = normalize(tip)
            val origin = transformPoint(invHead, floatArrayOf(0f, 0f, 0f))
            val dir = transformDir(invHead, dirHead)

            val hit = if (st.dragPanel != null) ui.intersect(st.dragPanel!!, origin, dir) else ui.raycast(origin, dir)

            // Hover: destaca o botão sob o cursor
            if (hit != null && st.dragPanel == null) {
                hit.panel.setHover(hit.panel.hitTestButton(hit.u, hit.v))
            }

            // Início da pinça: clique em botão, ou arrasto da janela fora dos botões
            if (pinchNow && !st.pinching && hit != null) {
                val index = hit.panel.hitTestButton(hit.u, hit.v)
                if (index >= 0) {
                    hit.panel.buttons[index].onClick()
                } else {
                    st.dragPanel = hit.panel
                    st.dragOffX = hit.panel.cx - hit.point[0]
                    st.dragOffY = hit.panel.cy - hit.point[1]
                    ui.bringToFront(hit.panel)
                }
            }

            // Arrasto enquanto a pinça está fechada
            if (!pinchNow) {
                st.dragPanel = null
            } else {
                val panel = st.dragPanel
                if (panel != null) {
                    val h = ui.intersect(panel, origin, dir)
                    if (h != null) {
                        panel.cx = (h.point[0] + st.dragOffX).coerceIn(-3f, 3f)
                        panel.cy = (h.point[1] + st.dragOffY).coerceIn(-1.5f, 1.5f)
                    }
                }
            }
            st.pinching = pinchNow

            // Contorno da mão: linhas em volta da mão, já no espaço da cabeça
            val loops = buildHandLoops(xy, aspect).map { loop ->
                val arr = FloatArray(loop.pts.size * 3)
                loop.pts.forEachIndexed { i, q -> toHead(q.x / aspect, q.y, arr, i * 3) }
                Loop(arr, loop.closed)
            }

            // Palma virada para o menu: a bolinha vai para a tela. Caso contrário, fica na mão.
            val hitHead = hit?.let { transformPoint(headView, it.point) }
            val palmFacesMenu = isPalmFacingMenu(hand, xy)
            val palmPoint = floatArrayOf(joints[9 * 3], joints[9 * 3 + 1], joints[9 * 3 + 2])
            val onScreen = palmFacesMenu && hitHead != null
            val cursor = if (onScreen) hitHead!! else palmPoint
            visuals.add(Visual(hand.isLeft, loops, cursor, onScreen))
        }

        // Mão que saiu da câmera solta qualquer arrasto
        for ((key, st) in states) {
            if (key !in seen) {
                st.dragPanel = null
                st.pinching = false
            }
        }
    }

    /**
     * A palma está virada para o menu (para o lado do usuário)? Usa a orientação do triângulo
     * punho–indicador–mindinho na imagem. Se a bolinha ficar invertida no celular, troque
     * FLIP_PALM_SIGN para false.
     */
    private fun isPalmFacingMenu(hand: HandTracker.Hand, xy: FloatArray): Boolean {
        val v1x = xy[5 * 2] - xy[0]
        val v1y = xy[5 * 2 + 1] - xy[1]
        val v2x = xy[17 * 2] - xy[0]
        val v2y = xy[17 * 2 + 1] - xy[1]
        val cross = v1x * v2y - v1y * v2x
        // Para a mão esquerda o sinal se inverte (a imagem é espelhada entre as mãos)
        val sign = cross > 0f
        val facing = if (hand.isLeft) !sign else sign
        return facing != FLIP_PALM_SIGN
    }

    /** Clique com o botão do viewer Cardboard: age sobre o que está no centro do olhar. */
    fun gazeClick(invHead: FloatArray) {
        val origin = transformPoint(invHead, floatArrayOf(0f, 0f, 0f))
        val dir = transformDir(invHead, floatArrayOf(0f, 0f, -1f))
        val hit = ui.raycast(origin, dir) ?: return
        val index = hit.panel.hitTestButton(hit.u, hit.v)
        if (index >= 0) hit.panel.buttons[index].onClick()
    }

    /** Converte um ponto normalizado da câmera (0..1) para o plano à frente da cabeça. */
    private fun toHead(x: Float, y: Float, out: FloatArray, offset: Int) {
        out[offset] = (x - 0.5f) * 2f * planeHalfW
        out[offset + 1] = -(y - 0.5f) * 2f * planeHalfH
        out[offset + 2] = -PLANE_DISTANCE
    }

    companion object {
        /** Distância do plano onde a mão é desenhada, em metros. */
        const val PLANE_DISTANCE = 2f
        /** tan(30°): metade do campo de visão vertical de 60° (valor inicial antes da primeira medição). */
        private val HALF_TAN = tan(Math.toRadians(30.0)).toFloat()
        private const val PINCH_ON = 0.055f
        private const val PINCH_OFF = 0.085f
        /** Inverta (true → false) se a bolinha aparecer no lado errado quando a palma vira para o menu. */
        private const val FLIP_PALM_SIGN = false

        private fun normalize(v: FloatArray): FloatArray {
            val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
        }

        private fun transformPoint(m: FloatArray, p: FloatArray): FloatArray {
            val r = FloatArray(4)
            Matrix.multiplyMV(r, 0, m, 0, floatArrayOf(p[0], p[1], p[2], 1f), 0)
            return floatArrayOf(r[0], r[1], r[2])
        }

        private fun transformDir(m: FloatArray, d: FloatArray): FloatArray {
            val r = FloatArray(4)
            Matrix.multiplyMV(r, 0, m, 0, floatArrayOf(d[0], d[1], d[2], 0f), 0)
            return floatArrayOf(r[0], r[1], r[2])
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Contorno da mão (portado do app web, arquivo outline.ts). Trabalha em coordenadas px-aspecto:
// x já multiplicado pela proporção da câmera, y normalizado (0..1).
// ---------------------------------------------------------------------------------------------

private const val OUTLINE_FIT = 1f
/** Corte do contorno no pulso (em tamanhos da mão). Acima disso, a linha some. */
private const val OUTLINE_CUT = 0.9f
/** Espaçamento dos pontos da linha, em tamanhos da mão. Menos pontos = mais leve para o celular. */
private const val OUTLINE_STEP = 0.07f

private class P(val x: Float, val y: Float)

private class OutLoop(val pts: List<P>, val closed: Boolean)

private class Capsule(val ax: Float, val ay: Float, val bx: Float, val by: Float, val ra: Float, val rb: Float)

private class Finger(val ids: IntArray, val radii: FloatArray)

private val FINGERS = listOf(
    Finger(intArrayOf(1, 2, 3, 4), floatArrayOf(0.21f, 0.165f, 0.135f, 0.115f)),     // polegar
    Finger(intArrayOf(5, 6, 7, 8), floatArrayOf(0.14f, 0.125f, 0.11f, 0.1f)),        // indicador
    Finger(intArrayOf(9, 10, 11, 12), floatArrayOf(0.14f, 0.125f, 0.11f, 0.1f)),     // médio
    Finger(intArrayOf(13, 14, 15, 16), floatArrayOf(0.135f, 0.12f, 0.108f, 0.098f)), // anelar
    Finger(intArrayOf(17, 18, 19, 20), floatArrayOf(0.13f, 0.112f, 0.098f, 0.09f)),  // mínimo
)
private val PALM_IDS = intArrayOf(0, 1, 2, 5, 9, 13, 17)

private fun hdist(a: P, b: P): Float = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

private fun segDist(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float, ra: Float, rb: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val len = if (dx * dx + dy * dy == 0f) 1f else dx * dx + dy * dy
    val t = (((x - ax) * dx + (y - ay) * dy) / len).coerceIn(0f, 1f)
    val ex = x - ax - dx * t
    val ey = y - ay - dy * t
    return sqrt(ex * ex + ey * ey) - (ra + (rb - ra) * t)
}

private fun capsuleDist(x: Float, y: Float, c: Capsule): Float =
    segDist(x, y, c.ax, c.ay, c.bx, c.by, c.ra, c.rb)

/** Distância com sinal até o polígono da palma (negativo por dentro). */
private fun polyDist(x: Float, y: Float, poly: List<P>): Float {
    var best = Float.MAX_VALUE
    var inside = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val a = poly[i]
        val b = poly[j]
        best = min(best, segDist(x, y, a.x, a.y, b.x, b.y, 0f, 0f))
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) inside = !inside
        j = i
    }
    return if (inside) -best else best
}

/** Marching squares: devolve as linhas de nível zero do campo, em volta das regiões negativas. */
private fun marchingSquares(
    field: (Float, Float) -> Float,
    x0: Float, y0: Float, cols: Int, rows: Int, cell: Float,
): List<List<P>> {
    val values = FloatArray(cols * rows)
    for (j in 0 until rows) for (i in 0 until cols) values[j * cols + i] = field(x0 + i * cell, y0 + j * cell)

    val points = HashMap<Int, P>()
    val links = HashMap<Int, MutableList<Int>>()

    // dir 0 = aresta horizontal, 1 = aresta vertical
    fun edge(i: Int, j: Int, dir: Int): Int {
        val id = (j * cols + i) * 2 + dir
        if (!points.containsKey(id)) {
            val a = values[j * cols + i]
            val b = if (dir == 1) values[(j + 1) * cols + i] else values[j * cols + i + 1]
            val t = a / (a - b)
            points[id] = if (dir == 0) P(x0 + (i + t) * cell, y0 + j * cell) else P(x0 + i * cell, y0 + (j + t) * cell)
        }
        return id
    }

    fun link(a: Int, b: Int) {
        links.getOrPut(a) { mutableListOf() }.add(b)
        links.getOrPut(b) { mutableListOf() }.add(a)
    }

    for (j in 0 until rows - 1) {
        for (i in 0 until cols - 1) {
            val tl = values[j * cols + i] < 0f
            val tr = values[j * cols + i + 1] < 0f
            val br = values[(j + 1) * cols + i + 1] < 0f
            val bl = values[(j + 1) * cols + i] < 0f
            val cut = ArrayList<Int>(4)
            if (tl != tr) cut.add(edge(i, j, 0))
            if (tr != br) cut.add(edge(i + 1, j, 1))
            if (br != bl) cut.add(edge(i, j + 1, 0))
            if (bl != tl) cut.add(edge(i, j, 1))
            if (cut.size == 2) {
                link(cut[0], cut[1])
            } else if (cut.size == 4) {
                if (tl) {
                    link(cut[0], cut[1])
                    link(cut[2], cut[3])
                } else {
                    link(cut[0], cut[3])
                    link(cut[1], cut[2])
                }
            }
        }
    }

    val loops = ArrayList<List<P>>()
    val seen = HashSet<Int>()
    for (start in links.keys.toList()) {
        if (start in seen) continue
        val loop = ArrayList<P>()
        var current: Int? = start
        while (current != null) {
            seen.add(current)
            loop.add(points[current]!!)
            current = links[current]!!.firstOrNull { it !in seen }
        }
        if (loop.size > 8) loops.add(loop)
    }
    return loops
}

/** Suavização de média (laplaciana) em um laço fechado. */
private fun smooth(loop: List<P>, passes: Int): List<P> {
    var p = loop
    val n = p.size
    repeat(passes) {
        val cur = p
        p = List(n) { i ->
            val a = cur[(i - 1 + n) % n]
            val c = cur[i]
            val b = cur[(i + 1) % n]
            P((a.x + 2f * c.x + b.x) / 4f, (a.y + 2f * c.y + b.y) / 4f)
        }
    }
    return p
}

/** Reamostra a linha por distância, para ter pontos espaçados de forma regular. */
private fun resample(pts: List<P>, closed: Boolean, step: Float): List<P> {
    if (pts.size < 2) return pts
    val out = ArrayList<P>()
    out.add(pts[0])
    var carry = 0f
    val segments = if (closed) pts.size else pts.size - 1
    for (i in 0 until segments) {
        val a = pts[i]
        val b = pts[(i + 1) % pts.size]
        val segLen = hdist(a, b)
        var d = step - carry
        while (d <= segLen) {
            val t = d / segLen
            out.add(P(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            d += step
        }
        carry = segLen - (d - step)
    }
    if (!closed) out.add(pts.last())
    return out
}

/** Contorno da mão: linhas fechadas (dedos e palma) e abertas (pulso, que some na ponta). */
private fun buildHandLoops(xy: FloatArray, aspect: Float): List<OutLoop> {
    val p = List(21) { P(xy[it * 2] * aspect, xy[it * 2 + 1]) }
    val s = maxOf(hdist(p[0], p[9]), hdist(p[5], p[17]) * 1.35f, hdist(p[0], p[5]) * 0.9f, 0.02f)
    val k = s * OUTLINE_FIT

    // Direção do pulso em direção ao braço
    val len = hdist(p[9], p[0]).coerceAtLeast(1e-6f)
    val downX = (p[0].x - p[9].x) / len
    val downY = (p[0].y - p[9].y) / len
    val arm = P(p[0].x + downX * 1.2f * s, p[0].y + downY * 1.2f * s)

    val caps = ArrayList<Capsule>()
    for (f in FINGERS) {
        for (i in 0 until 3) {
            val a = p[f.ids[i]]
            val b = p[f.ids[i + 1]]
            caps.add(Capsule(a.x, a.y, b.x, b.y, f.radii[i] * k, f.radii[i + 1] * k))
        }
    }
    caps.add(Capsule(p[0].x, p[0].y, p[17].x, p[17].y, 0.26f * k, 0.14f * k))
    caps.add(Capsule(p[0].x, p[0].y, p[1].x, p[1].y, 0.27f * k, 0.22f * k))
    caps.add(Capsule(p[0].x, p[0].y, arm.x, arm.y, 0.33f * k, 0.38f * k))

    val palm = PALM_IDS.map { p[it] }
    val palmRadius = 0.13f * k
    val field = { x: Float, y: Float ->
        var d = polyDist(x, y, palm) - palmRadius
        for (c in caps) d = min(d, capsuleDist(x, y, c))
        d
    }

    val all = p + arm
    val margin = s * 0.55f
    val minX = all.minOf { it.x } - margin
    val minY = all.minOf { it.y } - margin
    val maxX = all.maxOf { it.x } + margin
    val maxY = all.maxOf { it.y } + margin
    val cell = s / 30f
    val cols = ceil((maxX - minX) / cell).toInt() + 1
    val rows = ceil((maxY - minY) / cell).toInt() + 1
    val raws = marchingSquares(field, minX, minY, cols, rows, cell)

    val out = ArrayList<OutLoop>()
    val depth = { q: P -> ((q.x - p[0].x) * downX + (q.y - p[0].y) * downY) / s }
    for (raw in raws) {
        val loop = smooth(raw, 4)
        if (loop.none { depth(it) > OUTLINE_CUT }) {
            out.add(OutLoop(resample(loop, true, s * OUTLINE_STEP), true))
            continue
        }
        // Gira o laço para começar fora do corte, e separa os trechos que sobram
        val first = loop.indexOfFirst { depth(it) > OUTLINE_CUT }
        val rotated = loop.subList(first, loop.size) + loop.subList(0, first)
        var run = ArrayList<P>()
        for (q in rotated) {
            if (depth(q) > OUTLINE_CUT) {
                if (run.size >= 2) out.add(OutLoop(resample(run, false, s * OUTLINE_STEP), false))
                run = ArrayList()
            } else {
                run.add(q)
            }
        }
        if (run.size >= 2) out.add(OutLoop(resample(run, false, s * OUTLINE_STEP), false))
    }
    return out
}

/** Filtro One Euro: tira o tremor quando a mão está parada e quase não atrasa quando ela se move. */
private class OneEuro(private val minCutoff: Float = 1.6f, private val beta: Float = 0.012f) {
    private var x = 0f
    private var dx = 0f
    private var t = 0.0
    private var started = false

    private fun alpha(cutoff: Float, dt: Float): Float = 1f / (1f + 1f / (2f * PI.toFloat() * cutoff * dt))

    fun filter(value: Float, time: Double): Float {
        if (!started) {
            started = true
            x = value
            t = time
            return value
        }
        val dt = max((time - t).toFloat(), 0.001f)
        t = time
        dx += alpha(1f, dt) * ((value - x) / dt - dx)
        x += alpha(minCutoff + beta * abs(dx), dt) * (value - x)
        return x
    }
}
