package com.seerflix.tv.core.network

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive strings stored in DataStore (API keys, auth tokens, session cookies) using
 * an Android Keystore AES-256-GCM key.
 *
 * Existing plaintext values (without [PREFIX]) are returned untouched on [decrypt] so upgrades
 * migrate transparently without signing anyone out. On plain JVM unit tests where `AndroidKeyStore`
 * does not exist, values fall back to plaintext unless [keyOverrideForTesting] is installed.
 */
internal object SecretCipher {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "lumen_prefs_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128
    internal const val PREFIX = "enc:v1:"

    private val secureRandom = SecureRandom()

    @Volatile
    internal var keyOverrideForTesting: SecretKey? = null

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = resolveKey() ?: return plainText
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (keyOverrideForTesting != null) {
                val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
                val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val combined = ByteArray(iv.size + cipherBytes.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
                PREFIX + Base64.getEncoder().encodeToString(combined)
            } else {
                // Android Keystore requires randomized encryption to generate its own IV.
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val combined = ByteArray(iv.size + cipherBytes.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
                PREFIX + Base64.getEncoder().encodeToString(combined)
            }
        }.getOrDefault(plainText)
    }

    fun decrypt(stored: String?): String {
        if (stored.isNullOrEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored
        // The Keystore can fail for a moment (right after boot, under memory pressure): ask twice
        // before reporting the value as unreadable.
        return decryptOnce(stored).ifEmpty { decryptOnce(stored) }
    }

    private fun decryptOnce(stored: String): String {
        val key = resolveKey() ?: return ""
        return runCatching {
            val payload = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            require(payload.size > IV_LENGTH_BYTES)
            val iv = payload.copyOfRange(0, IV_LENGTH_BYTES)
            val cipherBytes = payload.copyOfRange(IV_LENGTH_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun isEncrypted(stored: String?): Boolean = stored?.startsWith(PREFIX) == true

    private fun resolveKey(): SecretKey? {
        keyOverrideForTesting?.let { return it }
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
            if (existing != null) return existing
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            generator.init(spec)
            generator.generateKey()
        }.getOrNull()
    }
}
