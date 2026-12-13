package com.seerflix.tv.core.data

import androidx.compose.runtime.Immutable
import com.seerflix.tv.core.model.LiveTvProgram
import com.seerflix.tv.core.network.GeneralClient
import com.seerflix.tv.core.player.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Where a game is: not started, being played, or over. */
enum class GameState { PRE, IN, POST }

@Immutable
data class LiveTeam(
    /** Nickname, e.g. "Lakers". */
    val name: String,
    /** Full name, e.g. "Los Angeles Lakers". */
    val displayName: String,
    val shortName: String,
    val abbreviation: String,
    /** City / school, e.g. "Los Angeles" or "Michigan". */
    val location: String,
    val score: String?
)

@Immutable
data class LiveGame(
    val id: String,
    val league: ScoreLeague,
    val home: LiveTeam,
    val away: LiveTeam,
    val state: GameState,
    /** The feed's short status, e.g. "Q3 - 5:12", "Halftime", "Final", "Bot 7th". */
    val detail: String,
    val startMs: Long
) {
    /** "BOS 85 – LAL 88" (away first in US sports, home first in football / soccer). */
    val scoreLine: String
        get() {
            val (first, second) = if (league.homeFirst) home to away else away to home
            return "${first.abbreviation} ${first.score ?: "0"} – ${second.abbreviation} ${second.score ?: "0"}"
        }
}

/**
 * Leagues on the free ESPN scoreboard feed, with the words / guide genres that point to them.
 * [teamNicknamesOnly]: pro US leagues, where the city alone is ambiguous ("Los Angeles" is
 * two NBA teams), so only nicknames and full names count when matching a guide title.
 */
enum class ScoreLeague(
    val path: String,
    val label: String,
    val keywords: List<String>,
    val genres: List<String>,
    val teamNicknamesOnly: Boolean,
    val homeFirst: Boolean = false
) {
    NFL("football/nfl", "NFL", listOf("nfl", "night football", "redzone"), listOf("football", "american football"), true),
    NCAAF("football/college-football", "NCAAF", listOf("college football", "ncaaf", "ncaa football", "cfb"), listOf("football", "american football", "college football"), false),
    NBA("basketball/nba", "NBA", listOf("nba"), listOf("basketball"), true),
    WNBA("basketball/wnba", "WNBA", listOf("wnba"), listOf("basketball"), true),
    NCAAB("basketball/mens-college-basketball", "NCAAB", listOf("college basketball", "ncaab", "ncaa basketball", "march madness"), listOf("basketball", "college basketball"), false),
    MLB("baseball/mlb", "MLB", listOf("mlb", "baseball"), listOf("baseball"), true),
    NHL("hockey/nhl", "NHL", listOf("nhl", "hockey"), listOf("hockey", "ice hockey"), true),
    EPL("soccer/eng.1", "EPL", listOf("premier league", "epl"), listOf("soccer", "football"), false, homeFirst = true),
    MLS("soccer/usa.1", "MLS", listOf("mls", "major league soccer"), listOf("soccer"), false, homeFirst = true),
    UCL("soccer/uefa.champions", "UCL", listOf("champions league", "ucl"), listOf("soccer", "football"), false, homeFirst = true)
}

/** Parsing the scoreboard feed and matching its games to guide programmes (pure, unit-tested). */
object LiveScoreMatcher {

    private val NON_ALNUM = Regex("[^a-z0-9]+")

    /** Lower case, no accents, words separated by single spaces and padded: " celtics at lakers ". */
    fun words(text: String): String =
        " " + LiveTvEpgHelper.normalizeForSearch(text).replace(NON_ALNUM, " ").trim() + " "

    private fun programText(program: LiveTvProgram): String =
        listOfNotNull(program.title, program.episodeTitle).joinToString(" ")

    /** Leagues a sports programme may belong to, from words in its title or else its genres. */
    fun leaguesFor(program: LiveTvProgram): Set<ScoreLeague> {
        val text = words(programText(program))
        val byKeyword = ScoreLeague.entries.filterTo(LinkedHashSet()) { league ->
            league.keywords.any { text.contains(words(it)) }
        }
        if (byKeyword.isNotEmpty()) return byKeyword
        val genres = program.genres.map { words(it) }
        return ScoreLeague.entries.filterTo(LinkedHashSet()) { league ->
            league.genres.any { g -> genres.any { it.contains(words(g)) } }
        }
    }

    /** Whether [team] is named in [text] (already passed through [words]); [raw] keeps the case. */
    private fun mentions(text: String, raw: String, team: LiveTeam, league: ScoreLeague): Boolean {
        val names = buildList {
            add(team.displayName)
            add(team.name)
            add(team.shortName)
            if (!league.teamNicknamesOnly) add(team.location)
        }.map { words(it) }.filter { it.trim().length >= 3 }
        if (names.any { text.contains(it) }) return true
        // "BOS @ LAL": abbreviations only count written in capitals, so "at" / "la" don't match.
        val abbr = team.abbreviation
        return abbr.length >= 2 && Regex("(^|[^A-Za-z])" + Regex.escape(abbr) + "($|[^A-Za-z])").containsMatchIn(raw)
    }

    /**
     * The game [program] shows: both teams named in its title (or episode title), in a league
     * it may belong to, starting no earlier than 3 hours before the programme and before it ends.
     */
    fun matchGame(program: LiveTvProgram, games: List<LiveGame>): LiveGame? {
        val raw = programText(program)
        val text = words(raw)
        val leagues = leaguesFor(program)
        return games
            .filter { it.league in leagues || leagues.isEmpty() }
            .filter { g ->
                val windowStart = program.startMs - 3 * 3_600_000L
                val windowEnd = if (program.endMs > program.startMs) program.endMs else program.startMs + 4 * 3_600_000L
                (g.startMs <= 0L || program.startMs <= 0L || g.startMs in windowStart..windowEnd)
            }
            .filter { mentions(text, raw, it.home, it.league) && mentions(text, raw, it.away, it.league) }
            .minByOrNull { kotlin.math.abs(it.startMs - program.startMs) }
    }

    /** Games in one ESPN scoreboard answer. Anything it can't read is skipped, never thrown. */
    fun parseScoreboard(body: String, league: ScoreLeague, json: Json): List<LiveGame> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyList()
        val events = root["events"] as? JsonArray ?: return emptyList()
        return events.mapNotNull { ev -> runCatching { parseEvent(ev as JsonObject, league) }.getOrNull() }
    }

    private fun parseEvent(ev: JsonObject, league: ScoreLeague): LiveGame? {
        val competition = (ev["competitions"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val competitors = (competition["competitors"] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: return null
        val home = competitors.firstOrNull { it.str("homeAway") == "home" } ?: return null
        val away = competitors.firstOrNull { it.str("homeAway") == "away" } ?: return null
        val statusType = ((ev["status"] as? JsonObject)?.get("type") ?: (competition["status"] as? JsonObject)?.get("type")) as? JsonObject
        val state = when (statusType?.str("state")) {
            "in" -> GameState.IN
            "post" -> GameState.POST
            else -> GameState.PRE
        }
        val start = ev.str("date")?.let { parseDate(it) } ?: 0L
        return LiveGame(
            id = ev.str("id") ?: return null,
            league = league,
            home = team(home),
            away = team(away),
            state = state,
            detail = statusType?.str("shortDetail") ?: statusType?.str("detail") ?: statusType?.str("description").orEmpty(),
            startMs = start
        )
    }

    private fun team(competitor: JsonObject): LiveTeam {
        val t = competitor["team"] as? JsonObject ?: JsonObject(emptyMap())
        val display = t.str("displayName").orEmpty()
        return LiveTeam(
            name = t.str("name") ?: display,
            displayName = display,
            shortName = t.str("shortDisplayName") ?: display,
            abbreviation = t.str("abbreviation").orEmpty(),
            location = t.str("location").orEmpty(),
            score = competitor.str("score")
        )
    }

    /** ESPN writes "2026-12-13T00:30Z" (no seconds) as well as full ISO instants. */
    private fun parseDate(text: String): Long? = runCatching { java.time.Instant.parse(text).toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(text, DATE_NO_SECONDS).toInstant().toEpochMilli() }.getOrNull()

    private val DATE_NO_SECONDS = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mmX")

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

/**
 * Live scores for sports on the guide, from ESPN's public scoreboard feed (no account or key).
 * Only the leagues of sports programmes on now are fetched, each at most every 45 s while a game
 * in it is being played (5 min otherwise). Failures just mean no score is shown.
 */
@Singleton
class LiveScoresRepository @Inject constructor(
    @GeneralClient private val client: OkHttpClient,
    private val json: Json
) {
    private class Cached(val atMs: Long, val games: List<LiveGame>)

    private val cache = ConcurrentHashMap<ScoreLeague, Cached>()

    /** Score for each of [programs] (by programme id) that is a game being played or just over. */
    suspend fun scoresFor(programs: Collection<LiveTvProgram>, nowMs: Long = System.currentTimeMillis()): Map<String, LiveGame> {
        val sports = programs.filter { isSportsCandidate(it) }.distinctBy { it.id }
        if (sports.isEmpty()) return emptyMap()
        val leagues = sports.flatMapTo(LinkedHashSet()) { LiveScoreMatcher.leaguesFor(it) }
        if (leagues.isEmpty()) return emptyMap()
        val games = coroutineScope {
            leagues.map { league -> async { gamesFor(league, nowMs) } }.awaitAll().flatten()
        }
        return sports.mapNotNull { p ->
            LiveScoreMatcher.matchGame(p, games)?.takeIf { it.state != GameState.PRE }?.let { p.id to it }
        }.toMap()
    }

    private suspend fun gamesFor(league: ScoreLeague, nowMs: Long): List<LiveGame> {
        cache[league]?.let { c ->
            val ttl = if (c.games.any { it.state == GameState.IN }) LIVE_TTL_MS else IDLE_TTL_MS
            if (nowMs - c.atMs < ttl) return c.games
        }
        val games = withContext(Dispatchers.IO) {
            runCatchingCancellable {
                val request = Request.Builder()
                    .url("$BASE_URL/${league.path}/scoreboard")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    LiveScoreMatcher.parseScoreboard(resp.body?.string().orEmpty(), league, json)
                }
            }.getOrNull()
        }
        // A failed fetch keeps the last scores for a while rather than blanking them.
        val result = games ?: cache[league]?.games.orEmpty()
        cache[league] = Cached(nowMs, result)
        return result
    }

    companion object {
        private const val BASE_URL = "https://site.api.espn.com/apis/site/v2/sports"
        private const val LIVE_TTL_MS = 45_000L
        private const val IDLE_TTL_MS = 5 * 60_000L
        /** How often screens showing scores ask again. */
        const val REFRESH_MS = 45_000L

        fun isSportsCandidate(program: LiveTvProgram): Boolean =
            program.isSports || LiveScoreMatcher.leaguesFor(program).isNotEmpty()
    }
}
