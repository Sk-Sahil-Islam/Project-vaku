package com.example.vaku.ui.presentation.common

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Opens the system share sheet for one or more photos. */
fun Context.sharePhotos(uris: List<Uri>) {
    if (uris.isEmpty()) return
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = contentResolver.getType(uris[0]) ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, uris[0])
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, "Share photos").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Permanently deletes photos from the device. Android 11+ shows its own confirmation dialog.
 * [onResult] is called with true once the photos are really gone.
 */
@Composable
fun rememberMediaDeleter(onResult: (Boolean) -> Unit): (List<Uri>) -> Unit {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    var retry by remember { mutableStateOf<(() -> Unit)?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        when {
            result.resultCode != Activity.RESULT_OK -> { retry = null; currentOnResult(false) }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> currentOnResult(true)
            else -> retry?.invoke() // Android 10: access was granted, delete again
        }
    }

    return remember(launcher) {
        fun attempt(uris: List<Uri>) {
            val resolver = context.contentResolver
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sender = MediaStore.createDeleteRequest(resolver, uris).intentSender
                    launcher.launch(IntentSenderRequest.Builder(sender).build())
                } else {
                    uris.forEach { resolver.delete(it, null, null) }
                    retry = null
                    currentOnResult(true)
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    retry = { attempt(uris) }
                    launcher.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                } else {
                    currentOnResult(false)
                }
            }
        }
        { uris: List<Uri> -> attempt(uris) }
    }
}