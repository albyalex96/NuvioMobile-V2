package com.nuvio.app.features.livetv

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.time.Clock

/** MotoGP's own results service: the calendar of the season and every session with its time. */
internal object LiveTvSportsMotoGp {
    private const val BASE = "https://api.motogp.pulselive.com/motogp/v1/results"
    private const val CALENDAR_MAX_AGE = 12 * HOUR_MILLIS
    private const val SESSIONS_MAX_AGE = 5 * MINUTE_MILLIS

    suspend fun sessions(
        league: LiveTvSportsLeague,
        window: LiveTvSportsWindow,
        get: suspend (url: String, maxAgeMillis: Long) -> JsonElement,
    ): List<LiveTvSportsEvent> {
        val seasonId = parseMotoGpSeasonId(get("$BASE/seasons", CALENDAR_MAX_AGE)) ?: error("no current season")
        val calendar = parseMotoGpEvents(get("$BASE/events?seasonUuid=$seasonId", CALENDAR_MAX_AGE))
        // Between two seasons the new one has no calendar yet: the caller uses the date-only one.
        if (calendar.isEmpty()) error("the season has no calendar yet")
        // A day of margin on each side: the calendar is in local time, the window in UTC.
        val from = shiftDay(window.first, -1)
        val until = shiftDay(window.last, 1)
        val weekends = calendar.filter { it.lastDay >= from && it.firstDay <= until }
        if (weekends.isEmpty()) return emptyList()
        val categoryId = parseMotoGpCategoryId(get("$BASE/categories?seasonUuid=$seasonId", CALENDAR_MAX_AGE))
            ?: return emptyList()
        val now = Clock.System.now().toEpochMilliseconds()
        return weekends.flatMap { event ->
            parseMotoGpSessions(
                root = get("$BASE/sessions?eventUuid=${event.id}&categoryUuid=$categoryId", SESSIONS_MAX_AGE),
                event = event,
                league = league,
                nowMillis = now,
                toEpochMillis = ::zonedToEpochMillis,
            )
        }
    }

    /** "YYYYMMDD" moved by [days], as "YYYY-MM-DD". */
    private fun shiftDay(day: String, days: Int): String {
        val date = LocalDate(day.take(4).toInt(), day.substring(4, 6).toInt(), day.substring(6, 8).toInt())
        return LocalDate.fromEpochDays(date.toEpochDays() + days).toString()
    }

    private fun zonedToEpochMillis(localDateTime: String, zoneId: String): Long? = runCatching {
        LocalDateTime.parse(localDateTime).toInstant(TimeZone.of(zoneId)).toEpochMilliseconds()
    }.getOrNull()
}

internal data class MotoGpEvent(val id: String, val name: String, val firstDay: String, val lastDay: String, val zoneId: String)

internal fun parseMotoGpSeasonId(root: JsonElement): String? =
    (root as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.firstOrNull { it.str("current") == "true" }?.str("id")

internal fun parseMotoGpEvents(root: JsonElement): List<MotoGpEvent> =
    (root as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { event ->
        if (event.str("test") == "true") return@mapNotNull null
        val id = event.str("id") ?: return@mapNotNull null
        val firstDay = event.str("date_start")?.take(10) ?: return@mapNotNull null
        val lastDay = event.str("date_end")?.take(10) ?: firstDay
        val circuit = event.obj("circuit")
        MotoGpEvent(
            id = id,
            name = event.str("sponsored_name") ?: event.str("name") ?: "MotoGP",
            firstDay = firstDay,
            lastDay = lastDay,
            zoneId = motoGpZone(
                country = event.obj("country")?.str("iso"),
                place = listOfNotNull(circuit?.str("place"), circuit?.str("name")).joinToString(" "),
            ),
        )
    }

private val motoGpZones = mapOf(
    "TH" to "Asia/Bangkok",
    "BR" to "America/Sao_Paulo",
    "US" to "America/Chicago",
    "AR" to "America/Argentina/Buenos_Aires",
    "QA" to "Asia/Qatar",
    "GB" to "Europe/London",
    "PT" to "Europe/Lisbon",
    "JP" to "Asia/Tokyo",
    "ID" to "Asia/Makassar",
    "MY" to "Asia/Kuala_Lumpur",
    "AU" to "Australia/Melbourne",
    "IN" to "Asia/Kolkata",
    "KZ" to "Asia/Almaty",
)

private fun motoGpZone(country: String?, place: String): String = when {
    place.contains("Adelaide", ignoreCase = true) -> "Australia/Adelaide"
    else -> motoGpZones[country?.uppercase()] ?: "Europe/Madrid"
}

internal fun parseMotoGpCategoryId(root: JsonElement): String? =
    (root as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        .firstOrNull { it.str("name")?.startsWith("MotoGP", ignoreCase = true) == true }
        ?.str("id")

private val motoGpSessionNames = mapOf(
    "FP" to "Practice",
    "PR" to "Practice",
    "Q" to "Qualifying",
    "SPR" to "Sprint",
    "WUP" to "Warm Up",
    "RAC" to "Race",
)

internal fun parseMotoGpSessions(
    root: JsonElement,
    event: MotoGpEvent,
    league: LiveTvSportsLeague,
    nowMillis: Long,
    toEpochMillis: (localDateTime: String, zoneId: String) -> Long?,
): List<LiveTvSportsEvent> = (root as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { session ->
    val id = session.str("id") ?: return@mapNotNull null
    val type = session.str("type") ?: return@mapNotNull null
    val localDateTime = session.str("date")?.take(19)?.takeIf { it.length == 19 } ?: return@mapNotNull null
    val startMillis = toEpochMillis(localDateTime, event.zoneId) ?: return@mapNotNull null
    val durationMillis = if (type == "RAC" || type == "PR") 70 * MINUTE_MILLIS else 45 * MINUTE_MILLIS
    val label = listOfNotNull(motoGpSessionNames[type] ?: type, session.str("number")).joinToString(" ")
    LiveTvSportsEvent(
        id = id,
        league = league,
        name = "${event.name} – $label",
        startMillis = startMillis,
        state = when {
            session.str("status") == "FINISHED" || nowMillis >= startMillis + durationMillis -> LiveTvSportsState.Finished
            nowMillis >= startMillis -> LiveTvSportsState.Live
            else -> LiveTvSportsState.Upcoming
        },
        statusDetail = "",
        competitors = emptyList(),
        broadcasts = emptyList(),
    )
}

private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotBlank)
private fun JsonObject.obj(key: String) = this[key] as? JsonObject
