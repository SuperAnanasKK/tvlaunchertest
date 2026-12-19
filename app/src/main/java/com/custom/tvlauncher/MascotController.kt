package com.custom.tvlauncher

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import java.util.Calendar
import java.util.Random

/** Решает, что и когда говорит Ананасик. */
class MascotController(
    private val bubble: BubbleView,
    private val mascot: MascotView
) {

    private val handler = Handler(Looper.getMainLooper())
    private val rnd = Random()
    private val recent = ArrayList<String>()

    var appCount = 0
    var newYear = false

    /** Реплики про погоду за окном (заполняет MainActivity после загрузки погоды) */
    var weatherPhrases: List<String> = emptyList()

    private var started = false
    private var onScreenMs = 0L
    private var resumedAt = 0L
    private var pausedAt = 0L
    private var lastReactionAt = 0L

    private val fixed = listOf(
        "Я Ананасик, ваш личный помощник. Правда, больше болтаю, чем помогаю.",
        "Знаете ли вы, что ананас — это не один плод, а много сросшихся ягод?",
        "Ананас растёт не на пальме, а прямо из земли, как трава.",
        "Ананас растёт больше года, так что цените каждый ломтик!",
        "В ананасе есть бромелайн, поэтому он слегка щиплет язык. Это нормально.",
        "Из листьев ананаса делают тонкую ткань. Я, кстати, тоже весь в листьях.",
        "Удерживайте OK на приложении, чтобы закрепить его наверху.",
        "Загляните в «Оформление»: там есть темы, пузырьки и настройка украшений.",
        "Нажмите MENU на любом приложении, и появится меню.",
        "Я не умею включать фильмы, но отлично умею за вас переживать.",
        "Если не знаете, что посмотреть, нажмите «Назад». Шучу, она ничего не делает.",
        "Пока вы думаете, я моргаю. Заметили?",
        "Я слежу за выбором на экране. В хорошем смысле.",
        "Ананас — символ гостеприимства. Так что вы у меня в гостях.",
        "Тссс... Мне кажется, этот телевизор мне подмигнул.",
        "Скучно? Попробуйте тему «Закат». Очень уютно.",
        "Не забывайте иногда отрываться от экрана и смотреть в окно.",
        "Моргать полезно. Я вот делаю это регулярно.",
        "Мне нравится, как вы нажимаете кнопки. Ритмично.",
        "Сегодня отличный день, чтобы запустить что-нибудь интересное.",
        "Совет дня: пейте воду. Желательно не ананасовую, мне обидно.",
        "Нажмите на меня кнопкой OK. Только осторожно, я щекотки боюсь."
    )

    // ---------- события ----------

    fun onResume() {
        val now = SystemClock.elapsedRealtime()
        resumedAt = now
        if (!started) {
            started = true
            val special = if (newYear) specialDayLine() else null
            say(special ?: (greetingWord() + "! Я Ананасик, ваш помощник. Выбирайте, что будем смотреть."))
        } else {
            say(welcomeBack(now - pausedAt))
        }
    }

    fun onPause() {
        val now = SystemClock.elapsedRealtime()
        onScreenMs += now - resumedAt
        pausedAt = now
        handler.removeCallbacksAndMessages(null)
    }

    fun react(app: AppInfo) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastReactionAt < 9000L) return
        if (rnd.nextInt(100) >= 60) return
        lastReactionAt = now

        val name = app.label.removePrefix("★ ")
        val low = name.lowercase()
        val text = when {
            app.pkg == "settings" -> pick(
                listOf("Что-то настраиваем? Только не сломайте!", "Настройки — это серьёзно. Я отвернусь.")
            )
            app.pkg == "style" -> pick(
                listOf("О, переодеваемся? Выбирайте тему!", "Оформление! Моя любимая плитка.")
            )
            app.pkg.lowercase().contains("youtube") || low.contains("youtube") -> pick(
                listOf("YouTube! Что сегодня смотрим?", "Только не засмотритесь до утра!")
            )
            else -> pick(
                listOf(
                    "Запустим «$name»? Нажмите OK.",
                    "«$name» — отличный выбор!",
                    "Хм, «$name». Я бы тоже заглянул."
                )
            )
        }
        say(text)
    }

    fun tickle() {
        say(
            pick(
                listOf(
                    "Хи-хи, щекотно!",
                    "Ой! Не нажимайте так сильно, я нежный.",
                    "Эй, я ананас, а не кнопка!",
                    "Ещё раз, и я начну смеяться."
                )
            )
        )
    }

    fun styleChanged() {
        say(
            pick(
                listOf(
                    "Вот это перемена! Мне нравится.",
                    "Ого, красота! Я даже стал выглядеть лучше.",
                    "Отличный выбор. Хотя я и так красивый."
                )
            )
        )
    }

    fun pinned(isNowPinned: Boolean) {
        say(if (isNowPinned) "Закрепил! Теперь оно всегда под рукой." else "Открепил. Ничего личного!")
    }

    // ---------- речь ----------

    fun say(text: String) {
        handler.removeCallbacksAndMessages(null)
        remember(text)

        mascot.hop()
        mascot.setTalking(true)

        bubble.animate().cancel()
        bubble.setTyped(text, 0)
        bubble.alpha = 0f
        bubble.scaleX = 0.85f
        bubble.scaleY = 0.85f
        bubble.animate().alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(220).setInterpolator(DecelerateInterpolator()).start()

        var n = 0
        val typer = object : Runnable {
            override fun run() {
                n++
                bubble.setTyped(text, n)
                if (n < text.length) {
                    handler.postDelayed(this, 35)
                } else {
                    finishTyping(text)
                }
            }
        }
        handler.postDelayed(typer, 250)
    }

    private fun finishTyping(text: String) {
        mascot.setTalking(false)
        val hold = 4500L + text.length * 60L
        handler.postDelayed({ bubble.animate().alpha(0f).setDuration(400).start() }, hold)
        handler.postDelayed({ say(idlePhrase()) }, hold + 400L + 8000L + rnd.nextInt(7000))
    }

    private fun remember(text: String) {
        recent.add(text)
        if (recent.size > 10) recent.removeAt(0)
    }

    private fun pick(pool: List<String>): String {
        val fresh = pool.filter { !recent.contains(it) }
        val src = if (fresh.isEmpty()) pool else fresh
        return src[rnd.nextInt(src.size)]
    }

    // ---------- фразы по обстоятельствам ----------

    private fun screenTime(): Long = onScreenMs + (SystemClock.elapsedRealtime() - resumedAt)

    private fun idlePhrase(): String {
        val pool = ArrayList<String>(fixed)

        val st = screenTime()
        if (st >= 2 * 60_000L) {
            val t = duration(st)
            pool.add("Вы уже $t на главном экране. Я соскучился, давайте что-нибудь запустим!")
            pool.add("Целых $t мы вместе на этом экране. Это ли не счастье?")
            pool.add("Вы провели здесь уже $t. Я не жалуюсь, просто считаю.")
        } else {
            pool.add("Мы только начали, а мне уже весело!")
        }

        if (appCount > 0) {
            val word = plural(appCount.toLong(), "приложение", "приложения", "приложений")
            pool.add("Здесь $appCount $word, и я знаю каждое в лицо.")
        }

        val extra = ArrayList<String>()
        val cal = Calendar.getInstance()
        when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> extra.add("Понедельник — день тяжёлый. Но у вас есть я!")
            Calendar.WEDNESDAY -> extra.add("Середина недели. Держитесь, вы почти у цели!")
            Calendar.FRIDAY -> extra.add("Пятница! Самое время для хорошего кино.")
            Calendar.SATURDAY, Calendar.SUNDAY -> extra.add("Выходной! Лучший день, чтобы ничего не делать.")
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> extra.add("Утро — отличное время для чашки кофе. А я бы выпил ананасового сока.")
            in 12..17 -> extra.add("Самое время пообедать. Только без ананасов на пицце, это спорный вопрос.")
            in 18..22 -> extra.add("Вечер — идеальное время для фильма. Включите что-нибудь уютное.")
            else -> {
                extra.add("Уже поздно. Телевизор подождёт, а сон — нет.")
                extra.add("Ночь на дворе. Ананасы ложатся спать рано, между прочим.")
            }
        }
        pool.addAll(extra)
        pool.addAll(extra)

        if (weatherPhrases.isNotEmpty()) {
            pool.addAll(weatherPhrases)
            pool.addAll(weatherPhrases)
        }

        if (newYear) {
            val ny = newYearPhrases()
            pool.addAll(ny)
            pool.addAll(ny)
            pool.addAll(ny)
        }

        return pick(pool)
    }

    private fun specialDayLine(): String? {
        val c = Calendar.getInstance()
        val m = c.get(Calendar.MONTH)
        val d = c.get(Calendar.DAY_OF_MONTH)
        return when {
            m == Calendar.DECEMBER && d == 31 ->
                "Сегодня последний день года! Загадывайте желания, я никому не скажу."
            m == Calendar.JANUARY && d == 1 ->
                "С Новым годом! Пусть он будет сладким, как спелый ананас!"
            m == Calendar.JANUARY && d == 7 ->
                "С Рождеством! Тепла и уюта вашему дому."
            else -> null
        }
    }

    private fun newYearPhrases(): List<String> {
        val list = ArrayList<String>()
        val c = Calendar.getInstance()
        val m = c.get(Calendar.MONTH)
        val d = c.get(Calendar.DAY_OF_MONTH)

        if (m == Calendar.DECEMBER && d <= 30) {
            val n = 32 - d
            val word = plural(n.toLong(), "день", "дня", "дней")
            val verb = if (n % 10 == 1 && n % 100 != 11) "остался" else "осталось"
            list.add("До Нового года $verb $n $word!")
            list.add("Новый год совсем близко: $verb $n $word. Ёлку уже нарядили?")
        }
        specialDayLine()?.let { list.add(it) }
        if (m == Calendar.JANUARY && d in 2..6) list.add("Праздники продолжаются, отдыхайте и ни в чём себе не отказывайте!")
        if (m == Calendar.JANUARY && d in 8..13) list.add("Праздники заканчиваются, а ананасы вечны.")
        if (m == Calendar.JANUARY && d >= 12) list.add("Завтра или послезавтра Старый Новый год, так что праздновать можно ещё раз!")

        list.add("Я надел шапку Деда Мороза. Не смейтесь, она мне как раз.")
        list.add("Мне идёт шапка, правда?")
        list.add("Ёлка, мандарины и хороший фильм — вот и весь Новый год.")
        list.add("Снег идёт, а вам не холодно. Красота!")
        list.add("Включите новогоднее кино, а я пока приготовлю попкорн. Ананасовый, конечно.")
        list.add("Загадайте желание. Ананасы умеют хранить секреты.")
        list.add("Видите, как мигает гирлянда? Это я старался.")
        return list
    }

    private fun welcomeBack(away: Long): String {
        if (away < 60_000L) {
            return pick(
                listOf(
                    "Быстро вы вернулись! Я даже не успел заскучать.",
                    "О, вы уже тут! Я как раз собирался поскучать.",
                    "С возвращением! Я никуда не уходил."
                )
            )
        }
        val t = duration(away)
        if (away < 30 * 60_000L) {
            return pick(
                listOf(
                    "С возвращением! Вас не было $t. Я соскучился!",
                    "Ура, вы вернулись! Целых $t без вас было так тихо."
                )
            )
        }
        return greetingWord() + "! Вас не было целых $t. Я уже начал волноваться."
    }

    private fun greetingWord(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..11 -> "Доброе утро"
            in 12..17 -> "Добрый день"
            in 18..22 -> "Добрый вечер"
            else -> "Доброй ночи"
        }
    }

    private fun plural(n: Long, one: String, few: String, many: String): String {
        val m10 = n % 10
        val m100 = n % 100
        return when {
            m100 in 11..14 -> many
            m10 == 1L -> one
            m10 in 2..4 -> few
            else -> many
        }
    }

    private fun duration(ms: Long): String {
        val totalMin = ms / 60_000L
        if (totalMin < 1) return "меньше минуты"
        val h = totalMin / 60
        val m = totalMin % 60
        val parts = ArrayList<String>()
        if (h > 0) parts.add("$h " + plural(h, "час", "часа", "часов"))
        if (m > 0) parts.add("$m " + plural(m, "минуту", "минуты", "минут"))
        return parts.joinToString(" ")
    }
}
