package com.example.vaku.ui.presentation.common

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Asks Android for permission to CHANGE photos (rename, rewrite). One system dialog covers all of them on Android 11+.
 * [onResult] is called with true once the app may write to all the photos.
 *
 * Android 11+: MediaStore.createWriteRequest. Android 10: the "allow this app to modify" dialog, once per photo.
 * Older Android: nothing to ask here (the storage permission decides, and a refused write is reported by the editor).
 */
@Composable
fun rememberWriteAccess(onResult: (Boolean) -> Unit): (List<Uri>) -> Unit {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    var retry by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        when {
            result.resultCode != Activity.RESULT_OK -> { retry = null; currentOnResult(false) }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> currentOnResult(true)
            else -> retry?.invoke()                       // Android 10: this photo is allowed, check the next one
        }
    }

    return remember(launcher) {
        fun attempt(uris: List<Uri>) {
            when {
                uris.isEmpty() -> currentOnResult(true)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> try {
                    val sender = MediaStore.createWriteRequest(context.contentResolver, uris).intentSender
                    launcher.launch(IntentSenderRequest.Builder(sender).build())
                } catch (_: Exception) {
                    currentOnResult(false)
                }
                Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                    val blocked = firstBlockedOnQ(context, uris)
                    when {
                        blocked == null -> { retry = null; currentOnResult(true) }
                        blocked.second == null -> { retry = null; currentOnResult(false) }
                        else -> {
                            retry = { attempt(uris) }
                            launcher.launch(IntentSenderRequest.Builder(blocked.second!!).build())
                        }
                    }
                }
                else -> currentOnResult(true)
            }
        }
        { uris: List<Uri> -> attempt(uris) }
    }
}

/**
 * Android 10: the first photo we may not write to yet. Returns null when all are writable, otherwise the photo and the
 * system dialog that asks the person (null dialog = it can't be asked).
 */
@RequiresApi(Build.VERSION_CODES.Q)
private fun firstBlockedOnQ(context: Context, uris: List<Uri>): Pair<Uri, android.content.IntentSender?>? {
    for (uri in uris) {
        try {
            context.contentResolver.openFileDescriptor(uri, "rw")?.close()
        } catch (e: RecoverableSecurityException) {
            return uri to e.userAction.actionIntent.intentSender
        } catch (_: Exception) {
            return uri to null
        }
    }
    return null
}