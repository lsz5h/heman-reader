package com.shizq.bika.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import com.shizq.bika.core.model.theme.DarkThemeConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UnifiedGlobalSettings(
    val darkThemeConfig: DarkThemeConfig = DarkThemeConfig.FOLLOW_SYSTEM,
    val fontScale: Float = 1.0f,
    val usePredictiveBack: Boolean = false,
    val continuousScrollEnabled: Boolean = true,
    val secureScreenEnabled: Boolean = false,
    val autoCheckIn: Boolean = true,
    val downloadOverWifiOnly: Boolean = false,
    val maxConcurrentDownloads: Int = 3,
    val isLoggingEnabled: Boolean = false,
)

/**
 * Bridges Bika's persisted content preferences into the unified native UI.
 * Only preferences that change what the unified app shows are exposed here;
 * upstream theme / typography / animation settings stay out of our settings.
 */
@HiltViewModel
class UnifiedPreferencesViewModel @Inject constructor(
    private val userPreferences: UserPreferencesDataSource,
) : ViewModel() {
    val bikaBlockedTags: StateFlow<Set<String>> = userPreferences.userData
        .map { it.filter.blockedTags }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val globalSettings: StateFlow<UnifiedGlobalSettings> = userPreferences.userData
        .map { preferences ->
            UnifiedGlobalSettings(
                darkThemeConfig = preferences.theme.darkThemeConfig,
                fontScale = preferences.app.fontScale,
                usePredictiveBack = preferences.app.predictiveBackEnabled,
                continuousScrollEnabled = preferences.app.continuousScrollEnabled,
                secureScreenEnabled = preferences.app.secureScreenEnabled,
                autoCheckIn = preferences.app.autoCheckIn,
                downloadOverWifiOnly = preferences.download.overWifiOnly,
                maxConcurrentDownloads = preferences.download.maxConcurrentDownloads,
                isLoggingEnabled = preferences.network.isLoggingEnabled,
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            UnifiedGlobalSettings(),
        )

    fun addBikaBlockedTag(raw: String) {
        val tag = raw.trim().trimStart('#').trim()
        if (tag.isEmpty()) return
        viewModelScope.launch { userPreferences.addBlockedTag(tag) }
    }

    fun removeBikaBlockedTag(tag: String) {
        viewModelScope.launch { userPreferences.removeBlockedTag(tag) }
    }

    fun setDarkTheme(config: DarkThemeConfig) {
        viewModelScope.launch { userPreferences.setDarkThemeConfig(config) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { userPreferences.setFontScale(scale) }
    }

    fun setUsePredictiveBack(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setUsePredictiveBack(enabled) }
    }

    fun setContinuousScrollEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setContinuousScrollEnabled(enabled) }
    }

    fun setSecureScreenEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setSecureScreenEnabled(enabled) }
    }

    fun setAutoCheckIn(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setAutoCheckIn(enabled) }
    }

    fun setDownloadOverWifiOnly(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setDownloadOverWifiOnly(enabled) }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        viewModelScope.launch { userPreferences.setMaxConcurrentDownloads(count) }
    }

    fun setLoggingEnabled(enabled: Boolean) {
        viewModelScope.launch { userPreferences.setIsLoggingEnabled(enabled) }
    }
}
