package com.example.vaku.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.core.util.tagCounts
import kotlinx.coroutines.flow.map
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ProfileUiState(
    /** false until the saved email has been read, so the placeholder doesn't flash. */
    val loaded: Boolean = false,
    /** null or blank = nothing saved (e.g. logged in before the email was being stored). */
    val email: String? = null,
    /** "Upload on Wi-Fi only". */
    val wifiOnly: Boolean = false,
    /** 5-star ratings in the photo viewer. Off by default. */
    val ratingsEnabled: Boolean = false,
    /** Tags on photos. Off by default. */
    val tagsEnabled: Boolean = false,
    /** Save the tags of uploaded photos to the account. */
    val tagSync: Boolean = true,
    /** "Remove metadata" in the photo menu and selection bar. Off by default. */
    val metadataRemoval: Boolean = false,
) {
    val hasEmail: Boolean get() = !email.isNullOrBlank()

    /** First letter of the email, for the avatar. Null when there is no email. */
    val initial: String? get() = email?.trim()?.firstOrNull()?.uppercase()
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val pref: VakuPref,
    private val activity: ActivityRepository,
) : ViewModel() {

    /** Every tag with the number of photos that have it, most used first. */
    val tags: StateFlow<List<Pair<String, Int>>> = activity.tags
        .map { tagCounts(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun renameTag(old: String, new: String) {
        viewModelScope.launch { activity.renameTag(old, new) }
    }

    fun deleteTag(tag: String) {
        viewModelScope.launch { activity.deleteTag(tag) }
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        pref.observeUserEmail(),
        pref.observeWifiOnlyUploads(),
        pref.observeRatingsEnabled(),
        combine(pref.observeTagsEnabled(), pref.observeTagSyncEnabled()) { on, sync -> on to sync },
        pref.observeMetadataRemovalEnabled(),
    ) { email, wifiOnly, ratings, tags, metadataRemoval ->
        ProfileUiState(
            loaded = true, email = email, wifiOnly = wifiOnly, ratingsEnabled = ratings,
            tagsEnabled = tags.first, tagSync = tags.second, metadataRemoval = metadataRemoval,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun setRatingsEnabled(enabled: Boolean) {
        viewModelScope.launch { pref.setRatingsEnabled(enabled) }
    }

    fun setTagsEnabled(enabled: Boolean) {
        viewModelScope.launch { pref.setTagsEnabled(enabled) }
    }

    fun setMetadataRemoval(enabled: Boolean) {
        viewModelScope.launch { pref.setMetadataRemovalEnabled(enabled) }
    }

    fun setTagSync(enabled: Boolean) {
        viewModelScope.launch { pref.setTagSyncEnabled(enabled) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { pref.setWifiOnlyUploads(enabled) }
    }
}