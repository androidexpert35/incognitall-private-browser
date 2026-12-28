package com.tony.incognitall.domain.model

/**
 * Categorizes a blocklist refresh failure without embedding presentation copy in domain code.
 */
enum class BlocklistFailureReason {
    UPDATE_CHECK_FAILED,
    DOWNLOAD_FAILED,
}
