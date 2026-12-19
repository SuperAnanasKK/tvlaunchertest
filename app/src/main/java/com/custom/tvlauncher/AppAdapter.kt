package com.custom.tvlauncher

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.palette.graphics.Palette
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private var items: List<AppInfo>,
    private val onClick: (AppInfo) -> Unit,
    private val onLongClick: (AppInfo) -> Unit,
    private val onFocusedColor: (Int) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {
    private var theme: LauncherTheme = Themes.all[0]
    private var intro = false
    private val handler = Handler(Looper.getMainLooper())
    private var lastFocus = -1
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val card: View = v.findViewById(R.id.card)
        val banner: ImageView = v.findViewById(R.id.banner)
        val label: TextView = v.findViewById(R.id.label)
        val shine: View = v.findViewById(R.id.shine)
    }
    fun setTheme(t: LauncherTheme) { theme = t; notifyDataSetChanged() }
    fun submit(list: List<AppInfo>, playIntro: Boolean) {
        items = list; intro = playIntro; notifyDataSetChanged()
        if (playIntro) { handler.removeCallbacksAndMessages(null); handler.postDelayed({ intro = false }, 1500) }
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))
    override fun getItemCount() = items.size
    private fun cardBackground(t: LauncherTheme, d: Float): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE; cornerRadius = 19f*d; setColor(t.card)
    }
    override fun onBindViewHolder(h: VH, position: Int) {
        val app = items[position]; val t = theme; val d = h.card.resources.displayMetrics.density
        h.banner.setImageDrawable(app.banner); h.label.text = app.label; h.label.setTextColor(t.text)
        h.card.background = cardBackground(t,d)
        h.card.foreground = GradientDrawable().apply { shape=GradientDrawable.RECTANGLE; cornerRadius=19f*d; setStroke((1*d).toInt().coerceAtLeast(1), Color.argb(0,255,255,255)) }
        val root=h.itemView; root.animate().cancel()
        if (intro) { root.alpha=0f; root.translationY=48f*d; root.animate().alpha(1f).translationY(0f).setDuration(460).setStartDelay((kotlin.math.abs(position-lastFocus)*28L).coerceAtMost(520L)).setInterpolator(DecelerateInterpolator()).start() }
        else { root.alpha=1f; root.translationY=0f }
        h.card.isFocusable=true; h.card.isFocusableInTouchMode=false
        h.label.alpha=0.62f
        h.shine.alpha=0f
        h.card.setOnClickListener { v ->
            v.animate().scaleX(1.10f).scaleY(1.10f).alpha(0.35f).setDuration(190).withEndAction {
                onClick(app)
                v.animate().scaleX(if(v.isFocused)1.055f else 1f).scaleY(if(v.isFocused)1.055f else 1f).alpha(1f).setDuration(180).start()
            }.start()
        }
        h.card.setOnLongClickListener { if(app.canManage){onLongClick(app);true}else false }
        h.card.setOnKeyListener { v, keyCode, event ->
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                val tilt = when (keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> 2.2f
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> -2.2f
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> 1.4f
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> -1.4f
                    else -> 0f
                }
                if (tilt != 0f) {
                    v.animate().rotationY(if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT || keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) tilt else 0f)
                        .rotationX(if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP || keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) tilt else 0f)
                        .setDuration(150).start()
                }
            }
            false
        }
        h.card.setOnFocusChangeListener { v, focused ->
            val target=if(focused)1.055f else 1f
            SpringAnimation(v, DynamicAnimation.SCALE_X, target).setSpring(SpringForce(target).setDampingRatio(0.72f).setStiffness(360f)).start()
            SpringAnimation(v, DynamicAnimation.SCALE_Y, target).setSpring(SpringForce(target).setDampingRatio(0.72f).setStiffness(360f)).start()
            v.elevation=if(focused) (18f*d) else 0f
            if (!focused) v.animate().rotationX(0f).rotationY(0f).setDuration(180).start()
            h.label.animate().alpha(if(focused)1f else 0.62f).setDuration(180).start()
            val stroke=if(focused)t.stroke else Color.TRANSPARENT
            (v.foreground as? GradientDrawable)?.setStroke((1*d).toInt().coerceAtLeast(1),stroke)
            v.background=GradientDrawable().apply { shape=GradientDrawable.RECTANGLE; cornerRadius=19f*d; setColor(if(focused)t.cardFocus else t.card); if(focused) setStroke((1*d).toInt().coerceAtLeast(1),t.stroke) }
            if(focused){
                lastFocus=position
                h.shine.animate().alpha(0.72f).setDuration(160).withEndAction { h.shine.animate().alpha(0f).setStartDelay(220).setDuration(650).start() }.start()
                try {
                    val drawable = app.banner
                    val bitmap = if (drawable is android.graphics.drawable.BitmapDrawable) drawable.bitmap else {
                        val bw = 96; val bh = 96
                        android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                            val c = android.graphics.Canvas(b); drawable.setBounds(0, 0, bw, bh); drawable.draw(c)
                        }
                    }
                    Palette.from(bitmap).generate { p ->
                    val color=p?.vibrantSwatch?.rgb ?: p?.dominantSwatch?.rgb
                    if(color!=null) onFocusedColor(color)
                } } catch (_:Throwable) { }
            }
        }
    }
}
