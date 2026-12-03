package com.monicahq.android.contact

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

class NewReminderTest {
    private val once =
        NewReminder(
            name = "  Call about the flat ",
            startsOn = LocalDate.of(2026, 12, 8),
            cadence = ReminderCadence.Once,
            interval = 4,
            time = LocalTime.of(9, 0),
            timeZone = "Europe/Paris",
        )

    private fun body(reminder: NewReminder) = Json.parseToJsonElement(reminder.toJson()).jsonObject

    // The request

    @Test
    fun `a once reminder sends no interval`() {
        assertEquals(
            Json.parseToJsonElement(
                """{"name":"Call about the flat","starts_on":"2026-12-08","cadence":"once","time":"09:00","timezone":"Europe/Paris"}""",
            ),
            body(once),
        )
    }

    @Test
    fun `a repeating reminder sends its cadence and interval`() {
        val monthly = body(once.copy(cadence = ReminderCadence.Monthly, interval = 3, time = LocalTime.of(18, 5)))

        assertEquals("\"monthly\"", monthly["cadence"].toString())
        assertEquals("3", monthly["interval"].toString())
        assertEquals("\"18:05\"", monthly["time"].toString())
    }

    @Test
    fun `dates and times are written with ASCII digits whatever the phone's language`() {
        val default = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"))

            val sent = body(once.copy(time = LocalTime.of(7, 45)))

            assertEquals("\"2026-12-08\"", sent["starts_on"].toString())
            assertEquals("\"07:45\"", sent["time"].toString())
        } finally {
            Locale.setDefault(default)
        }
    }

    @Test
    fun `a refusal's field is known by its API key`() {
        assertEquals(ReminderField.Name, ReminderField.fromApi("name"))
        assertEquals(ReminderField.StartsOn, ReminderField.fromApi("starts_on"))
        assertEquals(ReminderField.Interval, ReminderField.fromApi("interval"))
        assertEquals(ReminderField.Time, ReminderField.fromApi("time"))
        assertEquals(ReminderField.TimeZone, ReminderField.fromApi("timezone"))
        assertNull(ReminderField.fromApi("cadence"))
    }

    @Test
    fun `a saved cadence comes back, an unknown one is Once`() {
        assertEquals(ReminderCadence.Yearly, ReminderCadence.fromStored("Yearly"))
        assertEquals(ReminderCadence.Once, ReminderCadence.fromStored("Fortnightly"))
        assertEquals(ReminderCadence.Once, ReminderCadence.fromStored(null))
    }

    // The first day the calendar offers

    @Test
    fun `the first day is today in the reminder's zone`() {
        // 2026-12-03 10:30 UTC: still the 3rd in New York, already the 4th at Kiritimati (UTC+14).
        val now = ZonedDateTime.parse("2026-12-03T10:30:00Z").toInstant().toEpochMilli()

        assertEquals(LocalDate.of(2026, 12, 3), firstSelectableDay("America/New_York", now))
        assertEquals(LocalDate.of(2026, 12, 4), firstSelectableDay("Pacific/Kiritimati", now))
    }

    @Test
    fun `just after midnight UTC it is still yesterday west of Greenwich`() {
        val now = ZonedDateTime.parse("2026-12-04T00:30:00Z").toInstant().toEpochMilli()

        assertEquals(LocalDate.of(2026, 12, 3), firstSelectableDay("Pacific/Pago_Pago", now))
        assertEquals(LocalDate.of(2026, 12, 4), firstSelectableDay("UTC", now))
    }

    @Test
    fun `a zone the phone does not know counts as UTC`() {
        val now = ZonedDateTime.parse("2026-12-03T23:30:00Z").toInstant().toEpochMilli()

        assertEquals(LocalDate.of(2026, 12, 3), firstSelectableDay("Mars/Olympus_Mons", now))
    }

    // "Every [n] months"

    @Test
    fun `an interval is a whole number from 1 to 99`() {
        assertEquals(1, parseInterval("1"))
        assertEquals(99, parseInterval("99"))
        assertEquals(3, parseInterval(" 3 "))
        assertEquals(7, parseInterval("007"))
        assertNull(parseInterval("0"))
        assertNull(parseInterval("100"))
        assertNull(parseInterval(""))
        assertNull(parseInterval("-1"))
        assertNull(parseInterval("1.5"))
        assertNull(parseInterval("٣"))
    }

    @Test
    fun `a phrase is split around the number in each language's order`() {
        assertEquals("Every" to "months", splitAround("Every \u0000 months", "\u0000"))
        assertEquals("Tous les" to "mois", splitAround("Tous les \u0000 mois", "\u0000"))
        assertEquals("" to "回", splitAround("\u0000 回", "\u0000"))
        assertEquals("Monthly" to "", splitAround("Monthly", "\u0000"))
    }

    // Time zones

    @Test
    fun `only the zones the instance accepts are offered, sorted`() {
        val ids = setOf("US/Eastern", "Europe/Paris", "Etc/GMT+1", "EST", "SystemV/AST4", "UTC", "America/New_York", "Asia/Tokyo")

        assertEquals(listOf("America/New_York", "Asia/Tokyo", "Europe/Paris", "UTC"), timeZoneChoices(ids))
    }

    @Test
    fun `the phone's own list keeps the usual zones`() {
        val choices = timeZoneChoices(java.time.ZoneId.getAvailableZoneIds())

        listOf("Europe/Paris", "America/New_York", "Australia/Sydney", "UTC").forEach { assert(it in choices) { it } }
        assertFalse(choices.any { it.startsWith("Etc/") || it.startsWith("US/") || it.startsWith("SystemV/") })
    }

    @Test
    fun `typing part of a zone's name finds it, ignoring case, accents and underscores`() {
        val choices = listOf("America/New_York", "America/Sao_Paulo", "Europe/Paris")

        assertEquals(listOf("America/New_York"), matching(choices, "new york"))
        assertEquals(listOf("America/Sao_Paulo"), matching(choices, "São"))
        assertEquals(listOf("Europe/Paris"), matching(choices, "PAR"))
        assertEquals(choices, matching(choices, "  "))
        assertEquals(emptyList<String>(), matching(choices, "Tokyo"))
    }

    @Test
    fun `a zone reads with spaces`() {
        assertEquals("America/New York", zoneLabel("America/New_York"))
    }
}
