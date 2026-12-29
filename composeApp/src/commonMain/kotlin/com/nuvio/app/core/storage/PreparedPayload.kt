package com.nuvio.app.core.storage

import kotlin.concurrent.Volatile

/**
 * A stored payload decoded ahead of time on a background thread, while the first screens are being
 * composed. [decode] uses the prepared value only for the very same text (waiting for it when it is
 * still being decoded); anything else is decoded on the spot, as if nothing had been prepared.
 */
internal class PreparedPayload<T>(private val decoder: (String) -> T) {
    private class Prepared<T>(val payload: String, val value: Lazy<T>)

    @Volatile
    private var prepared: Prepared<T>? = null

    fun prepare(payload: String) {
        val next = Prepared(payload, lazy { decoder(payload) })
        prepared = next
        next.value.value
    }

    fun decode(payload: String): T {
        val ready = prepared
        prepared = null
        return if (ready != null && ready.payload == payload) ready.value.value else decoder(payload)
    }
}
