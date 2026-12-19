package com.custom.tvlauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.AttributeSet
import android.widget.TextView

/** Облачко с хвостиком справа. Текст печатается по буквам, а размер облачка не прыгает. */
class BubbleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : TextView(context, attrs) {

    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(240, 255, 255, 255) }
    private val path = Path()
    private val rect = RectF()
    private val tail = 12f * d

    init {
        setTextColor(Color.parseColor("#4E2600"))
        textSize = 18f
        maxLines = 3
        maxWidth = (380f * d).toInt()
        val ph = (18f * d).toInt()
        val pv = (12f * d).toInt()
        setPadding(ph, pv, ph + tail.toInt(), pv)
    }

    /** Показывает первые n символов, остальные невидимы, но место под них занято. */
    fun setTyped(full: String, n: Int) {
        val s = SpannableString(full)
        if (n < full.length) {
            s.setSpan(
                ForegroundColorSpan(Color.TRANSPARENT),
                n, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        text = s
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pivotX = w.toFloat()
        pivotY = h / 2f
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val bodyR = w - tail
        val r = 18f * d
        rect.set(0f, 0f, bodyR, h)
        path.reset()
        path.addRoundRect(rect, r, r, Path.Direction.CW)
        path.moveTo(bodyR - 1f, h * 0.35f)
        path.lineTo(w, h * 0.5f)
        path.lineTo(bodyR - 1f, h * 0.65f)
        path.close()
        canvas.drawPath(path, fill)
        super.onDraw(canvas)
    }
}
