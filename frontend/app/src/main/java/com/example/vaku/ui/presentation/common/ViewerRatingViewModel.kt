package com.example.vaku.ui.presentation.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.data.ActivityRepository
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    /** Tapping the star that is already the rating clears it, like the iPhone. */
    fun rate(id: Long, stars: Int) {
        val now = ratings.value[id] ?: 0
        viewModelScope.launch { activity.setRating(id, if (stars == now) 0 else stars) }
    }
}