package com.custom.tvlauncher

import android.content.Intent
import android.graphics.drawable.Drawable

data class AppInfo(
    val label: String,
    val pkg: String,
    val banner: Drawable,
    val intent: Intent,
    val canManage: Boolean = true,
    val onOpen: (() -> Unit)? = null
)
