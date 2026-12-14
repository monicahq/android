/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsMenuTest {
    @Test
    fun `the three groups come in the web app's order`() {
        assertEquals(
            listOf(SettingsGroup.You, SettingsGroup.ContactsAndTypes, SettingsGroup.Possessions),
            settingsMenu().map { it.first },
        )
    }

    @Test
    fun `each group holds the design's entries in order`() {
        val menu = settingsMenu().toMap()

        assertEquals(
            listOf(
                SettingsEntry.Profile,
                SettingsEntry.SecurityAndAccess,
                SettingsEntry.Preferences,
                SettingsEntry.Logs,
            ),
            menu[SettingsGroup.You],
        )
        assertEquals(
            listOf(
                SettingsEntry.ContactsAndMore,
                SettingsEntry.KeepInTouch,
                SettingsEntry.Templates,
                SettingsEntry.ValueLists,
                SettingsEntry.RelationshipTypes,
                SettingsEntry.LifeEventTypes,
            ),
            menu[SettingsGroup.ContactsAndTypes],
        )
        assertEquals(
            listOf(
                SettingsEntry.Locations,
                SettingsEntry.PossessionTypes,
                SettingsEntry.PossessionTags,
                SettingsEntry.PossessionConditions,
            ),
            menu[SettingsGroup.Possessions],
        )
        assertEquals(14, settingsMenu().sumOf { it.second.size })
    }

    @Test
    fun `only Profile, Preferences and Logs are built so far`() {
        assertEquals(
            listOf(SettingsEntry.Profile, SettingsEntry.Preferences, SettingsEntry.Logs),
            SettingsEntry.entries.filter { it.built },
        )
    }
}
