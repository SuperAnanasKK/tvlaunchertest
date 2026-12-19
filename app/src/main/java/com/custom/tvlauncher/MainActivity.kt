package com.custom.tvlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : Activity() {

    private lateinit var adapter: AppAdapter
    private lateinit var prefs: Prefs
    private lateinit var bg: PineappleBackground
    private lateinit var grid: RecyclerView
    private lateinit var mascot: MascotView
    private lateinit var controller: MascotController
    private var apps: List<AppInfo> = emptyList()
    private var firstLoad = true
    private var ready = false
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setup()
            ready = true
        } catch (e: Throwable) {
            showFatal(e)
        }
    }

    private fun versionLabel(): String = try {
        "v" + packageManager.getPackageInfo(packageName, 0).versionName
    } catch (e: Throwable) {
        "v?"
    }

    private fun showFatal(e: Throwable) {
        ready = false
        Log.e("TVLauncher", "fatal", e)
        val tv = TextView(this)
        tv.setTextColor(Color.WHITE)
        tv.setBackgroundColor(Color.BLACK)
        tv.textSize = 14f
        tv.setPadding(48, 48, 48, 48)
        tv.text = "Ошибка запуска, " + versionLabel() + "\n\n" +
            Log.getStackTraceString(e).take(1500)
        setContentView(tv)
    }

    private fun setup() {
        prefs = Prefs(this)
        setContentView(R.layout.activity_main)

        bg = findViewById<PineappleBackground>(R.id.bg)
        grid = findViewById<RecyclerView>(R.id.grid)
        mascot = findViewById<MascotView>(R.id.mascot)
        val bubble = findViewById<BubbleView>(R.id.bubble)
        controller = MascotController(bubble, mascot)

        adapter = AppAdapter(emptyList(), ::launch, ::showAppMenu)
        grid.layoutManager = GridLayoutManager(this, prefs.columns)
        grid.adapter = adapter

        findViewById<TextView>(R.id.hint).text =
            versionLabel() + "  ·  " + getString(R.string.hint)

        applyLook()

        // Нажатие OK на ананасе: он смеётся
        mascot.setOnClickListener { controller.tickle() }

        // Параллакс фона, взгляд помощника и его реплики следуют за фокусом пульта
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus != null) {
                val loc = IntArray(2)
                newFocus.getLocationOnScreen(loc)
                val dm = resources.displayMetrics
                val fx = loc[0] + newFocus.width / 2f
                val fy = loc[1] + newFocus.height / 2f
                bg.setParallax((fx / dm.widthPixels - 0.5f) * 2f, (fy / dm.heightPixels - 0.5f) * 2f)

                if (newFocus === mascot) {
                    mascot.lookAt(0f, 0.2f)
                } else {
                    val ml = IntArray(2)
                    mascot.getLocationOnScreen(ml)
                    val mx = ml[0] + mascot.width / 2f
                    val my = ml[1] + mascot.height * 0.6f
                    mascot.lookAt(
                        (fx - mx) / (dm.widthPixels / 2f),
                        (fy - my) / (dm.heightPixels / 2f)
                    )
                    val item = grid.findContainingItemView(newFocus)
                    if (item != null) {
                        val pos = grid.getChildAdapterPosition(item)
                        if (pos in apps.indices) controller.react(apps[pos])
                    }
                }
            }
        }

        // Плавное появление шапки
        val header = findViewById<View>(R.id.header)
        header.alpha = 0f
        header.translationY = -40f
        header.animate().alpha(1f).translationY(0f).setDuration(700).start()
        val title = findViewById<View>(R.id.title)
        title.alpha = 0f
        title.animate().alpha(1f).setStartDelay(250).setDuration(600).start()
    }

    override fun onResume() {
        super.onResume()
        if (!ready) return
        try {
            updateFestive()
            refresh(firstLoad)
            firstLoad = false
            controller.onResume()
        } catch (e: Throwable) {
            showFatal(e)
        }
    }

    override fun onPause() {
        super.onPause()
        if (ready) controller.onPause()
    }

    // ---------- оформление ----------

    private fun applyLook() {
        val t = Themes.all[prefs.theme]
        window.setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TL_BR, t.bg))

        findViewById<TextView>(R.id.tv_time).setTextColor(t.text)
        findViewById<TextView>(R.id.tv_date).setTextColor(t.textSoft)
        findViewById<TextView>(R.id.hint).setTextColor(t.textSoft)
        findViewById<TextView>(R.id.title).setTextColor(t.text)

        bg.setDecor(prefs.decor, prefs.density)
        bg.setGlowColor(t.glow)

        (grid.layoutManager as GridLayoutManager).spanCount = prefs.columns
        adapter.setTheme(t)
        updateFestive()
    }

    /** Новогоднее оформление: снег, гирлянда, шапка на Ананасике */
    private fun updateFestive() {
        val on = Season.isNewYear(prefs.newYear)
        bg.setFestive(on)
        mascot.setHat(on)
        controller.newYear = on
    }

    private fun dialog(): AlertDialog.Builder =
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)

    private fun showCustomizeMenu() {
        val decorNames = arrayOf("Ананасы", "Пузырьки", "Без украшений")
        val densNames = arrayOf("Мало", "Средне", "Много")
        val nyNames = arrayOf("Авто (13 дек — 13 янв)", "Всегда включено", "Выключено")
        val menu = arrayOf(
            "Тема: " + Themes.all[prefs.theme].name,
            "Фон: " + decorNames[prefs.decor],
            "Количество украшений: " + densNames[prefs.density],
            "Колонок: " + prefs.columns,
            "Новый год: " + nyNames[prefs.newYear]
        )
        dialog().setTitle("Оформление").setItems(menu) { _, which ->
            when (which) {
                0 -> choose("Тема", Themes.all.map { it.name }.toTypedArray(), prefs.theme) { prefs.theme = it }
                1 -> choose("Фон", decorNames, prefs.decor) { prefs.decor = it }
                2 -> choose("Количество украшений", densNames, prefs.density) { prefs.density = it }
                3 -> choose("Колонок", arrayOf("4", "5", "6"), prefs.columns - 4) { prefs.columns = it + 4 }
                4 -> choose("Новогоднее оформление", nyNames, prefs.newYear) { prefs.newYear = it }
            }
        }.show()
    }

    private fun choose(title: String, names: Array<String>, current: Int, save: (Int) -> Unit) {
        dialog().setTitle(title).setSingleChoiceItems(names, current) { d, which ->
            save(which)
            d.dismiss()
            applyLook()
            refresh(true)
            controller.styleChanged()
            showCustomizeMenu()
        }.show()
    }

    // ---------- список приложений ----------

    private fun report(e: Throwable) {
        Log.e("TVLauncher", "error", e)
        Toast.makeText(this, "Ошибка: ${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_LONG).show()
    }

    private fun refresh(intro: Boolean) {
        val list = ArrayList<AppInfo>()
        try {
            list.add(settingsTile())
            list.add(styleTile())
        } catch (e: Throwable) {
            report(e)
        }
        try {
            list.addAll(loadApps())
        } catch (e: Throwable) {
            report(e)
        }
        apps = list
        controller.appCount = maxOf(0, list.size - 2)
        adapter.submit(list, intro)

        ui.postDelayed({
            if (currentFocus == null) {
                grid.layoutManager?.findViewByPosition(0)?.requestFocus()
            }
        }, 200)
    }

    private fun tinted(res: Int): Drawable {
        val d = ContextCompat.getDrawable(this, res)!!.mutate()
        d.setTint(Themes.all[prefs.theme].text)
        return d
    }

    private fun settingsTile() = AppInfo(
        label = getString(R.string.settings),
        pkg = "settings",
        banner = tinted(R.drawable.ic_settings),
        intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        canManage = false
    )

    private fun styleTile() = AppInfo(
        label = "Оформление",
        pkg = "style",
        banner = tinted(R.drawable.ic_style),
        intent = Intent(),
        canManage = false,
        onOpen = { showCustomizeMenu() }
    )

    private fun loadApps(): List<AppInfo> {
        val pm = packageManager
        val pinned = prefs.pinned
        val result = LinkedHashMap<String, AppInfo>()

        fun query(category: String) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(i, 0)) {
                try {
                    val pkg = ri.activityInfo.packageName
                    if (pkg == packageName || result.containsKey(pkg)) continue
                    val banner = ri.activityInfo.loadBanner(pm) ?: ri.loadIcon(pm)
                    val launch = Intent(Intent.ACTION_MAIN).addCategory(category)
                        .setClassName(pkg, ri.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    val label = (if (pinned.contains(pkg)) "★ " else "") + ri.loadLabel(pm).toString()
                    result[pkg] = AppInfo(label, pkg, banner, launch)
                } catch (e: Throwable) {
                    Log.e("TVLauncher", "skip app", e)
                }
            }
        }
        query(Intent.CATEGORY_LEANBACK_LAUNCHER)
        query(Intent.CATEGORY_LAUNCHER)

        return result.values.sortedWith(
            compareByDescending<AppInfo> { pinned.contains(it.pkg) }.thenBy { it.label.lowercase() }
        )
    }

    private fun launch(app: AppInfo) {
        val open = app.onOpen
        if (open != null) {
            open()
            return
        }
        try {
            startActivity(app.intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- меню приложения (долгое нажатие OK / MENU) ----------

    private fun showAppMenu(app: AppInfo) {
        val pinned = prefs.pinned
        val isPinned = pinned.contains(app.pkg)
        val menu = arrayOf(
            if (isPinned) "Открепить" else "Закрепить наверху",
            "Информация о приложении"
        )
        dialog().setTitle(app.label).setItems(menu) { _, which ->
            if (which == 0) {
                prefs.pinned = if (isPinned) pinned - app.pkg else pinned + app.pkg
                refresh(false)
                controller.pinned(!isPinned)
            } else {
                openAppInfo(app)
            }
        }.show()
    }

    private fun openAppInfo(app: AppInfo) {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (ready && keyCode == KeyEvent.KEYCODE_MENU) {
            val focused = currentFocus ?: return true
            val item = grid.findContainingItemView(focused) ?: return true
            val pos = grid.getChildAdapterPosition(item)
            if (pos in apps.indices && apps[pos].canManage) showAppMenu(apps[pos])
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Лаунчер не закрывается по кнопке «Назад» (кроме экрана ошибки)
        if (!ready) finish()
    }
}
