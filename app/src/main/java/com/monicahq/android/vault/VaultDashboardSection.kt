/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The sections of a vault's dashboard, in the order the screen shows them, as on the web. */
enum class SectionKind(
    /** How the offline copy names it. */
    val stored: String,
) {
    Timeline("timeline"),
    Attention("attention"),
    Favourites("favourites"),
    Recent("recent"),
}

/**
 * What one section of the dashboard holds: the instance's count and the first rows, in the
 * instance's order (specs/006-vault-detail/data-model.md). Serializable: the offline copy keeps it
 * as JSON, without photo addresses.
 */
@Serializable
sealed interface SectionContent {
    /** How many items the section holds in all; never fewer than [rows]. */
    val total: Int

    val rows: List<Any>

    val kind: SectionKind

    /** The same section with no photo address, as the offline copy keeps it. */
    fun withoutPhotos(): SectionContent

    companion object {
        /** The most rows a card shows, as in the design. */
        const val ROWS_SHOWN = 3

        /** The most contacts Recently viewed lists, as on the web (`RECENTLY_VIEWED_SHOWN`). */
        const val RECENT_MAX = 5
    }
}

@Serializable
@SerialName("timeline")
data class TimelineSection(
    override val total: Int,
    override val rows: List<TimelineEntry>,
) : SectionContent {
    override val kind: SectionKind get() = SectionKind.Timeline

    override fun withoutPhotos(): SectionContent = this
}

@Serializable
@SerialName("attention")
data class AttentionSection(
    override val total: Int,
    override val rows: List<AttentionDate>,
) : SectionContent {
    override val kind: SectionKind get() = SectionKind.Attention

    override fun withoutPhotos(): SectionContent = this
}

@Serializable
@SerialName("favourites")
data class FavouritesSection(
    override val total: Int,
    override val rows: List<PersonRow>,
) : SectionContent {
    override val kind: SectionKind get() = SectionKind.Favourites

    override fun withoutPhotos(): SectionContent = copy(rows = rows.map { it.copy(avatarUrl = null) })
}

@Serializable
@SerialName("recent")
data class RecentSection(
    override val total: Int,
    override val rows: List<PersonRow>,
) : SectionContent {
    override val kind: SectionKind get() = SectionKind.Recent

    override fun withoutPhotos(): SectionContent = copy(rows = rows.map { it.copy(avatarUrl = null) })
}

/** A past life event of the vault. */
@Serializable
data class TimelineEntry(
    val id: String,
    /** Its title, or its type's name. */
    val name: String,
    /** Who took part, in the instance's order. */
    val participants: List<String>,
    /** ISO date, `yyyy-MM-dd`. A string so the copy needs no date serializer. */
    val happenedOn: String,
    val precision: DatePrecision,
)

/** How precisely a life event's day is known. Below [Day], the date holds the first day of the period. */
@Serializable
enum class DatePrecision { Day, Month, Year, Decade, Unknown }

/** A reminder date: overdue, today, or in the next seven days. */
@Serializable
data class AttentionDate(
    /** Null for a date too far off to have been generated yet. */
    val id: String?,
    /** What the reminder says. */
    val name: String,
    /** Who or what it is about; null once that record is gone. */
    val subject: Subject?,
    /** ISO date, `yyyy-MM-dd`. */
    val date: String,
    val category: AttentionCategory,
)

@Serializable
enum class AttentionCategory { Overdue, Today, Upcoming }

@Serializable
data class Subject(
    val type: SubjectType,
    val id: String,
    val name: String,
)

@Serializable
enum class SubjectType { Contact, Group, Entity }

/** A contact shown in Favourite people or Recently viewed. */
@Serializable
data class PersonRow(
    val id: String,
    val name: String,
    /** The address of its small photo, answering only to the session. Null without one, and always in the copy. */
    val avatarUrl: String? = null,
    /** When its page was last viewed (milliseconds); set in Recently viewed only. */
    val viewedAt: Long? = null,
)
