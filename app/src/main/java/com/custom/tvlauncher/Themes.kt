package com.custom.tvlauncher

import android.graphics.Color

class LauncherTheme(
    val name: String, val bg: IntArray, val text: Int, val textSoft: Int,
    val card: Int, val cardFocus: Int, val stroke: Int, val glow: Int
)

object Themes {
    private fun c(s: String) = Color.parseColor(s)
    val all = listOf(
        LauncherTheme("Графит", intArrayOf(c("#111315"), c("#202326"), c("#292C2F")), c("#F4F2EE"), c("#A9AAA8"), c("#CC25282B"), c("#E62E3235"), c("#66FFFFFF"), c("#665F8290")),
        LauncherTheme("Полночь", intArrayOf(c("#080F1D"), c("#101D31"), c("#17283D")), c("#F1F5FC"), c("#AAB8CC"), c("#CC172438"), c("#E622344B"), c("#66D9E8FF"), c("#665C91D8")),
        LauncherTheme("Бронза", intArrayOf(c("#171411"), c("#282019"), c("#33291F")), c("#F6F0E5"), c("#B7A995"), c("#CC30271E"), c("#E63B3024"), c("#66E7C58A"), c("#66C18B4A"))
    )
}
