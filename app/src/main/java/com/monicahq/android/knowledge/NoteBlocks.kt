/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import org.commonmark.ext.autolink.AutolinkExtension
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBlock
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableHead
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.ext.task.list.items.TaskListItemMarker
import org.commonmark.ext.task.list.items.TaskListItemsExtension
import org.commonmark.node.BlockQuote
import org.commonmark.node.BulletList
import org.commonmark.node.Code
import org.commonmark.node.Emphasis
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.HardLineBreak
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.Link
import org.commonmark.node.ListBlock
import org.commonmark.node.ListItem
import org.commonmark.node.Node
import org.commonmark.node.OrderedList
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.StrongEmphasis
import org.commonmark.node.Text
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser
import org.commonmark.node.Heading as MarkdownHeading

// A note's Markdown as flat blocks the note screen draws natively, one per list item
// (specs/020-knowledge-folders-notes/research.md R3). Nothing here loads anything.

/** One block of a note. [quoteDepth] counts the quotes it sits in. */
sealed interface NoteBlock {
    data class Heading(
        /** 1 to 6. */
        val level: Int,
        val text: NoteText,
    ) : NoteBlock

    data class Paragraph(
        val text: NoteText,
        val quoteDepth: Int = 0,
    ) : NoteBlock

    /** One item of a list, or (with no [marker]) a further paragraph of one. [depth] is 0 for a list that is not nested. */
    data class ListItem(
        val depth: Int,
        val marker: Marker?,
        val text: NoteText,
        val quoteDepth: Int = 0,
    ) : NoteBlock

    /** Code kept line by line; raw HTML written as a block is shown this way too, as the text it is. */
    data class Code(
        val text: String,
        val quoteDepth: Int = 0,
    ) : NoteBlock

    data class Rule(
        val quoteDepth: Int = 0,
    ) : NoteBlock

    data class TableRow(
        val cells: List<NoteText>,
        val isHeader: Boolean,
    ) : NoteBlock
}

/** What starts a list item. */
sealed interface Marker {
    data object Bullet : Marker

    data class Number(
        val value: Int,
    ) : Marker

    /** A task: its state is shown and said, never changed from the app. */
    data class Task(
        val done: Boolean,
    ) : Marker
}

/** Text with its styles, kept free of Compose so it is tested on the JVM. */
data class NoteText(
    val text: String,
    val spans: List<Span> = emptyList(),
)

/** [style] from [start] (included) to [end] (excluded) of the text. */
data class Span(
    val start: Int,
    val end: Int,
    val style: Style,
)

sealed interface Style {
    data object Bold : Style

    data object Italic : Style

    data object Code : Style

    data object Strikethrough : Style

    /** Only web addresses are kept (spec FR-006). */
    data class Link(
        val url: String,
    ) : Style
}

/** The blocks of [markdown]; none for a blank or missing text. Parsed as the web parses it (CommonMark + GFM). */
fun noteBlocks(markdown: String?): List<NoteBlock> {
    if (markdown.isNullOrBlank()) return emptyList()
    val blocks = mutableListOf<NoteBlock>()
    BlockWalker(blocks).walkChildren(parser.parse(markdown), Context())
    return blocks
}

/** A web address: the only kind of link a note may open. */
internal fun isWebAddress(url: String): Boolean = webAddress.containsMatchIn(url.trim())

private val webAddress = Regex("^https?://", RegexOption.IGNORE_CASE)

private val parser: Parser =
    Parser
        .builder()
        .extensions(
            listOf(
                TablesExtension.create(),
                StrikethroughExtension.create(),
                TaskListItemsExtension.create(),
                AutolinkExtension.create(),
            ),
        ).build()

/** Where a block sits: how deep in lists and quotes, and the marker its first paragraph takes. */
private data class Context(
    val listDepth: Int = -1,
    val quoteDepth: Int = 0,
    val marker: Marker? = null,
    val inList: Boolean = false,
)

private class BlockWalker(
    private val blocks: MutableList<NoteBlock>,
) {
    fun walkChildren(
        parent: Node,
        context: Context,
    ) {
        var context = context
        var child = parent.firstChild
        while (child != null) {
            // The task marker is not a block: its state is already in the item's marker.
            if (child !is TaskListItemMarker) {
                walk(child, context)
                // Only the first block of a list item takes its marker.
                context = context.copy(marker = null)
            }
            child = child.next
        }
    }

    private fun walk(
        node: Node,
        context: Context,
    ) {
        when (node) {
            is MarkdownHeading -> {
                blocks += NoteBlock.Heading(node.level.coerceIn(1, 6), inline(node))
            }

            is Paragraph -> {
                val text = inline(node)
                blocks +=
                    if (context.inList) {
                        NoteBlock.ListItem(context.listDepth, context.marker, text, context.quoteDepth)
                    } else {
                        NoteBlock.Paragraph(text, context.quoteDepth)
                    }
            }

            is ListBlock -> {
                items(node, context)
            }

            is BlockQuote -> {
                walkChildren(node, context.copy(quoteDepth = context.quoteDepth + 1, marker = null, inList = false))
            }

            is FencedCodeBlock -> {
                blocks += NoteBlock.Code(node.literal.trimEnd('\n'), context.quoteDepth)
            }

            is IndentedCodeBlock -> {
                blocks += NoteBlock.Code(node.literal.trimEnd('\n'), context.quoteDepth)
            }

            // Raw HTML is read as written, never drawn.
            is HtmlBlock -> {
                blocks += NoteBlock.Code(node.literal.trimEnd('\n'), context.quoteDepth)
            }

            is ThematicBreak -> {
                blocks += NoteBlock.Rule(context.quoteDepth)
            }

            is TableBlock -> {
                table(node)
            }

            // Link reference definitions and anything unknown add nothing to read.
            else -> {
                Unit
            }
        }
    }

    private fun items(
        list: ListBlock,
        context: Context,
    ) {
        val start = (list as? OrderedList)?.markerStartNumber ?: 1
        var index = 0
        var item = list.firstChild
        while (item != null) {
            if (item is ListItem) {
                val task = taskMarker(item)
                val marker =
                    when {
                        task != null -> Marker.Task(task.isChecked)
                        list is BulletList -> Marker.Bullet
                        else -> Marker.Number(start + index)
                    }
                val inner = Context(listDepth = context.listDepth + 1, quoteDepth = context.quoteDepth, marker = marker, inList = true)
                // An item that does not start with text (empty, or a list straight away) still shows its marker.
                val startsWithText = firstBlock(item) is Paragraph
                if (!startsWithText) blocks += NoteBlock.ListItem(inner.listDepth, marker, NoteText(""), inner.quoteDepth)
                walkChildren(item, if (startsWithText) inner else inner.copy(marker = null))
                index++
            }
            item = item.next
        }
    }

    private fun firstBlock(item: ListItem): Node? {
        var child = item.firstChild
        while (child is TaskListItemMarker) child = child.next
        return child
    }

    /** The task marker, which the extension puts first in the item or in its first paragraph. */
    private fun taskMarker(item: ListItem): TaskListItemMarker? =
        item.firstChild as? TaskListItemMarker ?: item.firstChild?.firstChild as? TaskListItemMarker

    private fun table(table: TableBlock) {
        var section = table.firstChild
        while (section != null) {
            var row = section.firstChild
            while (row != null) {
                val cells = mutableListOf<NoteText>()
                var header = section is TableHead
                var cell = row.firstChild
                while (cell != null) {
                    if (cell is TableCell) {
                        cells += inline(cell)
                        header = header || cell.isHeader
                    }
                    cell = cell.next
                }
                blocks += NoteBlock.TableRow(cells, header)
                row = row.next
            }
            section = section.next
        }
    }
}

/** The text of a block's inline content, with its styles and its web links. */
private fun inline(block: Node): NoteText {
    val builder = InlineBuilder()
    builder.children(block)
    return builder.build()
}

private class InlineBuilder {
    private val text = StringBuilder()
    private val spans = mutableListOf<Span>()

    fun build(): NoteText = NoteText(text.toString(), spans.filter { it.start < it.end })

    fun children(parent: Node) {
        var child = parent.firstChild
        while (child != null) {
            node(child)
            child = child.next
        }
    }

    private fun node(node: Node) {
        when (node) {
            is Text -> {
                text.append(node.literal)
            }

            is Code -> {
                styled(Style.Code) { text.append(node.literal) }
            }

            is Emphasis -> {
                styled(Style.Italic) { children(node) }
            }

            is StrongEmphasis -> {
                styled(Style.Bold) { children(node) }
            }

            is Strikethrough -> {
                styled(Style.Strikethrough) { children(node) }
            }

            is Link -> {
                if (isWebAddress(
                        node.destination,
                    )
                ) {
                    styled(Style.Link(node.destination.trim())) { children(node) }
                } else {
                    children(node)
                }
            }

            // Its description only: the image itself is never loaded.
            is Image -> {
                children(node)
            }

            is SoftLineBreak -> {
                text.append(' ')
            }

            is HardLineBreak -> {
                text.append('\n')
            }

            // Raw HTML stays the text it is.
            is HtmlInline -> {
                text.append(node.literal)
            }

            is TaskListItemMarker -> {
                Unit
            }

            else -> {
                children(node)
            }
        }
    }

    private fun styled(
        style: Style,
        content: () -> Unit,
    ) {
        val start = text.length
        content()
        spans += Span(start, text.length, style)
    }
}
