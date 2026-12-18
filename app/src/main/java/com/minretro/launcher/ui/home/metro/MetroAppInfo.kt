package com.minretro.launcher.ui.home.metro

/** One launcher entry, read directly from the package manager. */
data class MetroAppInfo(
    val packageName: String,
    val activityName: String,
    val name: String
) {
    val id: String get() = "$packageName|$activityName"
}
