package com.example.ui.util

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import java.util.Locale

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

fun Int.toFaDigits(): String = toString().toFaDigits()

fun String.toFaDigits(): String {
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '0'..'9') sb.append(PERSIAN_DIGITS[ch - '0']) else sb.append(ch)
    }
    return sb.toString()
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = (ms / 1000L).toInt()
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatDurationSec(sec: Int): String {
    if (sec <= 0) return "--:--"
    return formatDurationMs(sec * 1000L)
}

fun formatBytesFa(bytes: Long): String {
    if (bytes <= 0L) return "۰ مگابایت"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 1.0) {
        val kb = (bytes / 1024.0).toInt().coerceAtLeast(1)
        "${kb.toFaDigits()} کیلوبایت"
    } else {
        String.format(Locale.US, "%.1f", mb).toFaDigits() + " مگابایت"
    }
}

/**
 * Extracts a rich, atmospheric accent color from album artwork for the cinematic full player.
 */
fun extractAmbientAccentColor(bitmap: Bitmap?, fallback: Color): Color {
    if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return fallback
    return try {
        val scaled = Bitmap.createScaledBitmap(bitmap, 20, 20, true)
        var bestColor = 0
        var bestScore = -1f
        val hsv = FloatArray(3)
        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val pixel = scaled.getPixel(x, y)
                if (AndroidColor.alpha(pixel) < 180) continue
                AndroidColor.colorToHSV(pixel, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                // Prefer vivid, mid-bright colors that glow nicely on dark obsidian
                if (value < 0.22f || value > 0.94f) continue
                val score = (sat * 1.8f) + (1f - kotlin.math.abs(value - 0.58f))
                if (score > bestScore) {
                    bestScore = score
                    bestColor = pixel
                }
            }
        }
        if (scaled != bitmap) scaled.recycle()
        if (bestScore > 0.45f) {
            AndroidColor.colorToHSV(bestColor, hsv)
            hsv[1] = hsv[1].coerceIn(0.35f, 0.80f)
            hsv[2] = hsv[2].coerceIn(0.35f, 0.65f)
            Color(AndroidColor.HSVToColor(hsv))
        } else {
            fallback
        }
    } catch (_: Throwable) {
        fallback
    }
}
