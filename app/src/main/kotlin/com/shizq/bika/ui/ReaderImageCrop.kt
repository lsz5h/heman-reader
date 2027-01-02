package com.shizq.bika.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Trims uniform near-white margins from a page image. The operation is
 * conservative: it only runs when the detected content still covers at least
 * 55% of the original area, so full-colour pages and images with dark edges
 * are left untouched. Runs off the main thread.
 */
internal suspend fun cropWhiteBorders(source: ImageBitmap): ImageBitmap = withContext(Dispatchers.Default) {
    val bitmap = source.asAndroidBitmap()
    val width = bitmap.width
    val height = bitmap.height
    if (width < 16 || height < 16) return@withContext source

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            val color = pixels[row + x]
            val alpha = (color ushr 24) and 0xFF
            if (alpha <= 16) continue
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            if (r < 245 || g < 245 || b < 245) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (maxX < minX || maxY < minY) return@withContext source

    val cropWidth = maxX - minX + 1
    val cropHeight = maxY - minY + 1
    val trimLeft = minX
    val trimTop = minY
    val trimRight = width - 1 - maxX
    val trimBottom = height - 1 - maxY
    val minTrimX = (width * 0.02f).toInt().coerceAtLeast(1)
    val minTrimY = (height * 0.02f).toInt().coerceAtLeast(1)
    if (trimLeft < minTrimX && trimRight < minTrimX &&
        trimTop < minTrimY && trimBottom < minTrimY
    ) {
        return@withContext source
    }
    if (cropWidth.toLong() * cropHeight < width.toLong() * height * 55L / 100L) {
        return@withContext source
    }
    Bitmap.createBitmap(bitmap, minX, minY, cropWidth, cropHeight).asImageBitmap()
}
