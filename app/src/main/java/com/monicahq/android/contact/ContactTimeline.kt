/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError

// The whole timeline screen's state and the pure rules that shape it
// (specs/015-contact-timeline/data-model.md). Every decision lives here or in the view model.

/** What the timeline is narrowed to; null fields mean "all". */
data class TimelineFilter(
    /** `upcoming`, `past` or a year, as the instance names its slices; null for All. */
    val slice: String? = null,
    /** The id of a life event type; null for All event types. */
    val typeId: String? = null,
) {
    val isSet: Boolean get() = slice != null || typeId != null
}

/** What a section of the timeline is headed by. */
sealed interface SectionHeading {
    data object Upcoming : SectionHeading

    data class Year(
        val year: Int,
    ) : SectionHeading
}

/** A run of the timeline under one heading, with how many life events the instance counts in it. */
data class TimelineSection(
    val heading: SectionHeading,
    val count: Int,
    val events: List<LifeEventShown>,
)

/**
 * Groups the rows loaded so far into sections, in their order (research R2, R3). A life event dated on
 * or after [today] is upcoming; the others go under their year. A section's count is its slice's, the
 * whole period under the chosen type, so it does not grow while scrolling; without a slice, the rows.
 */
fun timelineSections(
    events: List<LifeEventShown>,
    slices: List<TimelineSlice>,
    today: String,
): List<TimelineSection> {
    val counts = slices.associate { it.slice to it.count }
    return events
        // Without the instance's today, nothing is called upcoming.
        .groupBy {
            if (today.isNotEmpty() &&
                it.happenedOn >= today
            ) {
                SectionHeading.Upcoming
            } else {
                SectionHeading.Year(it.happenedOn.take(4).toInt())
            }
        }.map { (heading, inSection) ->
            val key =
                when (heading) {
                    SectionHeading.Upcoming -> UPCOMING
                    is SectionHeading.Year -> heading.year.toString()
                }
            TimelineSection(heading, maxOf(counts[key] ?: 0, inSection.size), inSection)
        }
}

/** One choice of the Period sheet: null [slice] is All. */
data class PeriodChoice(
    val slice: String?,
    val count: Int,
)

/** The Period sheet: All, Upcoming and Past first, then the years under their heading. */
data class PeriodChoices(
    val main: List<PeriodChoice>,
    val years: List<PeriodChoice>,
)

/** The periods offered, in the instance's order, each with its count (FR-008). */
fun periodChoices(slices: List<TimelineSlice>): PeriodChoices {
    val all = slices.filter { it.slice == UPCOMING || it.slice == PAST }.sumOf { it.count }
    return PeriodChoices(
        main = listOf(PeriodChoice(null, all)) + slices.filterNot { it.isYear }.map { PeriodChoice(it.slice, it.count) },
        years = slices.filter { it.isYear }.map { PeriodChoice(it.slice, it.count) },
    )
}

/** A life event category, as the instance lists it. */
data class EventCategory(
    val id: String,
    val name: String,
    val position: Int,
)

/** A life event type, as the instance lists it. */
data class EventType(
    val id: String,
    val categoryId: String?,
    val name: String,
    val position: Int,
)

/** One heading of the Event type sheet and its types. A null [category] is a type with no known category. */
data class EventTypeGroup(
    val category: String?,
    val types: List<EventTypeChoice>,
)

data class EventTypeChoice(
    val id: String,
    val name: String,
)

/**
 * The Event type sheet: categories in the account's order, types by position inside each. Empty
 * categories are left out; types of an unknown category come last, under no heading (research R8).
 */
fun eventTypeGroups(
    categories: List<EventCategory>,
    types: List<EventType>,
): List<EventTypeGroup> {
    val byCategory = types.sortedBy { it.position }.groupBy { it.categoryId }
    val known = categories.sortedBy { it.position }
    val grouped =
        known.mapNotNull { category ->
            byCategory[category.id]?.let { EventTypeGroup(category.name, it.map { type -> EventTypeChoice(type.id, type.name) }) }
        }
    val ids = known.mapTo(mutableSetOf()) { it.id }
    val orphans = types.sortedBy { it.position }.filter { it.categoryId !in ids }.map { EventTypeChoice(it.id, it.name) }
    return if (orphans.isEmpty()) grouped else grouped + EventTypeGroup(null, orphans)
}

/** The name of a chosen type, or null when it is not (or no longer) listed. */
fun typeName(
    groups: List<EventTypeGroup>,
    typeId: String?,
): String? = groups.flatMap { it.types }.firstOrNull { it.id == typeId }?.name

const val UPCOMING = "upcoming"
const val PAST = "past"

/** Which filter sheet is open. */
enum class FilterSheet { Period, EventType }

/** What the timeline screen shows (data-model.md, "UI state"). */
data class ContactTimelineUiState(
    val contactName: String,
    val filter: TimelineFilter = TimelineFilter(),
    val list: TimelineListState = TimelineListState.Loading,
    val types: TypesState = TypesState.Loading,
    val loadingMore: Boolean = false,
    /** The next page failed: a "Try again" row ends the list. */
    val loadMoreError: AuthError? = null,
    val refreshing: Boolean = false,
    /** A pull to refresh failed: said once, then cleared. */
    val refreshError: AuthError? = null,
    /** A filter was chosen while the instance could not be reached: said once, the list kept. */
    val filterNeedsConnection: Boolean = false,
    val openSheet: FilterSheet? = null,
) {
    private val timeline: WholeTimeline? get() = (list as? TimelineListState.Loaded)?.timeline

    val sections: List<TimelineSection>
        get() = timeline?.let { timelineSections(it.events, it.slices, it.today) }.orEmpty()

    val periods: PeriodChoices
        get() = periodChoices(timeline?.slices.orEmpty())

    /** When the list shown is the copy, kept because the instance could not be reached; else null. */
    val staleSince: Long? get() = (list as? TimelineListState.Loaded)?.staleSince

    /** The list is shown from the copy and holds more than was kept: the rest needs the instance. */
    val moreNeedsConnection: Boolean get() = staleSince != null && timeline?.nextPage != null

    /** The list is loaded and holds nothing: which empty state to show. */
    val empty: TimelineEmpty?
        get() =
            when {
                timeline?.events?.isEmpty() != true -> null
                filter.isSet -> TimelineEmpty.NothingMatches
                else -> TimelineEmpty.NothingYet
            }
}

sealed interface TimelineListState {
    data object Loading : TimelineListState

    data class Loaded(
        val timeline: WholeTimeline,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : TimelineListState

    /** Deleted, moved out of the vault, or never there. */
    data object ContactNotFound : TimelineListState

    /** No copy to show: the error, with Try again. */
    data class Failed(
        val error: AuthError,
    ) : TimelineListState
}

/** The Event type choices: offered once loaded; unavailable offline or when they failed. */
sealed interface TypesState {
    data object Loading : TypesState

    data class Loaded(
        val groups: List<EventTypeGroup>,
    ) : TypesState

    data object Unavailable : TypesState
}

enum class TimelineEmpty { NothingYet, NothingMatches }
