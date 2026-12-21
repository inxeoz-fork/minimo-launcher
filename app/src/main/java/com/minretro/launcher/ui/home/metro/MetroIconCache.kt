package com.minretro.launcher.ui.home.metro

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** One saved app entry. The pixels are the finished four-tone icon. */
internal data class CachedAppIcon(
    val id: String,
    val packageName: String,
    val activityName: String,
    val name: String,
    val lastUpdate: Long,
    val pixels: IntArray?
) {
    fun toAppInfo(): MetroAppInfo = MetroAppInfo(
        packageName = packageName,
        activityName = activityName,
        name = name,
        icon = pixels?.let(::metroBitmapFromPixels)
    )
}

/** Keeps the converted icons in app storage so a new launch does not draw them again. */
internal class MetroIconCache(context: Context) {
    private val file = File(context.applicationContext.filesDir, "metro_app_icons.bin")

    fun read(): List<CachedAppIcon> {
        if (!file.exists()) return emptyList()
        return try {
            DataInputStream(BufferedInputStream(file.inputStream())).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != VERSION) return emptyList()
                val count = input.readInt()
                if (count < 0 || count > MAX_APPS) return emptyList()
                val result = ArrayList<CachedAppIcon>(count)
                repeat(count) {
                    val id = input.readUTF()
                    val packageName = input.readUTF()
                    val activityName = input.readUTF()
                    val name = input.readUTF()
                    val lastUpdate = input.readLong()
                    val length = input.readInt()
                    if (length != 0 && length != ICON_PIXELS * ICON_PIXELS) {
                        throw IOException("bad icon length")
                    }
                    val pixels = if (length == 0) null else IntArray(length) { input.readInt() }
                    result += CachedAppIcon(id, packageName, activityName, name, lastUpdate, pixels)
                }
                result
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun write(apps: List<CachedAppIcon>) {
        val temporary = File(file.parentFile, file.name + ".tmp")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(VERSION)
                output.writeInt(apps.size)
                apps.forEach { app ->
                    output.writeUTF(app.id)
                    output.writeUTF(app.packageName)
                    output.writeUTF(app.activityName)
                    output.writeUTF(app.name)
                    output.writeLong(app.lastUpdate)
                    val pixels = app.pixels
                    output.writeInt(pixels?.size ?: 0)
                    pixels?.forEach(output::writeInt)
                }
            }
            if (!temporary.renameTo(file)) throw IOException("cache replace failed")
        } catch (_: Exception) {
            temporary.delete()
        }
    }

    private companion object {
        const val MAGIC = 0x4D455452
        const val VERSION = 1
        const val MAX_APPS = 1000
    }
}
