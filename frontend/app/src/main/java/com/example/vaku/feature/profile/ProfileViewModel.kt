package com.example.vaku.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.domain.repository.AuthRepository
import com.example.vaku.data.pref.VakuPref
import com.example.vaku.core.util.tagCounts
import com.example.vaku.core.common.Resource
import com.example.vaku.domain.repository.PhotoHashRepository
import com.example.vaku.domain.repository.PhotoRepository
import com.example.vaku.feature.upload.UploadManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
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
    /** Chosen on Edit profile. null = none, so the start of the email is shown. */
    val name: String? = null,
    /** Chosen preset avatar. null = the initial letter. */
    val avatarId: String? = null,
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
    val initial: String? get() = (name ?: email)?.trim()?.firstOrNull()?.uppercase()
}

/** Where "Delete my data from Vaku" stands, after the user confirmed it. */
sealed interface DeleteDataState {
    data object Idle : DeleteDataState
    data object Deleting : DeleteDataState
    data object Deleted : DeleteDataState
    data class Failed(val message: String) : DeleteDataState
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val pref: VakuPref,
    private val activity: ActivityRepository,
    private val photos: PhotoRepository,
    private val hashes: PhotoHashRepository,
    private val uploads: UploadManager,
    private val auth: AuthRepository,
) : ViewModel() {

    private val _deleteAccount = MutableStateFlow<DeleteDataState>(DeleteDataState.Idle)
    val deleteAccount: StateFlow<DeleteDataState> = _deleteAccount.asStateFlow()

    /** On [DeleteDataState.Deleted] the screen signs out. */
    fun deleteAccount(password: String) {
        if (_deleteAccount.value == DeleteDataState.Deleting) return
        _deleteAccount.value = DeleteDataState.Deleting
        viewModelScope.launch {
            // Uploads are cancelled only once the server has accepted the password. Signing out clears the rest
            val result = auth.deleteAccount(password, onUploadsRunning = uploads::cancelAll)
            _deleteAccount.value = if (result is Resource.Error) {
                DeleteDataState.Failed(result.message ?: "Couldn't delete your account")
            } else {
                // Before signing out, while the account is still known
                pref.clearProfile()
                DeleteDataState.Deleted
            }
        }
    }

    fun dismissAccountResult() {
        if (_deleteAccount.value != DeleteDataState.Deleting) _deleteAccount.value = DeleteDataState.Idle
    }

    private val _deleteData = MutableStateFlow<DeleteDataState>(DeleteDataState.Idle)
    val deleteData: StateFlow<DeleteDataState> = _deleteData.asStateFlow()

    fun deleteMyData() {
        if (_deleteData.value == DeleteDataState.Deleting) return
        _deleteData.value = DeleteDataState.Deleting
        viewModelScope.launch {
            // Finished even if the screen goes away: the phone must not keep showing deleted photos as uploaded
            withContext(NonCancellable) {
                // First, so nothing queued is uploaded again right after the delete
                uploads.cancelAll()
                val result = photos.deleteMyData()
                _deleteData.value = if (result is Resource.Error) {
                    DeleteDataState.Failed(result.message ?: "Couldn't delete your data")
                } else {
                    hashes.clearServerHashes()
                    // The tags stay on the phone. Send them again if their photos are ever uploaded again
                    activity.tags.first().keys.forEach { activity.markTagsForResend(it) }
                    DeleteDataState.Deleted
                }
            }
        }
    }

    fun dismissDeleteResult() {
        if (_deleteData.value != DeleteDataState.Deleting) _deleteData.value = DeleteDataState.Idle
    }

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
        .combine(combine(pref.observeProfileName(), pref.observeProfileAvatar(), ::Pair)) { state, (name, avatar) ->
            state.copy(name = name, avatarId = avatar)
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