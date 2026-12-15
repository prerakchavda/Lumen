package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.MediaType
import com.seerflix.tv.core.network.SeerrApi
import com.seerflix.tv.core.network.SeerrDiscoverPageDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class SeerrDiscoveryTest {
    private val today = LocalDate.of(2026, 12, 15)
    private var calls = 0
    private var elapsed = 0L

    private val api = Proxy.newProxyInstance(
        SeerrApi::class.java.classLoader,
        arrayOf(SeerrApi::class.java)
    ) { _, method, _ ->
        check(method.name == "getDiscoverMovies" || method.name == "getDiscoverTv")
        SeerrDiscoverPageDto(results = listOf(SeerrMediaResultDto(++calls)))
    } as SeerrApi

    private val discovery = SeerrDiscovery(api) { elapsed }

    @Test
    fun `streaming pages respect date language region and expiration`() = runTest {
        suspend fun load(date: LocalDate = today, language: String = "en", region: String = "US") =
            discovery.streaming(
                StreamingService.NETFLIX,
                MediaType.MOVIE,
                1,
                date,
                DiscoveryLocale(language, region)
            ).single().id

        assertEquals(1, load())
        assertEquals(1, load())
        assertEquals(2, load(today.plusDays(1)))
        assertEquals(3, load(language = "fr"))
        assertEquals(4, load(region = "CA"))
        elapsed = TimeUnit.MINUTES.toNanos(10)
        assertEquals(5, load())
    }

    @Test
    fun `all curated filters participate in cache identity`() = runTest {
        val base = DiscoveryFilters(genre = "35")
        suspend fun load(filters: DiscoveryFilters) =
            discovery.curated(MediaType.SERIES, 1, today, "en", filters).single().id

        assertEquals(1, load(base))
        assertEquals(2, load(base.copy(withRuntimeLte = 35)))
        assertEquals(3, load(base.copy(excludeKeywords = "123")))
        assertEquals(4, load(base.copy(voteCountGte = 80)))
        assertEquals(1, load(base.copy()))
    }
}
