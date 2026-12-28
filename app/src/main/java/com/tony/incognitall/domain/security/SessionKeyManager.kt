package com.tony.incognitall.domain.security

/**
 * Manages the single ephemeral AES-256-GCM session key held exclusively in memory.
 *
 * The key is generated once per application session and is never written to disk
 * or stored in the Android Keystore. Callers receive a defensive copy via
 * [SecureBytes] and must [SecureBytes.close] it immediately after use to
 * zero their copy of the material.
 *
 * **Raw-ByteArray API note:** the original specification exposed `generateKey(): ByteArray`
 * and `currentKey(): ByteArray?`. Raw arrays have no guaranteed zeroing discipline —
 * callers can forget to wipe them. [SecureBytes] enforces this contract via [Closeable],
 * making it safe to use in `use {}` blocks. This interface therefore wraps all key
 * material in [SecureBytes] instead.
 */
interface SessionKeyManager {

    /**
     * Generates a cryptographically random AES-256 key, stores it in memory, and
     * returns a [SecureBytes] wrapping a defensive copy for the caller's immediate use.
     *
     * Calling this when a key already exists replaces the previous key; the old
     * material is zero-filled before the reference is released.
     *
     * The caller owns the returned [SecureBytes] and is responsible for closing it
     * as soon as the key material is no longer needed.
     */
    fun generateKey(): SecureBytes

    /**
     * Returns a [SecureBytes] wrapping a defensive copy of the current session
     * key, or `null` if no key has been generated or [destroyKey] has been called.
     *
     * The caller owns the returned [SecureBytes] and is responsible for closing
     * it as soon as the key material is no longer needed.
     */
    fun currentKey(): SecureBytes?

    /**
     * Irreversibly zeroes the in-memory key material and releases the reference.
     *
     * After this call [currentKey] always returns `null`. Callers that obtained
     * a [SecureBytes] before this call retain their (independent) copy until they
     * close it.
     */
    fun destroyKey()
}
