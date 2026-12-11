package com.example.vaku.feature.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.vaku.domain.model.MediaImage
import com.example.vaku.domain.model.MetaEdit
import com.example.vaku.domain.model.MetaInfo
import com.example.vaku.domain.model.MetaReport
import com.example.vaku.domain.repository.MetadataRepository
import com.example.vaku.domain.model.Recovery
import com.example.vaku.data.pref.VakuPref
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.example.vaku.core.permissions.rememberWriteAccess

@HiltViewModel
class MetadataViewModel @Inject constructor(
    private val repository: MetadataRepository,
    pref: VakuPref,
) : ViewModel() {

    /** The Profile switch. Off by default: no "Remove metadata" anywhere until it is on. */
    val removalEnabled: StateFlow<Boolean> = pref.observeMetadataRemovalEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    suspend fun info(image: MediaImage): MetaInfo = repository.info(image)

    suspend fun apply(images: List<MediaImage>, edit: MetaEdit, onProgress: (Int) -> Unit): MetaReport =
        repository.apply(images, edit, onProgress)

    /** An edit cut short earlier (app killed, phone off)? Finishes it when it can, otherwise asks to restore the photo. */
    suspend fun checkRecovery(): Recovery = repository.checkRecovery()

    suspend fun restore(): Boolean = repository.restore()
}

/** What a screen needs to edit photo info: [run] asks Android for permission, then edits and reports back. */
@Stable
class MetadataEditor internal constructor(
    /** "Remove metadata" is switched on in Profile. */
    val removalEnabled: Boolean,
    val busy: Boolean,
    private val runImpl: (List<MediaImage>, MetaEdit) -> Unit,
    private val infoImpl: suspend (MediaImage) -> MetaInfo,
) {
    fun run(images: List<MediaImage>, edit: MetaEdit) = runImpl(images, edit)
    suspend fun info(image: MediaImage): MetaInfo = infoImpl(image)
}

/**
 * Edits photos in place: permission prompt, a progress dialog while it works, and [onMessage] with the result
 * ("Metadata removed from 3 photos", or why something failed).
 */
@Composable
fun rememberMetadataEditor(
    onMessage: (String) -> Unit,
    /** True on ONE screen (Home): looks for an edit that was cut short and offers to put the original photo back. */
    checkRecovery: Boolean = false,
    viewModel: MetadataViewModel = hiltViewModel(),
): MetadataEditor {
    val removalEnabled by viewModel.removalEnabled.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val currentOnMessage by rememberUpdatedState(onMessage)
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var pending by remember { mutableStateOf<Pair<List<MediaImage>, MetaEdit>?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf<Recovery.NeedsRestore?>(null) }

    if (checkRecovery) {
        LaunchedEffect(Unit) { recovery = viewModel.checkRecovery() as? Recovery.NeedsRestore }
    }

    fun execute(images: List<MediaImage>, edit: MetaEdit) {
        scope.launch {
            progress = 0 to images.size
            val report = viewModel.apply(images, edit) { done -> progress = done to images.size }
            progress = null
            currentOnMessage(report.message(images.size, edit))
        }
    }

    val askAccess = rememberWriteAccess { granted ->
        if (restoring) {
            restoring = false
            val target = recovery
            if (!granted || target == null) {
                currentOnMessage("Android didn't allow it. Vaku will ask again the next time you open the app.")
            } else {
                scope.launch {
                    val ok = viewModel.restore()
                    recovery = null
                    currentOnMessage(if (ok) "The original photo was put back" else "Couldn't put the original photo back")
                }
            }
        } else {
            val request = pending
            pending = null
            if (request != null) {
                if (granted) execute(request.first, request.second)
                else currentOnMessage("Android didn't allow the change, so nothing was changed")
            }
        }
    }

    recovery?.let { target ->
        RestorePhotoDialog(
            name = target.name,
            onRestore = {
                restoring = true
                askAccess(listOf(target.uri))
            },
            onLater = { recovery = null },
        )
    }

    progress?.let { (done, total) -> MetadataProgressDialog(done, total) }

    val busy = progress != null
    return remember(removalEnabled, busy) {
        MetadataEditor(
            removalEnabled = removalEnabled,
            busy = busy,
            runImpl = { images, edit ->
                if (!busy && images.isNotEmpty()) {
                    pending = images to edit
                    askAccess(images.map { it.uri })
                }
            },
            infoImpl = viewModel::info,
        )
    }
}

private fun plural(n: Int) = if (n == 1) "1 photo" else "$n photos"

private fun MetaReport.message(total: Int, edit: MetaEdit): String {
    val what = when {
        edit.strip != null -> "Metadata removed from"
        edit.location != null && edit.newBaseName == null && edit.takenAt == null -> "Location updated on"
        edit.takenAt != null && edit.newBaseName == null && edit.location == null -> "Date & time updated on"
        else -> "Saved changes to"
    }
    val failure = failures.firstOrNull()
    return when {
        failure == null && changed == 0 && edit.strip != null ->
            if (total == 1) "This photo has no metadata to remove" else "None of these photos had metadata to remove"
        failure == null && changed == 0 -> "Nothing to change"
        failure == null -> "$what ${plural(changed)}" + if (unchanged > 0) " (${plural(unchanged)} needed nothing)" else ""
        total == 1 -> failure.reason
        changed == 0 -> "Couldn't change ${plural(failures.size)}. ${failure.reason}"
        else -> "$what ${plural(changed)}. ${failures.size} failed: ${failure.reason}"
    }
}