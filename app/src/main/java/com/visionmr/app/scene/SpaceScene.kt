package com.visionmr.app.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.random.Random

/**
 * Cenário "Espaço": céu estrelado com a Lua e Saturno.
 * É gerado uma vez como imagem equiretangular (2:1) e aplicado numa esfera ao redor do usuário.
 */
object SpaceScene {

    fun createSkyBitmap(width: Int = 2048, height: Int = 1024): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = width.toFloat()
        val h = height.toFloat()

        // Céu: do azul escuro no zênite ao preto no horizonte inferior
        paint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Color.rgb(4, 6, 20), Color.rgb(12, 16, 44), Color.rgb(2, 2, 8)),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Nebulosa suave
        paint.shader = RadialGradient(
            w * 0.45f, h * 0.35f, w * 0.25f,
            Color.argb(70, 90, 60, 160), Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Estrelas (seed fixa para o cenário ser sempre igual)
        val random = Random(7)
        repeat(2600) {
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h
            val r = 0.6f + random.nextFloat() * 1.8f
            val alpha = 120 + random.nextInt(136)
            paint.color = Color.argb(alpha, 255, 255, 255)
            c.drawCircle(x, y, r, paint)
        }

        drawMoon(c, paint, x = w * 0.22f, y = h * 0.32f, radius = 110f)
        drawSaturn(c, paint, x = w * 0.74f, y = h * 0.62f, radius = 88f)

        return bitmap
    }

    private fun drawMoon(c: Canvas, paint: Paint, x: Float, y: Float, radius: Float) {
        // Brilho ao redor
        paint.shader = RadialGradient(
            x, y, radius * 3.2f,
            Color.argb(90, 200, 210, 255), Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(x, y, radius * 3.2f, paint)
        paint.shader = null

        // Disco lunar com sombra em um lado
        paint.shader = RadialGradient(
            x - radius * 0.3f, y - radius * 0.3f, radius * 1.6f,
            intArrayOf(Color.rgb(245, 245, 240), Color.rgb(170, 172, 180), Color.rgb(90, 92, 100)),
            floatArrayOf(0f, 0.7f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(x, y, radius, paint)
        paint.shader = null

        // Crateras
        paint.color = Color.argb(70, 80, 80, 90)
        c.drawCircle(x - radius * 0.35f, y - radius * 0.2f, radius * 0.22f, paint)
        c.drawCircle(x + radius * 0.3f, y + radius * 0.1f, radius * 0.16f, paint)
        c.drawCircle(x + radius * 0.05f, y + radius * 0.5f, radius * 0.12f, paint)
        c.drawCircle(x - radius * 0.2f, y + radius * 0.45f, radius * 0.08f, paint)
    }

    private fun drawSaturn(c: Canvas, paint: Paint, x: Float, y: Float, radius: Float) {
        val ringRect = RectF(x - radius * 2.1f, y - radius * 0.55f, x + radius * 2.1f, y + radius * 0.55f)

        // Anel de trás (acima do planeta)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * 0.22f
        paint.color = Color.argb(150, 210, 190, 150)
        c.save()
        c.rotate(-18f, x, y)
        c.clipRect(x - radius * 3f, y - radius * 3f, x + radius * 3f, y)
        c.drawOval(ringRect, paint)
        c.restore()

        // Planeta com faixas
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(
            0f, y - radius, 0f, y + radius,
            intArrayOf(Color.rgb(236, 214, 170), Color.rgb(196, 160, 110), Color.rgb(225, 200, 150), Color.rgb(170, 130, 90)),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        c.drawCircle(x, y, radius, paint)
        paint.shader = null

        // Anel da frente (abaixo do planeta)
        paint.style = Paint.Style.STROKE
        paint.color = Color.argb(190, 225, 205, 165)
        c.save()
        c.rotate(-18f, x, y)
        c.clipRect(x - radius * 3f, y, x + radius * 3f, y + radius * 3f)
        c.drawOval(ringRect, paint)
        c.restore()
        paint.style = Paint.Style.FILL
    }
}
