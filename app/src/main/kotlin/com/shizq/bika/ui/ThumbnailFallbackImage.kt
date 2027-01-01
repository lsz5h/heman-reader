package com.shizq.bika.ui

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

private const val IMAGE_FALLBACK_TAG = "SanyuanseImageFallback"

/**
 * Shows the thumbnail while the full-size image is loading, then swaps in the
 * full-size image on success. If the full-size request fails, the thumbnail
 * stays on screen instead of leaving an empty card.
 *
 * When only one URL is available it is loaded directly, so callers can use
 * this everywhere without special-casing single-source covers.
 */
@Composable
internal fun ThumbnailFallbackImage(
    primaryUrl: String?,
    fallbackUrl: String? = null,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallbackContentScale: ContentScale = contentScale,
    contentAlignment: Alignment = Alignment.Center,
) {
    val primary = remember(primaryUrl) {
        primaryUrl?.trim()?.takeIf { it.isNotEmpty() }
    }
    val fallback = remember(fallbackUrl, primary) {
        fallbackUrl?.trim()?.takeIf { it.isNotEmpty() && it != primary }
    }
    if (primary == null) {
        if (fallback != null) {
            AsyncImage(
                model = fallback,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = fallbackContentScale,
                alignment = contentAlignment,
            )
        }
        return
    }

    var primarySucceeded by remember(primary) { mutableStateOf(false) }
    var primaryFailed by remember(primary) { mutableStateOf(false) }
    Box(modifier = modifier, contentAlignment = contentAlignment) {
        if (!primarySucceeded && fallback != null) {
            AsyncImage(
                model = fallback,
                contentDescription = if (primaryFailed) {
                    listOfNotNull(contentDescription, "缩略图兜底").joinToString(" · ")
                } else {
                    null
                },
                modifier = Modifier.fillMaxSize(),
                contentScale = fallbackContentScale,
                alignment = contentAlignment,
            )
        }
        AsyncImage(
            model = primary,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            alignment = contentAlignment,
            onState = { state ->
                when (state) {
                    is AsyncImagePainter.State.Success -> primarySucceeded = true
                    is AsyncImagePainter.State.Error -> {
                        primaryFailed = true
                        Log.w(IMAGE_FALLBACK_TAG, "主图加载失败，保留缩略图: $primary")
                    }
                    else -> Unit
                }
            },
        )
    }
}
