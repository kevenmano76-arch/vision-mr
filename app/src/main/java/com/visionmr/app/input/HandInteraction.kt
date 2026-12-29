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
        val tip: FloatArray,      // ponta do indicador
        val end: FloatArray,      // fim da linha branca
        val hit: FloatArray?,     // ponto atingido pelo raio (espaço da cabeça), se houver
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
            val hitHead = hit?.let { transformPoint(headView, it.point) }
            val end = hitHead ?: scale(dirHead, FAR_DISTANCE)
            visuals.add(Visual(hand.isLeft, outline, tip, end, hitHead))
        }

        // Mão que saiu da câmera solta qualquer arrasto
        for ((key, st) in states) {
            if (key !in seen) {
                st.dragPanel = null
                st.pinching = false
            }
        }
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
     * Contorno em volta da mão, em coordenadas da imagem (x,y de 0 a 1), com a proporção corrigida.
     * Cada dedo vira um traço com dois lados (um para fora e outro para dentro), com ponta arredondada.
     * Os lados se ligam pelas bases (vales entre os dedos) e fecham no pulso.
     * Retorna pares x,y em sequência.
     */
    private fun buildOutline(xy: FloatArray, aspect: Float): FloatArray {
        fun px(i: Int) = xy[i * 2] * aspect
        fun py(i: Int) = xy[i * 2 + 1]

        val length = dist(px(0), py(0), px(9), py(9)).coerceAtLeast(1e-3f)
        val w = length * FINGER_HALF_WIDTH

        // Centro da palma, usado para saber qual lado de cada dedo fica para fora
        val cx = listOf(0, 5, 9, 13, 17).map { px(it) }.average().toFloat()
        val cy = listOf(0, 5, 9, 13, 17).map { py(it) }.average().toFloat()

        val chains = arrayOf(intArrayOf(1, 2, 3, 4), intArrayOf(5, 6, 7, 8), intArrayOf(9, 10, 11, 12),
            intArrayOf(13, 14, 15, 16), intArrayOf(17, 18, 19, 20))

        val out = ArrayList<Float>()
        fun add(x: Float, y: Float) { out.add(x); out.add(y) }

        // Pulso, um pouco para fora da mão
        val wx = px(0) - cx
        val wy = py(0) - cy
        val wl = dist(wx, wy, 0f, 0f).coerceAtLeast(1e-4f)
        val wristX = px(0) + wx / wl * w * 1.5f
        val wristY = py(0) + wy / wl * w * 1.5f
        add(wristX, wristY)

        // Para cada dedo: lado de fora (base→ponta), ponta, lado de dentro (ponta→base)
        for (chain in chains) {
            val base = chain[0]
            val tip = chain[chain.size - 1]
            var dxv = px(tip) - px(base)
            var dyv = py(tip) - py(base)
            val dl = dist(dxv, dyv, 0f, 0f).coerceAtLeast(1e-4f)
            dxv /= dl
            dyv /= dl
            // normal perpendicular ao dedo
            var nx = -dyv
            var ny = dxv
            // mantém a normal apontando para fora da palma
            val mx = chain.map { px(it) }.average().toFloat() - cx
            val my = chain.map { py(it) }.average().toFloat() - cy
            if (nx * mx + ny * my < 0f) { nx = -nx; ny = -ny }

            val outPts = ArrayList<FloatArray>()
            val inPts = ArrayList<FloatArray>()
            for ((k, j) in chain.withIndex()) {
                val taper = w * (1f - 0.25f * k / (chain.size - 1))
                outPts.add(floatArrayOf(px(j) + nx * taper, py(j) + ny * taper))
                inPts.add(floatArrayOf(px(j) - nx * taper, py(j) - ny * taper))
            }
            for (p in outPts) add(p[0], p[1])
            // ponta arredondada
            add(px(tip) + dxv * w * 0.95f, py(tip) + dyv * w * 0.95f)
            for (p in inPts.asReversed()) add(p[0], p[1])
        }

        // Ordem: pulso, polegar, indicador, médio, anelar, mindinho. O último ponto volta ao pulso.
        // Entre dois dedos, o lado de dentro de um liga direto ao lado de fora do seguinte (o vale).
        return out.toFloatArray()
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
        /** Meia largura do contorno de cada dedo, em relação ao tamanho da mão. */
        private const val FINGER_HALF_WIDTH = 0.12f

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
