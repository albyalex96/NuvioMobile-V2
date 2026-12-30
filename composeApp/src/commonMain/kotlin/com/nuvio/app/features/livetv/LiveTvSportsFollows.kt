package com.nuvio.app.features.livetv

import com.nuvio.app.core.sync.decodeSyncString
import com.nuvio.app.core.sync.encodeSyncString
import com.nuvio.app.features.settings.ThemeSettingsStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class LiveTvSportsFollowState(
    val teams: List<LiveTvSportsTeam> = emptyList(),
    val leagueIds: Set<String> = emptySet(),
    val hideScores: Boolean = false,
) {
    val teamKeys: Set<String> = teams.mapTo(mutableSetOf()) { it.key }
}

@Serializable
private data class SavedSportsTeam(val id: String, val leagueId: String, val name: String, val logoUrl: String? = null)

@Serializable
private data class SavedSportsFollows(
    val teams: List<SavedSportsTeam> = emptyList(),
    val leagueIds: List<String> = emptyList(),
    val hideScores: Boolean = false,
)

/**
 * The teams and leagues the user follows and whether scores are hidden. Stored per profile and
 * carried in the profile sync, like the chosen leagues.
 */
object LiveTvSportsFollows {
    private const val STORAGE_KEY = "live_tv_sports_follows"
    private const val SYNC_KEY = "live_tv_sports_follows"
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(LiveTvSportsFollowState())
    val state: StateFlow<LiveTvSportsFollowState> = _state.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _state.value = decode(ThemeSettingsStorage.loadLocalString(STORAGE_KEY)) ?: LiveTvSportsFollowState()
    }

    /** Reloads the values of the profile now active. */
    fun onProfileChanged() {
        loaded = false
        ensureLoaded()
    }

    fun toggleTeam(team: LiveTvSportsTeam) = update { state ->
        val isFollowed = team.key in state.teamKeys
        state.copy(teams = if (isFollowed) state.teams.filterNot { it.key == team.key } else state.teams + team)
    }

    fun toggleLeague(leagueId: String) = update { state ->
        state.copy(leagueIds = if (leagueId in state.leagueIds) state.leagueIds - leagueId else state.leagueIds + leagueId)
    }

    fun toggleHideScores() = update { it.copy(hideScores = !it.hideScores) }

    private fun update(change: (LiveTvSportsFollowState) -> LiveTvSportsFollowState) {
        ensureLoaded()
        val next = change(_state.value)
        _state.value = next
        ThemeSettingsStorage.saveLocalString(STORAGE_KEY, encode(next))
    }

    private fun encode(state: LiveTvSportsFollowState): String = json.encodeToString(
        SavedSportsFollows.serializer(),
        SavedSportsFollows(
            teams = state.teams.map { SavedSportsTeam(it.id, it.leagueId, it.name, it.logoUrl) },
            leagueIds = state.leagueIds.sorted(),
            hideScores = state.hideScores,
        ),
    )

    private fun decode(raw: String?): LiveTvSportsFollowState? = raw?.let {
        runCatching { json.decodeFromString(SavedSportsFollows.serializer(), it) }.getOrNull()
    }?.let { saved ->
        LiveTvSportsFollowState(
            teams = saved.teams.map { LiveTvSportsTeam(it.id, it.leagueId, it.name, it.logoUrl) },
            leagueIds = saved.leagueIds.toSet(),
            hideScores = saved.hideScores,
        )
    }

    // ------------------------------------------------------------------------------- profile sync

    fun syncSignature(state: LiveTvSportsFollowState): String = "sports_follows_${encode(state)}"

    fun exportToSyncPayload(): JsonObject = buildJsonObject {
        ensureLoaded()
        put(SYNC_KEY, encodeSyncString(encode(_state.value)))
    }

    /** Applies the synced choices; payloads from older versions (no value) keep the local ones. */
    fun applyFromSyncPayload(payload: JsonObject) {
        val state = decode(payload.decodeSyncString(SYNC_KEY)) ?: return
        loaded = true
        _state.value = state
        ThemeSettingsStorage.saveLocalString(STORAGE_KEY, encode(state))
    }
}
