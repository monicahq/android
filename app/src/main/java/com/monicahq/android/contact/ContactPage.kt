/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// What a contact's page holds, as six parts (plus the whole timeline's list) read and kept one by one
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

    /** The whole timeline screen's unfiltered list (specs/015-contact-timeline), not on the contact's page. */
    WholeTimeline("whole_timeline"),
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
    /** The parts of the name, to edit them; null in copies kept before they were read (specs/014). */
    val nameParts: ContactName? = null,
    /** The template version the contact follows, to tick it among the choices. */
    val structureVersionId: String? = null,
    /** The name is also written other ways, changed on the web only. */
    val otherNameWays: Boolean = false,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.Contact

    override fun withoutPhotos(): ContactPartContent = copy(avatarUrl = null)
}

/**
 * The parts of a contact's name as the instance keeps them (specs/014-contact-edit/data-model.md),
 * each empty when not set.
 */
@Serializable
data class ContactName(
    val prefix: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val lastName: String = "",
    val suffix: String = "",
    val nickname: String = "",
    val maidenName: String = "",
)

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
 * a type the app does not know still shows its label and text. Everything after [rows] is what the
 * instance adds so the field can be drawn by type (specs/011-contact-template-pages/data-model.md);
 * each is null when the instance does not send it, and always when the field is [isHidden].
 */
@Serializable
data class FieldShown(
    val id: String,
    val label: String,
    val type: String,
    /** The text the instance writes, shown as is; null when empty or hidden. */
    val value: String? = null,
    /** Sensitive, and the key may not read it. */
    val isHidden: Boolean = false,
    /** The rows of a repeating field; null for any other field. */
    val rows: List<FieldRow>? = null,
    /** False for a divider, a heading or a help text, which hold no value. */
    val holdsValue: Boolean = true,
    /** The help written for the field; the words of a help text. */
    val helpText: String? = null,
    /** The label a phone, email or address carries ("Mobile", "Home"). */
    val tag: String? = null,
    /** The raw number, address or url of a phone, email or url field, for links and quick actions. */
    val raw: String? = null,
    /** The answer of a boolean field; null when unanswered. */
    val isTrue: Boolean? = null,
    /** The labels picked in a multiple choice, in the list's order. */
    val choices: List<String>? = null,
    /** The lines of an address, as the web draws them. */
    val addressLines: List<String>? = null,
    /** What the reminder following a date does, in the instance's words. */
    val reminder: String? = null,
    /** Who or what a relation points to. */
    val record: LinkedRecord? = null,
    /** The file a file, image or avatar field holds. */
    val file: FieldFile? = null,
    /** The field has to hold a value (what editing needs: specs/016-contact-section-edit/data-model.md). */
    val isRequired: Boolean = false,
    /** The stored value in the shape the section's save takes back; null when empty. */
    val input: FieldInput? = null,
    /** What the field can take; null on an instance that does not say it yet. */
    val offer: FieldOffer? = null,
    /** The active reminder following a date, as the save takes it back. */
    val reminderInput: ReminderInput? = null,
)

/** A stored value as `Save a section of a contact` takes it back (the pages answer's `input`). */
@Serializable
data class FieldInput(
    /** A string, a number, a boolean, an array of ids, an address object or a record id. */
    val value: JsonElement? = null,
    val labelId: Long? = null,
    val labelWording: String? = null,
    val yearIsUnknown: Boolean = false,
    val monthIsUnknown: Boolean = false,
)

/** What a field can take, so its input can be built (the pages answer's `offer`, contracts/monica-api.md). */
@Serializable
data class FieldOffer(
    /** The choices of a select, radio or multiple choice, or the labels of an email, phone or address. */
    val items: List<OfferedItem> = emptyList(),
    val takesNewChoices: Boolean = false,
    val min: Double? = null,
    val max: Double? = null,
    /** Empty takes any kind; a type ending in a star takes the whole family (any picture). */
    val acceptedTypes: List<String> = emptyList(),
    /** Bytes. */
    val maxFileSize: Long? = null,
    val uploadsAvailable: Boolean = true,
    val relation: RelationTarget? = null,
    val minRows: Int? = null,
    val maxRows: Int? = null,
    /** The fields of a new row of a repeating field. */
    val fields: List<FieldShown> = emptyList(),
    val takesReminder: Boolean = false,
    val yearMayBeUnknown: Boolean = false,
)

@Serializable
data class OfferedItem(
    val id: Long,
    val label: String,
    /** False for an item switched off that the contact still holds. */
    val isActive: Boolean = true,
    /** The open label, which takes a wording typed beside it. */
    val takesWording: Boolean = false,
)

/** What a relation may name: contacts, or records of one kind ([entityTypeId]) or of any kind. */
@Serializable
data class RelationTarget(
    val kind: RecordKind,
    val entityTypeId: String? = null,
    val entityTypeName: String? = null,
)

/** A reminder following a date: `cadence` is once, weekly, monthly or yearly; [time] is `HH:mm`. */
@Serializable
data class ReminderInput(
    val cadence: String,
    val interval: Int = 1,
    val time: String = "09:00",
    val timezone: String? = null,
    val name: String? = null,
)

/** What a relation field points to: a contact of the vault, or another kind of record. */
@Serializable
data class LinkedRecord(
    val kind: RecordKind,
    val id: String,
    val name: String,
    val initials: String? = null,
    /** The instance's `avatar_colour`, drawn through [com.monicahq.android.vault.faceColour]. */
    val avatarColour: String? = null,
    /** A contact known only through the relation, with no page of their own. */
    val isPartial: Boolean = false,
    /** The name of the record's kind ("Organization"); null for a contact. */
    val entityType: String? = null,
)

@Serializable
enum class RecordKind { Contact, Entity, Unknown }

/** A file held by a field. [contentUrl] answers only to the session's token. */
@Serializable
data class FieldFile(
    val id: String,
    val name: String,
    val mimeType: String? = null,
    /** Bytes. */
    val size: Long? = null,
    val contentUrl: String? = null,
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

    override fun withoutPhotos(): ContactPartContent = copy(links = links.map { it.copy(other = it.other.copy(avatarUrl = null)) })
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
    /** The instance's `avatar_colour`, drawn through [com.monicahq.android.vault.faceColour]. */
    val avatarColour: String? = null,
    /** Where the photo is fetched; null without a photo, for a partial person, and always in the copy. */
    val avatarUrl: String? = null,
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

/**
 * A contact's whole timeline as loaded so far, unfiltered when kept offline
 * (specs/015-contact-timeline/data-model.md).
 */
@Serializable
@SerialName("whole_timeline")
data class WholeTimeline(
    /** Every row loaded so far, in the instance's order, each once. */
    val events: List<LifeEventShown>,
    /** The page to ask next; null when the list is complete. */
    val nextPage: Int?,
    /** How many life events the list holds in all. */
    val total: Int,
    /** The periods and their counts, in the instance's order. */
    val slices: List<TimelineSlice>,
    /** The instance's today, ISO date: a life event dated on or after it is upcoming. */
    val today: String,
) : ContactPartContent {
    override val part: ContactPart get() = ContactPart.WholeTimeline
}

/** One period of the timeline: `upcoming`, `past` or a four-digit year, and how many it holds. */
@Serializable
data class TimelineSlice(
    val slice: String,
    val count: Int,
) {
    val isYear: Boolean get() = slice.length == 4 && slice.all { it.isDigit() }
}
