/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.annotation.StringRes
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The clock a time is written on, as Monica's `TimeFormatEnum` (specs/018-account-preferences). */
enum class TimeFormat(
    val wire: String,
    @param:StringRes val label: Int,
) {
    TwentyFour("24", R.string.preferences_time_24),
    Twelve("12", R.string.preferences_time_12),
    ;

    /** `H:i` or `g:i A`, as the web writes them: the AM and PM letters are not translated. */
    fun write(time: ZonedDateTime): String =
        when (this) {
            TwentyFour -> time.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH))
            Twelve -> time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
        }

    companion object {
        /** The web's default, also for a value the app does not know. */
        fun of(wire: String?): TimeFormat = entries.firstOrNull { it.wire == wire } ?: TwentyFour
    }
}

/** The order of a date's parts, as Monica's `DateFormatEnum`; [pattern] is its PHP format in `java.time` words. */
enum class DateFormat(
    val wire: String,
    private val pattern: String,
    @param:StringRes val label: Int,
) {
    DayFirst("d/m/Y", "dd/MM/yyyy", R.string.preferences_date_day_first),
    MonthFirst("m/d/Y", "MM/dd/yyyy", R.string.preferences_date_month_first),
    YearFirst("Y-m-d", "yyyy-MM-dd", R.string.preferences_date_year_first),
    MonthSpelled("j F Y", "d MMMM yyyy", R.string.preferences_date_month_spelled),
    ;

    /** The date in [language]'s words (the month's name, for [MonthSpelled]). */
    fun write(
        date: ZonedDateTime,
        language: String,
    ): String = date.format(DateTimeFormatter.ofPattern(pattern, localeOf(language)))

    companion object {
        fun of(wire: String?): DateFormat? = entries.firstOrNull { it.wire == wire }
    }
}

/** The separators of a number, as Monica's `NumberFormatEnum`. */
enum class NumberFormat(
    val wire: String,
    private val thousands: String,
    private val decimal: String,
    @param:StringRes val label: Int,
) {
    CommaDot("comma_dot", ",", ".", R.string.preferences_number_comma_dot),
    DotComma("dot_comma", ".", ",", R.string.preferences_number_dot_comma),
    SpaceComma("space_comma", " ", ",", R.string.preferences_number_space_comma),
    NoSeparator("no_separator", "", ".", R.string.preferences_number_no_separator),
    ;

    /** 1234.56 written with these separators, the web's example. */
    val example: String get() = "1${thousands}234${decimal}56"

    companion object {
        fun of(wire: String?): NumberFormat? = entries.firstOrNull { it.wire == wire }
    }
}

/** A language the instance offers (`GET /languages`): its label and region in its own words. */
@Serializable
data class Language(
    val code: String,
    val label: String,
    val region: String = "",
    /** What "Follow the language" means for dates and numbers. */
    val dateFormat: DateFormat = DateFormat.DayFirst,
    val numberFormat: NumberFormat = NumberFormat.CommaDot,
    /** The instance's default language, read by whoever has not chosen one. */
    val isDefault: Boolean = false,
)

/**
 * What the person chose about how Monica reads to them, as the user answer gives it
 * (specs/018-account-preferences/data-model.md). Kept with the session, so it is the copy read
 * offline. [language] and [place] describe the current language and zone from the instance's lists.
 */
@Serializable
data class AccountPreferences(
    /** Null: the instance's default language. */
    val locale: String? = null,
    val timeFormat: TimeFormat = TimeFormat.TwentyFour,
    /** Null: follow the language. */
    val dateFormat: DateFormat? = null,
    /** Null: follow the language. */
    val numberFormat: NumberFormat? = null,
    /** Null: the instance does not have Monica's preferences endpoints (research R6). */
    val usesReadableAddresses: Boolean? = null,
    val showsVaultList: Boolean = true,
    val language: Language? = null,
    /** "City, Country" of the person's zone, from the instance's list. */
    val place: String? = null,
)

/** A zone of the instance's list (`GET /timezones`), with its city and country in the account's language. */
data class TimeZoneEntry(
    val timezone: String,
    val city: String,
    val country: String = "",
) {
    /** What a result shows: "Lisbon, Portugal". */
    val name: String get() = if (country.isEmpty()) city else "$city, $country"

    /** What a search looks in, as the web's index. */
    val searchText: String get() = "$city $country $timezone".lowercase()
}

/** One choice of the Language and formats section, sent alone to `PUT /me/preferences`. */
sealed interface PreferencesChange {
    data class Locale(
        val code: String,
    ) : PreferencesChange

    data class Time(
        val format: TimeFormat,
    ) : PreferencesChange

    /** Null: follow the language. */
    data class Date(
        val format: DateFormat?,
    ) : PreferencesChange

    /** Null: follow the language. */
    data class Number(
        val format: NumberFormat?,
    ) : PreferencesChange

    data class Links(
        val readable: Boolean,
    ) : PreferencesChange

    /** The body: only the field this change is about, with an explicit null to follow the language. */
    fun toJson(): String =
        buildJsonObject {
            when (val change = this@PreferencesChange) {
                is Locale -> put("locale", JsonPrimitive(change.code))
                is Time -> put("time_format", JsonPrimitive(change.format.wire))
                is Date -> put("date_format", change.format?.let { JsonPrimitive(it.wire) } ?: JsonNull)
                is Number -> put("number_format", change.format?.let { JsonPrimitive(it.wire) } ?: JsonNull)
                is Links -> put("uses_readable_addresses", JsonPrimitive(change.readable))
            }
        }.toString()
}

private val json = Json { ignoreUnknownKeys = true }

/** `GET /languages`. */
fun parseLanguages(body: String): List<Language> =
    json.decodeFromString(LanguagesJson.serializer(), body).data.map {
        Language(
            code = it.code,
            label = it.label ?: it.code,
            region = it.region.orEmpty(),
            dateFormat = DateFormat.of(it.dateFormat) ?: DateFormat.DayFirst,
            numberFormat = NumberFormat.of(it.numberFormat) ?: NumberFormat.CommaDot,
            isDefault = it.isDefault ?: false,
        )
    }

/** `GET /timezones`. */
fun parseTimeZones(body: String): List<TimeZoneEntry> =
    json.decodeFromString(TimeZonesJson.serializer(), body).data.map {
        TimeZoneEntry(timezone = it.timezone, city = it.city ?: it.timezone.substringAfterLast('/'), country = it.country.orEmpty())
    }

@Serializable
private data class LanguagesJson(
    val data: List<LanguageJson>,
)

@Serializable
private data class LanguageJson(
    val code: String,
    val label: String? = null,
    val region: String? = null,
    @SerialName("date_format") val dateFormat: String? = null,
    @SerialName("number_format") val numberFormat: String? = null,
    @SerialName("is_default") val isDefault: Boolean? = null,
)

@Serializable
private data class TimeZonesJson(
    val data: List<TimeZoneJson>,
)

@Serializable
private data class TimeZoneJson(
    val timezone: String,
    val city: String? = null,
    val country: String? = null,
)

/** `fr_FR` → the `Locale` dates are written in. */
fun localeOf(code: String): Locale = Locale.forLanguageTag(code.replace('_', '-'))

/** The zone named [timezone], or UTC when the phone does not know it. */
fun zoneOf(timezone: String?): ZoneId = timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.of("UTC")

/** The person's language: the one chosen, else the instance's default, else what was kept, else its code. */
fun currentLanguage(
    preferences: AccountPreferences,
    languages: List<Language>,
): Language =
    languages.firstOrNull { it.code == preferences.locale }
        ?: languages.firstOrNull { preferences.locale == null && it.isDefault }
        ?: preferences.language?.takeIf { preferences.locale == null || it.code == preferences.locale }
        ?: Language(code = preferences.locale ?: "en", label = preferences.locale ?: "English")

/** The web's examples: 14:00 for a clock, the 21st of this month for a date. */
private fun exampleTime(
    now: Long,
    zone: ZoneId,
): ZonedDateTime =
    Instant
        .ofEpochMilli(now)
        .atZone(zone)
        .withHour(14)
        .withMinute(0)

private fun exampleDate(
    now: Long,
    zone: ZoneId,
): ZonedDateTime = Instant.ofEpochMilli(now).atZone(zone).withDayOfMonth(21)

fun timeExample(
    format: TimeFormat,
    now: Long,
    zone: ZoneId = ZoneId.of("UTC"),
): String = format.write(exampleTime(now, zone))

fun dateExample(
    format: DateFormat,
    language: Language,
    now: Long,
    zone: ZoneId = ZoneId.of("UTC"),
): String = format.write(exampleDate(now, zone), language.code)

/** "It is :time on :date where you are, in :language.": its three parts. */
data class Preview(
    val time: String,
    val date: String,
    val language: String,
)

fun preview(
    preferences: AccountPreferences,
    timezone: String?,
    languages: List<Language>,
    now: Long,
): Preview {
    val language = currentLanguage(preferences, languages)
    val there = Instant.ofEpochMilli(now).atZone(zoneOf(timezone))
    val date = (preferences.dateFormat ?: language.dateFormat).write(there, language.code)
    return Preview(time = preferences.timeFormat.write(there), date = date, language = language.label)
}

/** `+01:00`, the web's `P`. */
fun offsetOf(
    timezone: String?,
    now: Long,
): String = Instant.ofEpochMilli(now).atZone(zoneOf(timezone)).format(DateTimeFormatter.ofPattern("xxx", Locale.ENGLISH))

/** The time it is in [timezone], on the person's clock. */
fun clockOf(
    timezone: String?,
    format: TimeFormat,
    now: Long,
): String = format.write(Instant.ofEpochMilli(now).atZone(zoneOf(timezone)))

/** The web shows at most a screenful of cities. */
const val MAX_ZONE_RESULTS = 8

/** The zones a search reaches, as the web's picker: nothing until something is typed. */
fun searchZones(
    zones: List<TimeZoneEntry>,
    query: String,
): List<TimeZoneEntry> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptyList()
    return zones.filter { needle in it.searchText }.take(MAX_ZONE_RESULTS)
}

/** One option of a choice: its label, the example beside it, and whether it is the current one. */
data class PreferenceOption<T>(
    val value: T,
    /** A string resource, or 0 when [text] names it (a language). */
    @param:StringRes val label: Int,
    val text: String? = null,
    val hint: String,
    val selected: Boolean,
    /** The language [text] is written in, so TalkBack reads a language's name in its own voice. */
    val textLanguage: String? = null,
)

/** The section of the screen something happened in. */
enum class PreferenceSection { Formats, VaultList, TimeZone }

/** The option sheet open on Preferences. */
enum class PreferenceSheet { None, Language, TimeFormat, DateFormat, NumberFormat, Links }

/** The help dialog open on Preferences. */
enum class PreferenceHelp { None, TimeZone, VaultList }

/** A confirmation shown once, in a snackbar. */
enum class PreferencesMessage { PreferencesSaved, TimezoneSaved, VaultListShown, VaultListHidden }

/** What went wrong, under the section it happened in. */
sealed interface PreferencesError {
    val section: PreferenceSection

    /** The instance's own words. */
    data class Refused(
        override val section: PreferenceSection,
        val message: String,
    ) : PreferencesError

    data class Failed(
        override val section: PreferenceSection,
        val error: AuthError,
    ) : PreferencesError
}

/** The example links of the web's Links menu. */
const val READABLE_LINK_EXAMPLE = "/vaults/famille/contacts/jim-halpert"
const val IDENTIFIER_LINK_EXAMPLE = "/vaults/9f3c8b1e/contacts/1a7e5c90"

/** What Preferences shows (specs/018-account-preferences/data-model.md `PreferencesUiState`). */
sealed interface PreferencesUiState {
    data object Loading : PreferencesUiState

    /** Nothing kept and the instance could not be asked. */
    data class Failed(
        val error: AuthError,
    ) : PreferencesUiState

    data class Ready(
        val preferences: AccountPreferences,
        val timezone: String?,
        /** The instance has Monica's preferences endpoints (research R6). */
        val available: Boolean,
        val languages: List<Language> = emptyList(),
        val zones: List<TimeZoneEntry> = emptyList(),
        /** Non-null when the values shown are the copy kept offline: every change is off. */
        val staleSince: Long? = null,
        val sheet: PreferenceSheet = PreferenceSheet.None,
        val help: PreferenceHelp = PreferenceHelp.None,
        val formatsWork: Work = Work.Idle,
        val vaultListWork: Work = Work.Idle,
        val timezoneWork: Work = Work.Idle,
        val query: String = "",
        val error: PreferencesError? = null,
        val message: PreferencesMessage? = null,
        /** When the screen was drawn (phone clock, ms): examples, clocks and the preview read it. */
        val now: Long,
    ) : PreferencesUiState {
        val online: Boolean get() = staleSince == null

        val canChangeFormats: Boolean get() = online && available && formatsWork == Work.Idle

        val canChangeVaultList: Boolean get() = online && vaultListWork == Work.Idle

        val canSearchZones: Boolean get() = online && available && zones.isNotEmpty() && timezoneWork == Work.Idle

        val canUseDevice: Boolean get() = online && timezoneWork == Work.Idle

        val results: List<TimeZoneEntry> get() = searchZones(zones, query)

        val noResults: Boolean get() = query.isNotBlank() && results.isEmpty()

        val language: Language get() = currentLanguage(preferences, languages)

        val preview: Preview get() = preview(preferences, timezone, languages, now)

        val offset: String get() = offsetOf(timezone, now)

        val clock: String get() = clockOf(timezone, preferences.timeFormat, now)

        fun clockOf(zone: TimeZoneEntry): String = clockOf(zone.timezone, preferences.timeFormat, now)

        fun offsetOf(zone: TimeZoneEntry): String = offsetOf(zone.timezone, now)

        /** The current value written on each row's end. */
        val dateValue: String get() = dateExample(preferences.dateFormat ?: language.dateFormat, language, now)

        val numberValue: String get() = (preferences.numberFormat ?: language.numberFormat).example

        val languageOptions: List<PreferenceOption<String>>
            get() {
                val current = language.code
                return languages.map {
                    PreferenceOption(
                        it.code,
                        label = 0,
                        text = it.label,
                        hint = it.region,
                        selected = it.code == current,
                        textLanguage = it.code,
                    )
                }
            }

        val timeOptions: List<PreferenceOption<TimeFormat>>
            get() =
                TimeFormat.entries.map {
                    PreferenceOption(it, it.label, hint = timeExample(it, now), selected = it == preferences.timeFormat)
                }

        /** "Follow the language" (a null value) first, then every order. */
        val dateOptions: List<PreferenceOption<DateFormat?>>
            get() =
                listOf(
                    PreferenceOption<DateFormat?>(
                        null,
                        R.string.preferences_follow_language,
                        hint = dateExample(language.dateFormat, language, now),
                        selected = preferences.dateFormat == null,
                    ),
                ) +
                    DateFormat.entries.map {
                        PreferenceOption(it, it.label, hint = dateExample(it, language, now), selected = it == preferences.dateFormat)
                    }

        val numberOptions: List<PreferenceOption<NumberFormat?>>
            get() =
                listOf(
                    PreferenceOption<NumberFormat?>(
                        null,
                        R.string.preferences_follow_language,
                        hint = language.numberFormat.example,
                        selected = preferences.numberFormat == null,
                    ),
                ) +
                    NumberFormat.entries.map {
                        PreferenceOption(it, it.label, hint = it.example, selected = it == preferences.numberFormat)
                    }

        val linkOptions: List<PreferenceOption<Boolean>>
            get() {
                val readable = preferences.usesReadableAddresses ?: true
                return listOf(
                    PreferenceOption(true, R.string.preferences_links_names, hint = READABLE_LINK_EXAMPLE, selected = readable),
                    PreferenceOption(false, R.string.preferences_links_identifiers, hint = IDENTIFIER_LINK_EXAMPLE, selected = !readable),
                )
            }
    }
}
