package com.shizq.bika.ui

import android.content.Context

/**
 * Versioned first-run notice. Bump CURRENT_VERSION when the notice text changes
 * materially so returning users see the updated terms once.
 */
internal object UnifiedNotice {
    const val CURRENT_VERSION = 1
    private const val PREFS = "unified_notice"
    private const val KEY_VERSION = "accepted_version"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasAccepted(context: Context): Boolean =
        prefs(context).getInt(KEY_VERSION, 0) >= CURRENT_VERSION

    fun accept(context: Context) {
        prefs(context).edit().putInt(KEY_VERSION, CURRENT_VERSION).apply()
    }
}
