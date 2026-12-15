package com.seerflix.tv.core.data

import com.seerflix.tv.core.model.LiveTvProgram
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ESPN scoreboard parsing and matching games to guide programmes. */
class LiveScoresTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val start = java.time.Instant.parse("2026-12-13T00:30:00Z").toEpochMilli()

    // Trimmed copy of the scoreboard answer's shape (site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard).
    private val nbaBody = """
        {"leagues":[{"abbreviation":"NBA"}],
         "events":[
          {"id":"401","date":"2026-12-13T00:30Z","name":"Boston Celtics at Los Angeles Lakers","shortName":"BOS @ LAL",
           "status":{"clock":312.0,"displayClock":"5:12","period":3,
                     "type":{"id":"2","name":"STATUS_IN_PROGRESS","state":"in","completed":false,"description":"In Progress","detail":"5:12 - 3rd Quarter","shortDetail":"5:12 - 3rd"}},
           "competitions":[{"id":"401","competitors":[
              {"id":"13","homeAway":"home","score":"88","team":{"id":"13","location":"Los Angeles","name":"Lakers","abbreviation":"LAL","displayName":"Los Angeles Lakers","shortDisplayName":"Lakers"}},
              {"id":"2","homeAway":"away","score":"85","team":{"id":"2","location":"Boston","name":"Celtics","abbreviation":"BOS","displayName":"Boston Celtics","shortDisplayName":"Celtics"}}
           ]}]},
          {"id":"402","date":"2026-12-13T03:00Z",
           "status":{"type":{"state":"pre","shortDetail":"12/12 - 10:00 PM EST"}},
           "competitions":[{"competitors":[
              {"homeAway":"home","score":"0","team":{"location":"LA","name":"Clippers","abbreviation":"LAC","displayName":"LA Clippers","shortDisplayName":"Clippers"}},
              {"homeAway":"away","score":"0","team":{"location":"Denver","name":"Nuggets","abbreviation":"DEN","displayName":"Denver Nuggets","shortDisplayName":"Nuggets"}}
           ]}]},
          {"id":"bad","competitions":[]}
         ]}
    """.trimIndent()

    private val cfbBody = """
        {"events":[{"id":"501","date":"2026-12-13T17:00:00Z",
          "status":{"type":{"state":"post","shortDetail":"Final"}},
          "competitions":[{"competitors":[
            {"homeAway":"home","score":"27","team":{"location":"Ohio State","name":"Buckeyes","abbreviation":"OSU","displayName":"Ohio State Buckeyes","shortDisplayName":"Ohio State"}},
            {"homeAway":"away","score":"24","team":{"location":"Michigan","name":"Wolverines","abbreviation":"MICH","displayName":"Michigan Wolverines","shortDisplayName":"Michigan"}}
          ]}]}]}
    """.trimIndent()

    private fun program(
        title: String,
        startMs: Long = start - 15 * 60_000L,
        genres: List<String> = emptyList(),
        sports: Boolean = true
    ) =
        LiveTvProgram(
            id = title,
            title = title,
            startMs = startMs,
            endMs = startMs + 3 * 3_600_000L,
            genres = genres,
            isSports = sports
        )

    @Test
    fun `parses games, skipping events it cannot read`() {
        val games = LiveScoreMatcher.parseScoreboard(nbaBody, ScoreLeague.NBA, json)
        assertEquals(listOf("401", "402"), games.map { it.id })
        val g = games.first()
        assertEquals(GameState.IN, g.state)
        assertEquals("5:12 - 3rd", g.detail)
        assertEquals(start, g.startMs)
        assertEquals("BOS 85 – LAL 88", g.scoreLine)
        assertTrue(LiveScoreMatcher.parseScoreboard("not json", ScoreLeague.NBA, json).isEmpty())
    }

    @Test
    fun `matches guide titles by nickname, full name or capital abbreviations`() {
        val games = LiveScoreMatcher.parseScoreboard(nbaBody, ScoreLeague.NBA, json)
        assertEquals("401", LiveScoreMatcher.matchGame(program("NBA Basketball: Celtics at Lakers"), games)?.id)
        assertEquals(
            "401",
            LiveScoreMatcher.matchGame(
                program("Boston Celtics vs. Los Angeles Lakers", genres = listOf("Basketball")),
                games
            )?.id
        )
        assertEquals("401", LiveScoreMatcher.matchGame(program("NBA: BOS @ LAL"), games)?.id)
        // City alone is ambiguous in the NBA (two Los Angeles teams): no match.
        assertNull(LiveScoreMatcher.matchGame(program("NBA: Boston at Los Angeles"), games))
        // Only one team named.
        assertNull(LiveScoreMatcher.matchGame(program("NBA: Lakers Pregame"), games))
        // A replay a day later is outside the time window.
        assertNull(
            LiveScoreMatcher.matchGame(program("NBA: Celtics at Lakers", startMs = start + 24 * 3_600_000L), games)
        )
    }

    @Test
    fun `college games match by school name and use the league from the title`() {
        val games = LiveScoreMatcher.parseScoreboard(cfbBody, ScoreLeague.NCAAF, json)
        val p = program(
            "College Football: Michigan at Ohio State",
            startMs = java.time.Instant.parse("2026-12-13T16:45:00Z").toEpochMilli()
        )
        assertEquals(setOf(ScoreLeague.NCAAF), LiveScoreMatcher.leaguesFor(p))
        val g = LiveScoreMatcher.matchGame(p, games)
        assertEquals("501", g?.id)
        assertEquals(GameState.POST, g?.state)
        assertEquals("MICH 24 – OSU 27", g?.scoreLine)
    }

    @Test
    fun `leagues come from title words, else from genres`() {
        assertEquals(setOf(ScoreLeague.NHL), LiveScoreMatcher.leaguesFor(program("NHL Hockey: Rangers at Bruins")))
        assertEquals(
            setOf(ScoreLeague.NBA, ScoreLeague.WNBA, ScoreLeague.NCAAB),
            LiveScoreMatcher.leaguesFor(program("Celtics at Lakers", genres = listOf("Basketball")))
        )
        assertTrue(LiveScoreMatcher.leaguesFor(program("Cooking Show", sports = false)).isEmpty())
    }

    @Test
    fun `soccer lists the home side first`() {
        val body = """{"events":[{"id":"9","date":"2026-12-13T15:00Z","status":{"type":{"state":"in","shortDetail":"67'"}},
            "competitions":[{"competitors":[
              {"homeAway":"home","score":"2","team":{"location":"Arsenal","name":"Arsenal","abbreviation":"ARS","displayName":"Arsenal","shortDisplayName":"Arsenal"}},
              {"homeAway":"away","score":"1","team":{"location":"Chelsea","name":"Chelsea","abbreviation":"CHE",
                  "displayName":"Chelsea","shortDisplayName":"Chelsea"}}]}]}]}"""
        val g = LiveScoreMatcher.parseScoreboard(body, ScoreLeague.EPL, json).single()
        assertEquals("ARS 2 – CHE 1", g.scoreLine)
        val p = program(
            "Premier League: Arsenal v Chelsea",
            startMs = java.time.Instant.parse("2026-12-13T14:55:00Z").toEpochMilli()
        )
        assertEquals("9", LiveScoreMatcher.matchGame(p, listOf(g))?.id)
    }

    // Shape of api-web.nhle.com/v1/score/now (NHL.com's own feed).
    private val nhlBody = """
        {"currentDate":"2026-12-12","games":[
          {"id":2026020401,"gameState":"LIVE","startTimeUTC":"2026-12-13T00:00:00Z","period":2,
           "periodDescriptor":{"number":2,"periodType":"REG"},
           "clock":{"timeRemaining":"07:41","inIntermission":false},
           "awayTeam":{"id":6,"name":{"default":"Bruins"},"abbrev":"BOS","score":2},
           "homeTeam":{"id":10,"name":{"default":"Maple Leafs"},"abbrev":"TOR","score":1}},
          {"id":2026020402,"gameState":"OFF","startTimeUTC":"2026-12-12T23:00:00Z",
           "periodDescriptor":{"number":4,"periodType":"OT"},
           "awayTeam":{"commonName":{"default":"Rangers"},"placeName":{"default":"New York"},"abbrev":"NYR","score":3},
           "homeTeam":{"commonName":{"default":"Devils"},"placeName":{"default":"New Jersey"},"abbrev":"NJD","score":4}},
          {"id":2026020403,"gameState":"FUT","startTimeUTC":"2026-12-13T03:00:00Z",
           "awayTeam":{"name":{"default":"Kings"},"abbrev":"LAK"},"homeTeam":{"name":{"default":"Sharks"},"abbrev":"SJS"}},
          {"gameState":"LIVE"}
        ]}
    """.trimIndent()

    // Shape of statsapi.mlb.com/api/v1/schedule?sportId=1&hydrate=linescore,team (MLB.com's own feed).
    private val mlbBody = """
        {"totalGames":2,"dates":[{"date":"2026-07-04","games":[
          {"gamePk":746001,"gameDate":"2026-07-04T23:05:00Z",
           "status":{"abstractGameState":"Live","detailedState":"In Progress"},
           "teams":{
             "away":{"score":3,"team":{"name":"New York Yankees","teamName":"Yankees","shortName":"NY Yankees","abbreviation":"NYY","locationName":"Bronx"}},
             "home":{"score":5,"team":{"name":"Boston Red Sox","teamName":"Red Sox","shortName":"Boston","abbreviation":"BOS","locationName":"Boston"}}},
           "linescore":{"currentInning":7,"currentInningOrdinal":"7th","inningState":"Bottom","inningHalf":"Bottom"}},
          {"gamePk":746002,"gameDate":"2026-07-04T17:10:00Z",
           "status":{"abstractGameState":"Final","detailedState":"Final"},
           "teams":{"away":{"score":2,"team":{"name":"Chicago Cubs","teamName":"Cubs","abbreviation":"CHC"}},
                    "home":{"score":1,"team":{"name":"St. Louis Cardinals","teamName":"Cardinals","abbreviation":"STL"}}}}
        ]}]}
    """.trimIndent()

    @Test
    fun `parses the NHL's own score feed`() {
        val games = LiveScoreMatcher.parseNhlScore(nhlBody, json)
        assertEquals(listOf("2026020401", "2026020402", "2026020403"), games.map { it.id })
        val live = games[0]
        assertEquals(GameState.IN, live.state)
        assertEquals("P2 07:41", live.detail)
        assertEquals("Maple Leafs", live.home.name)
        assertEquals("BOS 2 – TOR 1", live.scoreLine)
        assertEquals("Final/OT", games[1].detail)
        assertEquals("New Jersey Devils", games[1].home.displayName)
        assertEquals(GameState.PRE, games[2].state)

        val match = LiveScoreMatcher.matchGame(
            program("NHL Hockey: Bruins at Maple Leafs", startMs = start - 30 * 60_000L),
            games
        )
        assertEquals("2026020401", match?.id)
        assertTrue(LiveScoreMatcher.parseNhlScore("{}", json).isEmpty())
    }

    @Test
    fun `parses MLB's own schedule feed`() {
        val games = LiveScoreMatcher.parseMlbSchedule(mlbBody, json)
        assertEquals(listOf("746001", "746002"), games.map { it.id })
        assertEquals("Bot 7th", games[0].detail)
        assertEquals("NYY 3 – BOS 5", games[0].scoreLine)
        assertEquals("Red Sox", games[0].home.name)
        assertEquals(GameState.POST, games[1].state)
        assertEquals("Final", games[1].detail)

        val gameStart = java.time.Instant.parse("2026-07-04T23:05:00Z").toEpochMilli()
        val match = LiveScoreMatcher.matchGame(
            program("MLB Baseball: New York Yankees at Boston Red Sox", startMs = gameStart - 5 * 60_000L),
            games
        )
        assertEquals("746001", match?.id)
        assertTrue(LiveScoreMatcher.parseMlbSchedule("nope", json).isEmpty())
    }
}
