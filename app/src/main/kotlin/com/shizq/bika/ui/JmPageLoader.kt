package com.shizq.bika.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Loads and descrambles a JM reader page natively.
 *
 * The slice-reordering algorithm is a Kotlin port of the bundled web app's
 * `utils/Function.js :: scramble_image` / `get_num` (the original uses canvas
 * drawImage). The web reader only needs this when album id >= scramble_id and
 * the image is not a GIF.
 */
internal object JmPageLoader {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(35, TimeUnit.SECONDS)
        .build()

    fun load(albumId: String, scrambleId: String, page: JmPage): ImageBitmap {
        val request = Request.Builder()
            .url(page.url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            .header("Referer", "https://www.cdnbtd.net/")
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .get()
            .build()
        val bytes = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("图片 HTTP ${response.code}")
            response.body.bytes()
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("图片解码失败")
        val result = descrambleIfNeeded(decoded, albumId, scrambleId, page.url)
        if (result !== decoded) decoded.recycle()
        return result.asImageBitmap()
    }

    /** Loads a normal (non-descrambled) manga page, e.g. a Pixiv manga page. */
    fun loadPlain(url: String, referer: String = "https://www.pixiv.net/"): ImageBitmap {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .get()
        if (referer.isNotBlank()) builder.header("Referer", referer)
        val request = builder.build()
        val bytes = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("图片 HTTP ${response.code}")
            response.body.bytes()
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("图片解码失败")
        return decoded.asImageBitmap()
    }

    /**
     * Load a page that was previously saved by UnifiedDownloads. JM files are
     * still sliced, so the same album/scramble metadata is applied to the
     * local bytes; other sources are plain images.
     */
    fun loadLocal(
        localPath: String,
        albumId: String? = null,
        scrambleId: String? = null,
        pageUrl: String = "",
    ): ImageBitmap {
        val file = File(localPath)
        if (!file.isFile) throw IOException("离线图片不存在：${file.name}")
        val bytes = file.readBytes()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IOException("离线图片解码失败")
        if (albumId != null && scrambleId != null) {
            val result = descrambleIfNeeded(decoded, albumId, scrambleId, pageUrl)
            if (result !== decoded) decoded.recycle()
            return result.asImageBitmap()
        }
        return decoded.asImageBitmap()
    }

    internal fun descrambleIfNeeded(
        source: Bitmap,
        albumId: String,
        scrambleId: String,
        pageUrl: String,
    ): Bitmap {
        val aid = albumId.toIntOrNull() ?: return source
        val threshold = scrambleId.toIntOrNull() ?: return source
        if (pageUrl.contains(".gif", ignoreCase = true) || aid < threshold) return source
        val pageName = pageNameFromUrl(pageUrl) ?: return source
        val sliceCount = sliceCount(albumId, pageName)
        if (sliceCount <= 1) return source
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0 || height < sliceCount) return source

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()
        val remainder = height % sliceCount
        for (i in 0 until sliceCount) {
            var copyHeight = height / sliceCount
            var destY = copyHeight * i
            val sourceY = height - copyHeight * (i + 1) - remainder
            if (i == 0) {
                copyHeight += remainder
            } else {
                destY += remainder
            }
            if (copyHeight > 0) {
                canvas.drawBitmap(
                    source,
                    Rect(0, sourceY, width, sourceY + copyHeight),
                    Rect(0, destY, width, destY + copyHeight),
                    paint,
                )
            }
        }
        return output
    }

    private fun pageNameFromUrl(pageUrl: String): String? {
        val path = Uri.parse(pageUrl).lastPathSegment ?: return null
        return path.substringBefore('.', "").takeIf { it.isNotBlank() }
    }

    /** Port of get_num(aidB64, pageB64). Both arguments are the plain strings after atob. */
    internal fun sliceCount(albumId: String, pageName: String): Int {
        val digest = MessageDigest.getInstance("MD5")
            .digest((albumId + pageName).toByteArray(Charsets.UTF_8))
        val full = digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        var key = full.last().code
        val aid = albumId.toIntOrNull() ?: 0
        if (aid in 268850..421925) key %= 10 else if (aid >= 421926) key %= 8
        return when (key) {
            0 -> 2
            1 -> 4
            2 -> 6
            3 -> 8
            4 -> 10
            5 -> 12
            6 -> 14
            7 -> 16
            8 -> 18
            9 -> 20
            else -> 10
        }
    }
}
