package com.thelightphone.sdk.audio

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The root must be immediate: legacy browser connections can block the main thread on it. */
internal const val LIBRARY_ROOT_ID = "com.thelightphone.sdk.audio.LIBRARY_ROOT"

/** Confined to the session thread, except for isolated provider calls and item conversion. */
internal class AudioLibraryBrowser(
    private val library: () -> LightAudioLibrary?,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logFailure: (Exception) -> Unit = {
        Log.w("LightAudioLibrary", "Provider failed: ${it.javaClass.simpleName}")
    },
) {
    val root: MediaItem = LightAudioLibraryItem(
        mediaId = LIBRARY_ROOT_ID,
        title = "Library",
        browsable = true,
        playable = false,
    ).mediaItem()

    // There is no provider lookup API. Keep recently emitted descriptions for getItem/subscribe,
    // rather than walking an arbitrary tool tree or retaining its whole catalog indefinitely.
    private val items = object : LinkedHashMap<String, MediaItem>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaItem>): Boolean =
            size > 512
    }

    fun item(mediaId: String): MediaItem? = if (mediaId == LIBRARY_ROOT_ID) root else items[mediaId]

    suspend fun children(
        parentId: String,
        page: Int = 0,
        pageSize: Int = Int.MAX_VALUE,
    ): List<MediaItem> = remember(invoke(emptyList()) { provider ->
        val children = if (parentId == LIBRARY_ROOT_ID) provider.onGetRoot() else provider.onGetChildren(parentId)
        children.page(page, pageSize).map { it.mediaItem() }
    })

    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        return remember(invoke(emptyList()) { provider -> provider.onSearch(query).map { it.mediaItem() } })
    }

    suspend fun play(mediaId: String): Boolean = invoke(false) { it.onPlayMediaId(mediaId) }

    private fun remember(result: List<MediaItem>): List<MediaItem> {
        for (item in result) items[item.mediaId] = item
        return result
    }

    private suspend fun <T> invoke(empty: T, call: (LightAudioLibrary) -> T): T {
        val provider = library() ?: return empty
        return withContext(workerDispatcher) {
            try {
                call(provider)
            } catch (error: Exception) {
                logFailure(error)
                empty
            }
        }
    }
}

internal fun <T> List<T>.page(page: Int, pageSize: Int): List<T> {
    if (page < 0 || pageSize <= 0) return emptyList()
    val start = page.toLong() * pageSize
    if (start >= size) return emptyList()
    return subList(start.toInt(), minOf(start + pageSize, size.toLong()).toInt())
}

private fun LightAudioLibraryItem.mediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(mediaId)
    .setMediaMetadata(MediaMetadata.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setArtworkUri(artworkUri?.let(Uri::parse))
        .setIsBrowsable(browsable)
        .setIsPlayable(playable)
        .setExtras(if (grid || groupTitle != null) Bundle().apply {
            if (grid) putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 2)
            groupTitle?.let { putString("android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT", it) }
        } else null)
        .build())
    .build()
