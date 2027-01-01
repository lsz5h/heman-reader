package com.shizq.bika.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.URI
import java.net.URLDecoder

/**
 * Session-wide "last keyword" bridge for the three sources.
 *
 * Search itself stays native in each source; this only remembers the keyword
 * the user last typed there so the unified search can offer it back later.
 */
object UnifiedSearchBridge {
    var lastQuery by mutableStateOf("")
        private set
    var lastSourceLabel by mutableStateOf<String?>(null)
        private set

    fun remember(query: String, sourceLabel: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        if (lastQuery != clean || lastSourceLabel != sourceLabel) {
            lastQuery = clean
            lastSourceLabel = sourceLabel
        }
    }
}

/** Extracts JMComic3's `?filter=` keyword from a same-origin search route. */
internal fun jmSearchQueryFromUrl(raw: String?): String? {
    val uri = parseLocalUri(raw) ?: return null
    if (uri.rawPath != "/search") return null
    val query = uri.rawQuery ?: return null
    val filter = query.split('&')
        .firstOrNull { it.substringBefore('=') == "filter" }
        ?.substringAfter('=', "")
        ?.takeIf { it.isNotBlank() }
        ?: return null
    return decodeUrlComponent(filter)
}

/** Extracts the `:keyword` segment from Pixiv Viewer's `/search/:keyword` route. */
internal fun pixivSearchQueryFromUrl(raw: String?): String? {
    val uri = parseLocalUri(raw) ?: return null
    val path = uri.rawPath ?: return null
    if (!path.startsWith("/search/")) return null
    val encoded = path.removePrefix("/search/")
    if (encoded.isBlank() || encoded.contains('/')) return null
    return decodeUrlComponent(encoded)
}

private fun parseLocalUri(raw: String?): URI? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (!uri.host.equals("localhost", ignoreCase = true)) return null
    if (!uri.scheme.equals("http", ignoreCase = true) &&
        !uri.scheme.equals("https", ignoreCase = true)
    ) {
        return null
    }
    return uri
}

private fun decodeUrlComponent(value: String): String? =
    runCatching { URLDecoder.decode(value, "UTF-8").trim() }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
