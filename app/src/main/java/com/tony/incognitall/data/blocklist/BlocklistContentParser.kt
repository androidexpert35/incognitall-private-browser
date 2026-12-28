package com.tony.incognitall.data.blocklist

import java.security.MessageDigest

/**
 * Derives stable versions of the downloaded filter lists, also when upstream omits headers.
 */
internal object BlocklistContentParser {

    /**
     * Extracts the upstream `! Version:` header when present in the first lines.
     *
     * @param content Blocklist content.
     * @return The declared upstream version, or `null` when no header is present.
     */
    fun findDeclaredVersion(content: String): String? =
        content.lineSequence()
            .take(10)
            .firstNotNullOfOrNull { line ->
                line.takeIf { it.trimStart().startsWith("! Version:", ignoreCase = true) }
                    ?.substringAfter("! Version:")
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
            }

    /**
     * Returns a stable version string for [content].
     *
     * Uses the upstream header when present; otherwise falls back to a SHA-256 fingerprint
     * of the content so version comparisons stay deterministic across sync runs.
     *
     * @param content Blocklist content.
     * @return Stable version identifier for change detection.
     */
    fun deriveVersion(content: String): String =
        findDeclaredVersion(content) ?: sha256(content)

    private fun sha256(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
