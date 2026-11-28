package com.thelightphone.sdk

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

private const val TAG = "LightContentPicker"
private const val FALLBACK_MIME_TYPE = "application/octet-stream"
private const val FALLBACK_NAME = "Selected content"

/**
 * Content chosen with [rememberContentPickerLauncher].
 *
 * [openStream] opens a new stream on every call so the caller controls reading and buffering.
 * Opening a stream blocks, so do it off the main thread and close the stream when finished.
 * The underlying read grant is temporary: consume the content while the activity that picked
 * it is alive, and do not persist this object.
 */
class PickedContent internal constructor(
    val name: String,
    val mimeType: String,
    private val uri: Uri,
    private val resolver: ContentResolver,
) {
    fun openStream(): InputStream = openContentStream(uri, resolver)
}

/**
 * Opens the system content picker from a composable.
 */
interface ContentPickerLauncher {
    /**
     * Opens the picker filtered to [mimeType], such as `image/*` for photos or `*/*` for
     * documents. The result is delivered to the callback passed to
     * [rememberContentPickerLauncher].
     */
    fun launch(mimeType: String)
}

/**
 * Remembers a picker backed by the activity result registry.
 *
 * Returns null when there is no activity to launch from. [onResult] receives
 * `success(null)` when the picker is cancelled, and a failure when no picker is available or
 * the selected content cannot be used. Resolution happens on an IO dispatcher.
 */
@Composable
fun rememberContentPickerLauncher(
    onResult: (Result<PickedContent?>) -> Unit,
): ContentPickerLauncher? {
    val activity = LocalActivity.current ?: return null
    val resolver = activity.applicationContext.contentResolver
    val latestOnResult = rememberUpdatedState(onResult)
    val scope = rememberCoroutineScope()

    // ActivityResultContracts.GetContent is ACTION_GET_CONTENT with CATEGORY_OPENABLE.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) {
            latestOnResult.value(Result.success(null))
        } else {
            scope.launch {
                latestOnResult.value(resolvePickedContent(uri, resolver))
            }
        }
    }

    return remember(launcher, resolver) {
        ActivityContentPickerLauncher(
            launchPicker = { mimeType -> launcher.launch(mimeType) },
            onLaunchError = { error -> latestOnResult.value(Result.failure(error)) },
        )
    }
}

private class ActivityContentPickerLauncher(
    private val launchPicker: (String) -> Unit,
    private val onLaunchError: (Throwable) -> Unit,
) : ContentPickerLauncher {
    override fun launch(mimeType: String) {
        if (mimeType.isBlank()) {
            onLaunchError(IllegalArgumentException("A MIME type is required to open the picker"))
            return
        }
        try {
            launchPicker(mimeType)
        } catch (error: ActivityNotFoundException) {
            onLaunchError(error)
        }
    }
}

private suspend fun resolvePickedContent(
    uri: Uri,
    resolver: ContentResolver,
): Result<PickedContent?> = withContext(Dispatchers.IO) {
    try {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
            throw IllegalArgumentException("The picker returned a non-content URI")
        }
        val name = resolveDisplayName(uri, resolver)
        val mimeType = resolveMimeType(uri, resolver)
        verifyReadable(uri, resolver)
        Result.success<PickedContent?>(PickedContent(name, mimeType, uri, resolver))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Result.failure(error)
    }
}

private fun resolveDisplayName(uri: Uri, resolver: ContentResolver): String {
    val queried = try {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) {
                cursor.getString(index)?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }
    } catch (error: Exception) {
        Log.w(TAG, "Unable to read the selected content name", error)
        null
    }
    return queried ?: fallbackDisplayName(uri)
}

private fun resolveMimeType(uri: Uri, resolver: ContentResolver): String = try {
    resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: FALLBACK_MIME_TYPE
} catch (error: Exception) {
    Log.w(TAG, "Unable to read the selected content type", error)
    FALLBACK_MIME_TYPE
}

private fun fallbackDisplayName(uri: Uri): String = uri.lastPathSegment
    ?.substringAfterLast('/')
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: FALLBACK_NAME

// Open once here so a picker result whose grant is already unusable fails the callback
// instead of looking successful until the caller tries to upload it.
private fun verifyReadable(uri: Uri, resolver: ContentResolver) {
    openContentStream(uri, resolver).use { }
}

private fun openContentStream(uri: Uri, resolver: ContentResolver): InputStream = try {
    resolver.openInputStream(uri)
        ?: throw FileNotFoundException("The selected content is no longer available")
} catch (error: SecurityException) {
    throw IOException("Read access to the selected content was lost", error)
}
