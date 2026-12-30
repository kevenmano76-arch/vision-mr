package com.visionmr.app.input

import android.opengl.Matrix
import com.visionmr.app.hand.HandTracker
import com.visionmr.app.ui.Panel
import com.visionmr.app.ui.Ui
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Converte as 21 posições de cada mão (da câmera) em:
 *  - um contorno brilhante em volta da mão, desenhado na frente do usuário;
 *  - um raio (linha branca) a partir do dedo indicador;
 *  - clique quando o polegar e o indicador se encontram (pinça);
 *  - arrasto de janelas pinçando fora dos botões.
 *
 * Tudo roda na thread de render.
 */
class HandInteraction(private val ui: Ui) {

    /** Dados de uma mão para o renderer. Todos os pontos estão no espaço da cabeça. */
    class Visual(
        val isLeft: Boolean,
        val outline: FloatArray,  // contorno da mão: pontos x,y,z em sequência (fecha sozinho)
        val cursor: FloatArray,   // bolinha: na mão (palma virada para longe) ou na tela (palma virada para o menu)
        val onScreen: Boolean,    // true quando a bolinha está sobre uma janela
    )

    private class PointerState {
        var pinching = false
        var dragPanel: Panel? = null
        var dragOffX = 0f
        var dragOffY = 0f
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

        for (hand in hands) {
            val key = if (hand.isLeft) "L" else "R"
            seen.add(key)
            val st = states.getOrPut(key) { PointerState() }
            val xy = hand.xy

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

            // Contorno da mão (em volta dos dedos) e linha branca
            val outlineXy = buildOutline(xy, aspect)
            val outline = FloatArray(outlineXy.size / 2 * 3)
            for (i in 0 until outlineXy.size / 2) {
                toHead(outlineXy[i * 2], outlineXy[i * 2 + 1], outline, i * 3)
            }
            // Palma virada para o menu: a bolinha vai para a tela. Caso contrário, fica na mão.
            val hitHead = hit?.let { transformPoint(headView, it.point) }
            val palmFacesMenu = isPalmFacingMenu(hand, xy)
            val palmPoint = floatArrayOf(joints[9 * 3], joints[9 * 3 + 1], joints[9 * 3 + 2])
            val onScreen = palmFacesMenu && hitHead != null
            val cursor = if (onScreen) hitHead!! else palmPoint
            visuals.add(Visual(hand.isLeft, outline, cursor, onScreen))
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

    /**
     * Contorno suave em volta da mão (pares x,y em sequência, fecha sozinho).
     * Cada dedo é uma curva suave (Catmull-Rom) pelas juntas, com borda dos dois lados e
     * ponta arredondada. Os vales entre os dedos ligam o lado de dentro de um dedo ao lado
     * de fora do seguinte. Fecha no antebraço.
     */
    private fun buildOutline(xy: FloatArray, aspect: Float): FloatArray {
        val px = FloatArray(21) { xy[it * 2] * aspect }
        val py = FloatArray(21) { xy[it * 2 + 1] }
        val cx = (px[0] + px[5] + px[9] + px[13] + px[17]) / 5f
        val cy = (py[0] + py[5] + py[9] + py[13] + py[17]) / 5f
        val size = dist(px[0], py[0], px[9], py[9]).coerceAtLeast(1e-3f)

        val out = ArrayList<Float>()
        // Os pontos do contorno estão multiplicados pela proporção da câmera; volta para 0..1 antes de desenhar
        fun add(x: Float, y: Float) { out.add(x / aspect); out.add(y) }

        // Antebraço: dois pontos abaixo do pulso, saindo do lado do polegar e do mindinho
        val awayX = px[0] - cx
        val awayY = py[0] - cy
        add(px[1] + (px[0] - px[1]) * 0.1f + awayX * 0.6f, py[1] + (py[0] - py[1]) * 0.1f + awayY * 0.6f)

        val chains = arrayOf(
            intArrayOf(1, 2, 3, 4) to 0.095f,
            intArrayOf(5, 6, 7, 8) to 0.085f,
            intArrayOf(9, 10, 11, 12) to 0.088f,
            intArrayOf(13, 14, 15, 16) to 0.083f,
            intArrayOf(17, 18, 19, 20) to 0.077f,
        )
        for ((idx, widthRatio) in chains) {
            val halfW = size * widthRatio
            val (xs, ys) = sampleChain(idx, px, py)
            val n = xs.size

            // Tangente e normal de cada amostra
            val nx = FloatArray(n)
            val ny = FloatArray(n)
            for (k in 0 until n) {
                val a = (k - 1).coerceAtLeast(0)
                val b = (k + 1).coerceAtMost(n - 1)
                var tx = xs[b] - xs[a]
                var ty = ys[b] - ys[a]
                val len = dist(tx, ty, 0f, 0f).coerceAtLeast(1e-6f)
                tx /= len; ty /= len
                nx[k] = -ty
                ny[k] = tx
            }
            // A normal aponta para fora da palma
            val mx = xs.average().toFloat() - cx
            val my = ys.average().toFloat() - cy
            if (nx[n / 2] * mx + ny[n / 2] * my < 0f) {
                for (k in 0 until n) { nx[k] = -nx[k]; ny[k] = -ny[k] }
            }

            // Lado de fora (base → ponta): afina um pouco em direção à ponta
            val radius = FloatArray(n) { halfW * (1f - 0.22f * it / (n - 1)) }
            for (k in 0 until n) add(xs[k] + nx[k] * radius[k], ys[k] + ny[k] * radius[k])

            // Ponta arredondada: meio círculo do lado de fora até o lado de dentro
            val last = n - 1
            val tipX = xs[last]
            val tipY = ys[last]
            val tipR = radius[last]
            // tangente da ponta = normal rotacionada de volta (normal = (-ty, tx))
            val dx = -ny[last]
            val dy = nx[last]
            for (a in 1 until TIP_ARC_STEPS) {
                val ang = Math.PI * a / TIP_ARC_STEPS
                val c = Math.cos(ang).toFloat()
                val sn = Math.sin(ang).toFloat()
                add(tipX + tipR * (c * nx[last] + sn * dx), tipY + tipR * (c * ny[last] + sn * dy))
            }

            // Lado de dentro (ponta → base)
            for (k in last downTo 0) add(xs[k] - nx[k] * radius[k], ys[k] - ny[k] * radius[k])
        }

        // Antebraço do lado do mindinho
        add(px[17] + (px[0] - px[17]) * 0.1f + awayX * 0.6f, py[17] + (py[0] - py[17]) * 0.1f + awayY * 0.6f)

        return out.toFloatArray()
    }

    /**
     * Linha suave pelas juntas de um dedo (Catmull-Rom). Retorna as coordenadas das amostras.
     */
    private fun sampleChain(idx: IntArray, px: FloatArray, py: FloatArray): Pair<FloatArray, FloatArray> {
        val m = idx.size
        val count = (m - 1) * CURVE_STEPS + 1
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        var out = 0
        for (k in 0 until m - 1) {
            val i0 = idx[(k - 1).coerceAtLeast(0)]
            val i1 = idx[k]
            val i2 = idx[k + 1]
            val i3 = idx[(k + 2).coerceAtMost(m - 1)]
            for (s in 0 until CURVE_STEPS) {
                val t = s.toFloat() / CURVE_STEPS
                xs[out] = catmull(px[i0], px[i1], px[i2], px[i3], t)
                ys[out] = catmull(py[i0], py[i1], py[i2], py[i3], t)
                out++
            }
        }
        xs[out] = px[idx[m - 1]]
        ys[out] = py[idx[m - 1]]
        return xs to ys
    }

    private fun catmull(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (2f * p1 + (-p0 + p2) * t +
            (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
            (-p0 + 3f * p1 - 3f * p2 + p3) * t3)
    }

    /** Converte um ponto normalizado da câmera (0..1) para o plano à frente da cabeça. */
    private fun toHead(x: Float, y: Float, out: FloatArray, offset: Int) {
        out[offset] = (x - 0.5f) * 2f * planeHalfW
        out[offset + 1] = -(y - 0.5f) * 2f * planeHalfH
        out[offset + 2] = -PLANE_DISTANCE
    }

    private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx
        val dy = ay - by
        return sqrt(dx * dx + dy * dy)
    }

    companion object {
        /** Distância do plano onde a mão é desenhada, em metros. */
        const val PLANE_DISTANCE = 2f
        /** tan(30°): metade do campo de visão vertical de 60° (valor inicial antes da primeira medição). */
        private val HALF_TAN = tan(Math.toRadians(30.0)).toFloat()
        private const val PINCH_ON = 0.055f
        private const val PINCH_OFF = 0.085f
        private const val FAR_DISTANCE = 6f
        /** Inverta (true → false) se a bolinha aparecer no lado errado quando a palma vira para o menu. */
        private const val FLIP_PALM_SIGN = false
        /** Amostras entre duas juntas e passos da ponta arredondada. */
        private const val CURVE_STEPS = 3
        private const val TIP_ARC_STEPS = 6

        private fun normalize(v: FloatArray): FloatArray {
            val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
            return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
        }

        private fun scale(v: FloatArray, s: Float) = floatArrayOf(v[0] * s, v[1] * s, v[2] * s)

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
