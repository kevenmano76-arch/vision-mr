package com.visionmr.app

import android.graphics.Color
import android.opengl.GLES20
import android.opengl.Matrix
import android.util.Log
import com.google.cardboard.sdk.CardboardView
import com.google.cardboard.sdk.HeadTransform
import com.google.cardboard.sdk.Viewport
import com.visionmr.app.gl.CubeMesh
import com.visionmr.app.gl.GlUtils
import javax.microedition.khronos.egl.EGLConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Renderer da cena de VR. Coloca cubos coloridos ao redor do usuário.
 * Olhe para um cubo (ele fica mais claro) e aperte o botão do viewer para "coletá-lo".
 */
class VrRenderer : CardboardView.Renderer {

    private class Target(
        val position: FloatArray,
        val direction: FloatArray, // vetor unitário apontando da origem para o cubo
        val size: Float,
        val color: FloatArray,
    ) {
        var collected = false
    }

    private val random = Random(42)
    private val targets: List<Target> = createTargets(TARGET_COUNT)

    // Estado atualizado no render thread
    private val headView = FloatArray(16)
    private val forward = FloatArray(3)
    private var gazedIndex = -1
    private var score = 0
    private var startNs = System.nanoTime()

    // Matrizes temporárias (evita alocar a cada frame)
    private val model = FloatArray(16)
    private val modelView = FloatArray(16)
    private val mvp = FloatArray(16)

    private var program = 0
    private var positionAttr = 0
    private var normalAttr = 0
    private var mvpUniform = 0
    private var modelUniform = 0
    private var colorUniform = 0
    private var mesh: CubeMesh? = null

    /** Marcado pela thread de UI quando o botão do viewer é pressionado. */
    @Volatile
    private var triggerPending = false

    fun onTrigger() {
        triggerPending = true
    }

    override fun onSurfaceCreated(config: EGLConfig?) {
        GLES20.glClearColor(0.03f, 0.05f, 0.10f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        program = GlUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionAttr = GLES20.glGetAttribLocation(program, "a_Position")
        normalAttr = GLES20.glGetAttribLocation(program, "a_Normal")
        mvpUniform = GLES20.glGetUniformLocation(program, "u_MVP")
        modelUniform = GLES20.glGetUniformLocation(program, "u_Model")
        colorUniform = GLES20.glGetUniformLocation(program, "u_Color")
        mesh = CubeMesh()
        startNs = System.nanoTime()
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        // O SDK cuida do viewport de cada olho.
    }

    override fun onNewFrame(headTransform: HeadTransform) {
        headTransform.getHeadView(headView, 0)
        headTransform.getForwardVector(forward, 0)

        gazedIndex = findGazedTarget()

        if (triggerPending) {
            triggerPending = false
            if (gazedIndex >= 0) {
                targets[gazedIndex].collected = true
                score++
                Log.i(TAG, "Coletados: $score/${targets.size}")
                gazedIndex = -1
            }
        }
    }

    override fun onDrawEye(eye: CardboardView.Eye) {
        val mesh = mesh ?: return
        GLES20.glUseProgram(program)

        // view = eyeFromHead * headView (matriz de visão de cada olho)
        eye.applyHeadView(headView)
        val projection = eye.getPerspective(0.1f, 100f)
        val view = eye.getEyeView()
        val time = (System.nanoTime() - startNs) / 1_000_000_000f

        // Chão
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, -FLOOR_Y, 0f)
        Matrix.scaleM(model, 0, 40f, 0.02f, 40f)
        drawMesh(mesh, projection, view, FLOOR_COLOR)

        // Alvos
        for ((i, target) in targets.withIndex()) {
            if (target.collected) continue
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, target.position[0], target.position[1], target.position[2])
            Matrix.rotateM(model, 0, time * 40f + i * 17f, 0.3f, 1f, 0f)
            Matrix.scaleM(model, 0, target.size, target.size, target.size)

            val color = if (i == gazedIndex) {
                floatArrayOf(
                    minOf(1f, target.color[0] * 1.6f),
                    minOf(1f, target.color[1] * 1.6f),
                    minOf(1f, target.color[2] * 1.6f),
                    1f,
                )
            } else {
                target.color
            }
            drawMesh(mesh, projection, view, color)
        }
        GlUtils.checkGlError("onDrawEye")
    }

    override fun onFinishFrame(viewport: Viewport) {
        // Nada a fazer neste exemplo.
    }

    override fun onRendererShutdown() {
        if (program != 0) GLES20.glDeleteProgram(program)
        program = 0
    }

    private fun drawMesh(mesh: CubeMesh, projection: FloatArray, view: FloatArray, color: FloatArray) {
        Matrix.multiplyMM(modelView, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, modelView, 0)
        GLES20.glUniformMatrix4fv(mvpUniform, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(modelUniform, 1, false, model, 0)
        GLES20.glUniform4fv(colorUniform, 1, color, 0)
        mesh.draw(positionAttr, normalAttr)
    }

    /** Retorna o índice do alvo mais próximo do centro do olhar, ou -1. */
    private fun findGazedTarget(): Int {
        var best = -1
        var bestDot = GAZE_COS
        for ((i, target) in targets.withIndex()) {
            if (target.collected) continue
            val dot = forward[0] * target.direction[0] +
                    forward[1] * target.direction[1] +
                    forward[2] * target.direction[2]
            if (dot > bestDot) {
                bestDot = dot
                best = i
            }
        }
        return best
    }

    private fun createTargets(count: Int): List<Target> = List(count) {
        val theta = random.nextFloat() * 2f * PI.toFloat()
        val distance = 3f + random.nextFloat() * 5f
        val x = distance * sin(theta)
        val y = -0.8f + random.nextFloat() * 2.0f
        val z = -distance * cos(theta)

        val length = sqrt(x * x + y * y + z * z)
        val hue = random.nextFloat() * 360f
        val rgb = Color.HSVToColor(floatArrayOf(hue, 0.7f, 1f))

        Target(
            position = floatArrayOf(x, y, z),
            direction = floatArrayOf(x / length, y / length, z / length),
            size = 0.25f + random.nextFloat() * 0.25f,
            color = floatArrayOf(
                Color.red(rgb) / 255f,
                Color.green(rgb) / 255f,
                Color.blue(rgb) / 255f,
                1f,
            ),
        )
    }

    companion object {
        private const val TAG = "VrRenderer"
        private const val TARGET_COUNT = 40
        private const val FLOOR_Y = 1.6f
        private val FLOOR_COLOR = floatArrayOf(0.12f, 0.14f, 0.18f, 1f)
        /** cos(10°): alvos dentro de 10° do centro do olhar são "mirados". */
        private val GAZE_COS = kotlin.math.cos(Math.toRadians(10.0)).toFloat()

        private const val VERTEX_SHADER = """
            attribute vec3 a_Position;
            attribute vec3 a_Normal;
            uniform mat4 u_MVP;
            uniform mat4 u_Model;
            varying float v_Light;

            void main() {
                vec3 n = normalize(mat3(u_Model) * a_Normal);
                float diffuse = max(dot(n, normalize(vec3(0.4, 1.0, 0.6))), 0.0);
                v_Light = 0.35 + 0.65 * diffuse;
                gl_Position = u_MVP * vec4(a_Position, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 u_Color;
            varying float v_Light;

            void main() {
                gl_FragColor = vec4(u_Color.rgb * v_Light, u_Color.a);
            }
        """
    }
}
