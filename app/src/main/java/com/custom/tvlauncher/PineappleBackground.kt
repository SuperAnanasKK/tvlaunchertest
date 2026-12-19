package com.custom.tvlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Живой фон: плавающие световые пятна + украшения в три слоя глубины
 * (ананасы или пузырьки). Сдвиг зависит от фокуса пульта (setParallax).
 */
class PineappleBackground @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private class Item(val nx: Float, val ny: Float, val rot: Float, val phase: Float, val layer: Int)
    private class Layer(val heightDp: Float, val alpha: Int, val depth: Float, val count: Int)

    private val layers = listOf(
        Layer(34f, 80, 0.25f, 10),
        Layer(52f, 120, 0.55f, 8),
        Layer(78f, 170, 1.0f, 5)
    )

    private val bmp: Bitmap? = try {
        val o = BitmapFactory.Options().apply { inScaled = false }
        BitmapFactory.decodeResource(resources, R.drawable.pineapple, o)
    } catch (e: Throwable) {
        null
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val items = ArrayList<Item>()

    private var mode = 0
    private var densityLevel = 1
    private var glowColor = Color.argb(100, 255, 255, 255)
    private var glowShader: Shader? = null
    private var glowRadius = 0f

    private var targetX = 0f
    private var targetY = 0f
    private var curX = 0f
    private var curY = 0f
    private var last = 0L
    private var start = 0L

    init {
        circlePaint.color = Color.WHITE
        build()
    }

    private fun build() {
        items.clear()
        val mult = when (densityLevel) {
            0 -> 0.5f
            2 -> 1.7f
            else -> 1f
        }
        val rnd = Random(42)
        for ((li, layer) in layers.withIndex()) {
            val n = maxOf(1, (layer.count * mult).roundToInt())
            for (i in 0 until n) {
                val nx = (i + rnd.nextFloat() * 0.8f) / n
                val ny = (i * 0.37f + li * 0.21f + rnd.nextFloat() * 0.2f) % 1f
                val rot = rnd.nextFloat() * 50f - 25f
                val phase = rnd.nextFloat() * 6.28f
                items.add(Item(nx, ny, rot, phase, li))
            }
        }
    }

    /** m: 0 - ананасы, 1 - пузырьки, 2 - ничего; density: 0..2 */
    fun setDecor(m: Int, density: Int) {
        mode = m
        densityLevel = density
        build()
        invalidate()
    }

    fun setGlowColor(c: Int) {
        glowColor = c
        glowShader = null
        invalidate()
    }

    /** px, py от -1 до 1: где находится фокус на экране */
    fun setParallax(px: Float, py: Float) {
        targetX = px
        targetY = py
    }

    private fun wrap(v: Float, span: Float): Float {
        val m = v % span
        return if (m < 0) m + span else m
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        last = 0L
        start = System.nanoTime()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        glowShader = null
    }

    private fun drawBlob(canvas: Canvas, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.drawCircle(0f, 0f, glowRadius, glowPaint)
        canvas.restore()
    }

    private fun drawGlow(canvas: Canvas, t: Float, w: Float, h: Float, d: Float) {
        if (w <= 0f || h <= 0f) return
        if (glowShader == null) {
            glowRadius = maxOf(w, h) * 0.45f
            val s = RadialGradient(
                0f, 0f, glowRadius,
                glowColor, glowColor and 0x00FFFFFF,
                Shader.TileMode.CLAMP
            )
            glowShader = s
            glowPaint.shader = s
        }
        val p = 18f * d
        drawBlob(
            canvas,
            w * (0.3f + 0.2f * sin(t * 0.12f)) - curX * p,
            h * (0.35f + 0.2f * cos(t * 0.10f)) - curY * p
        )
        drawBlob(
            canvas,
            w * (0.75f + 0.15f * cos(t * 0.09f)) - curX * p,
            h * (0.7f + 0.15f * sin(t * 0.11f)) - curY * p
        )
    }

    override fun onDraw(canvas: Canvas) {
        if (mode == 2) return

        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.1f)
        last = now

        val k = 1f - exp(-dt * 3.5f)
        curX += (targetX - curX) * k
        curY += (targetY - curY) * k

        val t = (now - start) / 1e9f
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        val maxShift = 160f * d

        drawGlow(canvas, t, w, h, d)

        val b = bmp
        for ((li, layer) in layers.withIndex()) {
            var scale = 1f
            var padX = layer.heightDp * d
            var padY = padX
            if (mode == 0) {
                if (b == null) continue
                scale = layer.heightDp * d / b.height
                padX = b.width * scale
                padY = b.height * scale
            }
            val spanX = w + 2 * padX
            val spanY = h + 2 * padY
            paint.alpha = layer.alpha
            circlePaint.alpha = layer.alpha / 2

            for (item in items) {
                if (item.layer != li) continue
                val bob = sin(t * 0.6f + item.phase) * 8f * d * layer.depth
                val sx = item.nx * w - curX * layer.depth * maxShift
                val sy = item.ny * h - curY * layer.depth * maxShift * 0.6f + bob
                val x = wrap(sx + padX, spanX) - padX
                val y = wrap(sy + padY, spanY) - padY

                if (mode == 0 && b != null) {
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(item.rot + sin(t * 0.5f + item.phase) * 6f)
                    canvas.scale(scale, scale)
                    canvas.drawBitmap(b, -b.width / 2f, -b.height / 2f, paint)
                    canvas.restore()
                } else if (mode == 1) {
                    val base = layer.heightDp * d * 0.4f
                    val size = 0.6f + 0.4f * (item.phase / 6.28f)
                    val r = base * size * (1f + 0.08f * sin(t * 0.8f + item.phase))
                    canvas.drawCircle(x, y, r, circlePaint)
                }
            }
        }
        postInvalidateDelayed(33)
    }
}
