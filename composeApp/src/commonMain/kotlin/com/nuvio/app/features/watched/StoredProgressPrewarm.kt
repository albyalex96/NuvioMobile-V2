package com.nuvio.app.features.watched

import com.nuvio.app.core.storage.PreparedPayload
import com.nuvio.app.features.profiles.ProfileStorage
import com.nuvio.app.features.watchprogress.WatchProgressCodec
import com.nuvio.app.features.watchprogress.WatchProgressStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Watched items and progress of the last profile are large: they are decoded on background threads
 * while the first screens are composed, instead of blocking the main thread at the profile selection.
 *
 * It uses only the storages and the decoders, never the repositories: those initialize each other,
 * and starting them from a second thread could deadlock with the main one.
 */
internal object StoredProgressPrewarm {
    @Serializable
    private data class StoredActiveProfile(val activeProfileIndex: Int = 1)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    val watched = PreparedPayload { payload ->
        runCatching { json.decodeFromString<StoredWatchedPayload>(payload) }.getOrDefault(StoredWatchedPayload())
    }
    val progress = PreparedPayload { payload -> WatchProgressCodec.decodePayload(payload) }

    fun prepareWatched() {
        val payload = lastProfileIndex()?.let(WatchedStorage::loadPayload).orEmpty().trim()
        if (payload.isNotEmpty() && shouldRestoreWatchedPayload(payload.length)) watched.prepare(payload)
    }

    fun prepareProgress() {
        val payload = lastProfileIndex()?.let(WatchProgressStorage::loadPayload).orEmpty().trim()
        if (payload.isNotEmpty()) progress.prepare(payload)
    }

    private fun lastProfileIndex(): Int? {
        val payload = ProfileStorage.loadPayload().orEmpty().trim()
        if (payload.isEmpty()) return null
        return runCatching { json.decodeFromString<StoredActiveProfile>(payload).activeProfileIndex }.getOrNull()
    }
}
