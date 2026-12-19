package com.custom.tvlauncher

import java.util.Calendar

object Season {
    /** mode: 0 - авто (13 декабря - 13 января), 1 - всегда, 2 - выключено */
    fun isNewYear(mode: Int): Boolean {
        if (mode == 1) return true
        if (mode == 2) return false
        val c = Calendar.getInstance()
        val m = c.get(Calendar.MONTH)
        val d = c.get(Calendar.DAY_OF_MONTH)
        return (m == Calendar.DECEMBER && d >= 13) || (m == Calendar.JANUARY && d <= 13)
    }
}
