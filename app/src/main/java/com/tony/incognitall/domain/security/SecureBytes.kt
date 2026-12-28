package com.tony.incognitall.domain.security

import java.io.Closeable
import java.util.Arrays

/**
 * Wraps a [ByteArray] holding sensitive key material and guarantees that the
 * array is zero-filled when [close] is called.
 *
 * Always use inside a `use {}` block or call [close] explicitly in a
 * `finally` block. Never retain the wrapped [bytes] reference beyond the
 * scope in which the [SecureBytes] was obtained.
 *
 * @property bytes The raw key material. Do not hold this reference after [close].
 */
class SecureBytes(val bytes: ByteArray) : Closeable {

    private var closed = false

    /**
     * Zero-fills [bytes] and marks this instance as closed.
     *
     * Idempotent: safe to call more than once.
     */
    override fun close() {
        if (!closed) {
            Arrays.fill(bytes, 0)
            closed = true
        }
    }
}
