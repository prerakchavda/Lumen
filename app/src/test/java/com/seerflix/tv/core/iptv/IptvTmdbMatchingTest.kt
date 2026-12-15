package com.seerflix.tv.core.iptv

import com.seerflix.tv.core.network.SeerrCastDto
import com.seerflix.tv.core.network.SeerrCreditsDto
import com.seerflix.tv.core.network.SeerrEpisodeDto
import com.seerflix.tv.core.network.SeerrGenreDto
import com.seerflix.tv.core.network.SeerrMediaResultDto
import com.seerflix.tv.core.network.SeerrMovieDetailsDto
import com.seerflix.tv.core.network.SeerrSeasonDetailDto
import com.seerflix.tv.core.network.SeerrTvDetailsDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvTmdbMatchingTest {

    // ---- Title parsing ---------------------------------------------------------------------------

    @Test
    fun `provider tags and year are removed`() {
        assertEquals(IptvTitles.Parsed("The Batman", 2022), IptvTitles.parse("EN - The Batman (2022) [4K]"))
        assertEquals(IptvTitles.Parsed("Line of Duty", null), IptvTitles.parse("|UK| Line of Duty"))
        assertEquals(IptvTitles.Parsed("Dune: Part Two", 2024), IptvTitles.parse("[MULTI] Dune: Part Two (2024) FHD"))
        assertEquals(IptvTitles.Parsed("Oppenheimer", 2023), IptvTitles.parse("4K-EN - Oppenheimer (2023)"))
        assertEquals(IptvTitles.Parsed("Amélie", 2001), IptvTitles.parse("FR: Amélie (2001)"))
    }

    @Test
    fun `real titles that look like tags survive`() {
        assertEquals("FBI: Most Wanted", IptvTitles.parse("FBI: Most Wanted").title)
        assertEquals("It: Chapter Two", IptvTitles.parse("It: Chapter Two (2019)").title)
        assertEquals("Let Me In", IptvTitles.parse("Let Me In (2010)").title)
        assertEquals("Blade Runner 2049", IptvTitles.parse("Blade Runner 2049 (2017)").title)
        assertEquals("2012", IptvTitles.parse("2012 (2009)").title)
    }

    @Test
    fun `a trailing bare year is flagged as possibly part of the title`() {
        val p = IptvTitles.parse("Wonder Woman 1984")
        assertEquals("Wonder Woman", p.title)
        assertEquals(1984, p.year)
        assertTrue(p.yearMayBeTitle)
    }

    @Test
    fun `normalize ignores case accents punctuation and a leading the`() {
        assertEquals(
            IptvTitles.normalize("The Lord of the Rings: The Two Towers"),
            IptvTitles.normalize("Lord of the Rings - The Two Towers")
        )
        assertEquals("amelie", IptvTitles.normalize("Amélie"))
        assertEquals(IptvTitles.normalize("Fast & Furious"), IptvTitles.normalize("Fast and Furious"))
        assertEquals(IptvTitles.normalize("Ocean's Eleven"), IptvTitles.normalize("Oceans Eleven"))
    }

    // ---- TMDB ids from the panel -----------------------------------------------------------------

    private fun obj(json: String) = Json.parseToJsonElement(json) as JsonObject

    @Test
    fun `tmdb id is read as number string or link`() {
        assertEquals(414906, XtreamClient.tmdbIdOf(obj("""{"tmdb":"414906"}""")))
        assertEquals(414906, XtreamClient.tmdbIdOf(obj("""{"tmdb_id":414906}""")))
        assertEquals(
            1399,
            XtreamClient.tmdbIdOf(obj("""{"tmdb":"https://www.themoviedb.org/tv/1399-game-of-thrones"}"""))
        )
        assertNull(XtreamClient.tmdbIdOf(obj("""{"tmdb":"0","tmdb_id":""}""")))
        assertNull(XtreamClient.tmdbIdOf(obj("""{"name":"x"}""")))
    }

    @Test
    fun `movie and series lists carry the tmdb id`() {
        val movie = XtreamClient.parseMovie(obj("""{"stream_id":5,"name":"The Batman","tmdb":"414906"}"""))
        assertEquals(414906, movie?.tmdbId)
        val series = XtreamClient.parseSeries(obj("""{"series_id":7,"name":"Severance","tmdb":"95396"}"""))
        assertEquals(95396, series?.tmdbId)
    }

    // ---- Search matching -------------------------------------------------------------------------

    private fun movieResult(id: Int, title: String, date: String?) =
        SeerrMediaResultDto(id = id, mediaType = "movie", title = title, releaseDate = date)

    @Test
    fun `search match needs same title and a year within one`() {
        val results = listOf(
            movieResult(1, "Dune", "1984-12-14"),
            movieResult(2, "Dune", "2021-09-15"),
            SeerrMediaResultDto(id = 3, mediaType = "tv", name = "Dune", firstAirDate = "2000-12-03")
        )
        assertEquals(2, IptvMetadataRepository.pickMatch(results, IptvTitles.Parsed("Dune", 2021), null, isTv = false))
        assertEquals(1, IptvMetadataRepository.pickMatch(results, IptvTitles.Parsed("Dune", 1985), null, isTv = false))
        assertNull(IptvMetadataRepository.pickMatch(results, IptvTitles.Parsed("Dune", 2010), null, isTv = false))
        assertEquals(3, IptvMetadataRepository.pickMatch(results, IptvTitles.Parsed("Dune", null), null, isTv = true))
    }

    @Test
    fun `without a year only an unambiguous title matches`() {
        val results = listOf(movieResult(1, "Dune", "1984-12-14"), movieResult(2, "Dune", "2021-09-15"))
        assertNull(IptvMetadataRepository.pickMatch(results, IptvTitles.Parsed("Dune", null), null, isTv = false))
        val single =
            listOf(movieResult(9, "Oppenheimer", "2023-07-19"), movieResult(10, "Oppenheimer: The Real Story", null))
        assertEquals(
            9,
            IptvMetadataRepository.pickMatch(single, IptvTitles.Parsed("Oppenheimer", null), null, isTv = false)
        )
    }

    // ---- Filling gaps ----------------------------------------------------------------------------

    private val bareMovie = IptvMovie(
        streamId = 5,
        name = "EN - The Batman (2022)",
        posterUrl = null,
        categoryId = "1",
        rating = null,
        containerExtension = "mkv",
        addedEpochSec = null
    )

    @Test
    fun `movie gaps are filled and provider data is kept`() {
        val detail = IptvMovieDetail(
            bareMovie, plot = "Provider plot", genre = "N/A", director = null, cast = null,
            releaseDate = null, durationSec = null, backdropUrl = null, youtubeTrailer = null
        )
        val dto = SeerrMovieDetailsDto(
            id = 414906, title = "The Batman", overview = "TMDB plot", releaseDate = "2022-03-01", runtime = 176,
            voteAverage = 7.7, posterPath = "/p.jpg", backdropPath = "/b.jpg",
            genres = listOf(SeerrGenreDto(1, "Crime"), SeerrGenreDto(2, "Mystery")),
            credits = SeerrCreditsDto(
                listOf(SeerrCastDto(name = "Robert Pattinson"), SeerrCastDto(name = "Zoë Kravitz"))
            )
        )
        val merged = IptvMetadataRepository.mergeMovie(detail, dto)
        assertEquals("Provider plot", merged.plot)
        assertEquals("Crime, Mystery", merged.genre)
        assertEquals("Robert Pattinson, Zoë Kravitz", merged.cast)
        assertEquals("2022-03-01", merged.releaseDate)
        assertEquals(176 * 60L, merged.durationSec)
        assertEquals("https://image.tmdb.org/t/p/w342/p.jpg", merged.movie.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/b.jpg", merged.backdropUrl)
        assertEquals(7.7, merged.movie.rating!!, 0.001)
        assertEquals(414906, merged.movie.tmdbId)
    }

    @Test
    fun `placeholder episode titles are replaced, real ones kept`() {
        assertTrue(IptvMetadataRepository.isPlaceholderEpisodeTitle("Episode 3", "Severance"))
        assertTrue(IptvMetadataRepository.isPlaceholderEpisodeTitle("Severance - S01E03", "EN - Severance"))
        assertTrue(IptvMetadataRepository.isPlaceholderEpisodeTitle("S01E03", "Severance"))
        assertTrue(IptvMetadataRepository.isPlaceholderEpisodeTitle("Severance", "Severance"))
        assertFalse(IptvMetadataRepository.isPlaceholderEpisodeTitle("In Perpetuity", "Severance"))
        assertFalse(IptvMetadataRepository.isPlaceholderEpisodeTitle("Severance - S01E03 - In Perpetuity", "Severance"))
    }

    @Test
    fun `series episodes get names plots and stills by number`() {
        val series = IptvSeries(7, "Severance", null, "2", null, null, null, null, null, null)
        val ep = IptvEpisode(100, 7, 1, 3, "Severance - S01E03", null, null, null, "mkv")
        val detail = IptvSeriesDetail(series, null, null, mapOf(1 to listOf(ep)))
        val dto =
            SeerrTvDetailsDto(
                id = 95396,
                name = "Severance",
                overview = "Show plot",
                posterPath = "/c.jpg",
                firstAirDate = "2022-02-18"
            )
        val season = SeerrSeasonDetailDto(
            seasonNumber = 1,
            episodes = listOf(
                SeerrEpisodeDto(
                    episodeNumber = 3,
                    seasonNumber = 1,
                    name = "In Perpetuity",
                    overview = "Ep plot",
                    stillPath = "/s.jpg"
                )
            )
        )
        val merged = IptvMetadataRepository.mergeSeries(detail, dto, mapOf(1 to season))
        val e = merged.episodesBySeason.getValue(1).single()
        assertEquals("In Perpetuity", e.title)
        assertEquals("Ep plot", e.plot)
        assertEquals("https://image.tmdb.org/t/p/w780/s.jpg", e.imageUrl)
        assertEquals("Show plot", merged.series.plot)
        assertEquals("https://image.tmdb.org/t/p/w342/c.jpg", merged.series.coverUrl)
        assertEquals("2022-02-18", merged.series.releaseDate)
    }

    // ---- Details page -> IPTV copy ---------------------------------------------------------------

    private fun movie(id: Long, name: String, tmdb: Int? = null) =
        IptvMovie(id, name, null, "1", null, "mp4", null, tmdbId = tmdb)

    private fun movieIndex(list: List<IptvMovie>) = IptvLinkIndex(list, {
        it.tmdbId
    }, { IptvLinkIndex.keysOf(it.name, null) })

    @Test
    fun `details link prefers the panel's tmdb id`() {
        val index = movieIndex(listOf(movie(1, "EN - Dune (2021)", tmdb = 438631), movie(2, "Dune (2021) 4K")))
        assertEquals(listOf(1L), index.find(438631, listOf("Dune"), 2021, requireYear = true).map { it.streamId })
    }

    @Test
    fun `details link by title needs a matching year for movies`() {
        val index =
            movieIndex(listOf(movie(1, "EN - Dune (1984)"), movie(2, "|UK| Dune (2021) [4K]"), movie(3, "Dune")))
        assertEquals(listOf(2L), index.find(438631, listOf("Dune"), 2021, requireYear = true).map { it.streamId })
        assertTrue(index.find(999, listOf("Dune"), 2010, requireYear = true).isEmpty())
        // A copy with another tmdb id is a different title, never matched by name.
        val other = movieIndex(listOf(movie(4, "Dune (2021)", tmdb = 1)))
        assertTrue(other.find(438631, listOf("Dune"), 2021, requireYear = true).isEmpty())
    }

    @Test
    fun `details link keeps a trailing number that belongs to the title`() {
        val index = movieIndex(listOf(movie(1, "Wonder Woman 1984")))
        assertEquals(
            listOf(1L),
            index.find(464052, listOf("Wonder Woman 1984"), 2020, requireYear = false).map { it.streamId }
        )
    }

    @Test
    fun `shows without a year can match by title`() {
        val list = listOf(IptvSeries(7, "EN - Severance", null, "2", null, null, null, null, null, null))
        val index =
            IptvLinkIndex(list, { it.tmdbId }, { IptvLinkIndex.keysOf(it.name, IptvTitles.yearOf(it.releaseDate)) })
        assertEquals(listOf(7L), index.find(95396, listOf("Severance"), 2022, requireYear = false).map { it.seriesId })
    }
}
