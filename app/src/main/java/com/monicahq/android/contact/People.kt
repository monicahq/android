/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError
import com.monicahq.android.vault.Ago
import com.monicahq.android.vault.DatePrecision
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.timelineAgo
import java.time.Instant
import java.time.ZoneId

// What the People screen decides, as pure functions so it is tested without a screen
// (specs/007-people-list/data-model.md, "Pure functions").

/** A run of rows under one header, or none. */
data class PeopleGroup(
    val header: GroupHeader?,
    val rows: List<PersonListed>,
)

/** The web's two runs of Everybody, each with how many people it holds. */
sealed interface GroupHeader {
    val count: Int

    data class Favourites(
        override val count: Int,
    ) : GroupHeader

    data class Others(
        override val count: Int,
    ) : GroupHeader
}

/**
 * The rows loaded so far, in runs as the web shows them (research R4): under Everybody, when the
 * vault has favourites, "Favourites" then "Everybody else", each with its count. The instance lists
 * favourites first, so each run is one block. Any other case is one run without a header.
 */
fun peopleGroups(
    rows: List<PersonListed>,
    filter: PeopleFilter,
    favouritesTotal: Int?,
    total: Int,
): List<PeopleGroup> {
    if (rows.isEmpty()) return emptyList()
    if (filter != PeopleFilter.Everybody || favouritesTotal == null || favouritesTotal <= 0) return listOf(PeopleGroup(null, rows))
    val (favourites, others) = rows.partition { it.isFavourite }
    return listOfNotNull(
        favourites.takeIf { it.isNotEmpty() }?.let { PeopleGroup(GroupHeader.Favourites(favouritesTotal), it) },
        others.takeIf { it.isNotEmpty() }?.let { PeopleGroup(GroupHeader.Others((total - favouritesTotal).coerceAtLeast(0)), it) },
    )
}

/**
 * The contact's fixed colour (one of the instance's eight, `Contact::AVATAR_COLOURS`) drawn with
 * the closest measured pair of the app's palette (research R7). Any other value is neutral slate.
 */
fun faceColour(hex: String?): VaultColour =
    when (hex?.lowercase()) {
        "#0ea5e9", "#14b8a6" -> VaultColour.Teal
        "#6366f1" -> VaultColour.Blue
        "#a855f7" -> VaultColour.Violet
        "#ec4899" -> VaultColour.Plum
        "#f97316" -> VaultColour.Rust
        "#eab308" -> VaultColour.Amber
        "#22c55e" -> VaultColour.Green
        else -> VaultColour.Slate
    }

/** What the right side of a row says about when they last spoke (research R6). */
sealed interface LastSpoke {
    /** The person's own contact: nothing. */
    data object Nobody : LastSpoke

    /** "Not yet". */
    data object NotYet : LastSpoke

    data class When(
        val ago: Ago,
    ) : LastSpoke
}

/** When the person last spoke with [row], counted in days in the phone's [zone] as the timeline does. */
fun lastSpoke(
    row: PersonListed,
    now: Long,
    zone: ZoneId,
): LastSpoke {
    if (row.isMe) return LastSpoke.Nobody
    val at = row.lastSpokeAt ?: return LastSpoke.NotYet
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return timelineAgo(day, DatePrecision.Day, today)?.let { LastSpoke.When(it) } ?: LastSpoke.NotYet
}

/** How many rows from the end the next page starts loading (research R2). */
const val LOAD_MORE_THRESHOLD = 10

/** Whether showing row [lastVisibleIndex] of the [loaded] rows should load the next page, when there is one. */
fun shouldLoadMore(
    lastVisibleIndex: Int,
    loaded: Int,
    hasNext: Boolean,
    loading: Boolean,
): Boolean = !loading && hasNext && lastVisibleIndex >= loaded - LOAD_MORE_THRESHOLD

/** Why a search could not be answered. */
sealed interface SearchFailure {
    /** Offline: the search is the instance's only (FR-015). */
    data object NeedsConnection : SearchFailure

    data class Other(
        val error: AuthError,
    ) : SearchFailure
}

fun searchFailure(error: AuthError): SearchFailure =
    when (error) {
        AuthError.Unreachable, AuthError.Timeout -> SearchFailure.NeedsConnection
        else -> SearchFailure.Other(error)
    }
