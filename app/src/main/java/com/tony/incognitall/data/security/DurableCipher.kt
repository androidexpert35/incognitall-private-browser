package com.tony.incognitall.data.security

/** Encrypts data that has to stay readable in later sessions. */
interface DurableCipher {

    /**
     * @param plain Data to protect.
     * @return The encrypted form, different on every call.
     */
    fun encrypt(plain: ByteArray): ByteArray

    /**
     * @param encrypted Result of [encrypt].
     * @return The data, or `null` when it can never be read again because the key is gone or the
     *   data was changed. Any other failure is thrown, since a later attempt may succeed.
     */
    fun decrypt(encrypted: ByteArray): ByteArray?
}
