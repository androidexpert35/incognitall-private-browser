package com.tony.incognitall.data.security

import android.util.Log
import com.tony.incognitall.BuildConfig
import com.tony.incognitall.domain.security.SecureBytes
import com.tony.incognitall.domain.security.SessionKeyManager
import java.util.Arrays
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.crypto.KeyGenerator
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * In-memory AES-256-GCM session key manager.
 *
 * Key material is:
 * - generated via [javax.crypto.KeyGenerator] and held only in a heap [ByteArray],
 * - never written to disk or stored in the Android Keystore,
 * - zero-filled by [destroyKey] (or by [generateKey] when replacing an existing key)
 *   before the old reference is released.
 *
 * Thread safety is enforced by a [ReentrantReadWriteLock]:
 * - [currentKey] and the copy step in [generateKey] acquire the read lock so
 *   the array cannot be zeroed mid-copy by a concurrent [destroyKey].
 * - [destroyKey] and the replace step in [generateKey] acquire the write lock.
 *
 * Key material is never emitted to any log under any circumstances.
 */
@Singleton
class SessionKeyManagerImpl @Inject constructor() : SessionKeyManager {

    private val lock = ReentrantReadWriteLock()

    // null until generateKey() is called, or after destroyKey().
    private var keyBytes: ByteArray? = null

    /**
     * Generates a fresh AES-256 key, replaces the current one (zero-filling the old
     * material first), and returns a [SecureBytes] copy for the caller's immediate use.
     */
    override fun generateKey(): SecureBytes {
        val fresh = generateRawKey()
        val copy: ByteArray

        lock.write {
            val old = keyBytes
            if (old != null) {
                Arrays.fill(old, 0)
            }
            keyBytes = fresh
            copy = fresh.copyOf()
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Session key generated (${copy.size * Byte.SIZE_BITS}-bit $ALGORITHM).")
        }

        return SecureBytes(copy)
    }

    /**
     * Returns a [SecureBytes] wrapping a defensive copy of the current key, or `null`
     * if no key exists or [destroyKey] has already been called.
     */
    override fun currentKey(): SecureBytes? = lock.read {
        val raw = keyBytes ?: return@read null
        SecureBytes(raw.copyOf())
    }

    /**
     * Zero-fills the key material and sets the internal reference to `null`.
     * Idempotent: safe to call more than once.
     */
    override fun destroyKey(): Unit = lock.write {
        val raw = keyBytes ?: return@write
        Arrays.fill(raw, 0)
        keyBytes = null
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Session key destroyed.")
        }
    }

    private fun generateRawKey(): ByteArray {
        val generator = KeyGenerator.getInstance(ALGORITHM)
        generator.init(KEY_SIZE_BITS)
        return generator.generateKey().encoded
    }

    private companion object {
        private const val ALGORITHM = "AES"
        private const val KEY_SIZE_BITS = 256
        private const val TAG = "SessionKeyManager"
    }
}
