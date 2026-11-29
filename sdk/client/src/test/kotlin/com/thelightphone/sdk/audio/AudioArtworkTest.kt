package com.thelightphone.sdk.audio

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.BitmapLoader
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.SizeLimitedBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.test.Test
import java.util.concurrent.ExecutionException
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertSame

@OptIn(UnstableApi::class)
class AudioArtworkTest {
    private val artwork = "https://cdn.example.com/cover.jpg"

    @Test
    fun itemArtworkReachesMediaItemWithoutArtworkBytes() {
        val item = LightAudioItem(
            source = LightAudioSource.UrlSource("https://cdn.example.com/audio.mp3"),
            metadata = LightMediaMetadata("Track", artworkUri = artwork),
        ).toMediaItem()

        assertEquals(artwork, item.mediaMetadata.artworkUri?.toString())
        assertNull(item.mediaMetadata.artworkData)
    }

    @Test
    fun absentItemArtworkStaysNull() {
        val item = LightAudioItem(
            source = LightAudioSource.UrlSource("https://cdn.example.com/audio.mp3"),
            metadata = LightMediaMetadata("Track"),
        ).toMediaItem()

        assertNull(item.mediaMetadata.artworkUri)
        assertNull(item.mediaMetadata.artworkData)
    }

    @Test
    fun sessionQueueArtworkReachesMediaItemWithoutArtworkBytes() {
        val item = LightAudioQueueItem(
            id = "track",
            metadata = LightMediaMetadata("Track", artworkUri = artwork),
        ).mediaItem()

        assertEquals(artwork, item.mediaMetadata.artworkUri?.toString())
        assertNull(item.mediaMetadata.artworkData)
    }

    @Test
    fun absentSessionQueueArtworkStaysNull() {
        val item = LightAudioQueueItem("track", LightMediaMetadata("Track")).mediaItem()

        assertNull(item.mediaMetadata.artworkUri)
        assertNull(item.mediaMetadata.artworkData)
    }

    @Test
    fun artworkReadsBackFromMediaItem() {
        val item = MediaItem.Builder()
            .setMediaId("track")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Track")
                    .setArtworkUri(Uri.parse(artwork))
                    .build()
            )
            .build()

        assertEquals(
            LightMediaMetadata("Track", artworkUri = artwork),
            item.toLightQueueItem().metadata,
        )
    }

    @Test
    fun absentArtworkReadsBackAsNull() {
        val item = MediaItem.Builder()
            .setMediaId("track")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Track").build())
            .build()

        assertNull(item.toLightQueueItem().metadata.artworkUri)
    }

    @Test
    fun artworkMetadataDoesNotLoadBitmapBytes() {
        val loader = CacheBitmapLoader(SizeLimitedBitmapLoader(UriOnlyArtwork(), 512, false))
        val withArtwork = LightAudioItem(
            source = LightAudioSource.UrlSource("https://cdn.example.com/audio.mp3"),
            metadata = LightMediaMetadata("Track", artworkUri = artwork),
        ).toMediaItem()
        val withoutArtwork = LightAudioItem(
            source = LightAudioSource.UrlSource("https://cdn.example.com/audio.mp3"),
            metadata = LightMediaMetadata("Track"),
        ).toMediaItem()

        assertNull(loader.loadBitmapFromMetadata(withArtwork.mediaMetadata))
        assertNull(loader.loadBitmapFromMetadata(withoutArtwork.mediaMetadata))
    }

    @Test
    fun existingEmbeddedArtworkStillUsesTheMedia3Decoder() {
        val bytes = byteArrayOf(1, 2, 3)
        val decodingFailure = IllegalArgumentException("test image")
        val decoded = Futures.immediateFailedFuture<Bitmap>(decodingFailure)
        var calls = 0
        val existing = object : BitmapLoader {
            override fun supportsMimeType(mimeType: String): Boolean = true
            override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
                assertContentEquals(bytes, data)
                calls++
                return decoded
            }
            override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
                error("URI artwork must not be fetched")
        }
        val loader = UriOnlyArtwork(existing)
        val metadata = MediaMetadata.Builder()
            .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()

        val failure = assertFailsWith<ExecutionException> {
            loader.loadBitmapFromMetadata(metadata)!!.get()
        }
        assertSame(decodingFailure, failure.cause)
        assertEquals(1, calls)
        assertNull(loader.loadBitmapFromMetadata(
            MediaMetadata.Builder().setArtworkUri(Uri.parse(artwork)).build()
        ))
        assertEquals(1, calls)
    }

    @Test
    fun copyingMetadataRetainsArtwork() {
        val metadata = LightMediaMetadata("Track", artworkUri = artwork)

        assertEquals(artwork, metadata.copy(artist = "Artist").artworkUri)
        assertEquals("other.jpg", metadata.copy(artworkUri = "other.jpg").artworkUri)
    }

    @Test
    fun metadataWithoutArtworkKeepsLegacyValueSemantics() {
        val metadata = LightMediaMetadata("Title", "Artist", "Album", 1_000L)

        assertEquals(metadata, metadata.copy())
        assertEquals(metadata.hashCode(), LightMediaMetadata("Title", "Artist", "Album", 1_000L).hashCode())
        assertEquals(
            "LightMediaMetadata(title=Title, artist=Artist, album=Album, durationMs=1000)",
            metadata.toString(),
        )
    }

    @Test
    fun metadataKeepsItsPreArtworkJvmSurface() {
        val type = LightMediaMetadata::class.java
        val string = String::class.java
        val long = Long::class.javaObjectType
        val int = Int::class.javaPrimitiveType!!
        val marker = Class.forName("kotlin.jvm.internal.DefaultConstructorMarker")
        val constructors = type.declaredConstructors.map { it.parameterTypes.toList() }

        assertTrue(constructors.contains(listOf(string, string, string, long)))
        assertTrue(constructors.contains(listOf(string, string, string, long, int, marker)))
        assertTrue(constructors.contains(listOf(string, string, string, long, string)))

        assertEquals(string, type.getMethod("component1").returnType)
        assertEquals(string, type.getMethod("component2").returnType)
        assertEquals(string, type.getMethod("component3").returnType)
        assertEquals(long, type.getMethod("component4").returnType)
        assertEquals(type, type.getMethod("copy", string, string, string, long).returnType)
        assertNotNull(
            type.getMethod("copy\$default", type, string, string, string, long, int, Any::class.java)
        )
        assertEquals(string, type.getMethod("getArtworkUri").returnType)
        assertEquals(type, type.getMethod("copy", string, string, string, long, string).returnType)
    }
}
