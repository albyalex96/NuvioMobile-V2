package com.nuvio.app.features.livetv

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.live_tv_sports_hub_paused
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock

internal val liveTvSportsLog = Logger.withTag("LiveTvSports")

// ---------------------------------------------------------------------------------------------
// Models
// ---------------------------------------------------------------------------------------------

enum class LiveTvSportsState { Upcoming, Live, Finished }

data class LiveTvSportsCompetitor(
    val name: String,
    val shortName: String,
    val logoUrl: String?,
    val score: String?,
    val isHome: Boolean,
    val isWinner: Boolean,
    /** ESPN's id of the team, which its schedule, standings and details use. */
    val teamId: String? = null,
    /** Other names the team or the player goes by. */
    val aliases: List<String> = emptyList(),
)

data class LiveTvSportsEvent(
    val id: String,
    val league: LiveTvSportsLeague,
    val name: String,
    val startMillis: Long,
    val state: LiveTvSportsState,
    val statusDetail: String,
    val competitors: List<LiveTvSportsCompetitor>,
    val broadcasts: List<String>,
    /** False for events that come with a date only (sporting-events.org): no start time to show. */
    val hasTime: Boolean = true,
    /** The tournament or the card the game is part of. */
    val competition: String? = null,
) {
    val key: String get() = "${league.id}:$id"
}

/** A team the user can follow. */
data class LiveTvSportsTeam(
    val id: String,
    val leagueId: String,
    val name: String,
    val logoUrl: String?,
) {
    val key: String get() = liveTvSportsTeamKey(leagueId, id)
}

/** Soccer and rugby teams keep their id in every competition; elsewhere it only holds in the league. */
internal fun liveTvSportsTeamKey(leagueId: String, teamId: String): String {
    val sport = leagueId.substringBefore('/')
    return if (sport == "soccer" || sport == "rugby") "$sport:$teamId" else "$leagueId:$teamId"
}

internal fun LiveTvSportsEvent.teamKey(competitor: LiveTvSportsCompetitor): String? =
    competitor.teamId?.let { liveTvSportsTeamKey(league.id, it) }

data class LiveTvSportsUiState(
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null,
    /** The day picked in the strip is loading (yesterday, today and tomorrow are always there). */
    val isLoadingDay: Boolean = false,
    val events: List<LiveTvSportsEvent> = emptyList(),
)

// ---------------------------------------------------------------------------------------------
// Repository
// ---------------------------------------------------------------------------------------------

object LiveTvSportsRepository {
    private class Loaded(val events: List<LiveTvSportsEvent>, val fetchedAtMillis: Long, val failures: Int = 0, val error: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _uiState = MutableStateFlow(LiveTvSportsUiState())
    val uiState: StateFlow<LiveTvSportsUiState> = _uiState.asStateFlow()

    /** At most this many leagues are asked at once, so a long list of leagues doesn't flood the network. */
    private const val PARALLEL_LEAGUES = 8
    private const val MANUAL_REFRESH_GAP_MILLIS = 30_000L
    private const val PAST_DAY_MAX_AGE_MILLIS = 12 * HOUR_MILLIS
    private const val COMING_DAY_MAX_AGE_MILLIS = 3 * HOUR_MILLIS
    private const val SCHEDULE_MAX_AGE_MILLIS = 3 * HOUR_MILLIS
    private const val RETRY_MILLIS = 10 * MINUTE_MILLIS
    private const val MAX_KEPT_DAYS = 5
    private const val MAX_KEPT_TEAM_LISTS = 12

    private val gate = Semaphore(PARALLEL_LEAGUES)

    // Touched on the main thread only.
    /** Yesterday to the day after tomorrow, by league. */
    private val feeds = mutableMapOf<String, Loaded>()

    /** The other days of the strip, by epoch day. */
    private val days = LinkedHashMap<Long, Loaded>()

    /** The games of the followed teams, by team key. */
    private val schedules = mutableMapOf<String, Loaded>()
    private val teamLists = LinkedHashMap<String, List<LiveTvSportsTeam>>()
    private var followedTeams: List<LiveTvSportsTeam> = emptyList()
    private var shownDay = 0
    private var loadedDay = 0L
    private var job: Job? = null
    private var dayJob: Job? = null
    private var scheduleJob: Job? = null

    /** Leagues of the last load, so a change in the settings reloads at once. */
    private var loadedSignature: String? = null

    /** The leagues to load: the ones picked in Settings → Sports (or the defaults). */
    internal fun enabledLeagues(): List<LiveTvSportsLeague> {
        LiveTvSportsSettingsRepository.ensureLoaded()
        return LiveTvSportsSettingsRepository.settings.value.enabledLeagues()
    }

    private fun currentSignature(): String {
        LiveTvSportsSettingsRepository.ensureLoaded()
        return LiveTvSportsSettingsRepository.settings.value.signature()
    }

    /** Refreshes the leagues that are due: every minute with a game on, much less often otherwise. */
    fun refreshIfStale() {
        if (job?.isActive == true) return
        val signature = currentSignature()
        if (loadedSignature != null && loadedSignature != signature) {
            days.clear()
            showDay(shownDay)
        }
        val leaguesChanged = loadedSignature != signature
        loadedSignature = signature
        val today = liveTvSportsToday()
        val now = nowMillis()
        val due = enabledLeagues().filter { league ->
            if (LiveTvSportsEspn.isPaused() && league.feed is LiveTvSportsFeed.Espn && feeds[league.id] != null) return@filter false
            val feed = feeds[league.id] ?: return@filter true
            loadedDay != today || now >= liveTvSportsNextCheckMillis(league, feed.events, feed.fetchedAtMillis, feed.failures)
        }
        when {
            due.isNotEmpty() -> load(due, isVisible = feeds.isEmpty() || leaguesChanged)
            leaguesChanged || !_uiState.value.hasLoaded -> publish(isLast = true)
        }
    }

    fun refresh() {
        loadedSignature = currentSignature()
        val now = nowMillis()
        val leagues = enabledLeagues().filter { league ->
            val feed = feeds[league.id]
            feed == null || feed.failures > 0 || now - feed.fetchedAtMillis >= MANUAL_REFRESH_GAP_MILLIS
        }
        days.clear()
        schedules.clear()
        if (leagues.isEmpty()) publish(isLast = true) else load(leagues, isVisible = true)
        showDay(shownDay)
        loadSchedules(followedTeams)
    }

    /** Keeps the scores of one league fresh, for the game details shown over the player. */
    suspend fun refreshLeague(leagueId: String) {
        val league = liveTvSportsLeague(leagueId) ?: return
        val feed = feeds[leagueId]
        if (feed != null && nowMillis() < liveTvSportsNextCheckMillis(league, feed.events, feed.fetchedAtMillis, feed.failures)) return
        job?.join()
        load(listOf(league), isVisible = false)
        job?.join()
    }

    private fun load(leagues: List<LiveTvSportsLeague>, isVisible: Boolean) {
        job?.cancel()
        _uiState.update { it.copy(isLoading = isVisible, errorMessage = null) }
        job = scope.launch {
            val window = LiveTvSportsWindow.around(nowMillis())
            loadedDay = liveTvSportsToday()
            val results = fetchAll(leagues, window)
            val fetchedAt = nowMillis()
            results.forEach { (league, result) ->
                val previous = feeds[league.id]
                val error = result.exceptionOrNull()
                feeds[league.id] = Loaded(
                    // A league that fails keeps the games it had.
                    events = result.getOrNull() ?: previous?.events.orEmpty(),
                    fetchedAtMillis = fetchedAt,
                    failures = if (error == null) 0 else (previous?.failures ?: 0) + 1,
                    error = error?.let { it.message ?: it::class.simpleName },
                )
            }
            val failed = results.count { it.second.isFailure }
            if (failed < results.size) LiveTvSportsRemindersRepository.updateFromEvents(results.flatMap { it.second.getOrNull().orEmpty() })
            liveTvSportsLog.i { "Loaded ${results.size} leagues, $failed failed" }
            publish(isLast = true)
        }
    }

    private suspend fun fetchAll(
        leagues: List<LiveTvSportsLeague>,
        window: LiveTvSportsWindow,
    ): List<Pair<LiveTvSportsLeague, Result<List<LiveTvSportsEvent>>>> = withContext(Dispatchers.Default) {
        leagues.map { league ->
            async {
                gate.withPermit {
                    league to try {
                        Result.success(LiveTvSportsFeeds.fetch(league, window))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        if (!error.isSportsLimit) liveTvSportsLog.w { "${league.id} failed: ${error.message}" }
                        Result.failure(error)
                    }
                }
            }
        }.awaitAll()
    }

    /** Loads the day at [offset] from today. The days around today come with the normal refresh. */
    fun showDay(offset: Int) {
        shownDay = offset
        dayJob?.cancel()
        val epochDay = liveTvSportsToday() + offset
        val needsLoading = offset !in -1..1 && !isDayFresh(epochDay)
        _uiState.update { it.copy(isLoadingDay = needsLoading) }
        if (!needsLoading) return
        dayJob = scope.launch {
            // The date-only calendars already come whole with the normal refresh.
            val leagues = enabledLeagues().filterNot { it.feed is LiveTvSportsFeed.Fixtures }
            val window = LiveTvSportsWindow.ofLocalDay(liveTvSportsDayStart(epochDay), liveTvSportsDayStart(epochDay + 1))
            val results = fetchAll(leagues, window)
            val hasFailures = results.any { it.second.isFailure }
            val now = nowMillis()
            days.remove(epochDay)
            days[epochDay] = Loaded(
                events = results.flatMap { it.second.getOrNull().orEmpty() },
                // After a failure the day is asked again in a few minutes.
                fetchedAtMillis = if (hasFailures) now - dayMaxAgeMillis(epochDay) + RETRY_MILLIS else now,
            )
            while (days.size > MAX_KEPT_DAYS) days.remove(days.keys.first())
            publish()
            _uiState.update { it.copy(isLoadingDay = false) }
        }
    }

    private fun dayMaxAgeMillis(epochDay: Long): Long =
        if (epochDay < liveTvSportsToday()) PAST_DAY_MAX_AGE_MILLIS else COMING_DAY_MAX_AGE_MILLIS

    private fun isDayFresh(epochDay: Long): Boolean =
        days[epochDay]?.let { nowMillis() - it.fetchedAtMillis < dayMaxAgeMillis(epochDay) } == true

    /** Loads the games of the followed teams, also in leagues that are turned off. */
    fun loadSchedules(teams: List<LiveTvSportsTeam>) {
        followedTeams = teams
        scheduleJob?.cancel()
        scheduleJob = scope.launch {
            publish()
            val now = nowMillis()
            val due = teams.filter { team -> schedules[team.key]?.let { now - it.fetchedAtMillis >= SCHEDULE_MAX_AGE_MILLIS } != false }
            if (due.isEmpty()) return@launch
            val results = withContext(Dispatchers.Default) {
                due.map { team ->
                    async {
                        gate.withPermit {
                            team.key to runCatching { LiveTvSportsFeeds.schedule(team) }.onFailure { error ->
                                if (error is CancellationException) throw error
                                liveTvSportsLog.w { "Schedule of ${team.name} failed: ${error.message}" }
                            }
                        }
                    }
                }.awaitAll()
            }
            results.forEach { (key, result) ->
                schedules[key] = Loaded(
                    events = result.getOrNull() ?: schedules[key]?.events.orEmpty(),
                    fetchedAtMillis = if (result.isSuccess) now else now - SCHEDULE_MAX_AGE_MILLIS + RETRY_MILLIS,
                )
            }
            publish()
        }
    }

    /** The teams of a league, for the team picker. */
    suspend fun teams(league: LiveTvSportsLeague): List<LiveTvSportsTeam> {
        teamLists[league.id]?.let { return it }
        val teams = withContext(Dispatchers.Default) { LiveTvSportsFeeds.teams(league) }
        if (teams.isNotEmpty()) {
            teamLists[league.id] = teams
            while (teamLists.size > MAX_KEPT_TEAM_LISTS) teamLists.remove(teamLists.keys.first())
        }
        return teams
    }

    private fun publish(isLast: Boolean = false) {
        val now = nowMillis()
        val enabled = enabledLeagues()
        val loaded = enabled.mapNotNull { feeds[it.id] }
        val followedKeys = followedTeams.mapTo(mutableSetOf()) { it.key }
        // The normal refresh comes first: its scores are the freshest ones of a game.
        val sources = loaded + days.values + schedules.filterKeys { it in followedKeys }.values
        val freshKeys = loaded.flatMapTo(mutableSetOf()) { feed -> feed.events.map { it.key } }
        val events = sources.flatMap { it.events }
            .distinctBy { it.key }
            .filter { event ->
                when (event.state) {
                    // A schedule is only read every few hours: a game it calls live may be over.
                    LiveTvSportsState.Live -> event.key in freshKeys || now - event.startMillis <= 4 * HOUR_MILLIS
                    // A start more than a day gone means the feed never marked it finished
                    // (date-only fixtures), so it's dropped.
                    LiveTvSportsState.Upcoming -> now - event.startMillis <= DAY_MILLIS &&
                        event.startMillis - now <= (LIVE_TV_SPORTS_DAYS_AHEAD + 1) * DAY_MILLIS
                    LiveTvSportsState.Finished -> now - event.startMillis <= (LIVE_TV_SPORTS_DAYS_BACK + 1) * DAY_MILLIS
                }
            }
        _uiState.update { state ->
            state.copy(
                isLoading = state.isLoading && !isLast,
                hasLoaded = state.hasLoaded || isLast || events.isNotEmpty(),
                errorMessage = if (isLast && events.isEmpty()) loaded.firstNotNullOfOrNull { it.error } else null,
                events = events,
            )
        }
        if (isLast && events.isEmpty() && LiveTvSportsEspn.isPaused()) {
            scope.launch {
                val message = getString(Res.string.live_tv_sports_hub_paused)
                _uiState.update { if (it.events.isEmpty()) it.copy(errorMessage = message) else it }
            }
        }
    }

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
}

/** Today on the device's calendar, as days from the epoch. */
internal fun liveTvSportsToday(): Long =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toEpochDays().toLong()

internal fun liveTvSportsDayStart(epochDay: Long): Long =
    LocalDate.fromEpochDays(epochDay).atStartOfDayIn(TimeZone.currentSystemDefault()).toEpochMilliseconds()
