/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.AuthError
import com.monicahq.android.network.ApiResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.math.BigDecimal

// Editing one section of a contact's page (specs/016-contact-section-edit/data-model.md, "Editing").
// Everything here is pure: what each field's input holds, what changed, what is sent, what is checked
// before sending, and where the instance's refusals go. The view model only calls it.

/** Where a field sits: at the top of the section, or as [childId] of row [row] of a repeating field. */
@Serializable
data class FieldPath(
    val fieldId: String,
    val row: Int? = null,
    val childId: String? = null,
)

/** Why a field shows without an input. */
enum class ReadOnlyReason {
    /** Sensitive, and the key may not read it. */
    Hidden,

    /** The instance takes no value for it in a section (an avatar), or the app does not know its type. */
    NotHere,

    /** The instance does not say what it offers yet (research R11). */
    OnTheWeb,
}

/** One field of the section, in template order. */
sealed interface DraftItem {
    val field: FieldShown

    /** A heading, a help text or a divider. */
    data class Layout(
        override val field: FieldShown,
    ) : DraftItem

    data class ReadOnly(
        override val field: FieldShown,
        val reason: ReadOnlyReason,
    ) : DraftItem

    /** Its input is the [SectionDraft.values] entry of its id. */
    data class Editable(
        override val field: FieldShown,
    ) : DraftItem
}

/** The time a reminder rings and how often, as the web's box under a date offers it. */
@Serializable
data class ReminderDraft(
    val on: Boolean = false,
    val cadence: String = "yearly",
    val interval: Int = 1,
    /** `HH:mm`. */
    val time: String = "09:00",
)

/** A file picked on the phone, read again when the section is saved. */
@Serializable
data class PickedFile(
    val uri: String,
    val name: String,
    val mediaType: String,
    /** Bytes. */
    val size: Long,
)

/** One row of a repeating field: its id when it is stored, and the inputs of its fields. */
@Serializable
data class RowDraft(
    val id: String? = null,
    val values: Map<String, FieldDraft> = emptyMap(),
)

/** The input of one field, by kind. Serializable so typed values survive process death (research R4). */
@Serializable
sealed interface FieldDraft {
    @Serializable
    @SerialName("text")
    data class Text(
        val text: String = "",
    ) : FieldDraft

    /** An email or phone with a label list. [labelId] picks the label; [wording] goes with the open one. */
    @Serializable
    @SerialName("labelled")
    data class Labelled(
        val text: String = "",
        val labelId: Long? = null,
        val wording: String = "",
    ) : FieldDraft

    @Serializable
    @SerialName("number")
    data class Number(
        val text: String = "",
    ) : FieldDraft

    @Serializable
    @SerialName("duration")
    data class Duration(
        val hours: String = "",
        val minutes: String = "",
    ) : FieldDraft

    @Serializable
    @SerialName("yes_no")
    data class YesNo(
        val answer: Boolean? = null,
    ) : FieldDraft

    @Serializable
    @SerialName("choice")
    data class Choice(
        val itemId: Long? = null,
    ) : FieldDraft

    @Serializable
    @SerialName("choices")
    data class Choices(
        val itemIds: List<Long> = emptyList(),
        val newChoices: List<String> = emptyList(),
    ) : FieldDraft

    /** [parts] by the API's names (street, extended, po_box, city, region, postal_code). */
    @Serializable
    @SerialName("address")
    data class Address(
        val parts: Map<String, String> = emptyMap(),
        /** A two letter code, or empty for none. */
        val countryCode: String = "",
        /** A place that is not on the list, written as typed. */
        val countryName: String = "",
        val labelId: Long? = null,
        val wording: String = "",
    ) : FieldDraft

    /** [date] is `yyyy-MM-dd`, or empty. */
    @Serializable
    @SerialName("date")
    data class Date(
        val date: String = "",
        val yearUnknown: Boolean = false,
        val monthUnknown: Boolean = false,
        val reminder: ReminderDraft = ReminderDraft(),
    ) : FieldDraft

    @Serializable
    @SerialName("relation")
    data class Relation(
        val record: LinkedRecord? = null,
    ) : FieldDraft

    /** [kept] is the stored file while it stays; [picked] a new one replacing it. */
    @Serializable
    @SerialName("file")
    data class File(
        val kept: FieldFile? = null,
        val picked: PickedFile? = null,
    ) : FieldDraft

    @Serializable
    @SerialName("rows")
    data class Rows(
        val rows: List<RowDraft> = emptyList(),
    ) : FieldDraft
}

/** The section being edited: its fields, what was stored in each, and what is typed now. */
data class SectionDraft(
    val sectionId: String,
    val title: String,
    val items: List<DraftItem>,
    val values: Map<String, FieldDraft>,
    val baseline: Map<String, FieldDraft>,
) {
    val isChanged: Boolean get() = values != baseline

    /** The field of [path], top-level or a child of a repeating field. */
    fun fieldAt(path: FieldPath): FieldShown? {
        val top = items.firstOrNull { it.field.id == path.fieldId }?.field ?: return null
        val childId = path.childId ?: return top
        return rowFields(top).firstOrNull { it.id == childId }
    }

    /** The input at [path]. */
    fun valueAt(path: FieldPath): FieldDraft? {
        val top = values[path.fieldId] ?: return null
        val childId = path.childId ?: return top
        val row = path.row ?: return null
        return (top as? FieldDraft.Rows)
            ?.rows
            ?.getOrNull(row)
            ?.values
            ?.get(childId)
    }

    /** [path]'s input replaced by [change] applied to it; unchanged when there is none. */
    fun update(
        path: FieldPath,
        change: (FieldDraft) -> FieldDraft,
    ): SectionDraft {
        val top = values[path.fieldId] ?: return this
        val childId = path.childId
        val row = path.row
        val next =
            if (childId == null || row == null) {
                change(top)
            } else {
                val rows = (top as? FieldDraft.Rows)?.rows ?: return this
                val target = rows.getOrNull(row) ?: return this
                val child = target.values[childId] ?: return this
                FieldDraft.Rows(rows.toMutableList().also { it[row] = target.copy(values = target.values + (childId to change(child))) })
            }
        return copy(values = values + (path.fieldId to next))
    }

    /** What Save sends: only the fields whose input differs from what was stored. */
    fun changes(): SectionChanges {
        val fields = mutableMapOf<String, JsonElement>()
        val labels = mutableMapOf<String, JsonElement>()
        val wordings = mutableMapOf<String, JsonElement>()
        val years = mutableMapOf<String, JsonElement>()
        val months = mutableMapOf<String, JsonElement>()
        val newChoices = mutableMapOf<String, JsonElement>()
        val reminders = mutableMapOf<String, JsonElement>()
        val files = mutableMapOf<String, PickedFile>()
        val removed = mutableListOf<String>()
        for (item in items) {
            if (item !is DraftItem.Editable) continue
            val id = item.field.id
            val now = values[id] ?: continue
            val before = baseline[id] ?: continue
            if (now is FieldDraft.Date && before is FieldDraft.Date && now.reminder != before.reminder) {
                reminderJson(now.reminder, before.reminder, item.field.reminderInput)?.let { reminders[id] = it }
            }
            if (sameValue(now, before)) continue
            when (now) {
                is FieldDraft.File -> {
                    val picked = now.picked
                    when {
                        picked != null -> files["fields[$id]"] = picked
                        now.kept == null -> removed += "fields[$id]"
                    }
                }

                is FieldDraft.Rows -> {
                    fields[id] = rowsJson(item.field, now)
                }

                else -> {
                    fields[id] = valueJson(now)
                    labelOf(now)?.let { (label, wording) ->
                        labels[id] = label?.let { JsonPrimitive(it) } ?: JsonNull
                        wordings[id] = wording.ifBlank { null }?.let { JsonPrimitive(it) } ?: JsonNull
                    }
                    if (now is FieldDraft.Date) {
                        // A date sent without them loses its unknown year and month (SetFieldValues).
                        years[id] = JsonPrimitive(now.yearUnknown)
                        months[id] = JsonPrimitive(now.monthUnknown)
                    }
                    if (now is FieldDraft.Choices && now.newChoices.isNotEmpty()) {
                        newChoices[id] = JsonArray(now.newChoices.map { JsonPrimitive(it) })
                    }
                }
            }
        }
        val body =
            buildJsonObject {
                if (fields.isNotEmpty()) put("fields", JsonObject(fields))
                if (labels.isNotEmpty()) put("labels", JsonObject(labels))
                if (wordings.isNotEmpty()) put("label_wordings", JsonObject(wordings))
                if (years.isNotEmpty()) put("year_is_unknown", JsonObject(years))
                if (months.isNotEmpty()) put("month_is_unknown", JsonObject(months))
                if (newChoices.isNotEmpty()) put("new_choices", JsonObject(newChoices))
                if (reminders.isNotEmpty()) put("reminders", JsonObject(reminders))
            }
        return SectionChanges(body, files, removed)
    }
}

/** What one save sends: the JSON body, and the files picked or removed, by their form key. */
data class SectionChanges(
    val body: JsonObject = JsonObject(emptyMap()),
    val files: Map<String, PickedFile> = emptyMap(),
    val removedFiles: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = body.isEmpty() && files.isEmpty() && removedFiles.isEmpty()

    /** A file goes only as multipart form data, which PHP reads on a POST (research R9). */
    val needsForm: Boolean get() = files.isNotEmpty() || removedFiles.isNotEmpty()
}

/** What a check before sending, or the instance, says about a field. */
sealed interface CheckMessage {
    data object Required : CheckMessage

    data object NotANumber : CheckMessage

    data class OutOfRange(
        val min: Double?,
        val max: Double?,
    ) : CheckMessage

    data object BadDuration : CheckMessage

    data object NotAnEmail : CheckMessage

    data object NotAWebAddress : CheckMessage

    data class FileTooLarge(
        val max: Long,
    ) : CheckMessage

    data object FileKindRefused : CheckMessage

    /** A picked file the phone no longer lets the app read. */
    data object Unreadable : CheckMessage

    data class TooManyRows(
        val max: Int,
    ) : CheckMessage

    data class TooFewRows(
        val min: Int,
    ) : CheckMessage

    /** The instance's own words. */
    data class Instance(
        val text: String,
    ) : CheckMessage
}

/** A message above the fields: the instance's on the whole section, or the connection's. */
sealed interface SectionMessage {
    data class Instance(
        val text: String,
    ) : SectionMessage

    data class NotReached(
        val error: AuthError,
    ) : SectionMessage

    /** Some fields have a check message. */
    data object FieldsToReview : SectionMessage
}

// Building the draft

private val TEXT_TYPES = setOf("text", "textarea", "url")
private val LABEL_TYPES = setOf("email", "phone")
private val CHOICE_TYPES = setOf("select", "radio")
private val DATE_TYPES = setOf("date", "recurring_date")
private val FILE_TYPES = setOf("file", "image")

/** The kinds a repeating field's rows can hold here; a repeater with any other child stays read only. */
private val ROW_CHILD_TYPES =
    TEXT_TYPES + LABEL_TYPES + CHOICE_TYPES + DATE_TYPES + setOf("number", "duration", "boolean", "multiselect", "address", "relation")

/** The fields of one row of [repeater]: its template's, or those of its first row on an older instance. */
fun rowFields(repeater: FieldShown): List<FieldShown> =
    repeater.offer
        ?.fields
        ?.takeIf { it.isNotEmpty() }
        ?: repeater.rows
            ?.firstOrNull()
            ?.fields
            .orEmpty()

/** The draft of [section]: an input for each field the app can edit, filled with what is stored. */
fun sectionDraft(section: PageSection): SectionDraft {
    val values = mutableMapOf<String, FieldDraft>()
    val items =
        section.fields.map { field ->
            when {
                !field.holdsValue -> {
                    DraftItem.Layout(field)
                }

                field.isHidden -> {
                    DraftItem.ReadOnly(field, ReadOnlyReason.Hidden)
                }

                else -> {
                    when (val built = baselineOf(field, inRow = false)) {
                        is Built.Value -> {
                            values[field.id] = built.draft
                            DraftItem.Editable(field)
                        }

                        is Built.No -> {
                            DraftItem.ReadOnly(field, built.reason)
                        }
                    }
                }
            }
        }
    return SectionDraft(section.id, section.title, items, values, values.toMap())
}

/** Whether the pencil shows: at least one field of [section] can be edited here. */
fun sectionIsEditable(section: PageSection): Boolean = sectionDraft(section).values.isNotEmpty()

private sealed interface Built {
    data class Value(
        val draft: FieldDraft,
    ) : Built

    data class No(
        val reason: ReadOnlyReason,
    ) : Built
}

private fun baselineOf(
    field: FieldShown,
    inRow: Boolean,
): Built {
    val input = field.input
    val offer = field.offer
    val text = (input?.value as? JsonPrimitive)?.contentOrNull.orEmpty()
    val draft: FieldDraft =
        when (field.type) {
            in TEXT_TYPES -> {
                FieldDraft.Text(text)
            }

            in LABEL_TYPES -> {
                when {
                    offer == null -> return Built.No(ReadOnlyReason.OnTheWeb)
                    offer.items.isEmpty() -> FieldDraft.Text(text)
                    else -> FieldDraft.Labelled(text, input?.labelId, input?.labelWording.orEmpty())
                }
            }

            "number" -> {
                FieldDraft.Number(text)
            }

            "duration" -> {
                val minutes = (input?.value as? JsonPrimitive)?.longOrNull
                if (minutes == null) FieldDraft.Duration() else FieldDraft.Duration((minutes / 60).toString(), (minutes % 60).toString())
            }

            "boolean" -> {
                FieldDraft.YesNo((input?.value as? JsonPrimitive)?.booleanOrNull)
            }

            in CHOICE_TYPES -> {
                if (offer == null) return Built.No(ReadOnlyReason.OnTheWeb)
                FieldDraft.Choice((input?.value as? JsonPrimitive)?.longOrNull)
            }

            "multiselect" -> {
                if (offer == null) return Built.No(ReadOnlyReason.OnTheWeb)
                FieldDraft.Choices((input?.value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull })
            }

            "address" -> {
                if (offer == null) return Built.No(ReadOnlyReason.OnTheWeb)
                addressOf(input)
            }

            in DATE_TYPES -> {
                val reminder =
                    field.reminderInput?.let { ReminderDraft(true, it.cadence, it.interval, it.time) } ?: ReminderDraft()
                FieldDraft.Date(text, input?.yearIsUnknown == true, input?.monthIsUnknown == true, reminder)
            }

            "relation" -> {
                if (offer?.relation == null) return Built.No(ReadOnlyReason.OnTheWeb)
                FieldDraft.Relation(field.record)
            }

            in FILE_TYPES -> {
                if (offer == null || inRow) return Built.No(if (inRow) ReadOnlyReason.NotHere else ReadOnlyReason.OnTheWeb)
                FieldDraft.File(field.file)
            }

            "repeater" -> {
                if (offer == null || inRow) return Built.No(if (inRow) ReadOnlyReason.NotHere else ReadOnlyReason.OnTheWeb)
                rowsOf(field) ?: return Built.No(ReadOnlyReason.OnTheWeb)
            }

            else -> {
                return Built.No(ReadOnlyReason.NotHere)
            }
        }
    return Built.Value(draft)
}

/** The rows of [repeater], or null when one of its fields cannot be edited here: the rows go back whole. */
private fun rowsOf(repeater: FieldShown): FieldDraft.Rows? {
    val children = rowFields(repeater).filter { it.holdsValue }
    if (children.any { it.isHidden || it.type !in ROW_CHILD_TYPES }) return null
    val rows =
        repeater.rows.orEmpty().map { row ->
            val values =
                row.fields.filter { it.holdsValue }.associate { child ->
                    val built = baselineOf(child, inRow = true) as? Built.Value ?: return null
                    child.id to built.draft
                }
            RowDraft(row.id, values)
        }
    return FieldDraft.Rows(rows)
}

/** An empty row of [repeater], ready to be filled. */
fun newRow(repeater: FieldShown): RowDraft =
    RowDraft(
        values =
            rowFields(repeater)
                .filter { it.holdsValue }
                .mapNotNull { child ->
                    val empty = child.copy(input = null, record = null, file = null, reminderInput = null)
                    (baselineOf(empty, inRow = true) as? Built.Value)?.let { child.id to it.draft }
                }.toMap(),
    )

private val ADDRESS_PARTS = listOf("street", "extended", "po_box", "city", "region", "postal_code")

/** The parts of an address field, in the order the editor shows them. */
val addressParts: List<String> get() = ADDRESS_PARTS

private fun addressOf(input: FieldInput?): FieldDraft.Address {
    val stored = input?.value as? JsonObject

    fun part(name: String) = (stored?.get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
    return FieldDraft.Address(
        parts = ADDRESS_PARTS.associateWith { part(it) },
        countryCode = part("country"),
        countryName = part("country_name"),
        labelId = input?.labelId,
        wording = input?.labelWording.orEmpty(),
    )
}

// What is sent

/** Whether [now] holds the same value as [before], leaving a date's reminder aside. */
private fun sameValue(
    now: FieldDraft,
    before: FieldDraft,
): Boolean =
    if (now is FieldDraft.Date && before is FieldDraft.Date) {
        now.copy(reminder = before.reminder) == before
    } else {
        now == before
    }

private fun labelOf(draft: FieldDraft): Pair<Long?, String>? =
    when (draft) {
        is FieldDraft.Labelled -> draft.labelId to draft.wording
        is FieldDraft.Address -> draft.labelId to draft.wording
        else -> null
    }

/** The value of [draft] in the shape the save takes; [JsonNull] empties the field. */
fun valueJson(draft: FieldDraft): JsonElement =
    when (draft) {
        is FieldDraft.Text -> {
            draft.text.ifBlank { null }?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.Labelled -> {
            draft.text.ifBlank { null }?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.Number -> {
            numberOf(draft.text)?.let { JsonPrimitive(it.stripTrailingZeros().let { n -> if (n.scale() < 0) n.setScale(0) else n }) }
                ?: JsonNull
        }

        is FieldDraft.Duration -> {
            durationMinutes(draft)?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.YesNo -> {
            draft.answer?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.Choice -> {
            draft.itemId?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.Choices -> {
            JsonArray(draft.itemIds.map { JsonPrimitive(it) })
        }

        is FieldDraft.Address -> {
            addressJson(draft)
        }

        is FieldDraft.Date -> {
            draft.date.ifBlank { null }?.let { JsonPrimitive(it) } ?: JsonNull
        }

        is FieldDraft.Relation -> {
            draft.record?.let { JsonPrimitive(it.id) } ?: JsonNull
        }

        is FieldDraft.File, is FieldDraft.Rows -> {
            JsonNull
        }
    }

/** The number typed in [text], a comma read as a decimal point; null when empty or not a number. */
fun numberOf(text: String): BigDecimal? =
    text
        .trim()
        .replace(',', '.')
        .ifEmpty { null }
        ?.toBigDecimalOrNull()

/** Minutes of [draft], or null when both are empty or one is not a whole number. */
fun durationMinutes(draft: FieldDraft.Duration): Long? {
    if (draft.hours.isBlank() && draft.minutes.isBlank()) return null
    val hours =
        draft.hours
            .trim()
            .ifEmpty { "0" }
            .toLongOrNull() ?: return null
    val minutes =
        draft.minutes
            .trim()
            .ifEmpty { "0" }
            .toLongOrNull() ?: return null
    return hours * MINUTES_PER_HOUR + minutes
}

private fun addressJson(draft: FieldDraft.Address): JsonElement {
    val empty = draft.parts.values.all { it.isBlank() } && draft.countryCode.isBlank() && draft.countryName.isBlank()
    if (empty) return JsonNull
    return buildJsonObject {
        ADDRESS_PARTS.forEach { put(it, draft.parts[it].orEmpty()) }
        put("country", if (draft.countryName.isNotBlank()) "" else draft.countryCode)
        if (draft.countryName.isNotBlank()) put("country_name", draft.countryName)
    }
}

private fun rowsJson(
    repeater: FieldShown,
    draft: FieldDraft.Rows,
): JsonElement {
    val children = rowFields(repeater).associateBy { it.id }
    return JsonArray(
        draft.rows.map { row ->
            buildJsonObject {
                row.id?.toLongOrNull()?.let { put("id", it) }
                put("values", JsonObject(row.values.mapValues { (_, value) -> valueJson(value) }))
                val labelled = row.values.mapNotNull { (id, value) -> labelOf(value)?.let { id to it } }
                if (labelled.isNotEmpty()) {
                    put(
                        "labels",
                        JsonObject(
                            labelled.associate { (id, label) ->
                                id to (label.first?.let { JsonPrimitive(it) } ?: JsonNull)
                            },
                        ),
                    )
                    put(
                        "label_wordings",
                        JsonObject(
                            labelled.associate { (id, label) ->
                                id to
                                    (label.second.ifBlank { null }?.let { JsonPrimitive(it) } ?: JsonNull)
                            },
                        ),
                    )
                }
                val years =
                    row.values.filter { (id, value) -> value is FieldDraft.Date && children[id]?.type == "recurring_date" }
                if (years.isNotEmpty()) {
                    put("unknown_year", JsonObject(years.mapValues { (_, value) -> JsonPrimitive((value as FieldDraft.Date).yearUnknown) }))
                }
            }
        },
    )
}

/** The reminder sent for a date: its settings, null to take it away, or nothing when it did not change. */
private fun reminderJson(
    now: ReminderDraft,
    before: ReminderDraft,
    stored: ReminderInput?,
): JsonElement? =
    when {
        now.on -> {
            buildJsonObject {
                put("cadence", now.cadence)
                put("interval", now.interval)
                put("time", now.time)
                stored?.timezone?.let { put("timezone", it) }
                stored?.name?.let { put("name", it) }
            }
        }

        before.on -> {
            JsonNull
        }

        else -> {
            null
        }
    }

/**
 * [body] as multipart form fields, keys in brackets as PHP reads them: `fields[150][0][values][151]`.
 * Booleans are `1` or `0`; null and empty lists are an empty string, which the instance reads as null.
 */
fun formParts(body: JsonObject): List<Pair<String, String>> {
    val parts = mutableListOf<Pair<String, String>>()

    fun add(
        key: String,
        element: JsonElement,
    ) {
        when (element) {
            is JsonNull -> {
                parts += key to ""
            }

            is JsonPrimitive -> {
                parts += key to (element.booleanOrNull?.let { if (it) "1" else "0" }.takeIf { !element.isString } ?: element.content)
            }

            is JsonArray -> {
                if (element.isEmpty()) parts += key to ""
                element.forEachIndexed { index, child -> add("$key[$index]", child) }
            }

            is JsonObject -> {
                if (element.isEmpty()) parts += key to ""
                element.forEach { (name, child) -> add("$key[$name]", child) }
            }
        }
    }
    body.forEach { (key, value) -> add(key, value) }
    return parts
}

// Checks before sending (research R5)

private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
private val WEB_ADDRESS = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://\\S+$")

/** What the app can tell is wrong before sending, by field; only fields that changed are checked. */
fun checkDraft(draft: SectionDraft): Map<FieldPath, CheckMessage> {
    val found = linkedMapOf<FieldPath, CheckMessage>()
    for (item in draft.items) {
        if (item !is DraftItem.Editable) continue
        val field = item.field
        val now = draft.values[field.id] ?: continue
        if (now == draft.baseline[field.id]) continue
        if (now is FieldDraft.Rows) {
            val offer = field.offer
            val max = offer?.maxRows
            val min = offer?.minRows
            when {
                max != null && now.rows.size > max -> found[FieldPath(field.id)] = CheckMessage.TooManyRows(max)
                min != null && now.rows.size < min -> found[FieldPath(field.id)] = CheckMessage.TooFewRows(min)
            }
            val children = rowFields(field).associateBy { it.id }
            now.rows.forEachIndexed { index, row ->
                row.values.forEach { (childId, value) ->
                    val child = children[childId] ?: return@forEach
                    checkOne(child, value)?.let { found[FieldPath(field.id, index, childId)] = it }
                }
            }
        } else {
            checkOne(field, now)?.let { found[FieldPath(field.id)] = it }
        }
    }
    return found
}

private fun checkOne(
    field: FieldShown,
    draft: FieldDraft,
): CheckMessage? {
    if (field.isRequired && isEmpty(draft)) return CheckMessage.Required
    return when (draft) {
        is FieldDraft.Text -> {
            shapeOf(field.type, draft.text)
        }

        is FieldDraft.Labelled -> {
            shapeOf(field.type, draft.text)
        }

        is FieldDraft.Number -> {
            val text = draft.text.trim()
            if (text.isEmpty()) return null
            val number = numberOf(text) ?: return CheckMessage.NotANumber
            val min = field.offer?.min
            val max = field.offer?.max
            if ((min != null && number < BigDecimal(min.toString())) || (max != null && number > BigDecimal(max.toString()))) {
                CheckMessage.OutOfRange(min, max)
            } else {
                null
            }
        }

        is FieldDraft.Duration -> {
            if (draft.hours.isBlank() && draft.minutes.isBlank()) return null
            val minutes = durationMinutes(draft)
            if (minutes == null || minutes <= 0) CheckMessage.BadDuration else null
        }

        is FieldDraft.File -> {
            checkFile(field.offer, draft.picked)
        }

        else -> {
            null
        }
    }
}

private fun shapeOf(
    type: String,
    text: String,
): CheckMessage? {
    val value = text.trim()
    if (value.isEmpty()) return null
    return when (type) {
        "email" -> if (EMAIL.matches(value)) null else CheckMessage.NotAnEmail
        "url" -> if (WEB_ADDRESS.matches(value)) null else CheckMessage.NotAWebAddress
        else -> null
    }
}

/** Whether the instance would take [picked] in a field offering [offer]. */
fun checkFile(
    offer: FieldOffer?,
    picked: PickedFile?,
): CheckMessage? {
    if (picked == null || offer == null) return null
    val max = offer.maxFileSize
    if (max != null && picked.size > max) return CheckMessage.FileTooLarge(max)
    val accepted = offer.acceptedTypes
    val type = picked.mediaType.lowercase()
    val fits =
        accepted.isEmpty() ||
            accepted.any { wanted ->
                val kind = wanted.lowercase()
                if (kind.endsWith("/*")) type.startsWith(kind.removeSuffix("*")) else type == kind
            }
    return if (fits) null else CheckMessage.FileKindRefused
}

private fun isEmpty(draft: FieldDraft): Boolean =
    when (draft) {
        is FieldDraft.Text -> draft.text.isBlank()
        is FieldDraft.Labelled -> draft.text.isBlank()
        is FieldDraft.Number -> draft.text.isBlank()
        is FieldDraft.Duration -> draft.hours.isBlank() && draft.minutes.isBlank()
        is FieldDraft.YesNo -> draft.answer == null
        is FieldDraft.Choice -> draft.itemId == null
        is FieldDraft.Choices -> draft.itemIds.isEmpty() && draft.newChoices.isEmpty()
        is FieldDraft.Address -> addressJson(draft) == JsonNull
        is FieldDraft.Date -> draft.date.isBlank()
        is FieldDraft.Relation -> draft.record == null
        is FieldDraft.File -> draft.kept == null && draft.picked == null
        is FieldDraft.Rows -> draft.rows.isEmpty()
    }

// The instance's refusals (research R6)

/** Where the instance's refusal goes: messages by field, and one for the whole section when it has one. */
data class Refused(
    val fields: Map<FieldPath, CheckMessage>,
    val section: String?,
)

/**
 * The 422 keys mapped to their field: `fields.{id}`, `fields.{id}.{part}`, `fields.{id}.{n}.values.{child}`,
 * `labels.{id}`, `label_wordings.{id}`, `year_is_unknown.{id}`, `new_choices.{id}.{n}`, `reminders.{id}.*`.
 * `fields` alone, and a key naming no field of the section, go above the fields.
 */
fun refusedBy(
    invalid: ApiResult.Invalid,
    draft: SectionDraft,
): Refused {
    val fields = linkedMapOf<FieldPath, CheckMessage>()
    var section: String? = null
    for ((key, message) in invalid.fields) {
        val parts = key.split('.')
        val id = parts.getOrNull(1)
        val path =
            when {
                id == null || draft.values[id] == null -> null
                parts[0] == "fields" && parts.size >= 5 && parts[3] == "values" -> FieldPath(id, parts[2].toIntOrNull(), parts[4])
                else -> FieldPath(id)
            }
        if (path == null) {
            section = section ?: message
        } else {
            fields.putIfAbsent(path, CheckMessage.Instance(message))
        }
    }
    if (fields.isEmpty() && section == null) section = invalid.message
    return Refused(fields, section)
}

/** The first of [paths] in template order, rows in their order: where focus goes after a refusal. */
fun firstInOrder(
    draft: SectionDraft,
    paths: Collection<FieldPath>,
): FieldPath? {
    val order = draft.items.map { it.field.id }
    return paths.minWithOrNull(compareBy<FieldPath>({ order.indexOf(it.fieldId) }, { it.row ?: -1 }))
}

private const val MINUTES_PER_HOUR = 60

/** The label of [itemId] among [offer]'s items, or null. */
fun itemLabel(
    offer: FieldOffer?,
    itemId: Long?,
): String? = offer?.items?.firstOrNull { it.id == itemId }?.label
