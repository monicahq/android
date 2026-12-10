/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.search

// What the vault search finds, people only (specs/008-contact-search/data-model.md). Never stored:
// online answers are the instance's alone (FR-015), offline ones are read from the People copy.

/** Where to search: the vault the screen was opened from, or every vault of the account. */
enum class SearchScope(
    /** What the instance's `scope` parameter calls it. */
    val apiValue: String,
) {
    Vault("vault"),
    Account("account"),
}

/** Where the words were found, when not in the name. */
data class Matched(
    /** The label of the value, or of the link. */
    val label: String,
    /** The value's text; null for a link or a sensitive value: the label is shown alone. */
    val excerpt: String?,
)

/** One person a search found. */
data class PersonFound(
    val id: String,
    val name: String,
    val vaultId: String,
    val vaultName: String,
    val archived: Boolean = false,
    /** Null when the name holds the words, or offline (the copy has no labels). */
    val matched: Matched? = null,
    /** Offline only: the list columns from the copy, shown as People shows them. */
    val details: List<String> = emptyList(),
)

/** The people found so far for one text and scope. */
data class SearchResults(
    val people: List<PersonFound>,
    /** How many people the instance found in all; offline, how many were found on the phone. */
    val total: Int,
    /** The page to ask for next; always null offline. */
    val nextPage: Int?,
    /** Set when answered from the phone's copy: when the oldest copy used was received, milliseconds. */
    val offlineSince: Long? = null,
)
