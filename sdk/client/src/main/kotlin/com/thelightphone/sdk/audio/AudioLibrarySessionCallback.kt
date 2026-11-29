package com.thelightphone.sdk.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Adds browsing without taking queue ownership away from the tool. */
@OptIn(UnstableApi::class)
internal open class AudioLibrarySessionCallback(
    private val scope: CoroutineScope,
    private val hasResolvingPlayer: () -> Boolean,
    private val browser: AudioLibraryBrowser = AudioLibraryBrowser({ LightAudioQueueSessions.library }),
) : MediaLibrarySession.Callback {
    private data class Search(val query: String, val result: Deferred<List<MediaItem>>)
    private val searches = mutableMapOf<MediaSession.ControllerInfo, Search>()

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(LibraryResult.ofItem(this.browser.root, params))

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = result {
        LibraryResult.ofItemList(this.browser.children(parentId, page, pageSize), params)
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(
        this.browser.item(mediaId)?.let { LibraryResult.ofItem(it, null) }
            ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
    )

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> {
        val search = scope.async { this@AudioLibrarySessionCallback.browser.search(query) }
        searches[browser] = Search(query, search)
        return result {
            val items = search.await()
            session.notifySearchResultChanged(browser, query, items.size, params)
            LibraryResult.ofVoid(params)
        }
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        // Legacy search can request results without first calling onSearch.
        val search = searches[browser]?.takeIf { it.query == query }?.result
            ?: scope.async { this@AudioLibrarySessionCallback.browser.search(query) }
                .also { searches[browser] = Search(query, it) }
        return result { LibraryResult.ofItemList(search.await().page(page, pageSize), params) }
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        searches.remove(controller)
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        if (controller.connectionHints.isToolController() ||
            mediaItems.any { it.localConfiguration != null || it.requestMetadata.mediaUri != null ||
                it.requestMetadata.searchQuery != null }
        ) {
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
        return onPlayFromMediaId(mediaItems.singleOrNull()?.mediaId.orEmpty())
    }

    internal fun onPlayFromMediaId(mediaId: String): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        if (mediaId.isEmpty() || !hasResolvingPlayer()) {
            return Futures.immediateFailedFuture(UnsupportedOperationException("No playable library item"))
        }
        // Media3 1.10.1 routes legacy playFromMediaId through onSetMediaItems. An empty
        // result preserves the tool's queue because this player never advertises CHANGE_MEDIA_ITEMS.
        return result {
            if (!browser.play(mediaId)) throw UnsupportedOperationException("Library playback refused")
            MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET)
        }
    }

    private fun <T> result(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        val job = scope.launch {
            try {
                future.set(block())
            } catch (cancelled: CancellationException) {
                future.cancel(false)
            } catch (error: Exception) {
                future.setException(error)
            }
        }
        job.invokeOnCompletion { if (job.isCancelled) future.cancel(false) }
        future.addListener({ if (future.isCancelled) job.cancel() }, MoreExecutors.directExecutor())
        return future
    }
}
