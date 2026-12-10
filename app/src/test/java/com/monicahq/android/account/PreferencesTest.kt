/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.auth.SignedInUser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/** The preferences' parsing, examples, preview and search (specs/018-account-preferences, research R2, R8). */
class PreferencesTest {
    /** 7 December 2026, 13:05 UTC. */
    private val now = ZonedDateTime.parse("2026-12-07T13:05:00Z").toInstant().toEpochMilli()

    private val english = Language("en", "English", "United States", DateFormat.MonthFirst, NumberFormat.CommaDot, isDefault = true)
    private val french = Language("fr_FR", "Français", "France", DateFormat.DayFirst, NumberFormat.SpaceComma)

    private fun user(attributes: String) =
        """{"data":{"type":"user","id":"7","attributes":{"email":"jane@example.com","timezone":"Europe/Paris",$attributes}}}"""

    // Parsing

    @Test
    fun `a user answer gives every preference`() {
        val preferences =
            parseUserAnswer(
                user(
                    """"locale":"fr_FR","time_format":"12","date_format":"Y-m-d","number_format":"dot_comma",""" +
                        """"uses_readable_addresses":false,"shows_vault_list":false""",
                ),
            ).user.preferences

        assertEquals(
            AccountPreferences(
                locale = "fr_FR",
                timeFormat = TimeFormat.Twelve,
                dateFormat = DateFormat.YearFirst,
                numberFormat = NumberFormat.DotComma,
                usesReadableAddresses = false,
                showsVaultList = false,
            ),
            preferences,
        )
    }

    @Test
    fun `an older instance has no links style, an unknown clock reads as 24-hour, null formats follow the language`() {
        val preferences =
            checkNotNull(parseUserAnswer(user(""""time_format":"25","date_format":null,"shows_vault_list":true""")).user.preferences)

        assertNull(preferences.usesReadableAddresses)
        assertEquals(TimeFormat.TwentyFour, preferences.timeFormat)
        assertNull(preferences.dateFormat)
        assertNull(preferences.numberFormat)
        assertNull(preferences.locale)
    }

    @Test
    fun `the languages and the zones of the instance are read`() {
        val languages =
            parseLanguages(
                """{"data":[{"code":"fr_FR","label":"Français","region":"France","date_format":"d/m/Y","number_format":"space_comma",""" +
                    """"is_default":false},{"code":"xx"}]}""",
            )
        assertEquals(french, languages[0])
        assertEquals(Language("xx", "xx"), languages[1])

        val zones =
            parseTimeZones(
                """{"data":[{"timezone":"Europe/Lisbon","city":"Lisbon","country":"Portugal"},{"timezone":"Antarctica/Troll"}]}""",
            )
        assertEquals(TimeZoneEntry("Europe/Lisbon", "Lisbon", "Portugal"), zones[0])
        assertEquals("Lisbon, Portugal", zones[0].name)
        assertEquals("lisbon portugal europe/lisbon", zones[0].searchText)
        assertEquals("Troll", zones[1].name)
    }

    @Test
    fun `a session with preferences is kept and read back whole`() {
        val user =
            SignedInUser(
                "7",
                "Jane Doe",
                "jane@example.com",
                preferences = AccountPreferences(locale = "fr_FR", language = french, place = "Paris, France"),
            )
        assertEquals(user, Json.decodeFromString(SignedInUser.serializer(), Json.encodeToString(SignedInUser.serializer(), user)))
    }

    @Test
    fun `each change sends only its field, an explicit null to follow the language`() {
        assertEquals("""{"locale":"fr_FR"}""", PreferencesChange.Locale("fr_FR").toJson())
        assertEquals("""{"time_format":"12"}""", PreferencesChange.Time(TimeFormat.Twelve).toJson())
        assertEquals("""{"date_format":"j F Y"}""", PreferencesChange.Date(DateFormat.MonthSpelled).toJson())
        assertEquals("""{"date_format":null}""", PreferencesChange.Date(null).toJson())
        assertEquals("""{"number_format":null}""", PreferencesChange.Number(null).toJson())
        assertEquals("""{"number_format":"no_separator"}""", PreferencesChange.Number(NumberFormat.NoSeparator).toJson())
        assertEquals("""{"uses_readable_addresses":false}""", PreferencesChange.Links(false).toJson())
    }

    // Examples and preview

    @Test
    fun `examples read as the web writes them`() {
        assertEquals("14:00", timeExample(TimeFormat.TwentyFour, now))
        assertEquals("2:00 PM", timeExample(TimeFormat.Twelve, now))
        assertEquals("21/12/2026", dateExample(DateFormat.DayFirst, english, now))
        assertEquals("12/21/2026", dateExample(DateFormat.MonthFirst, english, now))
        assertEquals("2026-12-21", dateExample(DateFormat.YearFirst, english, now))
        assertEquals("21 December 2026", dateExample(DateFormat.MonthSpelled, english, now))
        assertEquals("21 décembre 2026", dateExample(DateFormat.MonthSpelled, french, now))
        assertEquals("1,234.56", NumberFormat.CommaDot.example)
        assertEquals("1.234,56", NumberFormat.DotComma.example)
        assertEquals("1 234,56", NumberFormat.SpaceComma.example)
        assertEquals("1234.56", NumberFormat.NoSeparator.example)
    }

    @Test
    fun `the preview reads the person's clock, date and language, where they are`() {
        val preferences = AccountPreferences(locale = "fr_FR", timeFormat = TimeFormat.Twelve)

        assertEquals(Preview("2:05 PM", "07/12/2026", "Français"), preview(preferences, "Europe/Paris", listOf(english, french), now))
        assertEquals(
            Preview("13:05", "2026-12-07", "English"),
            preview(AccountPreferences(dateFormat = DateFormat.YearFirst), "Etc/Unknown", listOf(english, french), now),
        )
    }

    @Test
    fun `the language is the one chosen, else the default, else what was kept, else its code`() {
        val languages = listOf(english, french)
        assertEquals(french, currentLanguage(AccountPreferences(locale = "fr_FR"), languages))
        assertEquals(english, currentLanguage(AccountPreferences(locale = null), languages))
        assertEquals(french, currentLanguage(AccountPreferences(locale = "fr_FR", language = french), emptyList()))
        assertEquals("de_DE", currentLanguage(AccountPreferences(locale = "de_DE"), languages).label)
    }

    @Test
    fun `offsets and clocks of a zone`() {
        assertEquals("+01:00", offsetOf("Europe/Paris", now))
        assertEquals("+00:00", offsetOf("Europe/Lisbon", now))
        assertEquals("-05:00", offsetOf("America/New_York", now))
        assertEquals("08:05", clockOf("America/New_York", TimeFormat.TwentyFour, now))
        assertEquals("8:05 AM", clockOf("America/New_York", TimeFormat.Twelve, now))
    }

    // Search

    private val zones =
        listOf(
            TimeZoneEntry("Europe/Lisbon", "Lisbon", "Portugal"),
            TimeZoneEntry("Atlantic/Madeira", "Madeira", "Portugal"),
            TimeZoneEntry("Europe/Paris", "Paris", "France"),
        )

    @Test
    fun `a search finds a city, a country or a zone, whatever the case, and nothing until typed`() {
        assertEquals(listOf("Europe/Lisbon"), searchZones(zones, "  LISB ").map { it.timezone })
        assertEquals(listOf("Europe/Lisbon", "Atlantic/Madeira"), searchZones(zones, "portugal").map { it.timezone })
        assertEquals(listOf("Atlantic/Madeira"), searchZones(zones, "atlantic/").map { it.timezone })
        assertTrue(searchZones(zones, " ").isEmpty())
        assertTrue(searchZones(zones, "zzz").isEmpty())
    }

    @Test
    fun `a search shows at most a screenful`() {
        val many = (1..20).map { TimeZoneEntry("Area/City$it", "City $it") }
        assertEquals(MAX_ZONE_RESULTS, searchZones(many, "city").size)
    }

    // Describing the copy

    @Test
    fun `the copy describes the language and the zone from the lists, or keeps what it had while they stay`() {
        val before =
            SignedInUser(
                "7",
                "Jane",
                "jane@example.com",
                timezone = "Europe/Paris",
                preferences = AccountPreferences(locale = "fr_FR", language = french, place = "Paris, France"),
            )
        val same = before.copy(preferences = AccountPreferences(locale = "fr_FR"))
        assertEquals(before, describe(same, before, null, null))

        val moved = before.copy(timezone = "Europe/Lisbon", preferences = AccountPreferences(locale = "en"))
        val described = describe(moved, before, null, null).preferences
        assertNull(described?.language)
        assertNull(described?.place)

        val listed = describe(moved, before, listOf(english, french), zones).preferences
        assertEquals(english, listed?.language)
        assertEquals("Lisbon, Portugal", listed?.place)
    }

    // Rules

    private val ready =
        PreferencesUiState.Ready(
            preferences = AccountPreferences(locale = "en", usesReadableAddresses = true),
            timezone = "Europe/Paris",
            available = true,
            languages = listOf(english, french),
            zones = zones,
            now = now,
        )

    @Test
    fun `changes need the instance, its endpoints and nothing being sent`() {
        assertTrue(ready.canChangeFormats)
        assertTrue(ready.canChangeVaultList)
        assertTrue(ready.canSearchZones)
        assertTrue(ready.canUseDevice)

        val offline = ready.copy(staleSince = 1L)
        assertFalse(offline.canChangeFormats || offline.canChangeVaultList || offline.canSearchZones || offline.canUseDevice)

        val older = ready.copy(available = false)
        assertFalse(older.canChangeFormats)
        assertFalse(older.canSearchZones)
        assertTrue(older.canChangeVaultList)
        assertTrue(older.canUseDevice)

        assertFalse(ready.copy(formatsWork = Work.Sending).canChangeFormats)
        assertFalse(ready.copy(timezoneWork = Work.Sending).canUseDevice)
        assertFalse(ready.copy(vaultListWork = Work.Sending).canChangeVaultList)
        assertFalse(ready.copy(zones = emptyList()).canSearchZones)
    }

    @Test
    fun `options carry their examples, follow the language first, the current one marked`() {
        assertEquals(listOf(true, false), ready.languageOptions.map { it.selected })
        assertEquals("United States", ready.languageOptions[0].hint)
        assertEquals(listOf("14:00", "2:00 PM"), ready.timeOptions.map { it.hint })
        assertEquals(listOf(null) + DateFormat.entries, ready.dateOptions.map { it.value })
        assertEquals("12/21/2026", ready.dateOptions[0].hint)
        assertTrue(ready.dateOptions[0].selected)
        assertEquals("1,234.56", ready.numberOptions[0].hint)
        assertEquals(listOf(true, false), ready.linkOptions.map { it.selected })
        assertEquals("12/21/2026", ready.dateValue)

        val french = ready.copy(preferences = ready.preferences.copy(locale = "fr_FR", numberFormat = NumberFormat.DotComma))
        assertEquals(listOf(false, true), french.languageOptions.map { it.selected })
        assertEquals("21/12/2026", french.dateValue)
        assertEquals("1.234,56", french.numberValue)
        assertTrue(french.numberOptions.single { it.selected }.value == NumberFormat.DotComma)
    }

    @Test
    fun `results and no results follow the query`() {
        assertTrue(ready.results.isEmpty())
        assertFalse(ready.noResults)
        assertEquals(1, ready.copy(query = "paris").results.size)
        assertTrue(ready.copy(query = "zzz").noResults)
    }
}
