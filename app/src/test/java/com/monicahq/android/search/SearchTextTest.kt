/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.PeopleList
import com.monicahq.android.contact.PersonListed
import com.monicahq.android.vault.VaultColour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Collator
import java.util.Locale

class SearchTextTest {
    // Too short

    @Test
    fun `a text needs two letters or digits to be searched`() {
        listOf("", "  ", "d", "d!", "-.", " é ").forEach { assertFalse(it, isLongEnough(it)) }
        listOf("dw", "d2", "é a", "42").forEach { assertTrue(it, isLongEnough(it)) }
    }

    // Words

    @Test
    fun `words are the trimmed text split on any whitespace`() {
        assertEquals(listOf("schrute", "farms"), words("  schrute \t farms\n"))
        assertEquals(emptyList<String>(), words("   "))
    }

    @Test
    fun `the text is capped at 255 characters`() {
        assertEquals(255, words("a".repeat(300)).single().length)
    }

    // Folding

    @Test
    fun `folding ignores case and accents`() {
        assertEquals("zoe", fold("Zoé").text)
        assertEquals("ecole", fold("ÉCOLE").text)
        assertEquals("noel", fold("Noël").text)
    }

    @Test
    fun `folding keeps where each character came from`() {
        // "e" + combining acute: two characters in the original, one once folded.
        val folded = fold("Zoé M")

        assertEquals("zoe m", folded.text)
        assertEquals(listOf(0, 1, 2, 4, 5), folded.start.toList())
        assertEquals(listOf(0, 1, 3, 4, 5), folded.end.toList())
    }

    // Matching

    @Test
    fun `every word must be found, in any order and any field`() {
        assertTrue(matches(words("zoe mart"), listOf("Zoé Martin")))
        assertTrue(matches(words("MARTIN zo"), listOf("Zoé Martin")))
        assertTrue(matches(words("zoe paris"), listOf("Zoé Martin", "zoe@paris.fr")))
        assertFalse(matches(words("zoe paris"), listOf("Zoé Martin")))
        assertFalse(matches(emptyList(), listOf("Zoé Martin")))
    }

    // Highlights

    @Test
    fun `highlights cover each occurrence of each word`() {
        assertEquals(listOf(8..12), highlights("Schrute Farms", words("farms")))
        assertEquals(listOf(0..1, 4..5), highlights("abxxab", words("ab")))
        assertEquals(emptyList<IntRange>(), highlights("Schrute Farms", words("pam")))
    }

    @Test
    fun `overlapping and repeated words are merged`() {
        assertEquals(listOf(0..6), highlights("Schrute", words("schr hrute schr")))
    }

    @Test
    fun `highlights are given in the original text, accents included`() {
        assertEquals(listOf(0..2), highlights("Zoé Martin", words("zoe")))
        assertEquals(listOf(0..3), highlights("Zoé Martin", words("zoe")))
    }

    // Offline results

    private fun person(
        id: String,
        name: String,
        details: List<String> = emptyList(),
    ) = PersonListed(id, name, colour = VaultColour.Blue, details = details)

    private val pam = person("pam", "Pam Beesly", listOf("pam@dundermifflin.com"))
    private val dwight = person("dwight", "Dwight Schrute")
    private val angela = person("angela", "Angela Martin")
    private val zoe = person("zoe", "Zoé Martin")

    private fun list(
        filter: PeopleFilter,
        vararg rows: PersonListed,
    ) = PeopleList(filter, rows.toList(), total = rows.size, nextPage = null)

    private val collator: Collator = Collator.getInstance(Locale.ENGLISH)

    @Test
    fun `offline results are the kept people matching every word, merged by id and sorted by name`() {
        val kept =
            listOf(
                KeptPeople("work", "Work", list(PeopleFilter.Everybody, pam, dwight, angela)),
                KeptPeople("work", "Work", list(PeopleFilter.Favourites, angela)),
                KeptPeople("family", "Family", list(PeopleFilter.Everybody, zoe)),
            )

        assertEquals(
            listOf(
                PersonFound("angela", "Angela Martin", "work", "Work"),
                PersonFound("zoe", "Zoé Martin", "family", "Family"),
            ),
            offlineResults(kept, words("martin"), collator),
        )
    }

    @Test
    fun `offline matching reads the list columns too`() {
        val kept = listOf(KeptPeople("work", "Work", list(PeopleFilter.Everybody, pam, dwight)))

        assertEquals(
            listOf(PersonFound("pam", "Pam Beesly", "work", "Work", details = listOf("pam@dundermifflin.com"))),
            offlineResults(kept, words("dundermifflin"), collator),
        )
        assertEquals(emptyList<PersonFound>(), offlineResults(kept, words("farms"), collator))
    }
}
