/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteBlocksTest {
    private fun single(markdown: String): NoteBlock = noteBlocks(markdown).single()

    private fun text(markdown: String): NoteText = (single(markdown) as NoteBlock.Paragraph).text

    // Blocks

    @Test
    fun `a blank or missing text has no block`() {
        assertEquals(emptyList<NoteBlock>(), noteBlocks(null))
        assertEquals(emptyList<NoteBlock>(), noteBlocks("  \n\n "))
    }

    @Test
    fun `headings keep their level`() {
        val blocks = noteBlocks("# One\n## Two\n### Three\n#### Four\n##### Five\n###### Six\nSetext\n===")

        assertEquals(
            listOf(1, 2, 3, 4, 5, 6, 1),
            blocks.map { (it as NoteBlock.Heading).level },
        )
        assertEquals("Setext", (blocks.last() as NoteBlock.Heading).text.text)
    }

    @Test
    fun `a soft break is a space and a hard break a new line`() {
        assertEquals("one two", text("one\ntwo").text)
        assertEquals("one\ntwo", text("one  \ntwo").text)
    }

    @Test
    fun `paragraphs come one block each`() {
        assertEquals(
            listOf(NoteBlock.Paragraph(NoteText("First")), NoteBlock.Paragraph(NoteText("Second"))),
            noteBlocks("First\n\nSecond"),
        )
    }

    // Spans

    @Test
    fun `emphasis, strong, code and strikethrough are spans over their text`() {
        val text = text("a *b* **c** `d` ~~e~~")

        assertEquals("a b c d e", text.text)
        assertEquals(
            listOf(Span(2, 3, Style.Italic), Span(4, 5, Style.Bold), Span(6, 7, Style.Code), Span(8, 9, Style.Strikethrough)),
            text.spans,
        )
    }

    @Test
    fun `nested emphasis gives both spans`() {
        val text = text("***both***")

        assertEquals("both", text.text)
        assertEquals(setOf(Style.Bold, Style.Italic), text.spans.map { it.style }.toSet())
        assertTrue(text.spans.all { it.start == 0 && it.end == 4 })
    }

    // Links (spec FR-006)

    @Test
    fun `web links are kept, whatever the case of their scheme`() {
        val text = text("[site](https://example.com) and [old](HTTP://example.org)")

        assertEquals("site and old", text.text)
        assertEquals(
            listOf(Span(0, 4, Style.Link("https://example.com")), Span(9, 12, Style.Link("HTTP://example.org"))),
            text.spans,
        )
    }

    @Test
    fun `a bare web address becomes a link`() {
        val text = text("See https://monica.test/docs now")

        assertEquals(listOf(Span(4, 28, Style.Link("https://monica.test/docs"))), text.spans)
    }

    @Test
    fun `any other link keeps its text and loses its address`() {
        listOf(
            "javascript:alert(1)",
            "file:///etc/passwd",
            "mailto:pam@example.com",
            "relative/page",
            "monica://vault",
            "intent://x",
        ).forEach { url ->
            val text = text("[click]($url)")

            assertEquals("click", text.text)
            assertEquals(url, emptyList<Span>(), text.spans)
        }
    }

    @Test
    fun `an image is its description, never its address`() {
        val text = text("![The kitchen](https://example.com/kitchen.jpg)")

        assertEquals("The kitchen", text.text)
        assertEquals(emptyList<Span>(), text.spans)
    }

    // Raw HTML

    @Test
    fun `raw HTML stays the text it is`() {
        assertEquals("<b>bold</b> text", text("<b>bold</b> text").text)
        assertEquals(NoteBlock.Code("<div>\n<script>alert(1)</script>\n</div>"), single("<div>\n<script>alert(1)</script>\n</div>"))
    }

    // Lists

    @Test
    fun `bullets and numbers, numbered from where the list starts`() {
        val blocks = noteBlocks("- one\n- two\n\n3. three\n4. four")

        assertEquals(
            listOf(
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("one")),
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("two")),
                NoteBlock.ListItem(0, Marker.Number(3), NoteText("three")),
                NoteBlock.ListItem(0, Marker.Number(4), NoteText("four")),
            ),
            blocks,
        )
    }

    @Test
    fun `nested lists go one level deeper`() {
        val blocks = noteBlocks("- one\n  - inner\n    1. deepest\n- two")

        assertEquals(
            listOf(
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("one")),
                NoteBlock.ListItem(1, Marker.Bullet, NoteText("inner")),
                NoteBlock.ListItem(2, Marker.Number(1), NoteText("deepest")),
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("two")),
            ),
            blocks,
        )
    }

    @Test
    fun `tasks keep their state, and their box leaves the text`() {
        val blocks = noteBlocks("- [x] Book Chili's\n- [ ] Engrave the trophies\n- [X] Upper case")

        assertEquals(
            listOf(
                NoteBlock.ListItem(0, Marker.Task(done = true), NoteText("Book Chili's")),
                NoteBlock.ListItem(0, Marker.Task(done = false), NoteText("Engrave the trophies")),
                NoteBlock.ListItem(0, Marker.Task(done = true), NoteText("Upper case")),
            ),
            blocks,
        )
    }

    @Test
    fun `a second paragraph of an item has no marker, and an empty item keeps its own`() {
        val blocks = noteBlocks("- first\n\n  more of it\n-\n- last")

        assertEquals(
            listOf(
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("first")),
                NoteBlock.ListItem(0, null, NoteText("more of it")),
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("")),
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("last")),
            ),
            blocks,
        )
    }

    // Quotes, code, rules, tables

    @Test
    fun `quotes count how deep they are, and hold lists`() {
        val blocks = noteBlocks("> said\n>> said again\n\n> - in a quote")

        assertEquals(
            listOf(
                NoteBlock.Paragraph(NoteText("said"), quoteDepth = 1),
                NoteBlock.Paragraph(NoteText("said again"), quoteDepth = 2),
                NoteBlock.ListItem(0, Marker.Bullet, NoteText("in a quote"), quoteDepth = 1),
            ),
            blocks,
        )
    }

    @Test
    fun `code is kept line by line, fenced or indented`() {
        assertEquals(NoteBlock.Code("val a = 1\nval b = 2"), single("```kotlin\nval a = 1\nval b = 2\n```"))
        assertEquals(NoteBlock.Code("indented"), single("    indented"))
    }

    @Test
    fun `a thematic break is a rule`() {
        assertEquals(
            listOf(NoteBlock.Paragraph(NoteText("a")), NoteBlock.Rule(), NoteBlock.Paragraph(NoteText("b"))),
            noteBlocks("a\n\n---\n\nb"),
        )
    }

    @Test
    fun `a table is one row per line, the header marked, cells styled`() {
        val blocks = noteBlocks("| Room | Colour |\n|---|---|\n| Kitchen | **Sage** |\n| Hall | White |")

        assertEquals(
            listOf(
                NoteBlock.TableRow(listOf(NoteText("Room"), NoteText("Colour")), isHeader = true),
                NoteBlock.TableRow(listOf(NoteText("Kitchen"), NoteText("Sage", listOf(Span(0, 4, Style.Bold)))), isHeader = false),
                NoteBlock.TableRow(listOf(NoteText("Hall"), NoteText("White")), isHeader = false),
            ),
            blocks,
        )
    }

    @Test
    fun `a long note is read whole`() {
        val paragraph = "Lorem ipsum *dolor* sit amet, [link](https://example.com).\n\n"
        val markdown = paragraph.repeat(50_000 / paragraph.length + 1)

        val blocks = noteBlocks(markdown)

        assertTrue(markdown.length >= 50_000)
        assertEquals(markdown.length / paragraph.length, blocks.size)
    }

    @Test
    fun `only web addresses are web addresses`() {
        assertTrue(isWebAddress("https://example.com"))
        assertTrue(isWebAddress(" http://example.com"))
        assertFalse(isWebAddress("javascript:alert(1)"))
        assertFalse(isWebAddress("https:/broken"))
    }
}
