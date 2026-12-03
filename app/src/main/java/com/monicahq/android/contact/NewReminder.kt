package com.monicahq.android.contact

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.text.Normalizer
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// Adding a reminder about a contact (specs/010-contact-reminder-add): what is sent, and the pure
// rules the sheet follows. Each is unit tested; the sheet only draws them.

/** How often a reminder comes back, as the API names it. */
enum class ReminderCadence(
    val apiValue: String,
) {
    Once("once"),
    Weekly("weekly"),
    Monthly("monthly"),
    Yearly("yearly"),
    ;

    companion object {
        /** The cadence a saved name stands for, [Once] for anything unknown. */
        fun fromStored(value: String?): ReminderCadence = entries.firstOrNull { it.name == value } ?: Once
    }
}

/** The fields of the form the instance can name in a refusal (contracts/add-reminder.md). */
enum class ReminderField(
    val apiKey: String,
) {
    Name("name"),
    StartsOn("starts_on"),
    Interval("interval"),
    Time("time"),
    TimeZone("timezone"),
    ;

    companion object {
        fun fromApi(key: String): ReminderField? = entries.firstOrNull { it.apiKey == key }
    }
}

/** A reminder about a contact with a date of its own, as `POST .../reminders` takes it. */
data class NewReminder(
    val name: String,
    val startsOn: LocalDate,
    val cadence: ReminderCadence,
    /** How many weeks, months or years between two dates; not sent for [ReminderCadence.Once]. */
    val interval: Int,
    val time: LocalTime,
    /** An IANA identifier, always sent, so the instance holds the zone the person saw. */
    val timeZone: String,
) {
    /**
     * The request body. Dates and times use ASCII digits whatever the phone's language, since the
     * instance reads `Y-m-d` and `H:i`.
     */
    fun toJson(): String =
        buildJsonObject {
            put("name", name.trim())
            put("starts_on", startsOn.format(DateTimeFormatter.ISO_LOCAL_DATE))
            put("cadence", cadence.apiValue)
            if (cadence != ReminderCadence.Once) put("interval", interval)
            put("time", time.format(TIME_FORMAT))
            put("timezone", timeZone)
        }.toString()

    companion object {
        /** The instance's limit for what a reminder says, in characters. */
        const val MAX_NAME_LENGTH = 255

        /** The most weeks, months or years between two dates (`Reminder::MAXIMUM_INTERVAL`). */
        const val MAX_INTERVAL = 99

        /** The hour the web proposes (`Reminder::DEFAULT_TIME`). */
        val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)

        private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    }
}

/** The number typed in "Every [n] months": a whole number from 1 to 99, else null. */
fun parseInterval(text: String): Int? =
    text
        .trim()
        .takeIf { it.isNotEmpty() && it.all { char -> char in '0'..'9' } && it.length <= 3 }
        ?.toInt()
        ?.takeIf { it in 1..NewReminder.MAX_INTERVAL }

/**
 * The words before and after [marker] in [phrase], so the number field sits where the language puts
 * it ("Every [3] months", "Tous les [3] mois"). Without the marker, the whole phrase comes first.
 */
fun splitAround(
    phrase: String,
    marker: String,
): Pair<String, String> {
    val at = phrase.indexOf(marker)
    if (at < 0) return phrase.trim() to ""
    return phrase.substring(0, at).trim() to phrase.substring(at + marker.length).trim()
}

/** Today in [zoneId] (UTC for a zone the phone does not know): no reminder starts before it. */
fun firstSelectableDay(
    zoneId: String,
    nowMillis: Long,
): LocalDate {
    val zone =
        try {
            ZoneId.of(zoneId)
        } catch (_: DateTimeException) {
            ZoneOffset.UTC
        }
    return Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
}

/**
 * The zones offered, from the phone's list [ids]: only those under the IANA areas PHP lists, plus
 * UTC, sorted. Java's legacy aliases (`US/Eastern`, `Etc/GMT+1`, `EST`…) are left out, since the
 * instance refuses them (research R3).
 */
fun timeZoneChoices(ids: Set<String>): List<String> =
    ids
        .filter { id -> id == UTC || TIME_ZONE_AREAS.any { id.startsWith("$it/") } }
        .sorted()

/** The [choices] whose name holds [query], ignoring case, accents, and `_` for a space. */
fun matching(
    choices: List<String>,
    query: String,
): List<String> {
    val wanted = searchable(query)
    if (wanted.isEmpty()) return choices
    return choices.filter { wanted in searchable(it) }
}

/** A zone as a person reads it: `America/New_York` → `America/New York`. */
fun zoneLabel(id: String): String = id.replace('_', ' ')

private fun searchable(text: String): String =
    Normalizer
        .normalize(text.replace('_', ' '), Normalizer.Form.NFD)
        .replace(DIACRITICS, "")
        .lowercase(Locale.ROOT)
        .trim()

private val DIACRITICS = Regex("\\p{Mn}+")

private const val UTC = "UTC"

private val TIME_ZONE_AREAS =
    listOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")
