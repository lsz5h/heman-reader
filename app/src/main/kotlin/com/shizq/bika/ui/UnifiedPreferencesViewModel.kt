package com.shizq.bika.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shizq.bika.core.datastore.UserPreferencesDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    fun addBikaBlockedTag(raw: String) {
        val tag = raw.trim().trimStart('#').trim()
        if (tag.isEmpty()) return
        viewModelScope.launch { userPreferences.addBlockedTag(tag) }
    }

    fun removeBikaBlockedTag(tag: String) {
        viewModelScope.launch { userPreferences.removeBlockedTag(tag) }
    }
}
