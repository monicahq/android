package com.monicahq.android.contact

import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// What a contact's page holds, as six parts read and kept one by one
// (specs/009-contact-page/data-model.md). Serializable: the offline copy keeps each part as JSON,
// without photo addresses.

/** The parts of a contact's page, each read from its own endpoints and kept as its own copy row. */
enum class ContactPart(
    /** How the offline copy names it. */
    val stored: String,
) {
    Contact("contact"),
    Pages("pages"),
    Reminders("reminders"),
    Relationships("relationships"),
    Groups("groups"),
    Timeline("timeline"),
}

/** One part of a contact's page, as the instance answered it. */
@Serializable
sealed interface ContactPartContent {
    val part: ContactPart

    /** The same part with no photo address, as the offline copy keeps it. */
    fun withoutPhotos(): ContactPartContent = this
}

/** Who the contact is: the top bar, the header and the facts the product imposes. */
@Serializable
@SerialName("contact")
data class ContactHeader(
    val id: String,
    val name: String,
    val initials: String? = null,
    /** The instance's `avatar_colour`, mapped to a palette pair by [faceColour] when drawn. */
    val avatarColour: String? = null,
    /** Where the photo is fetched; null without a photo, and always in the copy. */
    val avatarUrl: String? = null,
    val isFavourite: Boolean = false,
    val isArchived: Boolean = false,
    val isPartial: Boolean = false,
    val isMe: Boolean = false,
    /** Null when the birthday is unknown or sensitive. */
    val age: Int? = null,
    val templateName: String? = null,
    /** When they were last in touch, milliseconds; null when never. */
    val lastInTouchAt: Long? = null,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Contact

    override fun withoutPhotos(): ContactPartContent = copy(avatarUrl = null)
}

/** The pages of the contact's own template version, with what is written on them (research R3). */
@Serializable
@SerialName("pages")
data class ContactPages(
    val pages: List<TemplatePage>,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Pages
}

/** One page of the template: a tab between Overview and Relationships. */
@Serializable
data class TemplatePage(
    val id: String,
    val key: String,
    val label: String,
    val sections: List<PageSection>,
)

/** One block of a page. */
@Serializable
data class PageSection(
    val id: String,
    val title: String,
    val fields: List<FieldShown>,
)

/**
 * One field with what the contact holds in it. Its [type] is the instance's own word, kept as is so
 * a type the app does not know still shows its label and text.
 */
@Serializable
data class FieldShown(
    val id: String,
    val label: String,
    val type: String,
    /** The text the instance writes, shown as is; null when empty or hidden. */
    val value: String? = null,
    /** The raw number or address of a phone or email field (`input.value`), for the quick actions. */
    val reach: String? = null,
    /** Sensitive, and the key may not read it. */
    val isHidden: Boolean = false,
    /** The name of the file a file, image or avatar field holds. */
    val fileName: String? = null,
    /** The rows of a repeating field; null for any other field. */
    val rows: List<FieldRow>? = null,
)

/** One repetition of a repeating field. */
@Serializable
data class FieldRow(
    val id: String,
    val fields: List<FieldShown>,
)

/** The reminder dates still waiting: overdue, today and upcoming (research R2). */
@Serializable
@SerialName("reminders")
data class ContactReminders(
    val dates: List<ReminderDate>,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Reminders
}

@Serializable
data class ReminderDate(
    val id: String,
    val name: String,
    /** ISO date, `yyyy-MM-dd`. */
    val date: String,
    val category: AttentionCategory,
    /** How often its reminder comes back; null when the reminder is not listed. */
    val cadence: Cadence? = null,
    val canAnswer: Boolean = false,
)

@Serializable
data class Cadence(
    val kind: CadenceKind,
    val interval: Int = 1,
)

@Serializable
enum class CadenceKind { Once, Weekly, Monthly, Yearly }

/** Every relationship of the contact, with what the types behave as (research R4). */
@Serializable
@SerialName("relationships")
data class ContactRelationships(
    val contactId: String,
    val links: List<Link>,
    val total: Int,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Relationships
}

@Serializable
data class Link(
    val id: String,
    val typeName: String,
    val behaviour: Behaviour,
    val isCurrent: Boolean,
    /** The contact holds role_a: for a parentage type, they are the parent. */
    val contactIsA: Boolean,
    val other: LinkedPerson,
)

/** What a relationship type feeds on the web: the family tree, romantic history, or nothing. */
@Serializable
enum class Behaviour { Parentage, Romantic, Other }

@Serializable
data class LinkedPerson(
    val id: String,
    val name: String,
    val role: String? = null,
    /** Somebody known only through the relationship, with no page of their own. */
    val isPartial: Boolean = false,
)

@Serializable
@SerialName("groups")
data class ContactGroups(
    val memberships: List<Membership>,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Groups
}

@Serializable
data class Membership(
    val id: String,
    val groupName: String,
    val role: String? = null,
    /** ISO dates, `yyyy-MM-dd`, or null when not said. */
    val joinedOn: String? = null,
    val leftOn: String? = null,
    val isCurrent: Boolean = true,
)

/** The latest past life events of the contact. */
@Serializable
@SerialName("timeline")
data class ContactTimeline(
    val events: List<LifeEventShown>,
    /** How many past life events the contact has in all. */
    val total: Int,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Timeline
}

@Serializable
data class LifeEventShown(
    val id: String,
    val name: String,
    /** ISO date, `yyyy-MM-dd`. */
    val happenedOn: String,
    val precision: DatePrecision,
    val location: String? = null,
    val narrative: String? = null,
    /** Who else took part, in order, without the contact. */
    val participants: List<String> = emptyList(),
)
