package com.custom.tvlauncher

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

data class City(
    val name: String,
    val lat: Double,
    val lon: Double,
    val region: String = ""
) {
    fun label(): String = if (region.isBlank()) name else "$name, $region"
}

data class WeatherData(
    val temp: Int,
    val feels: Int,
    val code: Int,
    val isDay: Boolean,
    val wind: Int,
    val min: Int,
    val max: Int,
    val time: Long
)

/** Погода из бесплатного API Open-Meteo (ключ не нужен). */
object Weather {

    val presets: List<City> = listOf(
        City("Москва", 55.7558, 37.6173),
        City("Санкт-Петербург", 59.9343, 30.3351),
        City("Новосибирск", 55.0084, 82.9357),
        City("Екатеринбург", 56.8389, 60.6057),
        City("Казань", 55.7961, 49.1064),
        City("Нижний Новгород", 56.2965, 43.9361),
        City("Краснодар", 45.0355, 38.9753),
        City("Минск", 53.9006, 27.5590),
        City("Алматы", 43.2220, 76.8512)
    )

    // ---------- сеть (вызывать только из фонового потока) ----------

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode != 200) throw java.io.IOException("HTTP " + c.responseCode)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun fetch(lat: Double, lon: Double): WeatherData {
        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&daily=temperature_2m_max,temperature_2m_min" +
            "&forecast_days=1&timezone=auto&wind_speed_unit=ms"
        val root = JSONObject(get(url))
        val cur = root.getJSONObject("current")
        val daily = root.getJSONObject("daily")
        return WeatherData(
            temp = cur.getDouble("temperature_2m").roundToInt(),
            feels = cur.getDouble("apparent_temperature").roundToInt(),
            code = cur.getInt("weather_code"),
            isDay = cur.optInt("is_day", 1) == 1,
            wind = cur.getDouble("wind_speed_10m").roundToInt(),
            min = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            max = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
            time = System.currentTimeMillis()
        )
    }

    fun search(query: String): List<City> {
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
            URLEncoder.encode(query, "UTF-8") + "&count=8&language=ru&format=json"
        val root = JSONObject(get(url))
        val arr = root.optJSONArray("results") ?: return emptyList()
        val list = ArrayList<City>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val region = listOf(o.optString("admin1", ""), o.optString("country", ""))
                .filter { it.isNotBlank() }
                .joinToString(", ")
            list.add(City(o.getString("name"), o.getDouble("latitude"), o.getDouble("longitude"), region))
        }
        return list
    }

    // ---------- кэш ----------

    fun toJson(w: WeatherData): String = JSONObject()
        .put("t", w.temp).put("f", w.feels).put("c", w.code).put("d", if (w.isDay) 1 else 0)
        .put("w", w.wind).put("mn", w.min).put("mx", w.max).put("ts", w.time)
        .toString()

    fun fromJson(s: String?): WeatherData? {
        if (s.isNullOrEmpty()) return null
        return try {
            val o = JSONObject(s)
            WeatherData(
                o.getInt("t"), o.getInt("f"), o.getInt("c"), o.getInt("d") == 1,
                o.getInt("w"), o.getInt("mn"), o.getInt("mx"), o.getLong("ts")
            )
        } catch (e: Exception) {
            null
        }
    }

    // ---------- оформление ----------

    /** Температура со знаком: +5°, −3°, 0° */
    fun fmt(t: Int): String = when {
        t > 0 -> "+$t°"
        t < 0 -> "\u2212${-t}°"
        else -> "0°"
    }

    fun describe(code: Int): String = when (code) {
        0 -> "Ясно"
        1 -> "Преимущественно ясно"
        2 -> "Переменная облачность"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        51, 53, 55 -> "Морось"
        56, 57 -> "Ледяная морось"
        61 -> "Небольшой дождь"
        63 -> "Дождь"
        65 -> "Сильный дождь"
        66, 67 -> "Ледяной дождь"
        71 -> "Небольшой снег"
        73 -> "Снег"
        75 -> "Сильный снег"
        77 -> "Снежная крупа"
        80 -> "Небольшой ливень"
        81 -> "Ливень"
        82 -> "Сильный ливень"
        85, 86 -> "Снегопад"
        95 -> "Гроза"
        96, 99 -> "Гроза с градом"
        else -> "Облачно"
    }

    fun emoji(code: Int, isDay: Boolean): String = when (code) {
        0, 1 -> if (isDay) "\u2600\uFE0F" else "\uD83C\uDF19"
        2 -> if (isDay) "\u26C5" else "\u2601\uFE0F"
        3 -> "\u2601\uFE0F"
        45, 48 -> "\uD83C\uDF2B\uFE0F"
        in 51..57 -> "\uD83C\uDF26\uFE0F"
        in 61..67 -> "\uD83C\uDF27\uFE0F"
        in 71..77, 85, 86 -> "\u2744\uFE0F"
        in 80..82 -> "\uD83C\uDF26\uFE0F"
        in 95..99 -> "\u26C8\uFE0F"
        else -> "\u2601\uFE0F"
    }

    fun title(w: WeatherData, city: String): String =
        emoji(w.code, w.isDay) + " " + fmt(w.temp) + "  " + city

    fun subtitle(w: WeatherData): String =
        describe(w.code) + ", ощущается " + fmt(w.feels) + "\n" +
            "Сегодня " + fmt(w.min) + "…" + fmt(w.max) + ", ветер " + w.wind + " м/с"

    /** Реплики Ананасика про погоду за окном. */
    fun mascotPhrases(w: WeatherData, city: String): List<String> {
        val l = ArrayList<String>()
        val t = fmt(w.temp)
        l.add("В городе $city сейчас $t, " + describe(w.code).lowercase() + ".")
        when {
            w.code in 95..99 -> l.add("За окном гроза! Не бойтесь, я с вами. Ну, почти.")
            w.code in 71..77 || w.code in 85..86 -> l.add("Идёт снег! Самое время для кино под пледом.")
            w.code in 51..67 || w.code in 80..82 -> {
                l.add("На улице дождь. Идеальная погода для фильма!")
                l.add("Если соберётесь выйти, не забудьте зонтик.")
            }
            w.code == 0 && w.isDay -> l.add("Снаружи ясно и солнечно. Хотя кино тоже неплохая идея.")
        }
        when {
            w.temp <= -15 -> l.add("Мороз $t! Одевайтесь теплее, ананасы такого не переживают.")
            w.temp <= 0 -> l.add("На улице $t. Лучшая погода для пледа и горячего чая.")
            w.temp >= 28 -> l.add("Жара, $t! Вот это по-ананасовому.")
        }
        return l
    }
}
