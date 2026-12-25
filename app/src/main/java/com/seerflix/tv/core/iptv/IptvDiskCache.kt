package com.seerflix.tv.core.iptv

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.withLock

private const val ACCOUNT_KEY_BYTES = 10

/**
 * Keeps the provider's category lists and full catalogues on disk, so opening the IPTV hub after a
 * restart shows them at once instead of downloading tens of MB again. One folder per login: another
 * provider (or user) never sees this one's lists.
 */
internal class IptvDiskCache(private val root: File?, private val json: Json) {
    private val rwLock = ReentrantReadWriteLock()
    private val clearEpoch = AtomicLong(0L)
    private val tempSeq = AtomicLong(0L)

    private fun dir(account: IptvAccount): File? = root?.let { File(it, accountKey(account)) }

    private fun file(account: IptvAccount, name: String): File? =
        dir(account)?.let { File(it, name.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json") }

    /** Saved copy and when it was written (epoch ms), or null when there is none / it's unreadable. */
    @OptIn(ExperimentalSerializationApi::class)
    fun <T> read(account: IptvAccount, name: String, serializer: KSerializer<T>): Pair<Long, T>? =
        rwLock.readLock().withLock {
            val f = file(account, name)?.takeIf { it.isFile } ?: return@withLock null
            runCatching {
                f.lastModified() to f.inputStream().buffered().use { json.decodeFromStream(serializer, it) }
            }
                .onFailure { f.delete() }
                .getOrNull()
        }

    fun exists(account: IptvAccount, name: String): Boolean = rwLock.readLock().withLock {
        file(account, name)?.isFile == true
    }

    @OptIn(ExperimentalSerializationApi::class)
    fun <T> write(account: IptvAccount, name: String, serializer: KSerializer<T>, value: T) {
        val epoch = clearEpoch.get()
        rwLock.readLock().withLock {
            if (clearEpoch.get() != epoch) return@withLock
            val f = file(account, name) ?: return@withLock
            val parent = f.parentFile ?: return@withLock
            val tmp = File(parent, "${f.name}.${tempSeq.incrementAndGet()}.tmp")
            try {
                runCatching {
                    parent.mkdirs()
                    tmp.outputStream().buffered().use { json.encodeToStream(serializer, value, it) }
                    if (clearEpoch.get() != epoch) {
                        tmp.delete()
                        return@runCatching
                    }
                    if (!tmp.renameTo(f)) {
                        f.delete()
                        tmp.renameTo(f)
                    }
                }
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    /** Removes saved files whose names start with [prefix] (an older format), for every login. */
    fun deleteByPrefix(prefix: String) {
        rwLock.writeLock().withLock {
            root?.listFiles()?.forEach { dir ->
                dir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
            }
        }
    }

    fun clear() {
        clearEpoch.incrementAndGet()
        rwLock.writeLock().withLock {
            root?.deleteRecursively()
        }
    }

    private fun accountKey(account: IptvAccount): String {
        val digest = MessageDigest.getInstance(
            "SHA-256"
        ).digest("${account.serverUrl}|${account.username}".toByteArray())
        return digest.take(ACCOUNT_KEY_BYTES).joinToString("") { "%02x".format(it) }
    }
}
