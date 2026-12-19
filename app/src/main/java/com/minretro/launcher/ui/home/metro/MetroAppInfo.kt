package com.minretro.launcher.ui.home.metro

import androidx.compose.ui.graphics.ImageBitmap

/** One launcher entry, read directly from the package manager. */
data class MetroAppInfo(
    val packageName: String,
    val activityName: String,
    val name: String,
    val icon: ImageBitmap? = null
) {
    val id: String get() = "$packageName|$activityName"
}
