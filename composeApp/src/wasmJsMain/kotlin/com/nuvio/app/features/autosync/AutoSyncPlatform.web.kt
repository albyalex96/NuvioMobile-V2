package com.nuvio.app.features.autosync

// Auto Sync runs on the Android players only.
internal actual suspend fun <T> autoSyncHttpGet(
    url: String,
    headers: Map<String, String>,
    kind: AutoSyncHttpClientKind,
    timeoutMs: Long?,
    block: suspend (AutoSyncHttpResponse) -> T,
): T = throw UnsupportedOperationException("Auto Sync is not available on this platform")

internal actual fun autoSyncIsCharsetSupported(charsetName: String): Boolean =
    charsetName.equals("UTF-8", ignoreCase = true)

internal actual fun autoSyncDecodeBytes(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    charsetName: String,
    strict: Boolean,
): String? {
    if (!autoSyncIsCharsetSupported(charsetName)) return null
    return runCatching { bytes.decodeToString(offset, offset + length, throwOnInvalidSequence = strict) }.getOrNull()
}
