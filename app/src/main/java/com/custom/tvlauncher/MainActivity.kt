package com.custom.tvlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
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
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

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

    // погода
    private val netExec = Executors.newSingleThreadExecutor()
    private var weatherData: WeatherData? = null
    private var weatherBusy = false
    private var uiTone: ToneGenerator? = null
    private val weatherTick = object : Runnable {
        override fun run() {
            if (prefs.timeTheme) applyLook()
            loadWeather(false)
            ui.postDelayed(this, 10 * 60_000L)
        }
    }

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
        mascot.visibility = View.GONE
        val bubble = findViewById<BubbleView>(R.id.bubble)
        controller = MascotController(bubble, mascot)

        adapter = AppAdapter(emptyList(), ::launch, ::showAppMenu, ::onFocusedAppColor)
        grid.layoutManager = GridLayoutManager(this, prefs.columns)
        grid.adapter = adapter

        findViewById<TextView>(R.id.hint).text =
            versionLabel() + "  ·  " + getString(R.string.hint)

        applyLook()

        weatherData = Weather.fromJson(prefs.weatherCache)
        renderWeather()

        // Нажатие OK на ананасе: он смеётся
        mascot.setOnClickListener { controller.tickle() }

        // Параллакс фона, взгляд помощника и его реплики следуют за фокусом пульта
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus != null) {
                if (prefs.sounds) playUiSound(false)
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
            applyLook()
            updateFestive()
            refresh(firstLoad)
            firstLoad = false
            controller.onResume()
            ui.removeCallbacks(weatherTick)
            ui.post(weatherTick)
        } catch (e: Throwable) {
            showFatal(e)
        }
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(weatherTick)
        if (ready) controller.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        netExec.shutdown()
        try { uiTone?.release() } catch (_: Throwable) { }
        uiTone = null
    }

    // ---------- оформление ----------

    private fun applyLook() {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val effectiveTheme = if (prefs.timeTheme) when (hour) { in 6..16 -> 1; in 17..20 -> 2; else -> 0 } else prefs.theme
        val t = Themes.all[effectiveTheme]
        window.setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TL_BR, t.bg))

        findViewById<TextView>(R.id.tv_time).setTextColor(t.text)
        findViewById<TextView>(R.id.tv_date).setTextColor(t.textSoft)
        findViewById<TextView>(R.id.hint).setTextColor(t.textSoft)
        findViewById<TextView>(R.id.title).setTextColor(t.text)
        findViewById<TextView>(R.id.tv_weather).setTextColor(t.text)
        findViewById<TextView>(R.id.tv_weather_sub).setTextColor(t.textSoft)

        bg.setDecor(if (prefs.economy) 2 else prefs.decor, if (prefs.economy) 0 else prefs.density)
        bg.setGlowColor(t.glow)
        bg.setEconomy(prefs.economy)
        bg.setWallpaper(prefs.wallpaper)

        (grid.layoutManager as GridLayoutManager).spanCount = prefs.columns
        adapter.setTheme(t)
        updateFestive()
    }

    private fun playUiSound(launch: Boolean) {
        try {
            if (uiTone == null) uiTone = ToneGenerator(AudioManager.STREAM_SYSTEM, 12)
            uiTone?.startTone(if (launch) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, if (launch) 75 else 28)
        } catch (_: Throwable) { }
    }

    private fun onFocusedAppColor(color: Int) {
        if (!prefs.adaptiveTheme) return
        bg.setGlowColor(Color.argb(105, Color.red(color), Color.green(color), Color.blue(color)))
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
            "Новый год: " + nyNames[prefs.newYear],
            "Скрытые приложения: " + hiddenApps().size,
            "Погода: " + (if (prefs.weatherOn) prefs.city.name else "выключена"),
            "Цвет под приложение: " + if (prefs.adaptiveTheme) "вкл" else "выкл",
            "Тема по времени суток: " + if (prefs.timeTheme) "вкл" else "выкл",
            "Звуки: " + if (prefs.sounds) "вкл" else "выкл",
            "Экономия ресурсов: " + if (prefs.economy) "вкл" else "выкл",
            "Свои обои с USB"
        )
        dialog().setTitle("Оформление").setItems(menu) { _, which ->
            when (which) {
                0 -> choose("Тема", Themes.all.map { it.name }.toTypedArray(), prefs.theme) { prefs.theme = it }
                1 -> choose("Фон", decorNames, prefs.decor) { prefs.decor = it }
                2 -> choose("Количество украшений", densNames, prefs.density) { prefs.density = it }
                3 -> choose("Колонок", arrayOf("4", "5", "6"), prefs.columns - 4) { prefs.columns = it + 4 }
                4 -> choose("Новогоднее оформление", nyNames, prefs.newYear) { prefs.newYear = it }
                5 -> showHiddenMenu()
                6 -> showWeatherMenu()
                7 -> { prefs.adaptiveTheme = !prefs.adaptiveTheme; applyLook(); showCustomizeMenu() }
                8 -> { prefs.timeTheme = !prefs.timeTheme; applyLook(); showCustomizeMenu() }
                9 -> { prefs.sounds = !prefs.sounds; showCustomizeMenu() }
                10 -> { prefs.economy = !prefs.economy; applyLook(); showCustomizeMenu() }
                11 -> chooseWallpaper()
            }
        }.show()
    }

    private fun chooseWallpaper() {
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
            startActivityForResult(i, 741)
        } catch (_: Throwable) { Toast.makeText(this, "Выбор обоев недоступен", Toast.LENGTH_SHORT).show() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 741 && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Throwable) { }
            prefs.wallpaper = uri.toString(); applyLook(); showCustomizeMenu()
        }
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
        val hidden = prefs.hidden
        val result = LinkedHashMap<String, AppInfo>()

        fun query(category: String) {
            val i = Intent(Intent.ACTION_MAIN).addCategory(category)
            for (ri in pm.queryIntentActivities(i, 0)) {
                try {
                    val pkg = ri.activityInfo.packageName
                    if (pkg == packageName || result.containsKey(pkg) || hidden.contains(pkg)) continue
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
            if (prefs.sounds) playUiSound(true)
            startActivity(app.intent)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.cant_open, Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- меню приложения (долгое нажатие OK / MENU) ----------

    private fun showAppMenu(app: AppInfo) {
        val pinned = prefs.pinned
        val isPinned = pinned.contains(app.pkg)
        val removal = removalKind(app.pkg)

        val names = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()

        names.add(if (isPinned) "Открепить" else "Закрепить наверху")
        actions.add {
            prefs.pinned = if (isPinned) pinned - app.pkg else pinned + app.pkg
            refresh(false)
            controller.pinned(!isPinned)
        }

        names.add("Скрыть с главного экрана")
        actions.add { hideApp(app) }

        names.add("Информация о приложении")
        actions.add { openAppInfo(app) }

        if (removal != REMOVAL_NONE) {
            names.add(if (removal == REMOVAL_UPDATES) "Удалить обновления" else "Удалить")
            actions.add { uninstall(app) }
        }

        dialog().setTitle(app.label).setItems(names.toTypedArray()) { _, which ->
            actions[which]()
        }.show()
    }

    // ---------- скрытие и удаление ----------

    private val REMOVAL_NONE = 0
    private val REMOVAL_FULL = 1
    private val REMOVAL_UPDATES = 2

    /** Что можно удалить: обычное приложение целиком, только обновления системного или ничего. */
    private fun removalKind(pkg: String): Int = try {
        val f = packageManager.getApplicationInfo(pkg, 0).flags
        val system = (f and ApplicationInfo.FLAG_SYSTEM) != 0
        val updated = (f and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        when {
            !system -> REMOVAL_FULL
            updated -> REMOVAL_UPDATES
            else -> REMOVAL_NONE
        }
    } catch (e: Exception) {
        REMOVAL_NONE
    }

    private fun uninstall(app: AppInfo) {
        try {
            startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            // список обновится сам: после возврата сработает onResume
        } catch (e: Exception) {
            Log.e("TVLauncher", "uninstall", e)
            Toast.makeText(this, "Окно удаления недоступно. Откройте «Информацию о приложении».", Toast.LENGTH_LONG).show()
            openAppInfo(app)
        }
    }

    private fun hideApp(app: AppInfo) {
        prefs.hidden = prefs.hidden + app.pkg
        prefs.pinned = prefs.pinned - app.pkg
        refresh(false)
        controller.say("Спрятал «" + app.label.removePrefix("★ ") + "». Вернуть можно в «Оформление» → «Скрытые приложения».")
    }

    /** Скрытые приложения (пакет, название). Заодно убирает из списка уже удалённые. */
    private fun hiddenApps(): List<Pair<String, String>> {
        val pm = packageManager
        val stored = prefs.hidden
        val found = ArrayList<Pair<String, String>>()
        for (pkg in stored) {
            try {
                found.add(pkg to pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString())
            } catch (e: Exception) {
                // приложение удалено — забываем
            }
        }
        if (found.size != stored.size) prefs.hidden = found.map { it.first }.toSet()
        return found.sortedBy { it.second.lowercase() }
    }

    private fun showHiddenMenu() {
        val list = hiddenApps()
        if (list.isEmpty()) {
            Toast.makeText(this, "Скрытых приложений нет", Toast.LENGTH_SHORT).show()
            showCustomizeMenu()
            return
        }
        val names = list.map { "Показать: " + it.second }.toTypedArray()
        dialog().setTitle("Скрытые приложения").setItems(names) { _, which ->
            prefs.hidden = prefs.hidden - list[which].first
            refresh(false)
            showHiddenMenu()
        }.setNegativeButton("Назад") { _, _ -> showCustomizeMenu() }.show()
    }

    // ---------- погода ----------

    private fun renderWeather() {
        val box = findViewById<View>(R.id.weather_box)
        val w = weatherData
        // слишком старые данные (телевизор давно без сети) не показываем
        if (!prefs.weatherOn || w == null || System.currentTimeMillis() - w.time > 3 * 3600_000L) {
            box.visibility = View.GONE
            return
        }
        val city = prefs.city.name
        findViewById<TextView>(R.id.tv_weather).text = Weather.title(w, city)
        findViewById<TextView>(R.id.tv_weather_sub).text = Weather.subtitle(w)
        box.visibility = View.VISIBLE
    }

    /** Загружает погоду, если данным больше 30 минут (или force). */
    private fun loadWeather(force: Boolean) {
        if (!prefs.weatherOn) {
            renderWeather()
            return
        }
        val cached = weatherData
        if (!force && cached != null && System.currentTimeMillis() - cached.time < 30 * 60_000L) return
        if (weatherBusy) return
        weatherBusy = true
        val city = prefs.city
        netExec.execute {
            val result = try {
                Weather.fetch(city.lat, city.lon)
            } catch (e: Throwable) {
                Log.w("TVLauncher", "weather failed: " + e)
                null
            }
            runOnUiThread {
                weatherBusy = false
                if (isDestroyed || isFinishing) return@runOnUiThread
                // за время запроса город мог смениться — тогда ответ игнорируем
                if (result != null && prefs.city == city) {
                    weatherData = result
                    prefs.weatherCache = Weather.toJson(result)
                    controller.weatherPhrases = Weather.mascotPhrases(result, city.name)
                    renderWeather()
                }
            }
        }
    }

    private fun showWeatherMenu() {
        val on = prefs.weatherOn
        val menu = arrayOf(
            "Показывать погоду: " + (if (on) "да" else "нет"),
            "Город: " + prefs.city.name,
            "Обновить сейчас"
        )
        dialog().setTitle("Погода").setItems(menu) { _, which ->
            when (which) {
                0 -> {
                    prefs.weatherOn = !on
                    if (prefs.weatherOn) loadWeather(true) else renderWeather()
                    showWeatherMenu()
                }
                1 -> showCityMenu()
                2 -> {
                    prefs.weatherOn = true
                    Toast.makeText(this, "Обновляю погоду…", Toast.LENGTH_SHORT).show()
                    loadWeather(true)
                    showWeatherMenu()
                }
            }
        }.setNegativeButton("Назад") { _, _ -> showCustomizeMenu() }.show()
    }

    private fun showCityMenu() {
        val names = ArrayList<String>()
        for (c in Weather.presets) names.add(c.name)
        names.add("Найти другой город…")
        dialog().setTitle("Город").setItems(names.toTypedArray()) { _, which ->
            if (which < Weather.presets.size) setCity(Weather.presets[which]) else showCitySearch()
        }.setNegativeButton("Назад") { _, _ -> showWeatherMenu() }.show()
    }

    private fun setCity(c: City) {
        prefs.city = c
        prefs.weatherOn = true
        weatherData = null
        controller.weatherPhrases = emptyList()
        renderWeather()
        loadWeather(true)
        showWeatherMenu()
    }

    private fun showCitySearch() {
        val input = EditText(this)
        input.setSingleLine(true)
        input.hint = "Название города"
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH

        val d = dialog().setTitle("Найти город").setView(input)
            .setPositiveButton("Найти") { _, _ -> searchCity(input.text.toString().trim()) }
            .setNegativeButton("Назад") { _, _ -> showCityMenu() }
            .create()
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                d.dismiss()
                searchCity(input.text.toString().trim())
                true
            } else false
        }
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        d.show()
    }

    private fun searchCity(query: String) {
        if (query.length < 2) {
            Toast.makeText(this, "Введите хотя бы 2 буквы", Toast.LENGTH_SHORT).show()
            showCitySearch()
            return
        }
        Toast.makeText(this, "Ищу…", Toast.LENGTH_SHORT).show()
        netExec.execute {
            val found = try {
                Weather.search(query)
            } catch (e: Throwable) {
                Log.w("TVLauncher", "city search failed: " + e)
                null
            }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                when {
                    found == null -> {
                        Toast.makeText(this, "Нет связи с сервисом погоды", Toast.LENGTH_LONG).show()
                        showCityMenu()
                    }
                    found.isEmpty() -> {
                        Toast.makeText(this, "Город не найден", Toast.LENGTH_SHORT).show()
                        showCitySearch()
                    }
                    else -> dialog().setTitle("Выберите город")
                        .setItems(found.map { it.label() }.toTypedArray()) { _, i -> setCity(found[i]) }
                        .setNegativeButton("Назад") { _, _ -> showCitySearch() }
                        .show()
                }
            }
        }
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
