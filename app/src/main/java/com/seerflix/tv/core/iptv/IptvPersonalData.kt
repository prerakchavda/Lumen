package com.seerflix.tv.core.iptv

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Reads stop with the screen. Pending saves keep their original owner even after navigation. */
internal class IptvPersonalData(
    private val data: IptvStore.Personal?,
    reader: CoroutineScope,
    private val writer: CoroutineScope,
    private val migration: Deferred<Unit>
) {
    private fun <T> read(source: Flow<T>?, empty: T): Flow<T> =
        source?.onStart { migration.await() }?.flowOn(Dispatchers.IO) ?: flowOf(empty)

    val favorites = read(data?.favorites, emptySet())
    val history = read(data?.history, emptyList())
    val recentChannels = read(data?.recentChannels, emptyList())
        .stateIn(reader, SharingStarted.WhileSubscribed(5_000), emptyList())
    val resume = read(data?.resume, emptyList())
        .stateIn(reader, SharingStarted.Eagerly, emptyList())

    private fun binding() = writer.async(start = CoroutineStart.UNDISPATCHED) { data?.bindWriter() }

    private var provider = binding()

    // Only the account browser survives an explicit sign-in. Outstanding saves retain their old binding.
    fun rebindProvider() {
        provider = binding()
    }

    private fun write(action: suspend IptvStore.Personal.() -> Unit) {
        val owner = provider
        writer.launch(start = CoroutineStart.UNDISPATCHED) {
            migration.await()
            owner.await()?.action()
        }
    }

    fun toggleFavorite(key: String) = write { this.toggleFavorite(key) }
    fun markChannelWatched(id: Long) = write { this.markChannelWatched(id) }
    fun removeResume(key: String) = write { this.removeResume(key) }
    fun saveResume(entry: IptvResumeEntry, next: IptvResumeEntry? = null, manual: Boolean? = null) =
        write { this.saveResume(entry, next, manual) }

    fun resumePositionMs(key: String): Long = resume.value.firstOrNull { it.key == key }?.positionMs ?: 0L
}
