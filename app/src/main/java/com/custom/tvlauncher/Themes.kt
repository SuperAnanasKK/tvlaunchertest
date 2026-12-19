package com.custom.tvlauncher

import android.graphics.Color

class LauncherTheme(
    val name: String,
    val bg: IntArray,
    val text: Int,
    val textSoft: Int,
    val card: Int,
    val cardFocus: Int,
    val stroke: Int,
    val glow: Int
)

object Themes {
    private fun c(s: String): Int = Color.parseColor(s)

    val all: List<LauncherTheme> = listOf(
        LauncherTheme(
            "Ананасовый",
            intArrayOf(c("#FF7A00"), c("#FFA000"), c("#FFD54F")),
            c("#4E2600"), c("#994E2600"), c("#59FFFFFF"), c("#FFFFF8E1"), c("#5D2E00"), c("#66FFFFFF")
        ),
        LauncherTheme(
            "Закат",
            intArrayOf(c("#FF512F"), c("#DD2476"), c("#5B1A8B")),
            c("#FFFFFF"), c("#CCFFFFFF"), c("#26FFFFFF"), c("#55FFFFFF"), c("#FFFFFF"), c("#55FFD180")
        ),
        LauncherTheme(
            "Океан",
            intArrayOf(c("#0F2027"), c("#203A43"), c("#2C5364")),
            c("#FFFFFF"), c("#B3FFFFFF"), c("#22FFFFFF"), c("#44FFFFFF"), c("#80DEEA"), c("#4426C6DA")
        ),
        LauncherTheme(
            "Мята",
            intArrayOf(c("#0B8F7E"), c("#38C97A"), c("#B6E86B")),
            c("#0B3D2E"), c("#990B3D2E"), c("#59FFFFFF"), c("#FFF1FFF3"), c("#0B3D2E"), c("#66FFFFFF")
        ),
        LauncherTheme(
            "Ночь",
            intArrayOf(c("#0F0C29"), c("#302B63"), c("#24243E")),
            c("#FFFFFF"), c("#B3FFFFFF"), c("#26FFFFFF"), c("#44FFFFFF"), c("#FFFFFF"), c("#447C4DFF")
        )
    )
}
