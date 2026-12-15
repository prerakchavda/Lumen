package com.seerflix.tv.core.iptv

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.security.MessageDigest

/**
 * Keeps the provider's category lists and full catalogues on disk, so opening the IPTV hub after a
 * restart shows them at once instead of downloading tens of MB again. One folder per login: another
 * provider (or user) never sees this one's lists.
 */
internal class IptvDiskCache(private val root: File?, private val json: Json) {

    private fun dir(account: IptvAccount): File? = root?.let { File(it, accountKey(account)) }

    private fun file(account: IptvAccount, name: String): File? =
        dir(account)?.let { File(it, name.replace(Regex("[^A-Za-z0-9_.-]"), "_") + ".json") }

    /** Saved copy and when it was written (epoch ms), or null when there is none / it's unreadable. */
    @OptIn(ExperimentalSerializationApi::class)
    fun <T> read(account: IptvAccount, name: String, serializer: KSerializer<T>): Pair<Long, T>? {
        val f = file(account, name)?.takeIf { it.isFile } ?: return null
        return runCatching {
            f.lastModified() to f.inputStream().buffered().use { json.decodeFromStream(serializer, it) }
        }
            .onFailure { f.delete() }
            .getOrNull()
    }

    fun exists(account: IptvAccount, name: String): Boolean = file(account, name)?.isFile == true

    @OptIn(ExperimentalSerializationApi::class)
    fun <T> write(account: IptvAccount, name: String, serializer: KSerializer<T>, value: T) {
        val f = file(account, name) ?: return
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.outputStream().buffered().use { json.encodeToStream(serializer, value, it) }
            if (!tmp.renameTo(f)) {
                f.delete()
                tmp.renameTo(f)
            }
        }
    }

    /** Removes saved files whose names start with [prefix] (an older format), for every login. */
    fun deleteByPrefix(prefix: String) {
        root?.listFiles()?.forEach { dir ->
            dir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
        }
    }

    fun clear() {
        root?.deleteRecursively()
    }

    private fun accountKey(account: IptvAccount): String {
        val digest = MessageDigest.getInstance(
            "SHA-256"
        ).digest("${account.serverUrl}|${account.username}".toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
