/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import com.monicahq.android.network.SentFile
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

/**
 * The parts of a contact's page, read from the instance and kept on the phone one part at a time
 * (specs/009-contact-page/contracts/contact-page.md). Reading changes nothing on the instance.
 *
 * The client is taken from [sessions] at each call and never kept, as in the other repositories.
 */
class ContactRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
    private val changes: ContactChanges = ContactChanges(),
    /** The faces kept in memory, forgotten when a photo changes. */
    private val avatars: AvatarRepository? = null,
) {
    /** The part kept on the phone, shown before (or instead of) the instance's answer. */
    suspend fun cachedPart(
        vaultId: String,
        contactId: String,
        part: ContactPart,
    ): Cached<ContactPartContent>? = offlineCopy.contacts.one(vaultId, contactId, part)

    /**
     * One part of the contact's page, from the instance, kept on the phone when it answers. A contact
     * the instance does not know answers [ApiResult.NotFound] and its kept parts are removed. Groups
     * answer [ApiResult.NotFound] when the instance has them switched off.
     */
    suspend fun part(
        vaultId: String,
        contactId: String,
        part: ContactPart,
    ): ApiResult<ContactPartContent> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val base = "/api/v1/vaults/$vaultId/contacts/$contactId"
        val result: ApiResult<ContactPartContent> =
            when (part) {
                ContactPart.Contact -> {
                    client.get(base) { json.decodeFromString(ContactDocument.serializer(), it).data.toHeader(client.avatarUrl(vaultId)) }
                }

                ContactPart.Pages -> {
                    client.get("$base/pages") { json.decodeFromString(PagesDocument.serializer(), it).toPages() }
                }

                ContactPart.Reminders -> {
                    reminders(client, base)
                }

                ContactPart.Relationships -> {
                    relationships(client, base, contactId, vaultId)
                }

                ContactPart.Groups -> {
                    client.get("$base/groups") { json.decodeFromString(MembershipList.serializer(), it).toGroups() }
                }

                ContactPart.Timeline -> {
                    client.get("/api/v1/vaults/$vaultId/life-events?contact=$contactId&slice=past&per_page=$TIMELINE_ROWS") {
                        json.decodeFromString(LifeEventList.serializer(), it).toTimeline(contactId)
                    }
                }

                // Read page by page by ContactTimelineRepository, never as one part.
                ContactPart.WholeTimeline -> {
                    return ApiResult.NotFound
                }
            }
        when {
            result is ApiResult.Success -> offlineCopy.contacts.replace(owner, vaultId, contactId, result.value, clock())
            result is ApiResult.NotFound && part == ContactPart.Contact -> offlineCopy.contacts.remove(owner, vaultId, contactId)
        }
        return result
    }

    /** The waiting dates, each with how often its reminder comes back (research R2). */
    private suspend fun reminders(
        client: ApiClient,
        base: String,
    ): ApiResult<ContactPartContent> {
        val dates =
            client.get(
                "$base/reminder-occurrences?per_page=$MAX_PER_PAGE",
            ) { json.decodeFromString(OccurrenceList.serializer(), it) }
        if (dates !is ApiResult.Success) return dates.failure()
        val rules = client.get("$base/reminders?per_page=$MAX_PER_PAGE") { json.decodeFromString(ReminderList.serializer(), it) }
        if (rules !is ApiResult.Success) return rules.failure()
        return ApiResult.Success(dates.value.toReminders(rules.value))
    }

    /** Every relationship and what each type behaves as, every page of both (research R4). */
    private suspend fun relationships(
        client: ApiClient,
        base: String,
        contactId: String,
        vaultId: String,
    ): ApiResult<ContactPartContent> {
        val links = allPages(client, "$base/relationships", RelationshipObject.serializer())
        if (links !is ApiResult.Success) return links.failure()
        val types = allPages(client, "/api/v1/relationship-types", RelationshipTypeObject.serializer())
        if (types !is ApiResult.Success) return types.failure()
        val behaviours = types.value.associate { it.id to behaviour(it.attributes?.systemBehavior) }
        return ApiResult.Success(
            ContactRelationships(
                contactId = contactId,
                links = links.value.mapNotNull { it.toLink(contactId, behaviours, client.avatarUrl(vaultId)) },
                total = links.value.size,
            ),
        )
    }

    /** Every item of a paged list, asked 100 at a time until the instance's total is reached. */
    private suspend fun <T> allPages(
        client: ApiClient,
        path: String,
        item: kotlinx.serialization.KSerializer<T>,
    ): ApiResult<List<T>> {
        val items = mutableListOf<T>()
        var page = 1
        while (true) {
            val separator = if ('?' in path) '&' else '?'
            val result =
                client.get("$path${separator}per_page=$MAX_PER_PAGE&page=$page") {
                    json.decodeFromString(PagedList.serializer(item), it)
                }
            if (result !is ApiResult.Success) return result.failure()
            items += result.value.data
            if (result.value.data.isEmpty() || items.size >= result.value.meta.total || page >= MAX_PAGES) return ApiResult.Success(items)
            page++
        }
    }

    /**
     * Adds a reminder written by hand about the contact (specs/010-add-contact-reminder/contracts/add-reminder.md).
     * Nothing is kept on the phone here: the Reminders part is read again once the instance accepted it.
     * Refusals come back as [ApiResult.Invalid].
     */
    suspend fun addReminder(
        vaultId: String,
        contactId: String,
        reminder: NewReminder,
    ): ApiResult<Unit> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body =
            buildJsonObject {
                put("name", reminder.name.trim())
                put("starts_on", reminder.startsOn.toString())
                put("cadence", reminder.repeat.cadence)
                put("interval", 1)
                put("time", reminder.time.format(HOURS_MINUTES))
                reminder.timezone?.let { put("timezone", it) }
            }
        return client.post("/api/v1/vaults/$vaultId/contacts/$contactId/reminders", body.toString()) { }
    }

    /**
     * Marks the contact as a favourite, or takes the mark off (specs/012-contact-favourite/contracts/favourite.md).
     * The instance answers the contact as it now reads: it is kept on the phone, and the vault is
     * said changed so the lists behind the page read it again. A contact the instance does not know
     * is removed from the phone. Nothing is kept otherwise.
     */
    suspend fun setFavourite(
        vaultId: String,
        contactId: String,
        favourite: Boolean,
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { put("favourite", favourite) }
        return keepHeader(owner, vaultId, contactId) {
            client.put("${base(vaultId, contactId)}/favourite", body.toString(), header(client, vaultId))
        }
    }

    /**
     * Changes the parts of the name in [changes], by API key, a null clearing one
     * (specs/014-contact-edit/contracts/api.md). The answer is kept as [setFavourite] does.
     */
    suspend fun updateName(
        vaultId: String,
        contactId: String,
        changes: Map<String, String?>,
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { changes.forEach { (key, value) -> put(key, value) } }
        return keepHeader(
            owner,
            vaultId,
            contactId,
        ) { client.put("${base(vaultId, contactId)}/name", body.toString(), header(client, vaultId)) }
    }

    /**
     * Sends the contact to the vault's trash. Gone already counts as done: either way every part kept
     * on the phone is removed and the vault is said changed. The Me contact is refused (422).
     */
    suspend fun delete(
        vaultId: String,
        contactId: String,
    ): ApiResult<Unit> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result =
            when (val answer = client.delete(base(vaultId, contactId))) {
                ApiResult.NotFound -> ApiResult.Success(Unit)
                else -> answer
            }
        if (result is ApiResult.Success) {
            offlineCopy.contacts.remove(owner, vaultId, contactId)
            changes.changed(vaultId)
        }
        return result
    }

    /**
     * Gives the contact [bytes] as their photo. The photo's address does not change, so the face kept
     * in [avatars] is forgotten. A 404 while the contact still reads means uploads are off (research R4).
     */
    suspend fun putPhoto(
        vaultId: String,
        contactId: String,
        bytes: ByteArray,
        mediaType: String,
    ): PhotoAnswer {
        val owner = owner() ?: return PhotoAnswer.Done(ApiResult.Discarded)
        val client = sessions.apiClient() ?: return PhotoAnswer.Done(ApiResult.Discarded)
        val file = SentFile(bytes, mediaType, "photo.${mediaType.substringAfter('/')}")
        val path = "${base(vaultId, contactId)}/avatar"
        val answer = client.postFile(path, "avatar", file, header(client, vaultId))
        if (answer == ApiResult.NotFound && client.get(base(vaultId, contactId)) { } is ApiResult.Success) {
            return PhotoAnswer.UploadsOff
        }
        val result = keepHeader(owner, vaultId, contactId) { answer }
        if (result is ApiResult.Success) avatars?.forget(client.avatarUrl(vaultId)(contactId))
        return PhotoAnswer.Done(result)
    }

    /**
     * Saves one section of the contact's page with what [changes] holds (specs/016-contact-section-edit,
     * contracts/monica-api.md §2): JSON, or a multipart `POST` with `_method=PUT` when a file is sent or
     * removed, [files] holding the picked files' bytes by form key. The answer is kept as [setFavourite]
     * does; the pages are read again by the contact's screen.
     */
    suspend fun saveSection(
        vaultId: String,
        contactId: String,
        sectionId: String,
        changes: SectionChanges,
        files: Map<String, SentFile> = emptyMap(),
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val path = "${base(vaultId, contactId)}/sections/$sectionId"
        return keepHeader(owner, vaultId, contactId) {
            if (changes.needsForm) {
                val fields = listOf("_method" to "PUT") + formParts(changes.body) + changes.removedFiles.map { it to "" }
                client.postForm(path, fields, files, header(client, vaultId))
            } else {
                client.put(path, changes.body.toString(), header(client, vaultId))
            }
        }
    }

    /** Every country an address can be in, as the instance names them; read for an address, never kept. */
    suspend fun countries(): ApiResult<List<Country>> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        return client.get("/api/v1/countries") { body ->
            json
                .decodeFromString(CountryList.serializer(), body)
                .data
                .mapNotNull { country -> Country(country.code ?: return@mapNotNull null, country.name ?: return@mapNotNull null) }
                .distinctBy { it.code }
        }
    }

    /** Takes the contact's photo off: they are drawn as their initials again. */
    suspend fun removePhoto(
        vaultId: String,
        contactId: String,
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result =
            keepHeader(owner, vaultId, contactId) { client.deleteFor("${base(vaultId, contactId)}/avatar", header(client, vaultId)) }
        if (result is ApiResult.Success) avatars?.forget(client.avatarUrl(vaultId)(contactId))
        return result
    }

    /** Makes the contact partial. The Me contact and archived ones are refused (422). */
    suspend fun setPartial(
        vaultId: String,
        contactId: String,
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body = buildJsonObject { put("partial", true) }
        return keepHeader(
            owner,
            vaultId,
            contactId,
        ) { client.put("${base(vaultId, contactId)}/partial", body.toString(), header(client, vaultId)) }
    }

    /** What moving the contact to [templateId] (at [versionId], else its published version) would do. */
    suspend fun previewTemplate(
        vaultId: String,
        contactId: String,
        templateId: String,
        versionId: String?,
    ): ApiResult<TemplatePreview> {
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val version = versionId?.let { "&structure_version_id=$it" }.orEmpty()
        return client.get("${base(vaultId, contactId)}/template-preview?template=$templateId$version") {
            json
                .decodeFromString(PreviewDocument.serializer(), it)
                .data.attributes
                .toPreview()
        }
    }

    /** Moves the contact to [templateId] at [versionId]; their pages are read again afterwards. */
    suspend fun changeTemplate(
        vaultId: String,
        contactId: String,
        templateId: String,
        versionId: String?,
    ): ApiResult<ContactHeader> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val body =
            buildJsonObject {
                put("template", templateId)
                versionId?.toLongOrNull()?.let { put("structure_version_id", it) }
            }
        return keepHeader(owner, vaultId, contactId) {
            client.put("${base(vaultId, contactId)}/template", body.toString(), header(client, vaultId))
        }
    }

    /**
     * Runs a change answering the contact as it now reads: the answer is kept on the phone and the
     * vault is said changed, so the lists behind the page read it again. A contact the instance does
     * not know is removed from the phone. Nothing is kept otherwise.
     */
    private suspend fun keepHeader(
        owner: Owner,
        vaultId: String,
        contactId: String,
        call: suspend () -> ApiResult<ContactHeader>,
    ): ApiResult<ContactHeader> {
        val result = call()
        when (result) {
            is ApiResult.Success -> {
                offlineCopy.contacts.replace(owner, vaultId, contactId, result.value, clock())
                changes.changed(vaultId)
            }

            ApiResult.NotFound -> {
                offlineCopy.contacts.remove(owner, vaultId, contactId)
            }

            else -> {}
        }
        return result
    }

    private fun base(
        vaultId: String,
        contactId: String,
    ) = "/api/v1/vaults/$vaultId/contacts/$contactId"

    private fun header(
        client: ApiClient,
        vaultId: String,
    ): (String) -> ContactHeader = { json.decodeFromString(ContactDocument.serializer(), it).data.toHeader(client.avatarUrl(vaultId)) }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** The hour a reminder is told at, as the API takes it: `09:00`. */
        val HOURS_MINUTES: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        /** The most the instance gives in one page. */
        const val MAX_PER_PAGE = 100

        /** A safety stop for a list that never ends. */
        const val MAX_PAGES = 50

        /** How many past life events the Timeline block shows. */
        const val TIMELINE_ROWS = 5
    }
}

/** What putting a photo came to. */
sealed interface PhotoAnswer {
    data class Done(
        val result: ApiResult<ContactHeader>,
    ) : PhotoAnswer

    /** The instance takes no files from this account for now. */
    data object UploadsOff : PhotoAnswer
}

/** A failed answer, typed for any part. Only called on what is not a [ApiResult.Success]. */
@Suppress("UNCHECKED_CAST")
private fun <T> ApiResult<*>.failure(): ApiResult<T> = this as ApiResult<T>

/** Where the photos of a vault's contacts are served: the address the API documents for a key. */
private fun ApiClient.avatarUrl(vaultId: String): (String) -> String = { id -> "$instanceUrl/api/v1/vaults/$vaultId/contacts/$id/avatar" }

// The instance's answers. A row missing what the screen needs is left out rather than failing the part.

@Serializable
private data class Meta(
    val total: Int = 0,
)

@Serializable
private data class PagedList<T>(
    val data: List<T> = emptyList(),
    val meta: Meta = Meta(),
)

@Serializable
private data class ContactDocument(
    val data: ContactObject,
)

@Serializable
private data class ContactObject(
    val id: String,
    val attributes: ContactAttributes = ContactAttributes(),
)

@Serializable
private data class ContactAttributes(
    val name: String? = null,
    val initials: String? = null,
    @SerialName("avatar_colour") val avatarColour: String? = null,
    /** Only whether it is null matters: the photo is fetched from the contact's avatar address. */
    val avatar: JsonElement? = null,
    @SerialName("is_favourite") val isFavourite: Boolean = false,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("is_partial") val isPartial: Boolean = false,
    @SerialName("is_me") val isMe: Boolean = false,
    val age: Int? = null,
    @SerialName("template_name") val templateName: String? = null,
    /** Seconds since 1970. */
    @SerialName("last_interaction_at") val lastInteractionAt: Long? = null,
    val prefix: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val suffix: String? = null,
    val nickname: String? = null,
    @SerialName("maiden_name") val maidenName: String? = null,
    /** A number on the instance; kept as text. */
    @SerialName("structure_version_id") val structureVersionId: JsonPrimitive? = null,
    @SerialName("name_representations") val nameRepresentations: List<JsonElement> = emptyList(),
)

private fun ContactObject.toHeader(avatarUrl: (String) -> String) =
    ContactHeader(
        id = id,
        name = attributes.name.orEmpty(),
        initials = attributes.initials,
        avatarColour = attributes.avatarColour,
        avatarUrl = if (attributes.avatar == null || attributes.avatar is JsonNull) null else avatarUrl(id),
        isFavourite = attributes.isFavourite,
        isArchived = attributes.isArchived,
        isPartial = attributes.isPartial,
        isMe = attributes.isMe,
        age = attributes.age,
        templateName = attributes.templateName,
        lastInTouchAt = attributes.lastInteractionAt?.let { TimeUnit.SECONDS.toMillis(it) },
        nameParts =
            ContactName(
                prefix = attributes.prefix.orEmpty(),
                firstName = attributes.firstName.orEmpty(),
                middleName = attributes.middleName.orEmpty(),
                lastName = attributes.lastName.orEmpty(),
                suffix = attributes.suffix.orEmpty(),
                nickname = attributes.nickname.orEmpty(),
                maidenName = attributes.maidenName.orEmpty(),
            ),
        structureVersionId = attributes.structureVersionId?.takeIf { it !is JsonNull }?.contentOrNull,
        otherNameWays = attributes.nameRepresentations.size > 1,
    )

@Serializable
private data class PreviewDocument(
    val data: PreviewObject,
)

@Serializable
private data class PreviewObject(
    val attributes: PreviewAttributes = PreviewAttributes(),
)

@Serializable
private data class PreviewAttributes(
    @SerialName("is_change") val isChange: Boolean = true,
    @SerialName("set_aside") val setAside: List<PreviewFieldObject> = emptyList(),
    @SerialName("brought_back") val broughtBack: List<PreviewFieldObject> = emptyList(),
    @SerialName("reminders_stopped") val remindersStopped: List<PreviewReminderObject> = emptyList(),
    @SerialName("reminders_restarted") val remindersRestarted: List<PreviewReminderObject> = emptyList(),
    @SerialName("hidden_count") val hiddenCount: Int = 0,
)

@Serializable
private data class PreviewFieldObject(
    val label: String? = null,
    val section: String? = null,
    val count: Int = 1,
)

@Serializable
private data class PreviewReminderObject(
    val label: String? = null,
)

private fun PreviewAttributes.toPreview() =
    TemplatePreview(
        isChange = isChange,
        setAside = setAside.mapNotNull { it.toField() },
        broughtBack = broughtBack.mapNotNull { it.toField() },
        remindersStopped = remindersStopped.mapNotNull { it.label },
        remindersRestarted = remindersRestarted.mapNotNull { it.label },
        hiddenCount = hiddenCount,
    )

private fun PreviewFieldObject.toField(): PreviewField? = label?.let { PreviewField(it, section.orEmpty(), count) }

@Serializable
private data class PagesDocument(
    val data: PagesObject,
)

@Serializable
private data class PagesObject(
    val attributes: PagesAttributes = PagesAttributes(),
)

@Serializable
private data class PagesAttributes(
    val pages: List<PageObject> = emptyList(),
)

@Serializable
private data class PageObject(
    val id: String? = null,
    val key: String? = null,
    val label: String? = null,
    val sections: List<SectionObject> = emptyList(),
)

@Serializable
private data class SectionObject(
    val id: String? = null,
    val title: String? = null,
    val fields: List<FieldObject> = emptyList(),
)

@Serializable
private data class FieldObject(
    val id: String? = null,
    val label: String? = null,
    val type: String? = null,
    @SerialName("is_hidden") val isHidden: Boolean = false,
    @SerialName("stores_value") val storesValue: Boolean = true,
    @SerialName("help_text") val helpText: String? = null,
    val value: String? = null,
    val input: JsonObject? = null,
    val choices: List<String>? = null,
    @SerialName("address_lines") val addressLines: List<String>? = null,
    val reminder: String? = null,
    val record: RecordObject? = null,
    val file: FileObject? = null,
    val rows: List<RowObject>? = null,
    @SerialName("is_required") val isRequired: Boolean = false,
    val offer: OfferObject? = null,
    @SerialName("reminder_input") val reminderInput: ReminderInputObject? = null,
)

@Serializable
private data class OfferObject(
    val items: List<OfferedItemObject> = emptyList(),
    @SerialName("takes_new_choices") val takesNewChoices: Boolean = false,
    val min: Double? = null,
    val max: Double? = null,
    @SerialName("accepted_mime_types") val acceptedMimeTypes: List<String> = emptyList(),
    @SerialName("max_file_size") val maxFileSize: Long? = null,
    @SerialName("uploads_available") val uploadsAvailable: Boolean? = null,
    val relation: RelationObject? = null,
    @SerialName("rows_min") val rowsMin: Int? = null,
    @SerialName("rows_max") val rowsMax: Int? = null,
    val fields: List<FieldObject>? = null,
    @SerialName("takes_reminder") val takesReminder: Boolean = false,
    @SerialName("year_may_be_unknown") val yearMayBeUnknown: Boolean = false,
)

@Serializable
private data class OfferedItemObject(
    val id: Long? = null,
    val label: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("takes_wording") val takesWording: Boolean = false,
)

@Serializable
private data class RelationObject(
    val target: String? = null,
    @SerialName("entity_type") val entityType: EntityTypeRef? = null,
)

@Serializable
private data class EntityTypeRef(
    val id: String? = null,
    val name: String? = null,
)

@Serializable
private data class ReminderInputObject(
    val cadence: String? = null,
    val interval: Int? = null,
    val time: String? = null,
    val timezone: String? = null,
    val name: String? = null,
)

@Serializable
private data class RecordObject(
    val type: String? = null,
    val id: String? = null,
    val name: String? = null,
    val initials: String? = null,
    @SerialName("avatar_colour") val avatarColour: String? = null,
    @SerialName("is_partial") val isPartial: Boolean? = null,
    @SerialName("entity_type") val entityType: String? = null,
)

@Serializable
private data class FileObject(
    val id: String? = null,
    val name: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    val size: Long? = null,
    val content: String? = null,
)

@Serializable
private data class RowObject(
    val id: JsonElement? = null,
    val fields: List<FieldObject> = emptyList(),
)

private fun PagesDocument.toPages() =
    ContactPages(
        data.attributes.pages.mapNotNull { page ->
            TemplatePage(
                id = page.id ?: return@mapNotNull null,
                key = page.key ?: page.id,
                label = page.label ?: return@mapNotNull null,
                sections =
                    page.sections.mapNotNull { section ->
                        PageSection(
                            id = section.id ?: return@mapNotNull null,
                            title = section.title.orEmpty(),
                            fields = section.fields.mapNotNull { it.toField() },
                        )
                    },
            )
        },
    )

/** The types whose raw string value is kept, for links and the quick actions (research R5). */
private val RAW_TYPES = setOf("phone", "email", "url")

private fun FieldObject.toField(): FieldShown? {
    val id = id ?: return null
    val label = label ?: return null
    val type = type ?: return null
    val base =
        FieldShown(
            id = id,
            label = label,
            type = type,
            isHidden = isHidden,
            holdsValue = storesValue,
            helpText = helpText,
            isRequired = isRequired,
        )
    // A field the key may not read carries nothing but its name.
    if (isHidden) return base
    val inputValue = input?.get("value") as? JsonPrimitive
    return base.copy(
        value = value,
        rows =
            rows?.mapNotNull { row ->
                val rowId = (row.id as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                FieldRow(rowId, row.fields.mapNotNull { it.toField() })
            },
        tag = (input?.get("label_wording") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
        raw = inputValue?.takeIf { it.isString && type in RAW_TYPES }?.contentOrNull?.takeIf { it.isNotBlank() },
        isTrue = inputValue?.takeIf { !it.isString && type == "boolean" }?.booleanOrNull,
        choices = choices?.takeIf { it.isNotEmpty() },
        addressLines = addressLines?.takeIf { it.isNotEmpty() },
        reminder = reminder?.takeIf { it.isNotBlank() },
        record = record?.toRecord(),
        file = file?.toFile(),
        input = input?.toInput(),
        offer = offer?.toOffer(),
        reminderInput =
            reminderInput?.cadence?.let {
                ReminderInput(it, reminderInput.interval ?: 1, reminderInput.time ?: "09:00", reminderInput.timezone, reminderInput.name)
            },
    )
}

private fun JsonObject.toInput(): FieldInput =
    FieldInput(
        value = get("value")?.takeIf { it !is JsonNull },
        labelId = (get("label_id") as? JsonPrimitive)?.longOrNull,
        labelWording = (get("label_wording") as? JsonPrimitive)?.contentOrNull,
        yearIsUnknown = (get("year_is_unknown") as? JsonPrimitive)?.booleanOrNull == true,
        monthIsUnknown = (get("month_is_unknown") as? JsonPrimitive)?.booleanOrNull == true,
    )

private fun OfferObject.toOffer(): FieldOffer =
    FieldOffer(
        items =
            items.mapNotNull { item ->
                OfferedItem(item.id ?: return@mapNotNull null, item.label.orEmpty(), item.isActive, item.takesWording)
            },
        takesNewChoices = takesNewChoices,
        min = min,
        max = max,
        acceptedTypes = acceptedMimeTypes,
        maxFileSize = maxFileSize,
        uploadsAvailable = uploadsAvailable != false,
        relation =
            relation?.let {
                when (it.target) {
                    "contact" -> RelationTarget(RecordKind.Contact)
                    "entity" -> RelationTarget(RecordKind.Entity, it.entityType?.id, it.entityType?.name)
                    else -> null
                }
            },
        minRows = rowsMin,
        maxRows = rowsMax,
        fields = fields.orEmpty().mapNotNull { it.toField() },
        takesReminder = takesReminder,
        yearMayBeUnknown = yearMayBeUnknown,
    )

private fun RecordObject.toRecord(): LinkedRecord? {
    val id = id ?: return null
    val name = name ?: return null
    val kind =
        when (type) {
            "contact" -> RecordKind.Contact
            "entity" -> RecordKind.Entity
            else -> RecordKind.Unknown
        }
    return LinkedRecord(kind, id, name, initials, avatarColour, isPartial == true, entityType)
}

private fun FileObject.toFile(): FieldFile? {
    val name = name ?: return null
    return FieldFile(id = id ?: name, name = name, mimeType = mimeType, size = size, contentUrl = content)
}

@Serializable
private data class OccurrenceList(
    val data: List<OccurrenceObject> = emptyList(),
)

@Serializable
private data class OccurrenceObject(
    val id: String? = null,
    val attributes: OccurrenceAttributes? = null,
    val links: OccurrenceLinks? = null,
)

@Serializable
private data class OccurrenceAttributes(
    val reminder: String? = null,
    val name: String? = null,
    val date: String? = null,
    val category: String? = null,
    val answer: String? = null,
    @SerialName("cancelled_reason") val cancelledReason: String? = null,
)

@Serializable
private data class OccurrenceLinks(
    val answer: String? = null,
)

@Serializable
private data class ReminderList(
    val data: List<ReminderObject> = emptyList(),
)

@Serializable
private data class ReminderObject(
    val id: String? = null,
    val attributes: ReminderAttributes? = null,
)

@Serializable
private data class ReminderAttributes(
    val cadence: String? = null,
    val interval: Int? = null,
)

private fun OccurrenceList.toReminders(rules: ReminderList): ContactReminders {
    val cadences =
        rules.data
            .mapNotNull { rule ->
                val id = rule.id ?: return@mapNotNull null
                val kind = cadenceKind(rule.attributes?.cadence) ?: return@mapNotNull null
                id to Cadence(kind, (rule.attributes?.interval ?: 1).coerceAtLeast(1))
            }.toMap()
    val dates =
        data.mapNotNull { occurrence ->
            val id = occurrence.id ?: return@mapNotNull null
            val attributes = occurrence.attributes ?: return@mapNotNull null
            // Only the dates still waiting for an answer (research R2).
            if (attributes.answer != null || attributes.cancelledReason != null) return@mapNotNull null
            val category = waitingCategory(attributes.category) ?: return@mapNotNull null
            ReminderDate(
                id = id,
                name = attributes.name ?: return@mapNotNull null,
                date = attributes.date?.takeIf { isIsoDate(it) } ?: return@mapNotNull null,
                category = category,
                cadence = attributes.reminder?.let { cadences[it] },
                canAnswer = occurrence.links?.answer != null,
            )
        }
    return ContactReminders(dates)
}

private fun waitingCategory(value: String?): AttentionCategory? =
    when (value) {
        "overdue" -> AttentionCategory.Overdue
        "today" -> AttentionCategory.Today
        "upcoming" -> AttentionCategory.Upcoming
        else -> null
    }

private fun cadenceKind(value: String?): CadenceKind? =
    when (value) {
        "once" -> CadenceKind.Once
        "weekly" -> CadenceKind.Weekly
        "monthly" -> CadenceKind.Monthly
        "yearly" -> CadenceKind.Yearly
        else -> null
    }

@Serializable
private data class RelationshipObject(
    val id: String? = null,
    val attributes: RelationshipAttributes? = null,
)

@Serializable
private data class RelationshipAttributes(
    @SerialName("relationship_type") val relationshipType: TypeRef? = null,
    val status: String? = null,
    @SerialName("contact_a") val contactA: PersonObject? = null,
    @SerialName("contact_b") val contactB: PersonObject? = null,
)

@Serializable
private data class TypeRef(
    val id: String? = null,
    val name: String? = null,
)

@Serializable
private data class PersonObject(
    val id: String? = null,
    val name: String? = null,
    @SerialName("is_partial") val isPartial: Boolean = false,
    val role: String? = null,
    @SerialName("avatar_colour") val avatarColour: String? = null,
    /** Only whether it is null matters: the photo is fetched from the contact's avatar address. */
    val avatar: JsonElement? = null,
)

@Serializable
private data class RelationshipTypeObject(
    val id: String = "",
    val attributes: RelationshipTypeAttributes? = null,
)

@Serializable
private data class RelationshipTypeAttributes(
    @SerialName("system_behavior") val systemBehavior: String? = null,
)

private fun behaviour(value: String?): Behaviour =
    when (value) {
        "genealogy_parentage" -> Behaviour.Parentage
        "romantic" -> Behaviour.Romantic
        else -> Behaviour.Other
    }

private fun RelationshipObject.toLink(
    contactId: String,
    behaviours: Map<String, Behaviour>,
    avatarUrl: (String) -> String,
): Link? {
    val id = id ?: return null
    val attributes = attributes ?: return null
    val type = attributes.relationshipType ?: return null
    val a = attributes.contactA ?: return null
    val b = attributes.contactB ?: return null
    val contactIsA =
        when (contactId) {
            a.id -> true
            b.id -> false
            else -> return null
        }
    val other = if (contactIsA) b else a
    val otherId = other.id ?: return null
    return Link(
        id = id,
        typeName = type.name.orEmpty(),
        behaviour = type.id?.let { behaviours[it] } ?: Behaviour.Other,
        isCurrent = attributes.status != "ended",
        contactIsA = contactIsA,
        other =
            LinkedPerson(
                id = otherId,
                name = other.name ?: return null,
                role = other.role,
                isPartial = other.isPartial,
                avatarColour = other.avatarColour,
                avatarUrl =
                    if (other.isPartial || other.avatar == null || other.avatar is JsonNull) null else avatarUrl(otherId),
            ),
    )
}

@Serializable
private data class MembershipList(
    val data: List<MembershipObject> = emptyList(),
)

@Serializable
private data class MembershipObject(
    val id: String? = null,
    val attributes: MembershipAttributes? = null,
)

@Serializable
private data class MembershipAttributes(
    val group: GroupRef? = null,
    val role: String? = null,
    @SerialName("joined_on") val joinedOn: String? = null,
    @SerialName("left_on") val leftOn: String? = null,
    @SerialName("is_current") val isCurrent: Boolean = true,
)

@Serializable
private data class GroupRef(
    val name: String? = null,
)

private fun MembershipList.toGroups() =
    ContactGroups(
        data.mapNotNull { membership ->
            val attributes = membership.attributes ?: return@mapNotNull null
            Membership(
                id = membership.id ?: return@mapNotNull null,
                groupName = attributes.group?.name ?: return@mapNotNull null,
                role = attributes.role,
                joinedOn = attributes.joinedOn?.takeIf { isIsoDate(it) },
                leftOn = attributes.leftOn?.takeIf { isIsoDate(it) },
                isCurrent = attributes.isCurrent,
            )
        },
    )

@Serializable
private data class LifeEventList(
    val data: List<LifeEventObject> = emptyList(),
    val meta: Meta = Meta(),
)

@Serializable
private data class LifeEventObject(
    val id: String? = null,
    val attributes: LifeEventAttributes? = null,
)

@Serializable
private data class LifeEventAttributes(
    val name: String? = null,
    @SerialName("happened_on") val happenedOn: String? = null,
    @SerialName("date_precision") val datePrecision: String? = null,
    val location: String? = null,
    val narrative: String? = null,
    val participants: List<ParticipantObject> = emptyList(),
)

@Serializable
private data class ParticipantObject(
    val id: String? = null,
    val name: String? = null,
)

private fun LifeEventList.toTimeline(contactId: String): ContactTimeline {
    val events = data.mapNotNull { it.toShown(contactId) }
    return ContactTimeline(events, total = maxOf(meta.total, events.size))
}

/** One page of `GET /vaults/{v}/life-events`, as rows of [contactId]'s timeline. */
internal class LifeEventPage(
    val events: List<LifeEventShown>,
    /** `meta.total`, or the rows read when it is lower. */
    val total: Int,
    /** How many life events the instance sent, rows left out included: none ends the list. */
    val received: Int,
)

/** Reads a page of life events; one missing its id, name or a valid date is left out. */
internal fun lifeEventPage(
    body: String,
    contactId: String,
): LifeEventPage {
    val list = lifeEventJson.decodeFromString(LifeEventList.serializer(), body)
    val events = list.data.mapNotNull { it.toShown(contactId) }
    return LifeEventPage(events, total = maxOf(list.meta.total, events.size), received = list.data.size)
}

private val lifeEventJson = Json { ignoreUnknownKeys = true }

private fun LifeEventObject.toShown(contactId: String): LifeEventShown? {
    val attributes = attributes ?: return null
    return LifeEventShown(
        id = id ?: return null,
        name = attributes.name ?: return null,
        happenedOn = attributes.happenedOn?.takeIf { isIsoDate(it) } ?: return null,
        precision = datePrecision(attributes.datePrecision),
        location = attributes.location?.takeIf { it.isNotBlank() },
        narrative = attributes.narrative?.takeIf { it.isNotBlank() },
        participants = attributes.participants.filter { it.id != contactId }.mapNotNull { it.name },
    )
}

private fun datePrecision(value: String?): DatePrecision =
    when (value) {
        "day" -> DatePrecision.Day
        "month" -> DatePrecision.Month
        "year" -> DatePrecision.Year
        "decade" -> DatePrecision.Decade
        else -> DatePrecision.Unknown
    }

private fun isIsoDate(value: String): Boolean = runCatching { java.time.LocalDate.parse(value) }.isSuccess

/** A country an address can be in. */
data class Country(
    /** Two letter ISO 3166 code. */
    val code: String,
    val name: String,
)

@Serializable
private data class CountryList(
    val data: List<CountryObject> = emptyList(),
)

@Serializable
private data class CountryObject(
    val code: String? = null,
    val name: String? = null,
)
