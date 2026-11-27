package to.volpa.youtubetldw.patches

import java.net.URI
import java.net.URISyntaxException

/**
 * Formats and validates replacement userscript URLs for binary patching {@code libchrobalt.so}.
 */
internal object UserscriptUrlFormatter {
    const val ORIGINAL_USERSCRIPT_URL =
        "https://cdn.jsdelivr.net/npm/@foxreis/tizentube/dist/userScript.js?v="

    const val DEFAULT_USERSCRIPT_URL = "https://tldw.volpa.to/js/tldw.js?v="

    const val ORIGINAL_CSP_HOST_SLOT = "tizentube.app"

    private val BUILTIN_CSP_ALLOWLIST_HOSTS = setOf(
        "cdn.jsdelivr.net",
        "api.github.com",
        "sponsor.ajay.app",
        "dearrow-thumb.ajay.app",
        ORIGINAL_CSP_HOST_SLOT,
    )

    val TARGET_LIBRARY_PATHS = listOf(
        "lib/armeabi-v7a/libchrobalt.so",
        "lib/arm64-v8a/libchrobalt.so",
    )

    /**
     * Returns the custom CSP allowlist host replacement to write over {@link #ORIGINAL_CSP_HOST_SLOT}
     * in {@code libchrobalt.so}, or {@code null} if the URL's host is already allowlisted by Cobalt.
     *
     * @throws IllegalArgumentException if a custom host does not match the exact 13-byte slot length.
     */
    fun resolveCspHostReplacement(rawUrl: String): String? {
        val parsedUri = parseValidatedUri(rawUrl)
        val host = parsedUri.host.lowercase()
        if (host in BUILTIN_CSP_ALLOWLIST_HOSTS) {
            return null
        }

        val expectedLength = ORIGINAL_CSP_HOST_SLOT.length
        require(host.length == expectedLength) {
            "Custom userscript host '$host' is ${host.length} bytes, but Cobalt's CSP allowlist " +
                "slot ('$ORIGINAL_CSP_HOST_SLOT') requires exactly $expectedLength bytes " +
                "(or use a built-in host such as cdn.jsdelivr.net)."
        }
        return host
    }

    /**
     * Parses, validates, and pads {@code rawUrl} to match the exact byte length of
     * {@link #ORIGINAL_USERSCRIPT_URL} while preserving a trailing {@code v=} query parameter
     * so Cobalt's appended cache-busting timestamp remains a valid query value.
     *
     * @throws IllegalArgumentException if {@code rawUrl} is invalid or exceeds the byte budget.
     */
    fun formatPaddedUserscriptUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        parseValidatedUri(trimmed)

        val normalized = when {
            trimmed.endsWith("?v=") || trimmed.endsWith("&v=") -> trimmed
            trimmed.contains("?") -> "$trimmed&v="
            else -> "$trimmed?v="
        }

        val targetLength = ORIGINAL_USERSCRIPT_URL.length
        val remaining = targetLength - normalized.length
        require(remaining >= 0) {
            "Normalized userscript URL '$normalized' is ${normalized.length} bytes, " +
                "exceeding the maximum of $targetLength bytes."
        }

        if (remaining == 0) {
            return normalized
        }

        val prefix = normalized.dropLast(2) // ends with '?' or '&'
        val padding = when (remaining) {
            1 -> "&"
            2 -> "p&"
            3 -> "p=&"
            else -> "p=${"0".repeat(remaining - 3)}&"
        }

        val padded = "${prefix}${padding}v="
        check(padded.length == targetLength) {
            "Internal error: padded URL length ${padded.length} != $targetLength"
        }
        return padded
    }

    private fun parseValidatedUri(rawUrl: String): URI {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "Userscript URL must not be blank." }
        require(trimmed.all { it.code in 0x21..0x7E }) {
            "Userscript URL must contain only printable ASCII characters without whitespace."
        }

        val parsedUri = try {
            URI(trimmed)
        } catch (exception: URISyntaxException) {
            throw IllegalArgumentException("Invalid userscript URL: $trimmed", exception)
        }

        val scheme = parsedUri.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") {
            "Userscript URL must use http:// or https:// scheme: $trimmed"
        }
        require(!parsedUri.host.isNullOrBlank()) {
            "Userscript URL must include a host: $trimmed"
        }
        require(parsedUri.fragment == null) {
            "Userscript URL must not contain a '#' fragment: $trimmed"
        }
        return parsedUri
    }

    /**
     * Replaces {@code needle} with {@code replacement} in {@code haystack}, requiring that
     * {@code needle} occurs exactly once and both byte arrays have identical length.
     *
     * @throws IllegalArgumentException if {@code needle} is empty or lengths differ.
     * @throws IllegalStateException if {@code needle} occurs 0 times or more than once.
     */
    fun replaceBytesExactlyOnce(
        haystack: ByteArray,
        needle: ByteArray,
        replacement: ByteArray,
    ): ByteArray {
        require(needle.isNotEmpty()) { "Needle must not be empty." }
        require(needle.size == replacement.size) {
            "Replacement length (${replacement.size}) must equal needle length (${needle.size})."
        }

        var matchIndex = -1
        var searchFrom = 0
        while (searchFrom <= haystack.size - needle.size) {
            val found = indexOfBytes(haystack, needle, searchFrom)
            if (found == -1) break
            if (matchIndex != -1) {
                throw IllegalStateException(
                    "Expected needle to appear once, but found multiple occurrences (at $matchIndex and $found)."
                )
            }
            matchIndex = found
            searchFrom = found + 1
        }

        if (matchIndex == -1) {
            throw IllegalStateException("Target userscript URL pattern not found in native library.")
        }

        val result = haystack.copyOf()
        replacement.copyInto(result, destinationOffset = matchIndex)
        return result
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, startIndex: Int): Int {
        outer@ for (index in startIndex..haystack.size - needle.size) {
            for (offset in needle.indices) {
                if (haystack[index + offset] != needle[offset]) {
                    continue@outer
                }
            }
            return index
        }
        return -1
    }
}
