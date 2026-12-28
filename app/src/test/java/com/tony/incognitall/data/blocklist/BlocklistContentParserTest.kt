package com.tony.incognitall.data.blocklist

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Verifies normalization and stable version derivation for third-party blocklist payloads.
 */
class BlocklistContentParserTest {

    @Test
    fun `given declared version header when deriving version then upstream version is preserved`() {
        val content = """
            ! Version: 2025.01.15
            ||ads.example^
        """.trimIndent()

        val version = BlocklistContentParser.deriveVersion(content)

        assertThat(version).isEqualTo("2025.01.15")
    }

    @Test
    fun `given content without version header when deriving version then hash stays deterministic`() {
        val content = """
            ||ads.example^
            ##.cookie-banner
        """.trimIndent()

        val firstVersion = BlocklistContentParser.deriveVersion(content)
        val secondVersion = BlocklistContentParser.deriveVersion(content)

        assertThat(firstVersion).isEqualTo(secondVersion)
        assertThat(firstVersion).hasLength(64)
    }
}
