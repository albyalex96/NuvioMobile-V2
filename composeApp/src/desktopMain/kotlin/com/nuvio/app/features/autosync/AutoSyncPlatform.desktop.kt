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
    runCatching { java.nio.charset.Charset.isSupported(charsetName) }.getOrDefault(false)

internal actual fun autoSyncDecodeBytes(
    bytes: ByteArray,
    offset: Int,
    length: Int,
    charsetName: String,
    strict: Boolean,
): String? = runCatching {
    val charset = java.nio.charset.Charset.forName(charsetName)
    val action = if (strict) java.nio.charset.CodingErrorAction.REPORT else java.nio.charset.CodingErrorAction.REPLACE
    charset.newDecoder()
        .onMalformedInput(action)
        .onUnmappableCharacter(action)
        .decode(java.nio.ByteBuffer.wrap(bytes, offset, length))
        .toString()
}.getOrNull()
