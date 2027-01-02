package com.shizq.bika.ui

import android.view.KeyEvent

/**
 * Activity-level hardware-key bridge for the active unified reader. The reader
 * installs a handler only while its full-screen content is visible and volume
 * key navigation is enabled, so other screens keep normal volume behavior.
 */
internal object UnifiedReaderVolumeKeys {
    @Volatile
    var handler: ((Int) -> Boolean)? = null

    fun onKeyEvent(event: KeyEvent): Boolean {
        val active = handler ?: return false
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            active(event.keyCode)
        }
        return true
    }
}
