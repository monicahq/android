/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsVaultTest {
    @Test
    fun `a vault screen gives its vault`() {
        assertEquals("v1", vaultIdOf(VaultDestination("v1")))
        assertEquals("v1", vaultIdOf(PeopleDestination("v1")))
        assertEquals("v1", vaultIdOf(SearchDestination("v1")))
        assertEquals("v1", vaultIdOf(ContactDestination("v1", "c1")))
        assertEquals("v1", vaultIdOf(ContactEditDestination("v1", "c1")))
        assertEquals("v1", vaultIdOf(ContactSectionEditDestination("v1", "c1", "s1")))
        assertEquals("v1", vaultIdOf(ContactTimelineDestination("v1", "c1", "Ann")))
        assertEquals("v1", vaultIdOf(KnowledgeDestination("v1")))
        assertEquals("v1", vaultIdOf(NoteDestination("v1", "n1", "Title")))
    }

    @Test
    fun `a settings screen gives the vault it was opened from`() {
        assertEquals("v1", vaultIdOf(ProfileDestination("v1")))
        assertEquals("v1", vaultIdOf(PreferencesDestination("v1")))
        assertEquals("v1", vaultIdOf(LogsDestination("v1")))
        assertEquals("v1", vaultIdOf(EmailsSentDestination("v1")))
    }

    @Test
    fun `a settings screen opened with no vault gives none`() {
        assertNull(vaultIdOf(ProfileDestination()))
        assertNull(vaultIdOf(PreferencesDestination()))
        assertNull(vaultIdOf(LogsDestination()))
        assertNull(vaultIdOf(EmailsSentDestination()))
    }

    @Test
    fun `the vault list and the new vault form belong to no vault`() {
        assertNull(vaultIdOf(VaultsDestination))
        assertNull(vaultIdOf(NewVaultDestination(hasVaults = true)))
    }
}
