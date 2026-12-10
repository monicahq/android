/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactEditTest {
    private val baseline = ContactName(firstName = "Chandler", lastName = "Bing", nickname = "Chan")

    // The name (US1)

    @Test
    fun `only the parts that changed are sent, trimmed`() {
        val typed = baseline.with(NameField.LastName, "  Bingg ").with(NameField.Prefix, "Mr")

        assertEquals(mapOf("prefix" to "Mr", "last_name" to "Bingg"), typed.changesFrom(baseline))
    }

    @Test
    fun `an emptied part is sent as null so the instance clears it`() {
        val typed = baseline.with(NameField.Nickname, "   ")

        assertEquals(mapOf("nickname" to null), typed.changesFrom(baseline))
    }

    @Test
    fun `spaces alone change nothing, and nothing changed sends nothing`() {
        assertEquals(emptyMap<String, String?>(), baseline.with(NameField.FirstName, " Chandler ").changesFrom(baseline))
        assertEquals(emptyMap<String, String?>(), baseline.changesFrom(baseline))
    }

    @Test
    fun `every part has its API key`() {
        val all = NameField.entries.fold(ContactName()) { name, field -> name.with(field, field.name) }

        assertEquals(
            listOf("prefix", "first_name", "middle_name", "last_name", "suffix", "nickname", "maiden_name"),
            all.changesFrom(ContactName()).keys.toList(),
        )
        NameField.entries.forEach { assertEquals(it, NameField.fromKey(it.key)) }
        assertEquals(null, NameField.fromKey("name"))
    }

    @Test
    fun `prefix and suffix stop at 50 characters, the other parts at 255`() {
        val long = "x".repeat(300)
        val typed = NameField.entries.fold(ContactName()) { name, field -> name.with(field, long) }

        assertEquals(50, typed.prefix.length)
        assertEquals(50, typed.suffix.length)
        listOf(typed.firstName, typed.middleName, typed.lastName, typed.nickname, typed.maidenName).forEach { assertEquals(255, it.length) }
    }

    @Test
    fun `a copy without name parts needs a connection to change the name`() {
        assertTrue(NameSection().needsConnection)
        assertFalse(NameSection(baseline = baseline).needsConnection)
        assertEquals(emptyMap<String, String?>(), NameSection(fields = baseline.with(NameField.FirstName, "Joey")).changes)
    }

    // The photo (US3)

    @Test
    fun `JPEG, PNG and WebP photos are taken, whatever the case of their type`() {
        listOf("image/jpeg", "image/png", "image/webp", "IMAGE/PNG").forEach { type ->
            val check = checkPhoto(PickedPhoto(type, byteArrayOf(1)))
            assertTrue(type, check is PhotoCheck.Ok)
            assertEquals(type.lowercase(), (check as PhotoCheck.Ok).mediaType)
            assertArrayEquals(byteArrayOf(1), check.bytes)
        }
    }

    @Test
    fun `other types are refused before their size`() {
        assertEquals(PhotoCheck.WrongType, checkPhoto(PickedPhoto("image/gif", byteArrayOf(1))))
        assertEquals(PhotoCheck.WrongType, checkPhoto(PickedPhoto("image/heic", null)))
        assertEquals(PhotoCheck.WrongType, checkPhoto(PickedPhoto(null, byteArrayOf(1))))
    }

    @Test
    fun `a photo read past 5 MB is too big`() {
        assertEquals(PhotoCheck.TooBig, checkPhoto(PickedPhoto("image/jpeg", null)))
    }

    // The template (US5)

    private val family =
        ContactTemplate("t1", "Family", listOf(PublishedVersion("12", 2, 2_000L), PublishedVersion("11", 1, 1_000L)))
    private val work = ContactTemplate("t2", "Work", listOf(PublishedVersion("21", 1, 3_000L)))

    @Test
    fun `nothing to move to hides the section`() {
        val alone = ContactTemplate("t1", "Family", listOf(PublishedVersion("11", 1, 1_000L)))

        assertEquals(emptyList<TemplateChoice>(), templateChoices(listOf(alone), "11"))
        assertEquals(emptyList<TemplateChoice>(), templateChoices(emptyList(), "11"))
    }

    @Test
    fun `the current version is ticked, the newest is the latest, and several versions are named`() {
        val choices = templateChoices(listOf(family, work), "11")

        assertEquals(listOf("t1", "t2"), choices.map { it.id })
        assertEquals(
            listOf(
                TemplateVersionChoice("12", 2, 2_000L, isLatest = true, isCurrent = false),
                TemplateVersionChoice("11", 1, 1_000L, isLatest = false, isCurrent = true),
            ),
            choices[0].versions,
        )
        assertTrue(choices[0].several)
        assertFalse(choices[1].several)
        val ready = TemplateSection.Ready(choices, chosen = TemplatePick("t2", "21"))
        assertEquals("t1", ready.current?.id)
        assertEquals("t2", ready.chosenTemplate?.id)
        assertEquals("21", ready.chosenVersion?.id)
    }

    @Test
    fun `a contact on a deleted template is shown every choice, none ticked`() {
        val choices = templateChoices(listOf(work), "99")

        assertEquals(1, choices.size)
        assertEquals(null, TemplateSection.Ready(choices).current)
    }

    @Test
    fun `a template without published version is left out`() {
        val empty = ContactTemplate("t3", "Empty", emptyList())

        assertEquals(listOf("t1", "t2"), templateChoices(listOf(family, empty, work), "11").map { it.id })
    }

    @Test
    fun `the preview keeps the web's four headings in order, empty ones left out`() {
        val field = PreviewField("Birthday", "Dates", 1)

        assertEquals(
            listOf(
                PreviewGroup(PreviewGroupKind.SetAside, fields = listOf(field)),
                PreviewGroup(PreviewGroupKind.RemindersRestarted, reminders = listOf("Call")),
            ),
            previewGroups(TemplatePreview(isChange = true, setAside = listOf(field), remindersRestarted = listOf("Call"))),
        )
        assertEquals(
            listOf(
                PreviewGroupKind.SetAside,
                PreviewGroupKind.BroughtBack,
                PreviewGroupKind.RemindersStopped,
                PreviewGroupKind.RemindersRestarted,
            ),
            previewGroups(
                TemplatePreview(
                    isChange = true,
                    setAside = listOf(field),
                    broughtBack = listOf(field),
                    remindersStopped = listOf("a"),
                    remindersRestarted = listOf("b"),
                ),
            ).map { it.kind },
        )
        assertEquals(emptyList<PreviewGroup>(), previewGroups(TemplatePreview(isChange = false)))
    }

    // Refusals

    @Test
    fun `the Me contact can be neither partial nor deleted, an archived one cannot be partial`() {
        fun state(header: ContactHeader) = ContactEditUiState(contact = EditContactState.Ready(header))
        val header = ContactHeader("c1", "Chandler Bing")

        assertEquals(Refusal.Me, state(header.copy(isMe = true)).partialRefusal)
        assertEquals(Refusal.Me, state(header.copy(isMe = true)).deletionRefusal)
        assertEquals(Refusal.Archived, state(header.copy(isArchived = true)).partialRefusal)
        assertEquals(null, state(header.copy(isArchived = true)).deletionRefusal)
        assertEquals(null, state(header).partialRefusal)
        assertTrue(state(header).partialShown)
        assertFalse(state(header.copy(isPartial = true)).partialShown)
        assertFalse(ContactEditUiState().partialShown)
    }
}
