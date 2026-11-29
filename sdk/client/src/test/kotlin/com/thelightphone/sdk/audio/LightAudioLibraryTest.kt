package com.thelightphone.sdk.audio

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val BROWSABLE_HINT = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
private const val GROUP_TITLE_HINT = "android.media.browse.CONTENT_STYLE_GROUP_TITLE_HINT"

class LightAudioLibraryConfigurationTest {
    @Test
    fun registeringTheSameInstanceIsHarmless() = withCleanLibrary {
        val library = FakeLibrary()
        LightAudioQueueSessions.configureLibrary(library)

        LightAudioQueueSessions.configureLibrary(library)

        assertSame(library, LightAudioQueueSessions.library)
    }

    @Test
    fun replacingTheRegisteredLibraryIsRejected() = withCleanLibrary {
        val first = FakeLibrary()
        val replacement = FakeLibrary()
        LightAudioQueueSessions.configureLibrary(first)

        assertFailsWith<IllegalStateException> {
            LightAudioQueueSessions.configureLibrary(replacement)
        }
        assertSame(first, LightAudioQueueSessions.library)
    }

    private fun withCleanLibrary(block: () -> Unit) {
        clearRegisteredLibrary()
        try {
            block()
        } finally {
            clearRegisteredLibrary()
        }
    }

    private fun clearRegisteredLibrary() {
        val field = LightAudioQueueSessions::class.java.getDeclaredField("library")
        field.isAccessible = true
        field.set(LightAudioQueueSessions, null)
    }
}

class LightAudioLibraryBrowserTest {
    @Test
    fun missingProviderYieldsEmptyResultsAndRefusesPlayback() = runTest {
        val logs = mutableListOf<Exception>()
        val browser = browser(null, logs)

        assertEquals(emptyList(), browser.children(LIBRARY_ROOT_ID))
        assertEquals(emptyList(), browser.children("folder"))
        assertEquals(emptyList(), browser.search("query"))
        assertFalse(browser.play("track"))

        assertTrue(logs.isEmpty())
    }

    @Test
    fun rootIsSyntheticBrowsableAndNotPlayable() {
        val browser = browser(null)

        assertEquals(LIBRARY_ROOT_ID, browser.root.mediaId)
        assertEquals(true, browser.root.mediaMetadata.isBrowsable)
        assertEquals(false, browser.root.mediaMetadata.isPlayable)
        assertSame(browser.root, browser.item(LIBRARY_ROOT_ID))
    }

    @Test
    fun rootChildrenUseOnGetRootAndOtherIdsUseOnGetChildren() = runTest {
        val library = FakeLibrary().apply {
            rootItems = listOf(item("folder", browsable = true, playable = false))
            childItems["folder"] = listOf(item("track", browsable = false, playable = true))
        }
        val browser = browser(library)

        assertEquals(listOf("folder"), browser.children(LIBRARY_ROOT_ID).map { it.mediaId })
        assertEquals(1, library.rootCalls.get())
        assertTrue(library.childRequests.isEmpty())

        assertEquals(listOf("track"), browser.children("folder").map { it.mediaId })
        assertEquals(listOf("folder"), library.childRequests)
        assertEquals(1, library.rootCalls.get())
    }

    @Test
    fun searchPassesTheExactQuery() = runTest {
        val library = FakeLibrary().apply {
            searchItems["The Kinks"] = listOf(item("waterloo-sunset", playable = true))
        }
        val browser = browser(library)

        assertEquals(
            listOf("waterloo-sunset"),
            browser.search("The Kinks").map { it.mediaId },
        )
        assertEquals(listOf("The Kinks"), library.searchQueries)
    }

    @Test
    fun itemsMapMetadataFlagsArtworkAndContentStyleHints() = runTest {
        val library = FakeLibrary().apply {
            rootItems = listOf(
                item(
                    mediaId = "folder",
                    title = "Albums",
                    subtitle = "Twelve records",
                    artworkUri = "https://example.com/albums.png",
                    browsable = true,
                    playable = false,
                    grid = true,
                    groupTitle = "Music",
                ),
                item(
                    mediaId = "grid-only",
                    title = "Grid",
                    browsable = true,
                    playable = false,
                    grid = true,
                ),
                item(
                    mediaId = "heading-only",
                    title = "Heading",
                    browsable = true,
                    playable = false,
                    groupTitle = "Grouped",
                ),
                item(mediaId = "track", title = "Track", browsable = false, playable = true),
            )
        }
        val browser = browser(library)

        val items = browser.children(LIBRARY_ROOT_ID).associateBy { it.mediaId }
        val folder = assertNotNull(items["folder"])
        val metadata = folder.mediaMetadata
        assertEquals("Albums", metadata.title.toString())
        assertEquals("Twelve records", metadata.subtitle.toString())
        assertEquals("https://example.com/albums.png", metadata.artworkUri?.toString())
        assertEquals(true, metadata.isBrowsable)
        assertEquals(false, metadata.isPlayable)
        val folderExtras = assertNotNull(metadata.extras)
        assertTrue(folderExtras.containsKey(BROWSABLE_HINT))
        assertEquals(2, folderExtras.getInt(BROWSABLE_HINT, -1))
        assertEquals("Music", folderExtras.getString(GROUP_TITLE_HINT))

        val gridExtras = assertNotNull(assertNotNull(items["grid-only"]).mediaMetadata.extras)
        assertTrue(gridExtras.containsKey(BROWSABLE_HINT))
        assertEquals(2, gridExtras.getInt(BROWSABLE_HINT, -1))
        assertFalse(gridExtras.containsKey(GROUP_TITLE_HINT))
        assertNull(gridExtras.getString(GROUP_TITLE_HINT))

        val headingExtras = assertNotNull(assertNotNull(items["heading-only"]).mediaMetadata.extras)
        assertFalse(headingExtras.containsKey(BROWSABLE_HINT))
        assertEquals(-1, headingExtras.getInt(BROWSABLE_HINT, -1))
        assertTrue(headingExtras.containsKey(GROUP_TITLE_HINT))
        assertEquals("Grouped", headingExtras.getString(GROUP_TITLE_HINT))

        val track = assertNotNull(items["track"])
        assertNull(track.mediaMetadata.extras)
        assertEquals(false, track.mediaMetadata.isBrowsable)
        assertEquals(true, track.mediaMetadata.isPlayable)
        assertNull(track.mediaMetadata.artworkUri)
    }

    @Test
    fun playForwardsTheMediaIdAndReturnsTheProviderDecision() = runTest {
        val library = FakeLibrary().apply { playResult = true }
        val browser = browser(library)

        assertTrue(browser.play("first"))
        library.playResult = false
        assertFalse(browser.play("second"))

        assertEquals(listOf("first", "second"), library.playRequests)
    }

    @Test
    fun blankSearchIsAnsweredWithoutCallingTheProvider() = runTest {
        val library = FakeLibrary()
        val logs = mutableListOf<Exception>()
        val browser = browser(library, logs)

        for (query in listOf("", " ", "\t\n")) {
            assertEquals(emptyList(), browser.search(query))
        }

        assertTrue(library.searchQueries.isEmpty())
        assertTrue(logs.isEmpty())
    }

    @Test
    fun failedChildrenReturnEmptyAndLogOnce() = runTest {
        val failure = IllegalStateException("browse failed")
        val logs = mutableListOf<Exception>()
        val library = FakeLibrary().apply { rootFailure = failure }
        val browser = browser(library, logs)

        assertEquals(emptyList(), browser.children(LIBRARY_ROOT_ID))

        assertEquals(listOf<Exception>(failure), logs)
        library.rootFailure = null
        library.rootItems = listOf(item("recovered", browsable = true, playable = false))
        assertEquals(listOf("recovered"), browser.children(LIBRARY_ROOT_ID).map { it.mediaId })
        assertEquals(1, logs.size)
    }

    @Test
    fun failedChildLookupReturnsEmptyAndLogsOnce() = runTest {
        val failure = IllegalArgumentException("children failed")
        val logs = mutableListOf<Exception>()
        val library = FakeLibrary().apply { childrenFailure = failure }
        val browser = browser(library, logs)

        assertEquals(emptyList(), browser.children("folder"))

        assertEquals(listOf<Exception>(failure), logs)
    }

    @Test
    fun failedSearchReturnsEmptyAndLogsOnce() = runTest {
        val failure = IllegalStateException("search failed")
        val logs = mutableListOf<Exception>()
        val library = FakeLibrary().apply { searchFailure = failure }
        val browser = browser(library, logs)

        assertEquals(emptyList(), browser.search("query"))

        assertEquals(listOf<Exception>(failure), logs)
    }

    @Test
    fun failedPlaybackRefusesAndLogsOnce() = runTest {
        val failure = IllegalStateException("play failed")
        val logs = mutableListOf<Exception>()
        val library = FakeLibrary().apply { playFailure = failure }
        val browser = browser(library, logs)

        assertFalse(browser.play("track"))

        assertEquals(listOf<Exception>(failure), logs)
    }

    @Test
    fun providerAndConversionRunOnTheWorkerWhileTheCallerKeepsItsContext() {
        lateinit var workerThread: Thread
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "library-worker").also { workerThread = it }
        }
        val worker: CoroutineDispatcher = executor.asCoroutineDispatcher()
        val library = FakeLibrary().apply {
            rootItems = listOf(
                item(
                    mediaId = "art",
                    title = "Art",
                    artworkUri = "https://example.com/art.png",
                    browsable = false,
                    playable = true,
                ),
            )
        }
        val logs = mutableListOf<Exception>()
        val browser = AudioLibraryBrowser({ library }, worker) { logs.add(it) }
        val caller = Thread.currentThread()

        try {
            runBlocking {
                val callerJob = coroutineContext[Job]

                val result = browser.children(LIBRARY_ROOT_ID)

                assertSame(callerJob, coroutineContext[Job])
                assertSame(caller, Thread.currentThread())
                assertEquals(listOf("art"), result.map { it.mediaId })
                assertNotNull(browser.item("art"))
            }
        } finally {
            executor.shutdownNow()
        }

        assertSame(workerThread, library.providerThreads.single())
        assertTrue(logs.isEmpty())
    }

    @Test
    fun paginationUsesLongOffsetsAndStaysInBounds() = runTest {
        val library = FakeLibrary().apply {
            childItems["folder"] = (0 until 5).map { index ->
                item("track-$index", browsable = false, playable = true)
            }
        }
        val browser = browser(library)

        assertEquals(listOf("track-0", "track-1"), ids(browser.children("folder", page = 0, pageSize = 2)))
        assertEquals(listOf("track-2", "track-3"), ids(browser.children("folder", page = 1, pageSize = 2)))
        assertEquals(listOf("track-4"), ids(browser.children("folder", page = 2, pageSize = 2)))
        assertEquals(emptyList(), ids(browser.children("folder", page = 3, pageSize = 2)))
        assertEquals(5, browser.children("folder", page = 0, pageSize = Int.MAX_VALUE).size)
        assertEquals(emptyList(), browser.children("folder", page = Int.MAX_VALUE, pageSize = Int.MAX_VALUE))
        assertEquals(emptyList(), browser.children("folder", page = 2, pageSize = Int.MAX_VALUE))
        assertEquals(emptyList(), browser.children("folder", page = Int.MAX_VALUE, pageSize = 1))
    }

    @Test
    fun lookupFindsTheRootAndPreviouslyBrowsedItemsOnly() = runTest {
        val library = FakeLibrary().apply {
            rootItems = listOf(item("folder", browsable = true, playable = false))
            childItems["folder"] = listOf(item("track", browsable = false, playable = true))
            searchItems["found"] = listOf(item("search-result", browsable = false, playable = true))
        }
        val browser = browser(library)

        assertSame(browser.root, browser.item(LIBRARY_ROOT_ID))
        assertNull(browser.item("folder"))
        assertNull(browser.item("unknown"))

        val folder = browser.children(LIBRARY_ROOT_ID).single()
        assertSame(folder, browser.item("folder"))
        assertNull(browser.item("track"))

        val track = browser.children("folder").single()
        assertSame(track, browser.item("track"))

        val searchResult = browser.search("found").single()
        assertSame(searchResult, browser.item("search-result"))
    }

    private fun ids(items: List<MediaItem>): List<String> = items.map { it.mediaId }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LightAudioLibraryPlaybackBridgeTest {
    @Test
    fun acceptedPlaybackLeavesTheToolQueueUntouched() = runTest {
        val library = FakeLibrary().apply { playResult = true }
        val logs = mutableListOf<Exception>()
        val browser = browser(library, logs, StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(this, { true }, browser)

        val future = callback.onPlayFromMediaId("track")
        advanceUntilIdle()

        assertTrue(future.isDone)
        val result = future.get()
        assertTrue(result.mediaItems.isEmpty())
        assertEquals(C.INDEX_UNSET, result.startIndex)
        assertEquals(C.TIME_UNSET, result.startPositionMs)
        assertEquals(listOf("track"), library.playRequests)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun refusedPlaybackFailsInsteadOfReturningASuccess() = runTest {
        val library = FakeLibrary().apply { playResult = false }
        val browser = browser(library, worker = StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(this, { true }, browser)

        val future = callback.onPlayFromMediaId("track")
        advanceUntilIdle()

        assertRefused(future)
        assertEquals(listOf("track"), library.playRequests)
    }

    @Test
    fun missingProviderFailsInsteadOfReturningASuccess() = runTest {
        val logs = mutableListOf<Exception>()
        val browser = browser(null, logs, StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(this, { true }, browser)

        val future = callback.onPlayFromMediaId("track")
        advanceUntilIdle()

        assertRefused(future)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun providerFailureFailsPlaybackAndLogsOnce() = runTest {
        val failure = IllegalStateException("play failed")
        val logs = mutableListOf<Exception>()
        val library = FakeLibrary().apply { playFailure = failure }
        val browser = browser(library, logs, StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(this, { true }, browser)

        val future = callback.onPlayFromMediaId("track")
        advanceUntilIdle()

        assertRefused(future)
        assertEquals(listOf<Exception>(failure), logs)
    }

    @Test
    fun unavailableQueuePlayerFailsWithoutCallingTheProvider() = runTest {
        val library = FakeLibrary()
        val browser = browser(library, worker = StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(this, { false }, browser)

        val future = callback.onPlayFromMediaId("track")

        assertRefused(future)
        assertTrue(library.playRequests.isEmpty())
    }

    @Test
    fun cancelledScopeCancelsThePendingPlaybackFuture() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val library = FakeLibrary()
        val browser = browser(library, worker = StandardTestDispatcher(testScheduler))
        val callback = AudioLibrarySessionCallback(scope, { true }, browser)

        val future = callback.onPlayFromMediaId("track")
        scope.cancel()
        advanceUntilIdle()

        assertTrue(future.isDone)
        assertTrue(future.isCancelled)
        assertTrue(library.playRequests.isEmpty())
    }

    private fun assertRefused(future: ListenableFuture<MediaSession.MediaItemsWithStartPosition>) {
        assertTrue(future.isDone)
        val failure = assertFailsWith<ExecutionException> { future.get() }
        assertTrue(failure.cause is UnsupportedOperationException)
    }
}

private fun browser(
    library: LightAudioLibrary?,
    logs: MutableList<Exception> = mutableListOf(),
    worker: CoroutineDispatcher = Dispatchers.Unconfined,
): AudioLibraryBrowser = AudioLibraryBrowser({ library }, worker) { logs.add(it) }

private fun item(
    mediaId: String,
    title: String = mediaId,
    subtitle: String? = null,
    artworkUri: String? = null,
    browsable: Boolean = false,
    playable: Boolean,
    grid: Boolean = false,
    groupTitle: String? = null,
): LightAudioLibraryItem = LightAudioLibraryItem(
    mediaId = mediaId,
    title = title,
    subtitle = subtitle,
    artworkUri = artworkUri,
    browsable = browsable,
    playable = playable,
    grid = grid,
    groupTitle = groupTitle,
)

private class FakeLibrary : LightAudioLibrary {
    var rootItems: List<LightAudioLibraryItem> = emptyList()
    val childItems = mutableMapOf<String, List<LightAudioLibraryItem>>()
    val searchItems = mutableMapOf<String, List<LightAudioLibraryItem>>()
    var playResult: Boolean = true
    var rootFailure: Exception? = null
    var childrenFailure: Exception? = null
    var searchFailure: Exception? = null
    var playFailure: Exception? = null

    val rootCalls = AtomicInteger()
    val childRequests = CopyOnWriteArrayList<String>()
    val searchQueries = CopyOnWriteArrayList<String>()
    val playRequests = CopyOnWriteArrayList<String>()
    val providerThreads = CopyOnWriteArrayList<Thread>()

    override fun onGetRoot(): List<LightAudioLibraryItem> {
        recordCall()
        rootCalls.incrementAndGet()
        rootFailure?.let { throw it }
        return rootItems
    }

    override fun onGetChildren(parentId: String): List<LightAudioLibraryItem> {
        recordCall()
        childRequests.add(parentId)
        childrenFailure?.let { throw it }
        return childItems[parentId].orEmpty()
    }

    override fun onSearch(query: String): List<LightAudioLibraryItem> {
        recordCall()
        searchQueries.add(query)
        searchFailure?.let { throw it }
        return searchItems[query].orEmpty()
    }

    override fun onPlayMediaId(mediaId: String): Boolean {
        recordCall()
        playRequests.add(mediaId)
        playFailure?.let { throw it }
        return playResult
    }

    private fun recordCall() {
        providerThreads.add(Thread.currentThread())
    }
}
