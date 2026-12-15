package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy

class SeerrChartProviderTest {
    private fun provider(movie: suspend (String) -> SeerrMovieDetailsDto): SeerrChartProvider {
        val unused = Proxy.newProxyInstance(
            SeerrApi::class.java.classLoader,
            arrayOf(SeerrApi::class.java)
        ) { _, method, _ -> error("Unexpected request to $method") } as SeerrApi
        return SeerrChartProvider(
            object : SeerrApi by unused {
                override suspend fun getMovieDetails(movieId: Int, language: String) = movie(language)
            }
        )
    }

    @Test
    fun `failed requests retry and cache entries respect language and region`() = runTest {
        val calls = mutableListOf<String>()
        val charts = provider {
            calls.add(it)
            check(calls.size > 1)
            SeerrMovieDetailsDto(1, title = it)
        }
        assertNull(charts.card(1, MediaType.MOVIE, "en", "US"))
        repeat(2) { assertEquals("en", charts.card(1, MediaType.MOVIE, "en", "US")?.result?.title) }
        charts.card(1, MediaType.MOVIE, "en", "GB")
        charts.card(1, MediaType.MOVIE, "fr", "GB")
        assertEquals(listOf("en", "en", "en", "fr"), calls)
    }

    @Test
    fun `waiters share a single replacement when the owner cancels`() = runTest {
        val release = CompletableDeferred<Unit>()
        var calls = 0
        val charts = provider {
            calls++
            if (calls == 1) awaitCancellation()
            release.await()
            SeerrMovieDetailsDto(1)
        }
        fun request() = async(start = CoroutineStart.UNDISPATCHED) {
            charts.card(1, MediaType.MOVIE, "en", "US")
        }
        val owner = request()
        val first = request()
        val second = request()
        owner.cancelAndJoin()
        release.complete(Unit)
        assertEquals(1, first.await()?.result?.id)
        assertEquals(1, second.await()?.result?.id)
        assertEquals(2, calls)
    }
}
