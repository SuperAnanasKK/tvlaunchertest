package com.custom.tvlauncher

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var theme: Int
        get() = sp.getInt("theme", 0).coerceIn(0, Themes.all.size - 1)
        set(v) = sp.edit().putInt("theme", v).apply()

    var adaptiveTheme: Boolean
        get() = sp.getBoolean("adaptive_theme", true)
        set(v) = sp.edit().putBoolean("adaptive_theme", v).apply()

    var timeTheme: Boolean
        get() = sp.getBoolean("time_theme", false)
        set(v) = sp.edit().putBoolean("time_theme", v).apply()

    var economy: Boolean
        get() = sp.getBoolean("economy", false)
        set(v) = sp.edit().putBoolean("economy", v).apply()

    var sounds: Boolean
        get() = sp.getBoolean("sounds", false)
        set(v) = sp.edit().putBoolean("sounds", v).apply()

    var wallpaper: String?
        get() = sp.getString("wallpaper", null)
        set(v) = sp.edit().putString("wallpaper", v).apply()

    /** 0 - ананасы, 1 - пузырьки, 2 - без украшений */
    var decor: Int
        get() = sp.getInt("decor", 2).coerceIn(0, 2)
        set(v) = sp.edit().putInt("decor", v).apply()

    /** 0 - мало, 1 - средне, 2 - много */
    var density: Int
        get() = sp.getInt("density", 1).coerceIn(0, 2)
        set(v) = sp.edit().putInt("density", v).apply()

    var columns: Int
        get() = sp.getInt("columns", 5).coerceIn(4, 6)
        set(v) = sp.edit().putInt("columns", v).apply()

    /** 0 - авто (13 дек - 13 янв), 1 - всегда, 2 - выключено */
    var newYear: Int
        get() = sp.getInt("newyear", 0).coerceIn(0, 2)
        set(v) = sp.edit().putInt("newyear", v).apply()

    var pinned: Set<String>
        get() = HashSet(sp.getStringSet("pinned", emptySet()) ?: emptySet())
        set(v) = sp.edit().putStringSet("pinned", HashSet(v)).apply()

    /** Приложения, скрытые с главного экрана */
    var hidden: Set<String>
        get() = HashSet(sp.getStringSet("hidden", emptySet()) ?: emptySet())
        set(v) = sp.edit().putStringSet("hidden", HashSet(v)).apply()

    /** Показывать ли погоду в шапке */
    var weatherOn: Boolean
        get() = sp.getBoolean("weather_on", true)
        set(v) = sp.edit().putBoolean("weather_on", v).apply()

    /** Город для погоды (по умолчанию Москва). При смене кэш сбрасывается. */
    var city: City
        get() = City(
            sp.getString("city_name", null) ?: "Москва",
            sp.getString("city_lat", null)?.toDoubleOrNull() ?: 55.7558,
            sp.getString("city_lon", null)?.toDoubleOrNull() ?: 37.6173
        )
        set(v) = sp.edit()
            .putString("city_name", v.name)
            .putString("city_lat", v.lat.toString())
            .putString("city_lon", v.lon.toString())
            .remove("weather_cache")
            .apply()

    var weatherCache: String?
        get() = sp.getString("weather_cache", null)
        set(v) = sp.edit().putString("weather_cache", v).apply()
}
