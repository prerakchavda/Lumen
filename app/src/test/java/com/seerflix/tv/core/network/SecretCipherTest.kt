package com.seerflix.tv.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.KeyStoreException
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecretCipherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @After
    fun tearDown() {
        SecretCipher.keyStoreForTesting = null
    }

    @Test
    fun `a broken Keystore is an error, never a plaintext value`() {
        SecretCipher.keyStoreForTesting = BrokenKeyStore

        val error = assertThrows(SecretEncryptionException::class.java) { SecretCipher.encrypt(SECRET) }

        assertTrue(error.cause is KeyStoreException)
        assertFalse(error.toString().contains(SECRET))
    }

    @Test
    fun `nothing secret reaches the disk while the Keystore is broken`() = runBlocking {
        val file = tempFolder.newFile("session.preferences_pb")
        val prefs = SessionPreferences(file, Json { ignoreUnknownKeys = true })
        SecretCipher.keyStoreForTesting = BrokenKeyStore

        val saved = runCatching {
            prefs.saveServerUrls(jellyfinUrl = "http://jf", seerrUrl = "http://seerr", seerrApiKey = SECRET)
        }

        assertTrue(saved.exceptionOrNull() is SecretEncryptionException)
        assertFalse(file.readText(Charsets.ISO_8859_1).contains(SECRET))
    }

    @Test
    fun `a Keystore that fails for a moment is asked again`() {
        val attempts = AtomicInteger()
        val key = newKey()
        SecretCipher.keyStoreForTesting = object : SecretKeyStore {
            override fun load(): SecretKey =
                if (attempts.getAndIncrement() == 0) throw KeyStoreException("busy") else key

            override fun generate(): SecretKey = error("the key exists")
        }

        val stored = SecretCipher.encrypt(SECRET)

        assertTrue(SecretCipher.isEncrypted(stored))
        assertEquals(SECRET, SecretCipher.decrypt(stored))
    }

    @Test
    fun `first writes racing each other share one key`() {
        val store = SlowKeyStore()
        SecretCipher.keyStoreForTesting = store
        val barrier = CyclicBarrier(THREADS)
        val pool = Executors.newFixedThreadPool(THREADS)
        try {
            val stored = (1..THREADS).map { n ->
                pool.submit(
                    Callable {
                        barrier.await()
                        n to SecretCipher.encrypt("$SECRET-$n")
                    }
                )
            }.map { it.get() }

            assertEquals(1, store.generated.get())
            stored.forEach { (n, value) -> assertEquals("$SECRET-$n", SecretCipher.decrypt(value)) }
        } finally {
            pool.shutdownNow()
        }
    }

    private object BrokenKeyStore : SecretKeyStore {
        override fun load(): SecretKey? = throw KeyStoreException("unavailable")
        override fun generate(): SecretKey = throw KeyStoreException("unavailable")
    }

    /** Like the real one, a new key replaces the previous one; creating it takes a while. */
    private class SlowKeyStore : SecretKeyStore {
        val generated = AtomicInteger()

        @Volatile
        private var key: SecretKey? = null

        override fun load(): SecretKey? = key

        override fun generate(): SecretKey {
            Thread.sleep(KEYGEN_MS)
            generated.incrementAndGet()
            return newKey().also { key = it }
        }
    }

    private companion object {
        const val SECRET = "fixture-secret-value"
        const val THREADS = 8
        const val KEYGEN_MS = 50L

        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
