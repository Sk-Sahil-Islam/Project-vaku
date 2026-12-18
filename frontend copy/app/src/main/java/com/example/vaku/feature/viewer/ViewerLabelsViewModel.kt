package com.example.vaku.feature.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.repository.PhotoLabelRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Feeds the "Labels" card of the viewer's info panel: what the phone sees in a photo ("beach", "dog"), and the user's
 * corrections of it. Lives here (like [ViewerRatingViewModel]) so every screen that opens the viewer gets it.
 */
@HiltViewModel
class ViewerLabelsViewModel @Inject constructor(
    private val repository: PhotoLabelRepository,
) : ViewModel() {

    /** photo id -> labels shown for it (the model's, with the user's changes). */
    val labels: StateFlow<Map<Long, List<String>>> = repository.labels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Photos whose labels the user changed. */
    val corrected: StateFlow<Set<Long>> = repository.corrected
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Every label in use, most photos first: offered when adding a label to a photo. */
    val allLabels: StateFlow<List<String>> = repository.labels
        .map { byPhoto ->
            byPhoto.values.flatten()
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { it.key }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setLabels(id: Long, labels: List<String>) {
        viewModelScope.launch { repository.setLabels(id, labels) }
    }

    fun reset(id: Long) {
        viewModelScope.launch { repository.resetLabels(id) }
    }
}