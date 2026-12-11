package com.example.vaku.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.ActivityRepository
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import com.example.vaku.core.util.allTagsByUse
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Feeds the star rating bar of [PhotoViewer]. Lives here (instead of in Home / Collections / Search) so every
 * screen that opens the viewer gets ratings without any extra parameters.
 */
@HiltViewModel
class ViewerRatingViewModel @Inject constructor(
    pref: VakuPref,
    private val activity: ActivityRepository,
) : ViewModel() {

    /** The Profile switch. Off by default, so the viewer shows no stars until the user turns it on. */
    val enabled: StateFlow<Boolean> = pref.observeRatingsEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** photo id -> 1..5. */
    val ratings: StateFlow<Map<Long, Int>> = activity.ratings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The Profile switch for tags. Off by default: no "Add Tags" card in the info panel until it is on. */
    val tagsEnabled: StateFlow<Boolean> = pref.observeTagsEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** photo id -> tags, A to Z. */
    val tags: StateFlow<Map<Long, List<String>>> = activity.tags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Every tag in use, most used first: offered as suggestions in the tag editor. */
    val allTags: StateFlow<List<String>> = activity.tags
        .map { allTagsByUse(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setTags(id: Long, tags: List<String>) {
        viewModelScope.launch { activity.setTags(id, tags) }
    }

    /** Tapping the star that is already the rating clears it, like the iPhone. */
    fun rate(id: Long, stars: Int) {
        val now = ratings.value[id] ?: 0
        viewModelScope.launch { activity.setRating(id, if (stars == now) 0 else stars) }
    }
}