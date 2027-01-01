package com.shizq.bika.ui

import java.util.Locale

/**
 * Pixiv detail pages fetch full-resolution originals. Those can be several
 * megabytes (or time out / be rate-limited), so keep the matching 600x1200
 * master thumbnail as a lightweight fallback for the same page.
 */
internal fun pixivThumbnailUrl(originalUrl: String?): String? {
    val raw = originalUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val pathAndHost = raw.substringBefore('#').substringBefore('?')
    if (!pathAndHost.startsWith("https://", ignoreCase = true)) return null
    val hostStart = "https://".length
    val pathStart = pathAndHost.indexOf('/', hostStart)
    if (pathStart < 0) return null
    val host = pathAndHost.substring(hostStart, pathStart).lowercase(Locale.ROOT)
    if (host != "i.pixiv.re" && host != "i.pximg.net") return null
    val path = pathAndHost.substring(pathStart)
    val originalMarker = "/img-original/"
    if (!path.startsWith(originalMarker)) return null
    val relative = path.removePrefix(originalMarker)
    val stem = relative.substringBeforeLast('.', relative)
    if (stem.isBlank() || stem.endsWith("/")) return null
    return "https://i.pixiv.re/c/600x1200_90/img-master/${stem}_master1200.jpg"
}
