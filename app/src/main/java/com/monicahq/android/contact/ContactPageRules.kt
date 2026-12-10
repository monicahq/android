/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.vault.AttentionCategory

// What the contact page decides, as pure functions so it is tested without a screen
// (specs/009-contact-page/data-model.md, "Pure functions").

/** A tab of the contact page: Overview, a page of the contact's template, or Relationships. */
sealed interface ContactTab {
    /** How the tab is saved and found again: [OVERVIEW], a page id, or [RELATIONSHIPS]. */
    val key: String

    /** What the tab shows beside its label; null for none. */
    val count: Int?

    data object Overview : ContactTab {
        override val key: String get() = OVERVIEW
        override val count: Int? get() = null
    }

    data class Page(
        val page: TemplatePage,
        override val count: Int?,
    ) : ContactTab {
        override val key: String get() = page.id
    }

    data class Relationships(
        override val count: Int?,
    ) : ContactTab {
        override val key: String get() = RELATIONSHIPS
    }

    companion object {
        const val OVERVIEW = "overview"
        const val RELATIONSHIPS = "relationships"
    }
}

/**
 * The tabs as the web lists them: Overview, then the pages of the contact's own template in its
 * order, then Relationships. A count of zero, or one not known yet, shows none.
 */
fun tabs(
    pages: ContactPages?,
    relationshipsTotal: Int?,
): List<ContactTab> =
    buildList {
        add(ContactTab.Overview)
        pages?.pages?.forEach { add(ContactTab.Page(it, filledCount(it).takeIf { count -> count > 0 })) }
        add(ContactTab.Relationships(relationshipsTotal?.takeIf { it > 0 }))
    }

/** How many fields of [page] hold something: a value, a file, or at least one row. Layout fields never count. */
fun filledCount(page: TemplatePage): Int = page.sections.sumOf { section -> section.fields.count { it.isFilled() } }

private fun FieldShown.isFilled(): Boolean = holdsValue && (value != null || file != null || !rows.isNullOrEmpty())

/** The tab to show: the one saved when it still exists, else Overview (research R8). */
fun selectedTab(
    saved: String?,
    tabs: List<ContactTab>,
): ContactTab = tabs.firstOrNull { it.key == saved } ?: ContactTab.Overview

/** What a field row draws, by type (specs/011-contact-template-pages/data-model.md, "FieldDisplay"). */
sealed interface FieldDisplay {
    /** The instance's text, line breaks kept: text, choices, numbers, dates, and any unknown type. */
    data class Text(
        val text: String,
    ) : FieldDisplay

    /** A long text, its line breaks kept. */
    data class Paragraph(
        val text: String,
    ) : FieldDisplay

    data class YesNo(
        val isYes: Boolean,
    ) : FieldDisplay

    /** A phone, an email or a web address, opened by [uri]. */
    data class Link(
        val kind: LinkKind,
        val text: String,
        val uri: String,
    ) : FieldDisplay

    data class Chips(
        val choices: List<String>,
    ) : FieldDisplay

    /** An address on its lines, opened in a maps app by [uri]. */
    data class Address(
        val lines: List<String>,
        val uri: String,
    ) : FieldDisplay

    /** Who or what a relation points to; [contactToOpen] is the contact page it opens, if any. */
    data class Relation(
        val record: LinkedRecord,
        val contactToOpen: String?,
    ) : FieldDisplay

    data class File(
        val file: FieldFile,
        val extension: String?,
    ) : FieldDisplay

    /** An image or avatar, fetched from [file]'s content address. */
    data class Picture(
        val file: FieldFile,
    ) : FieldDisplay

    data class Rows(
        val rows: List<FieldRow>,
    ) : FieldDisplay

    data class Heading(
        val text: String,
    ) : FieldDisplay

    data class Help(
        val text: String,
    ) : FieldDisplay

    data object Divider : FieldDisplay

    /** Sensitive, and the key may not read it. */
    data object Hidden : FieldDisplay

    data object NotRecorded : FieldDisplay
}

/** What a [FieldDisplay.Link] opens. */
enum class LinkKind { Phone, Email, Url }

private val LINK_KINDS = mapOf("phone" to LinkKind.Phone, "email" to LinkKind.Email, "url" to LinkKind.Url)
private val PICTURE_TYPES = setOf("image", "avatar")

/**
 * What [field] shows (research R6). Each drawing needs the data the instance adds for its type; when
 * that data is missing (an instance without it, a type the app does not know), the field shows the
 * text the instance writes, as before, so nothing is invented and nothing breaks.
 */
fun fieldDisplay(field: FieldShown): FieldDisplay {
    val file = field.file
    val record = field.record
    val linkKind = LINK_KINDS[field.type]
    val linkTarget = field.raw?.let { linkUri(field.type, it) }
    return when {
        field.isHidden -> {
            FieldDisplay.Hidden
        }

        !field.holdsValue -> {
            layoutDisplay(field)
        }

        !field.rows.isNullOrEmpty() -> {
            FieldDisplay.Rows(field.rows)
        }

        file != null && field.type in PICTURE_TYPES && file.contentUrl != null -> {
            FieldDisplay.Picture(file)
        }

        file != null -> {
            FieldDisplay.File(file, fileExtension(file.name))
        }

        record != null && field.type == "relation" -> {
            FieldDisplay.Relation(record, contactToOpen(record))
        }

        !field.choices.isNullOrEmpty() && field.type == "multiselect" -> {
            FieldDisplay.Chips(field.choices)
        }

        !field.addressLines.isNullOrEmpty() && field.type == "address" -> {
            FieldDisplay.Address(
                field.addressLines,
                mapUri(field.addressLines),
            )
        }

        linkKind != null && linkTarget != null -> {
            FieldDisplay.Link(linkKind, field.value ?: field.raw, linkTarget)
        }

        field.isTrue != null && field.type == "boolean" -> {
            FieldDisplay.YesNo(field.isTrue)
        }

        field.value != null && field.type == "textarea" -> {
            FieldDisplay.Paragraph(field.value)
        }

        field.value != null -> {
            FieldDisplay.Text(field.value)
        }

        else -> {
            FieldDisplay.NotRecorded
        }
    }
}

private fun layoutDisplay(field: FieldShown): FieldDisplay =
    when (field.type) {
        "heading" -> FieldDisplay.Heading(field.label)
        "help" -> FieldDisplay.Help(field.helpText?.takeIf { it.isNotBlank() } ?: field.label)
        else -> FieldDisplay.Divider
    }

/**
 * The address a phone, email or url field opens. A web address with no scheme is taken as https;
 * any scheme but http and https is refused, so a value can never launch something else.
 */
fun linkUri(
    type: String,
    raw: String,
): String? {
    val value = raw.trim()
    if (value.isEmpty()) return null
    return when (type) {
        "phone" -> "tel:${encode(value)}"
        "email" -> "mailto:${encode(value, keep = "@")}"
        "url" -> webAddress(value)
        else -> null
    }
}

// A scheme, unless what follows the colon is a port ("example.com:8080").
private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\\d)")

private fun webAddress(value: String): String? {
    if (value.any { it.isWhitespace() }) return null
    val scheme = SCHEME.find(value)?.value?.lowercase()
    return when {
        scheme == null -> "https://$value"
        scheme == "http:" || scheme == "https:" -> value
        else -> null
    }
}

/** The address a maps app opens on [lines], by query (`geo:0,0?q=`). */
fun mapUri(lines: List<String>): String = "geo:0,0?q=${encode(lines.joinToString(", "))}"

/** The extension shown on a file's tile, upper case: up to four letters or digits, else none. */
fun fileExtension(name: String): String? {
    val dot = name.lastIndexOf('.')
    if (dot <= 0 || dot == name.lastIndex) return null
    val extension = name.substring(dot + 1)
    return extension.takeIf { it.length <= 4 && it.all { char -> char.isLetterOrDigit() } }?.uppercase()
}

/** The contact page a relation opens: a contact of the vault with a page of its own, else none. */
fun contactToOpen(record: LinkedRecord): String? = record.id.takeIf { record.kind == RecordKind.Contact && !record.isPartial }

/** A row of a repeating field as a card: its first filled answer as title, the others below it. */
data class RowCard(
    val title: FieldShown?,
    val others: List<FieldShown>,
)

fun rowCard(row: FieldRow): RowCard {
    val title =
        row.fields.firstOrNull {
            it.holdsValue && fieldDisplay(it) !is FieldDisplay.NotRecorded &&
                fieldDisplay(it) !is FieldDisplay.Hidden
        }
    return RowCard(title, row.fields.filter { it !== title })
}

/** The content addresses of the pictures [page] shows, rows included, each once. */
fun picturesOf(page: TemplatePage): List<String> = pictureFiles(page).mapNotNull { it.contentUrl }.distinct()

/** The files of the pictures [page] shows, rows included, in order. */
fun pictureFiles(page: TemplatePage): List<FieldFile> =
    page.sections
        .flatMap { section -> section.fields.flatMap { it.withRows() } }
        .mapNotNull { (fieldDisplay(it) as? FieldDisplay.Picture)?.file }

/** The first phone number and email address the contact holds, for the quick actions. */
data class Reach(
    val phone: String? = null,
    val email: String? = null,
)

/** The first visible phone and email of [pages], pages then sections then fields then rows, in order (research R5). */
fun reachableBy(pages: ContactPages?): Reach {
    val fields = pages?.pages.orEmpty().flatMap { page -> page.sections.flatMap { section -> section.fields.flatMap { it.withRows() } } }

    fun first(type: String) = fields.firstOrNull { it.type == type && !it.isHidden && !it.raw.isNullOrBlank() }?.raw
    return Reach(phone = first("phone"), email = first("email"))
}

private fun FieldShown.withRows(): List<FieldShown> = listOf(this) + rows.orEmpty().flatMap { row -> row.fields.flatMap { it.withRows() } }

/** What a quick action hands to the phone's own app. */
enum class QuickAction { Call, Message, Email }

/** Call and Message with a phone, Email with an email address, in that order. */
fun quickActions(reach: Reach): List<QuickAction> =
    buildList {
        if (reach.phone != null) addAll(listOf(QuickAction.Call, QuickAction.Message))
        if (reach.email != null) add(QuickAction.Email)
    }

/** The address the phone's app is opened with, or null when the contact holds nothing for it. */
fun actionUri(
    action: QuickAction,
    reach: Reach,
): String? =
    when (action) {
        QuickAction.Call -> reach.phone?.let { "tel:${encode(it)}" }
        QuickAction.Message -> reach.phone?.let { "smsto:${encode(it)}" }
        QuickAction.Email -> reach.email?.let { "mailto:${encode(it, keep = "@")}" }
    }

/** Percent-encodes everything but letters, digits, `-._~` and [keep]. */
private fun encode(
    value: String,
    keep: String = "",
): String =
    buildString {
        value.trim().toByteArray(Charsets.UTF_8).forEach { byte ->
            val char = (byte.toInt() and 0xFF).toChar()
            if ((char.isLetterOrDigit() && char.code < 128) || char in "-._~" || char in keep) {
                append(char)
            } else {
                append('%').append("%02X".format(byte.toInt() and 0xFF))
            }
        }
    }

/** The web's reminder filters on the contact page (`ContactRemindersViewModel::filters`). */
enum class ReminderFilter(
    /** How the saved state names it. */
    val stored: String,
) {
    All("all"),
    Overdue("overdue"),
    Today("today"),
    Upcoming("upcoming"),
    ;

    companion object {
        fun fromStored(value: String?): ReminderFilter = entries.firstOrNull { it.stored == value } ?: All
    }
}

private fun ReminderFilter.holds(category: AttentionCategory): Boolean =
    when (this) {
        ReminderFilter.All -> true
        ReminderFilter.Overdue -> category == AttentionCategory.Overdue
        ReminderFilter.Today -> category == AttentionCategory.Today
        ReminderFilter.Upcoming -> category == AttentionCategory.Upcoming
    }

/** The dates [filter] shows: overdue, then today, then upcoming, each earliest first. */
fun remindersShown(
    dates: List<ReminderDate>,
    filter: ReminderFilter,
): List<ReminderDate> = dates.filter { filter.holds(it.category) }.sortedWith(compareBy({ it.category.ordinal }, { it.date }))

/** How many dates each chip holds. */
fun reminderCounts(dates: List<ReminderDate>): Map<ReminderFilter, Int> =
    ReminderFilter.entries.associateWith { filter -> dates.count { filter.holds(it.category) } }

/** The dates waiting for an answer now: overdue and today (the Reminders fact). */
fun awaitingAnswer(dates: List<ReminderDate>): Int =
    dates.count { it.category == AttentionCategory.Overdue || it.category == AttentionCategory.Today }

/** The web's Immediate family block: parents, children and current partners (`ImmediateFamilyBlock`). */
data class ImmediateFamily(
    val parents: List<LinkedPerson>,
    val children: List<LinkedPerson>,
    val partners: List<LinkedPerson>,
) {
    val isEmpty: Boolean get() = parents.isEmpty() && children.isEmpty() && partners.isEmpty()
}

/**
 * Who is in the contact's immediate family, as the web's scopes find them (research R4): through a
 * parentage type the contact holds role_b of (a parent) or role_a of (a child), and through a
 * current romantic one. The instance's order is kept.
 */
fun immediateFamily(relationships: ContactRelationships): ImmediateFamily {
    val links = relationships.links
    return ImmediateFamily(
        parents = links.filter { it.behaviour == Behaviour.Parentage && !it.contactIsA }.map { it.other },
        children = links.filter { it.behaviour == Behaviour.Parentage && it.contactIsA }.map { it.other },
        partners = links.filter { it.behaviour == Behaviour.Romantic && it.isCurrent }.map { it.other },
    )
}

/** Every relationship grouped under its type's name, the groups in the order they first appear. */
fun relationshipGroups(relationships: ContactRelationships): List<Pair<String, List<Link>>> =
    relationships.links.groupBy { it.typeName }.toList()

/** The life events of one year. */
data class TimelineYear(
    val year: Int,
    val events: List<LifeEventShown>,
)

/** The life events by year, newest year first, each year keeping the instance's order. */
fun timelineYears(events: List<LifeEventShown>): List<TimelineYear> =
    events
        .groupBy { it.happenedOn.take(4).toIntOrNull() ?: 0 }
        .map { (year, inYear) -> TimelineYear(year, inYear) }
        .sortedByDescending { it.year }

/** What the line under a group's name says about when the contact was in it. */
sealed interface MembershipSpan {
    data class Since(
        val date: String,
    ) : MembershipSpan

    data class Between(
        val from: String,
        val to: String,
    ) : MembershipSpan

    data class Until(
        val date: String,
    ) : MembershipSpan

    data object None : MembershipSpan
}

fun membershipSpan(membership: Membership): MembershipSpan {
    val joined = membership.joinedOn
    val left = membership.leftOn
    return when {
        joined != null && left != null -> MembershipSpan.Between(joined, left)
        left != null -> MembershipSpan.Until(left)
        joined != null -> MembershipSpan.Since(joined)
        else -> MembershipSpan.None
    }
}
