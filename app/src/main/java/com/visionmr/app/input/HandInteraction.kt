package com.visionmr.app.input

import android.opengl.Matrix
import com.visionmr.app.hand.HandTracker
import com.visionmr.app.ui.Panel
import com.visionmr.app.ui.Ui
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Converte as 21 posições de cada mão (da câmera) em:
 *  - esqueleto desenhado na frente do usuário;
 *  - um raio (linha branca) a partir do dedo indicador;
 *  - clique quando o polegar e o indicador se encontram (pinça);
 *  - arrasto de janelas pela barra branca de baixo.
 *
 * Tudo roda na thread de render.
 */
class HandInteraction(private val ui: Ui) {

    /** Dados de uma mão para o renderer. Todos os pontos estão no espaço da cabeça. */
    class Visual(
        val isLeft: Boolean,
        val joints: FloatArray,   // 21 pontos x 3 floats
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
                toHead(xy[j * 2], xy[j * 2 + 1], aspect, joints, j * 3)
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

            // Início da pinça = clique (ou início de arrasto na barra branca)
            if (pinchNow && !st.pinching && hit != null) {
                val index = hit.panel.hitTestButton(hit.u, hit.v)
                if (index >= 0) {
                    // Pinça em cima de um botão: clica
                    hit.panel.buttons[index].onClick()
                } else {
                    // Pinça na janela fora dos botões (inclusive na barra branca): arrasta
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

            // Dados para desenhar o esqueleto e a linha branca
            val hitHead = hit?.let { transformPoint(headView, it.point) }
            val end = hitHead ?: scale(dirHead, FAR_DISTANCE)
            visuals.add(Visual(hand.isLeft, joints, tip, end, hitHead))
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

    /** Converte um ponto normalizado da câmera (0..1) para o plano à frente da cabeça. */
    private fun toHead(x: Float, y: Float, aspect: Float, out: FloatArray, offset: Int) {
        val halfH = PLANE_DISTANCE * HALF_TAN
        val halfW = halfH * aspect
        out[offset] = (x - 0.5f) * 2f * halfW
        out[offset + 1] = -(y - 0.5f) * 2f * halfH
        out[offset + 2] = -PLANE_DISTANCE
    }

    companion object {
        /** Distância do plano onde a mão é desenhada, em metros. */
        const val PLANE_DISTANCE = 2f
        /** tan(30°): metade do campo de visão vertical de 60°. */
        private val HALF_TAN = tan(Math.toRadians(30.0)).toFloat()
        private const val PINCH_ON = 0.055f
        private const val PINCH_OFF = 0.085f
        private const val FAR_DISTANCE = 6f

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
