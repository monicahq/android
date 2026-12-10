/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

import com.monicahq.android.contact.PeopleList
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

// Pure text rules of the search (specs/008-contact-search/research.md, R3 and R5): when a text is
// long enough, how it is cut into words, how case and accents are ignored, which kept people match
// offline, and which parts of a name or value to highlight.

/** The instance's own limit on what it searches. */
const val SEARCH_MAX_LENGTH = 255

/** The instance searches a text only when it holds two letters or digits (FR-004). */
fun isLongEnough(text: String): Boolean =
    text
        .codePoints()
        .filter(Character::isLetterOrDigit)
        .limit(2)
        .count() == 2L

/** The words of [text]: capped at the instance's limit, trimmed, split on any whitespace. */
fun words(text: String): List<String> =
    text
        .take(SEARCH_MAX_LENGTH)
        .trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }

/** A text without case or accents, with where each of its characters starts and ends in the original. */
class Folded(
    val text: String,
    val start: IntArray,
    val end: IntArray,
)

/** Lower case, accents removed ("Zoé" → "zoe"), one code point at a time so indexes map back. */
fun fold(original: String): Folded {
    val text = StringBuilder()
    val start = ArrayList<Int>()
    val end = ArrayList<Int>()
    var index = 0
    while (index < original.length) {
        val next = original.offsetByCodePoints(index, 1)
        val folded =
            Normalizer
                .normalize(original.substring(index, next), Normalizer.Form.NFD)
                .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
                .lowercase(Locale.ROOT)
        if (folded.isEmpty()) {
            // A combining accent: it belongs to the character before it.
            if (end.isNotEmpty()) end[end.lastIndex] = next - 1
        } else {
            folded.forEach {
                text.append(it)
                start.add(index)
                end.add(next - 1)
            }
        }
        index = next
    }
    return Folded(text.toString(), start.toIntArray(), end.toIntArray())
}

/** Whether every word is found in at least one of [fields], ignoring case and accents. */
fun matches(
    words: List<String>,
    fields: List<String>,
): Boolean {
    if (words.isEmpty()) return false
    val folded = fields.map { fold(it).text }
    return words.all { word -> fold(word).text.let { w -> folded.any { it.contains(w) } } }
}

/** The parts of [text] holding one of [words], in the original's indexes, merged when they touch. */
fun highlights(
    text: String,
    words: List<String>,
): List<IntRange> {
    val folded = fold(text)
    val found =
        words
            .map { fold(it).text }
            .filter { it.isNotEmpty() }
            .flatMap { word ->
                generateSequence(folded.text.indexOf(word)) { from -> folded.text.indexOf(word, from + 1).takeIf { it >= 0 } }
                    .takeWhile { it >= 0 }
                    .map { folded.start[it]..folded.end[it + word.length - 1] }
                    .toList()
            }.sortedBy { it.first }
    return found.fold(mutableListOf()) { merged, range ->
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged.add(range)
        }
        merged
    }
}

/** One People list kept on the phone, with the vault it belongs to. */
data class KeptPeople(
    val vaultId: String,
    val vaultName: String,
    val list: PeopleList,
)

/**
 * The kept people matching every word in their name or list columns, each once (the same person
 * can be kept under several filters), sorted by name as [collator] orders them (FR-015a).
 */
fun offlineResults(
    kept: List<KeptPeople>,
    words: List<String>,
    collator: Collator,
): List<PersonFound> {
    val seen = mutableSetOf<String>()
    return kept
        .flatMap { lists -> lists.list.rows.map { lists to it } }
        .filter { (_, person) -> seen.add(person.id) }
        .filter { (_, person) -> matches(words, listOf(person.name) + person.details) }
        .map { (lists, person) ->
            PersonFound(
                id = person.id,
                name = person.name,
                vaultId = lists.vaultId,
                vaultName = lists.vaultName,
                details = person.details,
            )
        }.sortedWith(compareBy(collator) { it.name })
}
