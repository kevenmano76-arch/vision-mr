package com.visionmr.app

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import com.google.cardboard.sdk.CardboardView
import com.google.cardboard.sdk.HeadTransform
import com.google.cardboard.sdk.Viewport
import com.visionmr.app.gl.CubeMesh
import com.visionmr.app.gl.GlUtils
import com.visionmr.app.gl.QuadMesh
import com.visionmr.app.gl.SphereMesh
import com.visionmr.app.hand.HandTracker
import com.visionmr.app.input.HandInteraction
import com.visionmr.app.scene.ForestScene
import com.visionmr.app.scene.SpaceScene
import com.visionmr.app.ui.Panel
import com.visionmr.app.ui.Ui
import javax.microedition.khronos.egl.EGLConfig
import kotlin.math.sqrt

/**
 * Renderer estéreo do Cardboard. Desenha, nesta ordem:
 *  1. o cenário "Espaço" (esfera ao redor do usuário);
 *  2. as janelas (texturas dos painéis, presas ao mundo);
 *  3. o esqueleto das mãos e a linha branca (presos à cabeça).
 */
class VrRenderer(private val ui: Ui) : CardboardView.Renderer {

    /** Mãos do último frame da câmera (escrito pela thread da câmera). */
    @Volatile
    var latestHands: List<HandTracker.Hand> = emptyList()

    /** Proporção largura/altura do frame da câmera (escrito pela thread da câmera). */
    @Volatile
    var frameAspect = 4f / 3f

    /** Último frame da câmera traseira (escrito pela thread da câmera). */
    @Volatile
    var latestFrame: Bitmap? = null

    @Volatile
    private var viewerClickPending = false

    /** Frame que já foi enviado para a textura da câmera (só usado na thread de render). */
    private var uploadedFrame: Bitmap? = null
    private var cameraTexture = 0

    private val headView = FloatArray(16)
    private val invHead = FloatArray(16)
    private val interaction = HandInteraction(ui)

    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val pe = FloatArray(16)
    private val tmp = FloatArray(16)

    private var texProgram = 0
    private var texPosAttr = 0
    private var texUvAttr = 0
    private var texMvpUniform = 0
    private var texTintUniform = 0
    private var texSamplerUniform = 0

    private var colorProgram = 0
    private var colorPosAttr = 0
    private var colorNormalAttr = 0
    private var colorMvpUniform = 0
    private var colorModelUniform = 0
    private var colorUniform = 0

    private lateinit var quad: QuadMesh
    private lateinit var sphere: SphereMesh
    private lateinit var cube: CubeMesh
    /** Texturas dos cenários: [0] Espaço, [1] Floresta. */
    private val skyTextures = IntArray(2)

    /** Chamado pelo botão do viewer Cardboard (thread de UI). */
    fun requestViewerClick() {
        viewerClickPending = true
    }

    override fun onSurfaceCreated(config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        texProgram = GlUtils.createProgram(TEX_VERTEX, TEX_FRAGMENT)
        texPosAttr = GLES20.glGetAttribLocation(texProgram, "a_Position")
        texUvAttr = GLES20.glGetAttribLocation(texProgram, "a_TexCoord")
        texMvpUniform = GLES20.glGetUniformLocation(texProgram, "u_MVP")
        texTintUniform = GLES20.glGetUniformLocation(texProgram, "u_Tint")
        texSamplerUniform = GLES20.glGetUniformLocation(texProgram, "u_Texture")

        colorProgram = GlUtils.createProgram(COLOR_VERTEX, COLOR_FRAGMENT)
        colorPosAttr = GLES20.glGetAttribLocation(colorProgram, "a_Position")
        colorNormalAttr = GLES20.glGetAttribLocation(colorProgram, "a_Normal")
        colorMvpUniform = GLES20.glGetUniformLocation(colorProgram, "u_MVP")
        colorModelUniform = GLES20.glGetUniformLocation(colorProgram, "u_Model")
        colorUniform = GLES20.glGetUniformLocation(colorProgram, "u_Color")

        quad = QuadMesh()
        sphere = SphereMesh(48, 24)
        cube = CubeMesh()

        skyTextures[0] = createTexture(SpaceScene.createSkyBitmap())
        skyTextures[1] = createTexture(ForestScene.createSkyBitmap())
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        // O SDK cuida do viewport de cada olho.
    }

    override fun onNewFrame(headTransform: HeadTransform) {
        headTransform.getHeadView(headView, 0)
        Matrix.invertM(invHead, 0, headView, 0)

        val hands = latestHands
        val aspect = frameAspect

        if (viewerClickPending) {
            viewerClickPending = false
            interaction.gazeClick(invHead)
        }
        interaction.update(hands, aspect, headView, invHead)

        // Câmera de fundo: envia o frame novo para a textura (só quando o cenário é a câmera)
        val frame = latestFrame
        if (ui.sceneIndex == Ui.SCENE_CAMERA && frame != null && frame !== uploadedFrame) {
            uploadedFrame = frame
            if (cameraTexture == 0) {
                cameraTexture = createTexture(frame)
            } else {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cameraTexture)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, frame, 0)
            }
        }

        ui.update(System.currentTimeMillis())
        for (panel in ui.allPanels()) {
            if (panel.dirty) {
                panel.render()
                uploadPanel(panel)
            }
        }
    }

    override fun onDrawEye(eye: CardboardView.Eye) {
        eye.applyHeadView(headView)
        val projection = eye.getPerspective(0.1f, 200f)
        val view = eye.getEyeView()
        val eyeFromHead = eye.getEyeFromHead()

        // Projeção * olho (sem a visão do mundo): usada pelo que acompanha a cabeça
        Matrix.multiplyMM(pe, 0, projection, 0, eyeFromHead, 0)

        // 1. Fundo: câmera do celular (presa à cabeça) ou cenário (sempre atrás de tudo)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        if (ui.sceneIndex == Ui.SCENE_CAMERA && cameraTexture != 0) {
            Matrix.setIdentityM(model, 0)
            // Quad da câmera: cobre o olho inteiro e usa o mesmo retângulo que o rastreio
            val tanY = 1f / projection[5]
            val tanX = 1f / projection[0]
            val eyeHalfH = CAMERA_DISTANCE * tanY
            val eyeHalfW = CAMERA_DISTANCE * tanX
            val a = frameAspect
            val halfH = maxOf(eyeHalfH, eyeHalfW / a)
            val halfW = halfH * a
            interaction.setPlane(halfW, halfH)
            Matrix.translateM(model, 0, 0f, 0f, -CAMERA_DISTANCE)
            Matrix.scaleM(model, 0, 2f * halfW, 2f * halfH, 1f)
            Matrix.multiplyMM(mvp, 0, pe, 0, model, 0)
            drawTexturedQuad(cameraTexture, mvp, WHITE)
        } else {
            val sky = if (ui.sceneIndex == Ui.SCENE_FOREST) skyTextures[1] else skyTextures[0]
            Matrix.setIdentityM(model, 0)
            Matrix.scaleM(model, 0, SKY_RADIUS, SKY_RADIUS, SKY_RADIUS)
            multiply3(projection, view, model)
            drawTexturedSphere(sky, mvp, WHITE)
        }
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        // 2. Janelas (mundo)
        for (panel in ui.allPanels()) {
            if (panel.texture == 0) continue
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, panel.cx, panel.cy, panel.z)
            Matrix.scaleM(model, 0, panel.width, panel.height, 1f)
            multiply3(projection, view, model)
            drawTexturedQuad(panel.texture, mvp, WHITE)
        }

        // 3. Mãos (presas à cabeça): contorno azul brilhante e linha branca
        for (hand in interaction.visuals) {
            // Contorno em volta da mão: brilho largo e transparente por trás, depois o traço fino
            for (loop in hand.outline) drawLoop(loop, OUTLINE_HALO_THICKNESS, OUTLINE_HALO_COLOR)
            for (loop in hand.outline) drawLoop(loop, OUTLINE_GLOW_THICKNESS, OUTLINE_GLOW_COLOR)
            for (loop in hand.outline) drawLoop(loop, OUTLINE_THICKNESS, OUTLINE_COLOR)

            // Bolinha: na mão (palma virada para longe) ou sobre a tela (palma virada para o menu)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, hand.cursor[0], hand.cursor[1], hand.cursor[2])
            val size = if (hand.onScreen) CURSOR_SCREEN_SIZE else CURSOR_HAND_SIZE
            Matrix.scaleM(model, 0, size, size, size)
            drawColorCube(pe, POINTER_COLOR)
        }
        GlUtils.checkGlError("onDrawEye")
    }

    /** Desenha uma linha do contorno: fechada dá a volta, aberta para no último ponto. */
    private fun drawLoop(loop: HandInteraction.Loop, thickness: Float, color: FloatArray) {
        val pts = loop.xyz
        val n = pts.size / 3
        val segments = if (loop.closed) n else n - 1
        for (i in 0 until segments) {
            val j = (i + 1) % n
            segmentModel(pts, i * 3, pts, j * 3, thickness, model)
            drawColorCube(pe, color)
        }
    }

    override fun onFinishFrame(viewport: Viewport) {
        // Nada a fazer aqui.
    }

    override fun onRendererShutdown() {
        if (texProgram != 0) GLES20.glDeleteProgram(texProgram)
        if (colorProgram != 0) GLES20.glDeleteProgram(colorProgram)
        texProgram = 0
        colorProgram = 0
    }

    /** mvp = projection * view * m */
    private fun multiply3(projection: FloatArray, view: FloatArray, m: FloatArray) {
        Matrix.multiplyMM(tmp, 0, view, 0, m, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, tmp, 0)
    }

    private fun drawTexturedQuad(texture: Int, matrix: FloatArray, tint: FloatArray) {
        GLES20.glUseProgram(texProgram)
        bindTexture(texture)
        GLES20.glUniformMatrix4fv(texMvpUniform, 1, false, matrix, 0)
        GLES20.glUniform4fv(texTintUniform, 1, tint, 0)
        quad.draw(texPosAttr, texUvAttr)
    }

    private fun drawTexturedSphere(texture: Int, matrix: FloatArray, tint: FloatArray) {
        GLES20.glUseProgram(texProgram)
        bindTexture(texture)
        GLES20.glUniformMatrix4fv(texMvpUniform, 1, false, matrix, 0)
        GLES20.glUniform4fv(texTintUniform, 1, tint, 0)
        sphere.draw(texPosAttr, texUvAttr)
    }

    private fun bindTexture(texture: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glUniform1i(texSamplerUniform, 0)
    }

    /** Desenha o cubo unitário com a matriz de modelo atual. `projection` = P * (view ou eyeFromHead). */
    private fun drawColorCube(projection: FloatArray, color: FloatArray) {
        GLES20.glUseProgram(colorProgram)
        // A matriz de modelo atual está em `model`; a MVP é projection * model.
        Matrix.multiplyMM(mvp, 0, projection, 0, model, 0)
        GLES20.glUniformMatrix4fv(colorMvpUniform, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(colorModelUniform, 1, false, model, 0)
        GLES20.glUniform4fv(colorUniform, 1, color, 0)
        cube.draw(colorPosAttr, colorNormalAttr)
    }

    /**
     * Monta em `out` a matriz de um cilindro fino (cubo esticado) entre os pontos a e b.
     * Usa a orientação completa, então funciona em 3D.
     */
    private fun segmentModel(
        pa: FloatArray, oa: Int,
        pb: FloatArray, ob: Int,
        thickness: Float,
        out: FloatArray,
    ) {
        val dx = pb[ob] - pa[oa]
        val dy = pb[ob + 1] - pa[oa + 1]
        val dz = pb[ob + 2] - pa[oa + 2]
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val d = floatArrayOf(dx / len, dy / len, dz / len)

        // Eixo lateral perpendicular a d
        val up = if (kotlin.math.abs(d[1]) > 0.9f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
        val side = normalize(cross(d, up))
        val top = cross(side, d)

        val mx = (pa[oa] + pb[ob]) / 2f
        val my = (pa[oa + 1] + pb[ob + 1]) / 2f
        val mz = (pa[oa + 2] + pb[ob + 2]) / 2f

        // Colunas: X = d * len, Y = side * thickness, Z = top * thickness, T = meio
        out[0] = d[0] * len; out[1] = d[1] * len; out[2] = d[2] * len; out[3] = 0f
        out[4] = side[0] * thickness; out[5] = side[1] * thickness; out[6] = side[2] * thickness; out[7] = 0f
        out[8] = top[0] * thickness; out[9] = top[1] * thickness; out[10] = top[2] * thickness; out[11] = 0f
        out[12] = mx; out[13] = my; out[14] = mz; out[15] = 1f
    }

    private fun createTexture(bitmap: android.graphics.Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return ids[0]
    }

    private fun uploadPanel(panel: Panel) {
        if (panel.texture == 0) {
            panel.texture = createTexture(panel.bitmap)
        } else {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, panel.texture)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, panel.bitmap, 0)
        }
    }

    companion object {
        private const val SKY_RADIUS = 60f

        /** Distância da câmera de fundo, na frente da cabeça (mesmo plano usado pelas mãos). */
        private const val CAMERA_DISTANCE = 2f
        private const val OUTLINE_THICKNESS = 0.0028f
        private const val OUTLINE_GLOW_THICKNESS = 0.011f
        private const val OUTLINE_HALO_THICKNESS = 0.026f
        /** Bolinha: na mão (um pouco menor) e sobre a tela (maior, para aparecer bem). */
        private const val CURSOR_HAND_SIZE = 0.045f
        private const val CURSOR_SCREEN_SIZE = 0.06f

        private val WHITE = floatArrayOf(1f, 1f, 1f, 1f)
        private val OUTLINE_COLOR = floatArrayOf(0.85f, 0.96f, 1f, 1f)
        private val OUTLINE_GLOW_COLOR = floatArrayOf(0.35f, 0.75f, 1f, 0.55f)
        private val OUTLINE_HALO_COLOR = floatArrayOf(0.1f, 0.45f, 1f, 0.18f)
        private val POINTER_COLOR = floatArrayOf(1f, 1f, 1f, 1f)

        private fun normalize(v: FloatArray): FloatArray {
            val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
            return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
        }

        private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0],
        )

        private const val TEX_VERTEX = """
            attribute vec3 a_Position;
            attribute vec2 a_TexCoord;
            uniform mat4 u_MVP;
            varying vec2 v_Tex;

            void main() {
                v_Tex = a_TexCoord;
                gl_Position = u_MVP * vec4(a_Position, 1.0);
            }
        """

        private const val TEX_FRAGMENT = """
            precision mediump float;
            uniform sampler2D u_Texture;
            uniform vec4 u_Tint;
            varying vec2 v_Tex;

            void main() {
                gl_FragColor = texture2D(u_Texture, v_Tex) * u_Tint;
            }
        """

        private const val COLOR_VERTEX = """
            attribute vec3 a_Position;
            attribute vec3 a_Normal;
            uniform mat4 u_MVP;
            uniform mat4 u_Model;
            varying float v_Light;

            void main() {
                vec3 n = normalize(mat3(u_Model) * a_Normal);
                float diffuse = max(dot(n, normalize(vec3(0.4, 1.0, 0.6))), 0.0);
                v_Light = 0.55 + 0.45 * diffuse;
                gl_Position = u_MVP * vec4(a_Position, 1.0);
            }
        """

        private const val COLOR_FRAGMENT = """
            precision mediump float;
            uniform vec4 u_Color;
            varying float v_Light;

            void main() {
                gl_FragColor = vec4(u_Color.rgb * v_Light, u_Color.a);
            }
        """
    }
}
