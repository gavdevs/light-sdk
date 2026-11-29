package com.thelightphone.sdk.audio

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** URI artwork stays metadata; embedded artwork keeps its existing Media3 decoding path. */
@OptIn(UnstableApi::class)
internal class UriOnlyArtwork(private val embeddedArtwork: BitmapLoader? = null) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean =
        embeddedArtwork?.supportsMimeType(mimeType) ?: false

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        embeddedArtwork?.decodeBitmap(data) ?: unsupported

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = unsupported

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? =
        if (metadata.artworkData != null) embeddedArtwork?.loadBitmapFromMetadata(metadata) else null

    private companion object {
        val unsupported = Futures.immediateFailedFuture<Bitmap>(
            UnsupportedOperationException("Artwork is published by URI only")
        )
    }
}
