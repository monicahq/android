/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.vault.VaultColour
import kotlinx.serialization.Serializable

// The people of a vault, as the People screen lists them (specs/007-people-list/data-model.md).
// Serializable: the offline copy keeps each filter's list as JSON, without photo addresses.

/** The web's three groupings of the people screen. */
@Serializable
enum class PeopleFilter(
    /** What the instance's `filter` parameter calls it. */
    val apiValue: String,
    /** How the copy names it; never renamed, so a list kept by an older version is still found. */
    val stored: String,
) {
    Everybody("all", "all"),
    Favourites("favourites", "favourites"),
    Partial("names-only", "partial"),
}

/** One person as listed. */
@Serializable
data class PersonListed(
    val id: String,
    val name: String,
    /** Where the photo is fetched; null without a photo, and always null in the copy. */
    val avatarUrl: String? = null,
    /** The contact's fixed colour, mapped to a measured pair (research R7). */
    val colour: VaultColour,
    val isFavourite: Boolean = false,
    val isPartial: Boolean = false,
    /** The contact standing for the person using the app. */
    val isMe: Boolean = false,
    /** The values of the vault's columns other than last spoke, in the instance's order (research R5). */
    val details: List<String> = emptyList(),
    /** When they last spoke, milliseconds; null when they never did. */
    val lastSpokeAt: Long? = null,
)

/** One filter's list, loaded so far, without a search. */
@Serializable
data class PeopleList(
    val filter: PeopleFilter,
    val rows: List<PersonListed>,
    /** How many people the filter holds, as the instance counts them. */
    val total: Int,
    /** The page to ask for next; null once every person is loaded. */
    val nextPage: Int?,
) {
    /** Without the photo addresses, as the copy keeps it. */
    fun withoutPhotos(): PeopleList = copy(rows = rows.map { it.copy(avatarUrl = null) })

    companion object {
        const val PAGE_SIZE = 50
    }
}

/** How many people each chip holds, as the instance counts them; null while not known. */
data class PeopleCounts(
    val everybody: Int? = null,
    val favourites: Int? = null,
    val partial: Int? = null,
) {
    fun of(filter: PeopleFilter): Int? =
        when (filter) {
            PeopleFilter.Everybody -> everybody
            PeopleFilter.Favourites -> favourites
            PeopleFilter.Partial -> partial
        }

    fun with(
        filter: PeopleFilter,
        count: Int,
    ): PeopleCounts =
        when (filter) {
            PeopleFilter.Everybody -> copy(everybody = count)
            PeopleFilter.Favourites -> copy(favourites = count)
            PeopleFilter.Partial -> copy(partial = count)
        }
}
