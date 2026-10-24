package com.visionmr.app.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.random.Random

/**
 * Cenário "Floresta": céu claro, chão verde e pinheiros ao redor.
 * Gerado uma vez como imagem equiretangular (2:1), igual ao Espaço.
 */
object ForestScene {

    fun createSkyBitmap(width: Int = 2048, height: Int = 1024): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()
        val horizon = h * 0.5f

        // Céu: azul no alto, mais claro perto do horizonte
        paint.shader = LinearGradient(
            0f, 0f, 0f, horizon,
            intArrayOf(Color.rgb(60, 130, 210), Color.rgb(190, 225, 240)),
            null,
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w, horizon, paint)

        // Chão: verde perto do horizonte, mais escuro embaixo
        paint.shader = LinearGradient(
            0f, horizon, 0f, h,
            intArrayOf(Color.rgb(80, 130, 60), Color.rgb(30, 60, 25)),
            null,
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, horizon, w, h, paint)
        paint.shader = null

        // Sol
        paint.color = Color.argb(180, 255, 245, 210)
        c.drawCircle(w * 0.72f, h * 0.22f, h * 0.05f, paint)

        val rnd = Random(42)

        // Árvores do fundo (mais claras, menores)
        repeat(140) {
            val x = rnd.nextFloat() * w
            val treeH = h * (0.08f + rnd.nextFloat() * 0.10f)
            val base = horizon + rnd.nextFloat() * h * 0.01f
            paint.color = Color.rgb(40 + rnd.nextInt(20), 85 + rnd.nextInt(25), 75 + rnd.nextInt(20))
            drawPine(c, paint, x, base, treeH)
        }

        // Árvores da frente (mais escuras, maiores)
        repeat(90) {
            val x = rnd.nextFloat() * w
            val treeH = h * (0.18f + rnd.nextFloat() * 0.18f)
            val base = horizon + h * (0.03f + rnd.nextFloat() * 0.08f)
            paint.color = Color.rgb(12 + rnd.nextInt(15), 55 + rnd.nextInt(25), 22 + rnd.nextInt(15))
            drawPine(c, paint, x, base, treeH)
        }

        return bitmap
    }

    /** Pinheiro: triângulo com um tronco embaixo. */
    private fun drawPine(c: Canvas, paint: Paint, x: Float, base: Float, height: Float) {
        val halfW = height * 0.28f
        val path = Path().apply {
            moveTo(x, base - height)
            lineTo(x - halfW, base)
            lineTo(x + halfW, base)
            close()
        }
        paint.style = Paint.Style.FILL
        c.drawPath(path, paint)
        paint.color = Color.rgb(60, 40, 25)
        c.drawRect(RectF(x - height * 0.03f, base, x + height * 0.03f, base + height * 0.06f), paint)
    }
}
