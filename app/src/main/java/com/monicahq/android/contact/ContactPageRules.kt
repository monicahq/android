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

/** How many fields of [page] hold something: a value, a file, or at least one row. */
fun filledCount(page: TemplatePage): Int = page.sections.sumOf { section -> section.fields.count { it.isFilled() } }

private fun FieldShown.isFilled(): Boolean = value != null || fileName != null || !rows.isNullOrEmpty()

/** The tab to show: the one saved when it still exists, else Overview (research R8). */
fun selectedTab(
    saved: String?,
    tabs: List<ContactTab>,
): ContactTab = tabs.firstOrNull { it.key == saved } ?: ContactTab.Overview

/** What a field row draws. */
sealed interface FieldDisplay {
    /** The instance's text, line breaks kept. */
    data class Text(
        val text: String,
    ) : FieldDisplay

    data class File(
        val name: String,
    ) : FieldDisplay

    data class Rows(
        val rows: List<FieldRow>,
    ) : FieldDisplay

    /** Sensitive, and the key may not read it. */
    data object Hidden : FieldDisplay

    data object NotRecorded : FieldDisplay
}

/**
 * What [field] shows. Its type does not matter: the instance already wrote the value as the web
 * page shows it, so a type the app does not know still shows its text (research R3).
 */
fun fieldDisplay(field: FieldShown): FieldDisplay =
    when {
        field.isHidden -> FieldDisplay.Hidden
        !field.rows.isNullOrEmpty() -> FieldDisplay.Rows(field.rows)
        field.fileName != null -> FieldDisplay.File(field.fileName)
        field.value != null -> FieldDisplay.Text(field.value)
        else -> FieldDisplay.NotRecorded
    }

/** The first phone number and email address the contact holds, for the quick actions. */
data class Reach(
    val phone: String? = null,
    val email: String? = null,
)

/** The first visible phone and email of [pages], pages then sections then fields then rows, in order (research R5). */
fun reachableBy(pages: ContactPages?): Reach {
    val fields = pages?.pages.orEmpty().flatMap { page -> page.sections.flatMap { section -> section.fields.flatMap { it.withRows() } } }

    fun first(type: String) = fields.firstOrNull { it.type == type && !it.isHidden && it.reach != null }?.reach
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
