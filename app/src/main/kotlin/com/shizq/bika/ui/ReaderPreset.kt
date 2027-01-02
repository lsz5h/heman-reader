package com.shizq.bika.ui

import org.json.JSONObject

/**
 * Snapshot of the reader's global presentation settings. Per-work mode
 * overrides, reading position and active auto-scroll are deliberately not
 * part of a preset.
 */
internal data class ReaderPreset(
    val mode: String,
    val autoSpeed: Int,
    val eyeDim: Float,
    val background: String,
    val tapZone: String,
    val volumeKeys: Boolean,
    val invertVolumeKeys: Boolean,
    val showPageNumber: Boolean,
    val keepScreenOn: Boolean,
    val webtoonGap: Int,
    val webtoonSidePadding: Int,
    val cropBorders: Boolean,
    val doublePage: Boolean,
    val autoMode: Boolean,
    val doubleTapZoom: Boolean,
    val eink: Boolean,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("mode", mode)
        .put("autoSpeed", autoSpeed)
        .put("eyeDim", eyeDim.toDouble())
        .put("background", background)
        .put("tapZone", tapZone)
        .put("volumeKeys", volumeKeys)
        .put("invertVolumeKeys", invertVolumeKeys)
        .put("showPageNumber", showPageNumber)
        .put("keepScreenOn", keepScreenOn)
        .put("webtoonGap", webtoonGap)
        .put("webtoonSidePadding", webtoonSidePadding)
        .put("cropBorders", cropBorders)
        .put("doublePage", doublePage)
        .put("autoMode", autoMode)
        .put("doubleTapZoom", doubleTapZoom)
        .put("eink", eink)

    fun summary(): String {
        val parts = mutableListOf(
            MangaReaderMode.fromKey(mode).label,
        )
        if (autoMode) parts += "自动识别"
        if (doublePage) parts += "双页"
        if (cropBorders) parts += "裁白边"
        if (eink) parts += "墨水屏"
        if (doubleTapZoom) parts += "双击缩放"
        if (volumeKeys) parts += "音量键"
        return parts.joinToString(" · ")
    }

    companion object {
        fun fromJson(obj: JSONObject): ReaderPreset = ReaderPreset(
            mode = obj.optString("mode", MangaReaderMode.WEBTOON.key),
            autoSpeed = obj.optInt("autoSpeed", 5).coerceIn(1, 10),
            eyeDim = obj.optDouble("eyeDim", 0.0).toFloat().coerceIn(0f, 0.6f),
            background = obj.optString("background", UnifiedReaderBackground.BLACK.name),
            tapZone = obj.optString("tapZone", UnifiedReaderTapZone.DEFAULT.name),
            volumeKeys = obj.optBoolean("volumeKeys", false),
            invertVolumeKeys = obj.optBoolean("invertVolumeKeys", false),
            showPageNumber = obj.optBoolean("showPageNumber", true),
            keepScreenOn = obj.optBoolean("keepScreenOn", true),
            webtoonGap = obj.optInt("webtoonGap", 0).coerceIn(0, 24),
            webtoonSidePadding = obj.optInt("webtoonSidePadding", 0).coerceIn(0, 32),
            cropBorders = obj.optBoolean("cropBorders", false),
            doublePage = obj.optBoolean("doublePage", false),
            autoMode = obj.optBoolean("autoMode", false),
            doubleTapZoom = obj.optBoolean("doubleTapZoom", true),
            eink = obj.optBoolean("eink", false),
        )
    }
}
