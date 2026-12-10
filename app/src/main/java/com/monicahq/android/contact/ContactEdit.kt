/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError

// What the edit screen of a contact shows, and the pure rules behind it
// (specs/014-contact-edit/data-model.md).

/** One part of the name, with the key the API takes and how long it may be typed. */
enum class NameField(
    val key: String,
    val maxLength: Int,
) {
    Prefix("prefix", SHORT_PART),
    FirstName("first_name", LONG_PART),
    MiddleName("middle_name", LONG_PART),
    LastName("last_name", LONG_PART),
    Suffix("suffix", SHORT_PART),
    Nickname("nickname", LONG_PART),
    MaidenName("maiden_name", LONG_PART),
    ;

    companion object {
        fun fromKey(key: String): NameField? = entries.firstOrNull { it.key == key }
    }
}

private const val SHORT_PART = 50
private const val LONG_PART = 255

/** The text of one part of the name. */
operator fun ContactName.get(field: NameField): String =
    when (field) {
        NameField.Prefix -> prefix
        NameField.FirstName -> firstName
        NameField.MiddleName -> middleName
        NameField.LastName -> lastName
        NameField.Suffix -> suffix
        NameField.Nickname -> nickname
        NameField.MaidenName -> maidenName
    }

/** The name with [field] set to [text], cut at the field's length as it is typed. */
fun ContactName.with(
    field: NameField,
    text: String,
): ContactName {
    val value = text.take(field.maxLength)
    return when (field) {
        NameField.Prefix -> copy(prefix = value)
        NameField.FirstName -> copy(firstName = value)
        NameField.MiddleName -> copy(middleName = value)
        NameField.LastName -> copy(lastName = value)
        NameField.Suffix -> copy(suffix = value)
        NameField.Nickname -> copy(nickname = value)
        NameField.MaidenName -> copy(maidenName = value)
    }
}

/**
 * What to send to change the name from [baseline]: only the parts whose trimmed text changed, by API
 * key, an emptied part as null so the instance clears it (research R3). Empty when nothing changed.
 */
fun ContactName.changesFrom(baseline: ContactName): Map<String, String?> =
    NameField.entries
        .filter { this[it].trim() != baseline[it].trim() }
        .associate { field -> field.key to this[field].trim().ifEmpty { null } }

/** What the edit screen shows. Each section changes only its own part (research R2). */
data class ContactEditUiState(
    val contact: EditContactState = EditContactState.Loading,
    val name: NameSection = NameSection(),
    val photo: PhotoSection = PhotoSection(),
    val template: TemplateSection = TemplateSection.Loading,
    val partial: PartialSection = PartialSection(),
    val deletion: DeletionSection = DeletionSection(),
    val dialog: EditDialog = EditDialog.None,
    /** The screen asked to close: back to the contact. */
    val closed: Boolean = false,
    /** The name of the contact just deleted: the app shows People. */
    val deleted: String? = null,
    /** Something changed on the instance: the contact's screen reads it again (research R8). */
    val edited: Boolean = false,
    /** Said once in a snackbar, then cleared with [ContactEditViewModel.doneShown]. */
    val done: EditDone? = null,
) {
    val header: ContactHeader? get() = (contact as? EditContactState.Ready)?.header

    /** Shown from the copy kept on the phone: since when. */
    val staleSince: Long? get() = (contact as? EditContactState.Ready)?.staleSince

    /** Writes need the instance: a screen shown from the copy says so in each section. */
    val offline: Boolean get() = staleSince != null

    /** Why the contact cannot become partial, or null when it can. */
    val partialRefusal: Refusal?
        get() =
            header?.let {
                when {
                    it.isMe -> Refusal.Me
                    it.isArchived -> Refusal.Archived
                    else -> null
                }
            }

    /** The partial section is for full contacts only. */
    val partialShown: Boolean get() = header?.isPartial == false

    /** Why the contact cannot be deleted, or null when it can. */
    val deletionRefusal: Refusal? get() = if (header?.isMe == true) Refusal.Me else null
}

sealed interface EditContactState {
    data object Loading : EditContactState

    data class Ready(
        val header: ContactHeader,
        /** Shown from the copy because the instance could not be reached: since when. */
        val staleSince: Long? = null,
    ) : EditContactState

    data object NotFound : EditContactState

    data class Failed(
        val error: AuthError,
    ) : EditContactState
}

/** A fixed reason an action is not offered, from resources. */
enum class Refusal { Me, Archived }

/** What a section says after a change that did not happen. */
sealed interface EditMessage {
    /** The instance's own words. */
    data class Refused(
        val text: String,
    ) : EditMessage

    data class Failed(
        val error: AuthError,
    ) : EditMessage
}

data class NameSection(
    val fields: ContactName = ContactName(),
    /** The name as the instance last answered it; null when the copy has no name parts. */
    val baseline: ContactName? = null,
    val saving: Boolean = false,
    val fieldErrors: Map<NameField, String> = emptyMap(),
    val message: EditMessage? = null,
) {
    /** The copy kept before name parts were read: the name can only be changed online. */
    val needsConnection: Boolean get() = baseline == null

    val changes: Map<String, String?> get() = baseline?.let { fields.changesFrom(it) }.orEmpty()
}

enum class PhotoWork { None, Uploading, Removing }

sealed interface PhotoMessage {
    data object TooBig : PhotoMessage

    data object WrongType : PhotoMessage

    data object NoCameraApp : PhotoMessage

    data object UploadsOff : PhotoMessage

    data object Saved : PhotoMessage

    data object Removed : PhotoMessage

    data class Refused(
        val text: String,
    ) : PhotoMessage

    data class Failed(
        val error: AuthError,
    ) : PhotoMessage
}

data class PhotoSection(
    val working: PhotoWork = PhotoWork.None,
    val message: PhotoMessage? = null,
    /** The contact's face, once fetched. */
    val avatar: Avatar? = null,
)

data class PartialSection(
    val working: Boolean = false,
    /** The contact has no relationship: the dialog says where they will be found. */
    val noRelationship: Boolean = false,
    val message: EditMessage? = null,
)

data class DeletionSection(
    val deleting: Boolean = false,
    val message: EditMessage? = null,
)

/** A change whose section goes away or reloads, so it is said in a snackbar. */
enum class EditDone { Partial, Template }

enum class EditDialog { None, Discard, RemovePhoto, MakePartial, Delete }

sealed interface TemplateSection {
    data object Loading : TemplateSection

    /** No other template nor version to move to. */
    data object Hidden : TemplateSection

    data class Failed(
        val error: AuthError,
    ) : TemplateSection

    data class Ready(
        val choices: List<TemplateChoice>,
        val chosen: TemplatePick? = null,
        val preview: PreviewState = PreviewState.None,
        val changing: Boolean = false,
        val message: EditMessage? = null,
        /** "Read more" opened. */
        val consequencesOpen: Boolean = false,
    ) : TemplateSection {
        val current: TemplateChoice? get() = choices.firstOrNull { choice -> choice.versions.any { it.isCurrent } }

        val chosenTemplate: TemplateChoice? get() = chosen?.let { pick -> choices.firstOrNull { it.id == pick.templateId } }

        val chosenVersion: TemplateVersionChoice?
            get() = chosen?.let { pick -> chosenTemplate?.versions?.firstOrNull { it.id == pick.versionId } }
    }
}

data class TemplatePick(
    val templateId: String,
    val versionId: String,
)

sealed interface PreviewState {
    data object None : PreviewState

    data object Loading : PreviewState

    data class Ready(
        val groups: List<PreviewGroup>,
        val hiddenCount: Int,
    ) : PreviewState

    data class Refused(
        val text: String,
    ) : PreviewState

    data class Failed(
        val error: AuthError,
    ) : PreviewState
}

/** A contact template that can be moved to, with its published versions (specs/014, research R6). */
data class ContactTemplate(
    val id: String,
    val name: String,
    /** Newest first. */
    val versions: List<PublishedVersion>,
)

data class PublishedVersion(
    val id: String,
    val number: Int,
    /** Milliseconds, or null. */
    val publishedAt: Long?,
)

data class TemplateChoice(
    val id: String,
    val name: String,
    /** Newest first. */
    val versions: List<TemplateVersionChoice>,
) {
    /** Several versions: each is named by its number. */
    val several: Boolean get() = versions.size > 1
}

data class TemplateVersionChoice(
    val id: String,
    val number: Int,
    val publishedAt: Long?,
    val isLatest: Boolean,
    val isCurrent: Boolean,
)

/**
 * The template choices of the section, or an empty list when there is nothing to move to: no
 * version but the one the contact already follows (data-model.md `TemplateChoice`).
 */
fun templateChoices(
    templates: List<ContactTemplate>,
    currentVersionId: String?,
): List<TemplateChoice> {
    val choices =
        templates
            .filter { it.versions.isNotEmpty() }
            .map { template ->
                TemplateChoice(
                    id = template.id,
                    name = template.name,
                    versions =
                        template.versions.mapIndexed { index, version ->
                            TemplateVersionChoice(
                                id = version.id,
                                number = version.number,
                                publishedAt = version.publishedAt,
                                isLatest = index == 0,
                                isCurrent = version.id == currentVersionId,
                            )
                        },
                )
            }
    val others = choices.sumOf { choice -> choice.versions.count { !it.isCurrent } }
    return if (others == 0) emptyList() else choices
}

/** What changing the template does to the contact, as the instance previews it. */
data class TemplatePreview(
    val isChange: Boolean,
    val setAside: List<PreviewField> = emptyList(),
    val broughtBack: List<PreviewField> = emptyList(),
    val remindersStopped: List<String> = emptyList(),
    val remindersRestarted: List<String> = emptyList(),
    val hiddenCount: Int = 0,
)

data class PreviewField(
    val label: String,
    val section: String,
    val count: Int,
)

enum class PreviewGroupKind { SetAside, BroughtBack, RemindersStopped, RemindersRestarted }

data class PreviewGroup(
    val kind: PreviewGroupKind,
    /** Fields of the first two groups; empty for reminders. */
    val fields: List<PreviewField> = emptyList(),
    /** Reminder names of the last two groups. */
    val reminders: List<String> = emptyList(),
)

/** The web's four headings, in its order, the empty ones left out. */
fun previewGroups(preview: TemplatePreview): List<PreviewGroup> =
    listOf(
        PreviewGroup(PreviewGroupKind.SetAside, fields = preview.setAside),
        PreviewGroup(PreviewGroupKind.BroughtBack, fields = preview.broughtBack),
        PreviewGroup(PreviewGroupKind.RemindersStopped, reminders = preview.remindersStopped),
        PreviewGroup(PreviewGroupKind.RemindersRestarted, reminders = preview.remindersRestarted),
    ).filter { it.fields.isNotEmpty() || it.reminders.isNotEmpty() }
