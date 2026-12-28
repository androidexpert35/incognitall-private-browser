package com.tony.incognitall.data.security

import android.os.Build
import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM with a key that never leaves the Android Keystore. The key is separate from the
 * session key, which a wipe destroys.
 *
 * @property alias Name of the key in the Keystore.
 */
class KeystoreCipher(private val alias: String) : DurableCipher {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The Keystore picks a random initialisation vector for every message.
        val isReady = unlessLost {
            existingKey()?.let { cipher.init(Cipher.ENCRYPT_MODE, it) }
        } != null
        if (!isReady) cipher.init(Cipher.ENCRYPT_MODE, createKey())
        val iv = cipher.iv
        check(iv.size == IV_BYTES) { "Unexpected initialisation vector size" }
        return iv + cipher.doFinal(plain)
    }

    override fun decrypt(encrypted: ByteArray): ByteArray? {
        if (encrypted.size < IV_BYTES + TAG_BITS / 8) return null
        return unlessLost {
            // Old Android versions also answer "no such key" when the Keystore does not respond, so
            // the data is given up only after a second look.
            (existingKey() ?: existingKey())?.let { key ->
                Cipher.getInstance(TRANSFORMATION).run {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, encrypted, 0, IV_BYTES))
                    doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
                }
            }
        }
    }

    /** Runs [action]; `null` when it failed because the key or the data is lost for good. */
    private fun <T : Any> unlessLost(action: () -> T?): T? = try {
        action()
    } catch (error: GeneralSecurityException) {
        if (error.isPermanent()) null else throw error
    }

    private fun Throwable.isPermanent(): Boolean =
        generateSequence(this) { it.cause }.take(MAX_CAUSES).any { cause ->
            cause is AEADBadTagException ||
                cause is KeyPermanentlyInvalidatedException ||
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                cause is KeyStoreException &&
                cause.numericErrorCode in LostKeyCodes
        }

    private fun existingKey(): SecretKey? =
        KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(alias, null) as SecretKey?

    private fun createKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
            generateKey()
        }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
        const val MAX_CAUSES = 8

        @get:RequiresApi(Build.VERSION_CODES.TIRAMISU)
        val LostKeyCodes: Set<Int>
            get() = setOf(
                KeyStoreException.ERROR_KEY_CORRUPTED,
                KeyStoreException.ERROR_KEY_DOES_NOT_EXIST,
            )
    }
}
