package com.thelightphone.sdk.audio

/**
 * A stable catalog identity shared by browse results and playback requests.
 * Layout hints are advisory; hosts may render the same tree differently.
 *
 * @property mediaId stable identity passed back to the provider, not a playable URL
 * @property title label shown by browsing surfaces
 * @property subtitle optional secondary label
 * @property artworkUri optional artwork location; the SDK does not fetch image bytes
 * @property browsable whether the host may request children
 * @property playable whether the host may request playback
 * @property grid whether a host should prefer a grid for this folder's children
 * @property groupTitle optional heading grouping adjacent items
 */
class LightAudioLibraryItem(
    val mediaId: String,
    val title: String,
    val subtitle: String? = null,
    val artworkUri: String? = null,
    val browsable: Boolean,
    val playable: Boolean,
    val grid: Boolean = false,
    val groupTitle: String? = null,
)

/**
 * Application-owned browse access for the existing audio session.
 * Register during bootstrap with [LightAudioQueueSessions.configureLibrary].
 * Calls run on SDK worker threads and may overlap; implementations must not touch UI.
 * Exceptions produce empty results, or refused playback, without ending the session.
 */
interface LightAudioLibrary {
    /** Top-level entries beneath the SDK's root; `com.thelightphone.sdk.audio.LIBRARY_ROOT` is reserved. */
    fun onGetRoot(): List<LightAudioLibraryItem>

    /** Children of a previously published browsable identity. */
    fun onGetChildren(parentId: String): List<LightAudioLibraryItem>

    /** Search is never called for a blank query; the SDK answers those locally. */
    fun onSearch(query: String): List<LightAudioLibraryItem>

    /**
     * Start the tool's queue through its existing playback API and return true.
     * False refuses the request without resuming or replacing the current queue.
     */
    fun onPlayMediaId(mediaId: String): Boolean
}
