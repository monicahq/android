/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import com.monicahq.android.contact.Avatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VaultCardTest {
    private val fourFaces =
        listOf(Face("c1", "Pam Beesly"), Face("c2", "Dwight Schrute"), Face("c3", "Jim Halpert"), Face("c4", "Angela Martin"))

    private fun vault(
        contactCount: Int = 6,
        lastVisitedAt: Long? = 1_000L,
        faces: List<Face>? = fourFaces,
        upcomingReminderCount: Int? = 2,
    ) = Vault(
        id = "v1",
        name = "Personal",
        description = null,
        colour = VaultColour.Blue,
        isDefault = true,
        contactCount = contactCount,
        lastVisitedAt = lastVisitedAt,
        faces = faces,
        upcomingReminderCount = upcomingReminderCount,
    )

    @Test
    fun `an older instance keeps today's card`() {
        val card = vaultCardContent(vault(faces = null, lastVisitedAt = null, upcomingReminderCount = null, contactCount = 25), emptyMap())

        assertEquals(VaultCardContent(CardSubtitle.Contacts(25), faces = null, facesLine = null, datesThisMonth = null), card)
    }

    @Test
    fun `the line under the name says when the vault was opened`() {
        assertEquals(CardSubtitle.Opened(1_000L), vaultCardContent(vault(), emptyMap()).subtitle)
    }

    @Test
    fun `a vault never opened says so`() {
        assertEquals(CardSubtitle.NotOpened, vaultCardContent(vault(lastVisitedAt = null), emptyMap()).subtitle)
    }

    @Test
    fun `four faces show their initials, then how many more`() {
        val card = vaultCardContent(vault(), emptyMap())

        assertEquals(listOf("PB", "DS", "JH", "AM").map { FaceShown.Initials(it) }, card.faces)
        assertEquals(FacesLine.More(2), card.facesLine)
    }

    @Test
    fun `a small vault shows its faces only`() {
        val card = vaultCardContent(vault(contactCount = 2, faces = fourFaces.take(2)), emptyMap())

        assertEquals(2, card.faces?.size)
        assertNull(card.facesLine)
    }

    @Test
    fun `a vault with no face says nobody is in it`() {
        val card = vaultCardContent(vault(contactCount = 0, faces = emptyList()), emptyMap())

        assertEquals(emptyList<FaceShown>(), card.faces)
        assertEquals(FacesLine.Nobody, card.facesLine)
    }

    @Test
    fun `contacts the instance does not list as faces still leave nobody, not a count`() {
        assertEquals(FacesLine.Nobody, vaultCardContent(vault(contactCount = 3, faces = emptyList()), emptyMap()).facesLine)
    }

    @Test
    fun `a fetched photo shows, with the initials to fall back on`() {
        val photo = Avatar(byteArrayOf(1, 2))
        val faces = listOf(Face("c1", "Pam Beesly", "https://m.test/c1"), Face("c2", "Dwight Schrute", "https://m.test/c2"))

        val card = vaultCardContent(vault(contactCount = 2, faces = faces), mapOf("https://m.test/c1" to photo))

        assertEquals(listOf(FaceShown.Photo(photo, "PB"), FaceShown.Initials("DS")), card.faces)
    }

    @Test
    fun `a name without letters shows a person shape`() {
        assertEquals(
            listOf(FaceShown.Person),
            vaultCardContent(vault(contactCount = 1, faces = listOf(Face("c1", "123"))), emptyMap()).faces,
        )
    }

    @Test
    fun `the footer counts the dates this month, zero included`() {
        assertEquals(2, vaultCardContent(vault(), emptyMap()).datesThisMonth)
        assertEquals(0, vaultCardContent(vault(upcomingReminderCount = 0), emptyMap()).datesThisMonth)
    }

    @Test
    fun `a missing count leaves the footer out`() {
        assertNull(vaultCardContent(vault(upcomingReminderCount = null), emptyMap()).datesThisMonth)
    }
}
