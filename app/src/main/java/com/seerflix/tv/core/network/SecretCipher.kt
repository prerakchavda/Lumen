package com.seerflix.tv.core.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A secret could not be encrypted; it was not stored, and whatever was saved before is unchanged. */
class SecretEncryptionException(cause: Throwable?) : IOException("Could not encrypt a saved secret", cause)

/** Where the AES key lives. */
internal interface SecretKeyStore {
    fun load(): SecretKey?
    fun generate(): SecretKey
}

private object AndroidSecretKeyStore : SecretKeyStore {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "lumen_prefs_aes_gcm_v1"
    private const val KEY_SIZE_BITS = 256

    override fun load(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    override fun generate(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }
}

/**
 * Encrypts sensitive strings stored in DataStore (API keys, auth tokens, session cookies) using
 * an Android Keystore AES-256-GCM key.
 *
 * Existing plaintext values (without [PREFIX]) are returned untouched on [decrypt] so upgrades
 * migrate transparently without signing anyone out. New values are never stored in plaintext on a
 * device: when the Keystore fails, [encrypt] throws. Only plain JVM unit tests, which have no
 * Keystore at all, keep plaintext unless they install [keyOverrideForTesting] or [keyStoreForTesting].
 */
internal object SecretCipher {
    private const val TAG = "LumenSecrets"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128
    internal const val PREFIX = "enc:v1:"

    /** ART reports "Dalvik" on every Android version; no desktop JVM does. */
    private val isAndroidRuntime = System.getProperty("java.vm.name") == "Dalvik"
    private val secureRandom = SecureRandom()
    private val keyLock = Any()

    @Volatile
    internal var keyOverrideForTesting: SecretKey? = null

    @Volatile
    internal var keyStoreForTesting: SecretKeyStore? = null

    /** @throws SecretEncryptionException when the value cannot be encrypted; never returns it as is. */
    fun encrypt(plainText: String): String {
        val hasKeystore = isAndroidRuntime || keyOverrideForTesting != null || keyStoreForTesting != null
        if (plainText.isEmpty() || !hasKeystore) return plainText
        // Same as [decrypt]: the Keystore can fail for a moment, so ask twice before giving up.
        return runCatching { encryptOnce(plainText) }
            .recoverCatching { encryptOnce(plainText) }
            .getOrElse { error ->
                logFailure("Encryption failed; the value was not saved", error)
                throw SecretEncryptionException(error)
            }
    }

    private fun encryptOnce(plainText: String): String {
        val key = resolveKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        if (keyOverrideForTesting != null) {
            val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        } else {
            // Android Keystore requires randomized encryption to generate its own IV.
            cipher.init(Cipher.ENCRYPT_MODE, key)
        }
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.getEncoder().encodeToString(cipher.iv + cipherBytes)
    }

    fun decrypt(stored: String?): String = when {
        stored.isNullOrEmpty() -> ""
        !stored.startsWith(PREFIX) -> stored
        // The Keystore can fail for a moment (right after boot, under memory pressure): ask twice
        // before reporting the value as unreadable.
        else -> decryptOnce(stored).ifEmpty { decryptOnce(stored) }
    }

    private fun decryptOnce(stored: String): String = runCatching {
        val key = resolveKey()
        val payload = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
        require(payload.size > IV_LENGTH_BYTES)
        val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherBytes = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrDefault("")

    fun isEncrypted(stored: String?): Boolean = stored?.startsWith(PREFIX) == true

    /**
     * Loading and creating the key is one step: two first writes racing each other would otherwise
     * both create it, and what the first one encrypted could never be read again.
     */
    private fun resolveKey(): SecretKey = keyOverrideForTesting ?: synchronized(keyLock) {
        val store = keyStoreForTesting ?: AndroidSecretKeyStore
        store.load() ?: store.generate()
    }

    // android.util.Log has no implementation in plain JVM tests; logging must not hide [error].
    private fun logFailure(message: String, error: Throwable) {
        runCatching { Log.e(TAG, message, error) }
    }
}
