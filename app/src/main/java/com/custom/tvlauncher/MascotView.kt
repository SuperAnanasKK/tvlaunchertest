package com.custom.tvlauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Ананас-помощник: покачивается, моргает, следит глазами за выбором на экране,
 * подпрыгивает, когда начинает говорить, и шевелит ртом во время речи.
 */
class MascotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val bmp: Bitmap? = try {
        val o = BitmapFactory.Options().apply { inScaled = false }
        BitmapFactory.decodeResource(resources, R.drawable.pineapple, o)
    } catch (e: Throwable) {
        null
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dst = RectF()
    private val tmp = RectF()
    private val mouth = Path()
    private val hatPath = Path()
    private var hat = false
    private val rnd = Random()

    private val dark = Color.parseColor("#3B1D00")
    private val mouthDark = Color.parseColor("#5A1E00")

    private var talking = false
    private var lookX = 0f
    private var lookY = 0f
    private var curX = 0f
    private var curY = 0f
    private var t0 = System.nanoTime()
    private var hopStart = 0L
    private var nextBlink = 0L
    private var blinkStart = 0L

    fun setTalking(value: Boolean) {
        talking = value
    }

    /** x, y от -1 до 1: куда смотреть */
    fun lookAt(x: Float, y: Float) {
        lookX = x.coerceIn(-1f, 1f)
        lookY = y.coerceIn(-1f, 1f)
    }

    fun setHat(on: Boolean) {
        hat = on
        invalidate()
    }

    fun hop() {
        hopStart = System.nanoTime()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        t0 = System.nanoTime()
        nextBlink = t0 + 2_000_000_000L
    }

    private fun blinkFactor(now: Long): Float {
        if (now > nextBlink) {
            blinkStart = now
            nextBlink = now + (2500L + rnd.nextInt(3500)) * 1_000_000L
        }
        val p = (now - blinkStart) / 180_000_000f
        return if (p in 0f..1f) maxOf(abs(1f - 2f * p), 0.08f) else 1f
    }

    override fun onDraw(canvas: Canvas) {
        val b = bmp ?: return
        val now = System.nanoTime()
        val t = (now - t0) / 1e9f
        val d = resources.displayMetrics.density

        curX += (lookX - curX) * 0.18f
        curY += (lookY - curY) * 0.18f

        var h = height - 34f * d
        var w = h * b.width / b.height
        if (w > width - 8f * d) {
            w = width - 8f * d
            h = w * b.height / b.width
        }
        val bottom = height - 4f * d

        val bob = sin(t * 2.2f) * 2f * d
        var hop = 0f
        val hp = (now - hopStart) / 450_000_000f
        if (hopStart != 0L && hp in 0f..1f) {
            hop = -sin(hp * PI.toFloat()) * 14f * d
        }
        val sway = sin(t * 1.3f) * 2.5f
        val squash = if (talking) 0.03f * sin(t * 18f) else 0f

        canvas.save()
        canvas.translate(width / 2f, bottom + bob + hop)
        canvas.rotate(sway)
        canvas.scale(1f - squash, 1f + squash)
        dst.set(-w / 2f, -h, w / 2f, 0f)
        canvas.drawBitmap(b, null, dst, paint)
        drawFace(canvas, w, h, t, now, d)
        if (hat) drawHat(canvas, w, h)
        canvas.restore()

        if (isFocused) {
            stroke.color = Color.WHITE
            stroke.strokeWidth = 3f * d
            tmp.set(2f * d, 2f * d, width - 2f * d, height - 2f * d)
            canvas.drawRoundRect(tmp, 16f * d, 16f * d, stroke)
        }

        postInvalidateDelayed(33)
    }

    /** Шапка Деда Мороза набекрень на макушке */
    private fun drawHat(canvas: Canvas, w: Float, h: Float) {
        val d = resources.displayMetrics.density
        canvas.save()
        canvas.translate(w * 0.02f, -h * 0.90f)
        canvas.rotate(-12f)

        val bw = w * 0.52f
        val bh = maxOf(h * 0.05f, 5f * d)
        val ch = h * 0.17f

        hatPath.reset()
        hatPath.moveTo(-bw * 0.42f, 0f)
        hatPath.quadTo(-bw * 0.30f, -ch * 0.9f, bw * 0.28f, -ch)
        hatPath.quadTo(bw * 0.12f, -ch * 0.35f, bw * 0.42f, 0f)
        hatPath.close()
        fill.color = Color.rgb(211, 47, 47)
        canvas.drawPath(hatPath, fill)

        // белая оторочка и помпон
        fill.color = Color.WHITE
        stroke.color = Color.argb(160, 160, 160, 160)
        stroke.strokeWidth = 1f * d
        tmp.set(-bw / 2f, -bh / 2f, bw / 2f, bh / 2f)
        canvas.drawRoundRect(tmp, bh / 2f, bh / 2f, fill)
        canvas.drawRoundRect(tmp, bh / 2f, bh / 2f, stroke)
        canvas.drawCircle(bw * 0.28f, -ch, bh * 0.9f, fill)
        canvas.drawCircle(bw * 0.28f, -ch, bh * 0.9f, stroke)

        canvas.restore()
    }

    private fun drawFace(canvas: Canvas, w: Float, h: Float, t: Float, now: Long, d: Float) {
        val eyeY = -h * 0.32f
        val dx = w * 0.21f
        val r = w * 0.17f
        val blink = blinkFactor(now)

        // румянец
        fill.color = Color.argb(90, 255, 90, 80)
        canvas.drawCircle(-w * 0.31f, eyeY + h * 0.075f, w * 0.07f, fill)
        canvas.drawCircle(w * 0.31f, eyeY + h * 0.075f, w * 0.07f, fill)

        for (side in intArrayOf(-1, 1)) {
            val cx = side * dx
            if (blink < 0.25f) {
                stroke.color = dark
                stroke.strokeWidth = 2f * d
                canvas.drawLine(cx - r * 0.8f, eyeY, cx + r * 0.8f, eyeY, stroke)
            } else {
                fill.color = Color.WHITE
                tmp.set(cx - r, eyeY - r * blink, cx + r, eyeY + r * blink)
                canvas.drawOval(tmp, fill)
                stroke.color = dark
                stroke.strokeWidth = 1.4f * d
                canvas.drawOval(tmp, stroke)

                val pr = r * 0.52f
                val px = cx + curX * r * 0.36f
                val py = eyeY + curY * r * 0.30f * blink
                fill.color = dark
                tmp.set(px - pr, py - pr * blink, px + pr, py + pr * blink)
                canvas.drawOval(tmp, fill)
                fill.color = Color.WHITE
                canvas.drawCircle(px - pr * 0.3f, py - pr * 0.35f * blink, pr * 0.28f, fill)
            }
        }

        // рот
        val my = -h * 0.20f
        if (talking) {
            val open = 0.5f + 0.5f * sin(t * 16f)
            val mh = h * (0.015f + 0.05f * open)
            tmp.set(-w * 0.09f, my - mh, w * 0.09f, my + mh)
            fill.color = mouthDark
            canvas.drawOval(tmp, fill)
        } else {
            mouth.reset()
            mouth.moveTo(-w * 0.12f, my)
            mouth.quadTo(0f, my + h * 0.07f, w * 0.12f, my)
            stroke.color = dark
            stroke.strokeWidth = 2f * d
            canvas.drawPath(mouth, stroke)
        }
    }
}
