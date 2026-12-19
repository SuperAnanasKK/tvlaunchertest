package com.custom.tvlauncher

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private var items: List<AppInfo>,
    private val onClick: (AppInfo) -> Unit,
    private val onLongClick: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    private var theme: LauncherTheme = Themes.all[0]
    private var intro = false
    private val handler = Handler(Looper.getMainLooper())

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val card: View = v.findViewById(R.id.card)
        val banner: ImageView = v.findViewById(R.id.banner)
        val label: TextView = v.findViewById(R.id.label)
    }

    fun setTheme(t: LauncherTheme) {
        theme = t
        notifyDataSetChanged()
    }

    fun submit(list: List<AppInfo>, playIntro: Boolean) {
        items = list
        intro = playIntro
        notifyDataSetChanged()
        if (playIntro) {
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({ intro = false }, 1500)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    private fun cardBackground(t: LauncherTheme, d: Float): StateListDrawable {
        fun rect(fill: Int, strokeW: Int, strokeC: Int): GradientDrawable {
            val g = GradientDrawable()
            g.shape = GradientDrawable.RECTANGLE
            g.cornerRadius = 16f * d
            g.setColor(fill)
            if (strokeW > 0) g.setStroke(strokeW, strokeC)
            return g
        }
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), rect(t.cardFocus, (3 * d).toInt(), t.stroke))
        s.addState(intArrayOf(), rect(t.card, 0, 0))
        return s
    }

    override fun onBindViewHolder(h: VH, position: Int) {
        val app = items[position]
        val t = theme
        val d = h.card.resources.displayMetrics.density

        h.banner.setImageDrawable(app.banner)
        h.label.text = app.label
        h.label.setTextColor(t.text)
        h.card.background = cardBackground(t, d)

        // появление плиток по очереди
        val root = h.itemView
        root.animate().cancel()
        if (intro) {
            root.alpha = 0f
            root.translationY = 80f
            root.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(420)
                .setStartDelay(minOf(position * 45L, 700L))
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            root.alpha = 1f
            root.translationY = 0f
        }

        h.card.isFocusable = true
        h.card.isFocusableInTouchMode = false

        // нажатие: плитка «продавливается», потом открывается приложение
        h.card.setOnClickListener { v ->
            v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90).withEndAction {
                onClick(app)
                val s = if (v.isFocused) 1.12f else 1f
                v.animate().scaleX(s).scaleY(s).setDuration(160).start()
            }.start()
        }
        h.card.setOnLongClickListener {
            if (app.canManage) {
                onLongClick(app)
                true
            } else false
        }
        h.card.setOnFocusChangeListener { v, focused ->
            val s = if (focused) 1.12f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(160).start()
            v.elevation = if (focused) 24f else 0f
            h.label.isSelected = focused
        }
    }
}
