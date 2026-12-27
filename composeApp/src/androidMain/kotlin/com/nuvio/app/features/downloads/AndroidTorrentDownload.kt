package com.nuvio.app.features.downloads

import android.content.Context
import com.nuvio.app.features.p2p.P2pSettingsStorage
import com.nuvio.app.features.p2p.P2pStreamingEngine
import java.util.concurrent.TimeUnit

// The engine answers a read only once the pieces have arrived.
private val torrentDownloadHttpClient = downloadHttpClient.newBuilder()
    .readTimeout(5, TimeUnit.MINUTES)
    .build()

/** Downloads a torrent file from the local stream of the engine into the partial file of [destination]. */
internal suspend fun transferTorrentDownload(
    context: Context,
    item: DownloadItem,
    source: DownloadTorrentSource,
    destination: DownloadDestination,
    onHeaders: (totalBytes: Long?, validator: String?) -> Unit,
    onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
) {
    P2pSettingsStorage.initialize(context)
    P2pStreamingEngine.initialize(context)
    transferFromTorrentStream(item, source, partialBytes = destination::partialLength) { streamUrl ->
        transferAndroidDownload(
            item = item.copy(sourceUrl = streamUrl, sourceHeaders = emptyMap()),
            destination = destination,
            validator = null,
            client = torrentDownloadHttpClient,
            onHeaders = onHeaders,
            onProgress = onProgress,
        )
    }
}
