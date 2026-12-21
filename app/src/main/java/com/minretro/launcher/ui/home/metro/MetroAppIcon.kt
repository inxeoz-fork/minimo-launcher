package com.minretro.launcher.ui.home.metro

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import com.minretro.launcher.ui.theme.LcdMetroColors

internal const val ICON_PIXELS = 96
private const val COLOUR_SCORE_LIMIT = 185
private const val SATURATION_LIMIT = 0.2f
private const val SPREAD_LIMIT = 48
private const val TONE_CUT_1 = 64
private const val TONE_CUT_2 = 128
private const val TONE_CUT_3 = 192
private const val LUMA_RED = 299
private const val LUMA_GREEN = 587
private const val LUMA_BLUE = 114
private const val LUMA_DIVISOR = 1000
private const val MAX_CHANNEL = 255

/**
 * Converts app icons to four LCD tones. One loader serves the whole app list, so it reuses
 * the pixel buffers instead of allocating them once per app.
 */
internal class MetroIconLoader {
    private val pixels = IntArray(ICON_PIXELS * ICON_PIXELS)
    private val scratch = Bitmap.createBitmap(ICON_PIXELS, ICON_PIXELS, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(scratch)
    private val scores = IntArray(ICON_PIXELS * ICON_PIXELS)
    private val tones = intArrayOf(
        LcdMetroColors.Ink.toArgb() and 0xFFFFFF,
        LcdMetroColors.Muted.toArgb() and 0xFFFFFF,
        LcdMetroColors.Rule.toArgb() and 0xFFFFFF,
        LcdMetroColors.IconGreen.toArgb() and 0xFFFFFF
    )
    private var lowest = 0
    private var spread = 0

    /** Returns the toned pixels so the cache can store them without drawing the icon again. */
    internal fun loadPixels(packageManager: PackageManager, app: MetroAppInfo): IntArray? {
        val drawable = try {
            packageManager.getActivityIcon(ComponentName(app.packageName, app.activityName))
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        return try {
            scratch.eraseColor(0)
            drawable.setBounds(0, 0, ICON_PIXELS, ICON_PIXELS)
            drawable.draw(canvas)
            scratch.getPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS)
            scorePixels()
            applyTones()
            pixels.copyOf()
        } catch (_: Exception) {
            null
        }
    }

    private fun scorePixels() {
        var low = MAX_CHANNEL
        var high = 0
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val alpha = pixel ushr 24
            if (alpha == 0) {
                scores[index] = 0
                continue
            }
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            val brightest = maxOf(red, green, blue)
            val darkest = minOf(red, green, blue)
            val saturation = if (brightest == 0) 0f else (brightest - darkest).toFloat() / brightest
            val luminance = (red * LUMA_RED + green * LUMA_GREEN + blue * LUMA_BLUE) / LUMA_DIVISOR
            val score = if (saturation >= SATURATION_LIMIT) minOf(luminance, COLOUR_SCORE_LIMIT) else luminance
            scores[index] = score
            if (score < low) low = score
            if (score > high) high = score
        }
        lowest = low
        spread = high - low
    }

    private fun applyTones() {
        for (index in pixels.indices) {
            val alpha = pixels[index] ushr 24
            if (alpha == 0) continue
            val score = scores[index]
            val value = if (spread >= SPREAD_LIMIT) {
                (score - lowest) * MAX_CHANNEL / spread
            } else {
                score
            }
            val tone = when {
                value < TONE_CUT_1 -> tones[0]
                value < TONE_CUT_2 -> tones[1]
                value < TONE_CUT_3 -> tones[2]
                else -> tones[3]
            }
            pixels[index] = (alpha shl 24) or tone
        }
    }
}

/** Builds the image that the launcher draws from cached pixels. */
internal fun metroBitmapFromPixels(pixels: IntArray): ImageBitmap {
    val bitmap = Bitmap.createBitmap(ICON_PIXELS, ICON_PIXELS, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, ICON_PIXELS, 0, 0, ICON_PIXELS, ICON_PIXELS)
    return bitmap.asImageBitmap()
}

/** The icon sits to the left of the app name on every screen. */
@Composable
fun MetroAppIcon(app: MetroAppInfo, size: Dp, modifier: Modifier = Modifier) {
    val icon = app.icon
    if (icon == null) {
        Box(modifier.size(size).background(LcdMetroColors.Rule))
    } else {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = modifier.size(size),
            contentScale = ContentScale.Fit
        )
    }
}
