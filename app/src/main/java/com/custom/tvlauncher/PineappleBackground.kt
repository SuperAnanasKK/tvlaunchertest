package com.custom.tvlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RectF
import android.net.Uri
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
 * В новогодний период добавляются снег и гирлянда.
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
    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bulbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wirePath = Path()
    private val items = ArrayList<Item>()

    private val bulbColors = intArrayOf(
        Color.rgb(255, 64, 64),
        Color.rgb(255, 214, 0),
        Color.rgb(76, 217, 100),
        Color.rgb(64, 156, 255)
    )

    // снежинки
    private val flakeCount = 80
    private val flX = FloatArray(flakeCount)
    private val flY = FloatArray(flakeCount)
    private val flSize = FloatArray(flakeCount)
    private val flSpeed = FloatArray(flakeCount)
    private val flPhase = FloatArray(flakeCount)
    private var flakesReady = false

    private var mode = 0
    private var densityLevel = 1
    private var festive = false
    private var economy = false
    private var wallpaper: Bitmap? = null
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wallpaperPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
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
        snowPaint.color = Color.WHITE
        wirePaint.style = Paint.Style.STROKE
        wirePaint.strokeCap = Paint.Cap.ROUND
        wirePaint.color = Color.argb(200, 30, 30, 30)

        val fr = Random(7)
        for (i in 0 until flakeCount) {
            flX[i] = fr.nextFloat()
            flSize[i] = 1.2f + fr.nextFloat() * 2.6f
            flSpeed[i] = 18f + flSize[i] * 10f + fr.nextFloat() * 8f
            flPhase[i] = fr.nextFloat() * 6.28f
        }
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

    fun setEconomy(on: Boolean) { economy = on; if (on) { mode = 2; densityLevel = 0 }; invalidate() }

    fun setWallpaper(value: String?) {
        wallpaper = try {
            if (value.isNullOrBlank()) null else {
                val uri = Uri.parse(value)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val sample = maxOf(1, maxOf(bounds.outWidth / 1920, bounds.outHeight / 1080))
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }
        } catch (_: Throwable) { null }
        invalidate()
    }

    /** Новогоднее оформление: снег и гирлянда */
    fun setFestive(on: Boolean) {
        festive = on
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
        flakesReady = false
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

    private fun drawDecor(canvas: Canvas, t: Float, w: Float, h: Float, d: Float) {
        val maxShift = 160f * d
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
    }

    private fun drawSnow(canvas: Canvas, dt: Float, t: Float, w: Float, h: Float, d: Float) {
        if (h <= 0f) return
        if (!flakesReady) {
            val r = Random(11)
            for (i in 0 until flakeCount) flY[i] = r.nextFloat() * h
            flakesReady = true
        }
        for (i in 0 until flakeCount) {
            flY[i] += flSpeed[i] * d * dt
            if (flY[i] > h + 10f * d) flY[i] = -10f * d
            val depth = flSize[i] / 3.8f
            val sx = flX[i] * w + sin(t * 0.7f + flPhase[i]) * 16f * d - curX * depth * 70f * d
            val x = wrap(sx + 10f * d, w + 20f * d) - 10f * d
            snowPaint.alpha = (120 + 110 * depth).toInt().coerceIn(0, 255)
            canvas.drawCircle(x, flY[i], flSize[i] * d, snowPaint)
        }
    }

    private fun drawGarland(canvas: Canvas, t: Float, w: Float, d: Float) {
        val step = 64f * d
        val sag = 22f * d
        wirePaint.strokeWidth = 1.6f * d
        var idx = 0
        var x0 = -8f * d
        while (x0 < w) {
            wirePath.reset()
            wirePath.moveTo(x0, 0f)
            wirePath.quadTo(x0 + step / 2f, sag, x0 + step, 0f)
            canvas.drawPath(wirePath, wirePaint)
            for (k in 1..2) {
                val tt = k / 3f
                val bx = x0 + tt * step
                val by = 2f * (1f - tt) * tt * sag + 7f * d
                val a = (150 + 105 * sin(t * 2.2f + idx * 1.7f)).toInt().coerceIn(40, 255)
                bulbPaint.color = bulbColors[idx % bulbColors.size]
                bulbPaint.alpha = a / 3
                canvas.drawCircle(bx, by, 8f * d, bulbPaint)
                bulbPaint.alpha = a
                canvas.drawCircle(bx, by, 4.2f * d, bulbPaint)
                idx++
            }
            x0 += step
        }
    }

    override fun onDraw(canvas: Canvas) {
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

        val wall = wallpaper
        if (wall != null && w > 0f && h > 0f) {
            val scale = maxOf(w / wall.width, h / wall.height)
            val sw = wall.width * scale; val sh = wall.height * scale
            val dst = RectF((w-sw)/2f, (h-sh)/2f, (w+sw)/2f, (h+sh)/2f)
            canvas.drawBitmap(wall, null, dst, wallpaperPaint)
            shadePaint.color = Color.argb(142, 0, 0, 0); canvas.drawRect(0f,0f,w,h,shadePaint)
        } else {
            canvas.drawColor(Color.rgb(17,19,22))
            drawGlow(canvas, t, w, h, d)
            if (mode != 2 && !economy) drawDecor(canvas, t, w, h, d)
        }
        // Мягкая виньетка сохраняет читаемость по краям большого экрана.
        shadePaint.shader = android.graphics.RadialGradient(w/2f,h/2f,maxOf(w,h)*0.78f, intArrayOf(Color.TRANSPARENT, Color.argb(105,0,0,0)), null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,w,h,shadePaint); shadePaint.shader = null
        if (festive && !economy) {
            drawSnow(canvas, dt, t, w, h, d)
            drawGarland(canvas, t, w, d)
        }
        if (!economy) postInvalidateDelayed(40)
    }
}
