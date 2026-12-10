/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.network.ApiResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class SectionEditTest {
    private fun field(
        id: String,
        type: String,
        value: JsonElement? = null,
        offer: FieldOffer? = FieldOffer(),
        required: Boolean = false,
        labelId: Long? = null,
        wording: String? = null,
        yearUnknown: Boolean = false,
        reminder: ReminderInput? = null,
        record: LinkedRecord? = null,
        file: FieldFile? = null,
        rows: List<FieldRow>? = null,
    ) = FieldShown(
        id = id,
        label = "Field $id",
        type = type,
        isRequired = required,
        input = if (value == null && labelId == null) null else FieldInput(value, labelId, wording, yearUnknown),
        offer = offer,
        reminderInput = reminder,
        record = record,
        file = file,
        rows = rows,
    )

    private fun draftOf(vararg fields: FieldShown) = sectionDraft(PageSection("s1", "Work", fields.toList()))

    private val labels = FieldOffer(items = listOf(OfferedItem(1, "Work"), OfferedItem(2, "Other", takesWording = true)))

    // Building the draft

    @Test
    fun `each kind of field gets its input filled with what is stored`() {
        val draft =
            draftOf(
                field("1", "text", JsonPrimitive("Statistical analysis")),
                field("2", "email", JsonPrimitive("c@bing.com"), labels, labelId = 2, wording = "Home"),
                field("3", "number", JsonPrimitive(9)),
                field("4", "duration", JsonPrimitive(135)),
                field("5", "boolean", JsonPrimitive(true)),
                field("6", "select", JsonPrimitive(4)),
                field("7", "multiselect", JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(3)))),
                field(
                    "8",
                    "recurring_date",
                    JsonPrimitive("1968-04-08"),
                    yearUnknown = true,
                    reminder = ReminderInput("yearly", 2, "08:30"),
                ),
            )

        assertEquals(FieldDraft.Text("Statistical analysis"), draft.values["1"])
        assertEquals(FieldDraft.Labelled("c@bing.com", 2, "Home"), draft.values["2"])
        assertEquals(FieldDraft.Number("9"), draft.values["3"])
        assertEquals(FieldDraft.Duration("2", "15"), draft.values["4"])
        assertEquals(FieldDraft.YesNo(true), draft.values["5"])
        assertEquals(FieldDraft.Choice(4), draft.values["6"])
        assertEquals(FieldDraft.Choices(listOf(1, 3)), draft.values["7"])
        assertEquals(
            FieldDraft.Date("1968-04-08", yearUnknown = true, reminder = ReminderDraft(true, "yearly", 2, "08:30")),
            draft.values["8"],
        )
        assertFalse(draft.isChanged)
    }

    @Test
    fun `an email without labels is plain text, and without an offer it stays on the web`() {
        val draft =
            draftOf(
                field("1", "phone", JsonPrimitive("555"), FieldOffer()),
                field("2", "email", JsonPrimitive("c@bing.com"), offer = null),
            )

        assertEquals(FieldDraft.Text("555"), draft.values["1"])
        assertEquals(DraftItem.ReadOnly(draft.items[1].field, ReadOnlyReason.OnTheWeb), draft.items[1])
    }

    @Test
    fun `layout, hidden, avatar and unknown fields have no input`() {
        val draft =
            draftOf(
                FieldShown(id = "1", label = "Help", type = "help", holdsValue = false),
                FieldShown(id = "2", label = "Salary", type = "number", isHidden = true),
                field("3", "avatar"),
                field("4", "hologram"),
                field("5", "select", offer = null),
                field("6", "relation", offer = FieldOffer()),
            )

        assertTrue(draft.items[0] is DraftItem.Layout)
        assertEquals(ReadOnlyReason.Hidden, (draft.items[1] as DraftItem.ReadOnly).reason)
        assertEquals(ReadOnlyReason.NotHere, (draft.items[2] as DraftItem.ReadOnly).reason)
        assertEquals(ReadOnlyReason.NotHere, (draft.items[3] as DraftItem.ReadOnly).reason)
        assertEquals(ReadOnlyReason.OnTheWeb, (draft.items[4] as DraftItem.ReadOnly).reason)
        assertEquals(ReadOnlyReason.OnTheWeb, (draft.items[5] as DraftItem.ReadOnly).reason)
        assertTrue(draft.values.isEmpty())
        assertFalse(sectionIsEditable(PageSection("s1", "Work", draft.items.map { it.field })))
    }

    @Test
    fun `an address reads its parts, country and label`() {
        val value =
            buildJsonObject {
                put("street", "90 Bedford St")
                put("city", "New York")
                put("country", "US")
            }
        val draft = draftOf(field("1", "address", value, labels, labelId = 1))

        val address = draft.values["1"] as FieldDraft.Address
        assertEquals("90 Bedford St", address.parts["street"])
        assertEquals("", address.parts["po_box"])
        assertEquals("US", address.countryCode)
        assertEquals(1L, address.labelId)
    }

    private val employer = LinkedRecord(RecordKind.Entity, "e1", "Central Perk", entityType = "Organization")

    @Test
    fun `a relation and a file hold the record and the file stored`() {
        val file = FieldFile("f1", "cv.pdf", "application/pdf", 1200)
        val draft =
            draftOf(
                field("1", "relation", offer = FieldOffer(relation = RelationTarget(RecordKind.Entity)), record = employer),
                field("2", "file", offer = FieldOffer(acceptedTypes = listOf("application/pdf")), file = file),
            )

        assertEquals(FieldDraft.Relation(employer), draft.values["1"])
        assertEquals(FieldDraft.File(kept = file), draft.values["2"])
    }

    private fun repeater(
        vararg children: FieldShown,
        rows: List<FieldRow> = emptyList(),
        offer: FieldOffer = FieldOffer(fields = children.toList(), minRows = 1, maxRows = 2),
    ) = field("10", "repeater", offer = offer, rows = rows)

    @Test
    fun `a repeating field reads its rows, and an empty one gets new rows from its template`() {
        val child = field("11", "text")
        val stored = FieldRow("100", listOf(child.copy(input = FieldInput(JsonPrimitive("Ross")))))
        val draft = draftOf(repeater(child, rows = listOf(stored)))

        assertEquals(FieldDraft.Rows(listOf(RowDraft("100", mapOf("11" to FieldDraft.Text("Ross"))))), draft.values["10"])
        assertEquals(RowDraft(values = mapOf("11" to FieldDraft.Text(""))), newRow(draft.items[0].field))
    }

    @Test
    fun `a repeating field holding a file, a hidden field or a repeater stays read only`() {
        listOf(field("11", "file"), FieldShown(id = "11", label = "x", type = "text", isHidden = true), field("11", "repeater")).forEach {
            val draft = draftOf(repeater(it))

            assertEquals(ReadOnlyReason.OnTheWeb, (draft.items[0] as DraftItem.ReadOnly).reason)
        }
    }

    @Test
    fun `a repeating field without an offer stays on the web, as does a file without one`() {
        val draft = draftOf(field("10", "repeater", offer = null), field("2", "image", offer = null))

        assertEquals(ReadOnlyReason.OnTheWeb, (draft.items[0] as DraftItem.ReadOnly).reason)
        assertEquals(ReadOnlyReason.OnTheWeb, (draft.items[1] as DraftItem.ReadOnly).reason)
    }

    @Test
    fun `fieldAt and valueAt find a row's child, and update changes only it`() {
        val child = field("11", "text")
        val rows = listOf(FieldRow("100", listOf(child)), FieldRow("101", listOf(child)))
        val draft = draftOf(repeater(child, rows = rows))
        val path = FieldPath("10", 1, "11")

        assertEquals("11", draft.fieldAt(path)?.id)
        assertNull(draft.fieldAt(FieldPath("nope")))
        val typed = draft.update(path) { FieldDraft.Text("Monica") }

        assertEquals(FieldDraft.Text("Monica"), typed.valueAt(path))
        assertEquals(FieldDraft.Text(""), typed.valueAt(FieldPath("10", 0, "11")))
        assertNull(typed.valueAt(FieldPath("10", null, "11")))
        assertEquals(typed, typed.update(FieldPath("10", 5, "11")) { FieldDraft.Text("x") })
        assertEquals(typed, typed.update(FieldPath("missing")) { FieldDraft.Text("x") })
    }

    // What is sent

    @Test
    fun `only the fields that changed are sent`() {
        val draft = draftOf(field("1", "text", JsonPrimitive("a")), field("2", "text", JsonPrimitive("b")))
        val typed = draft.update(FieldPath("2")) { FieldDraft.Text("  ") }

        val changes = typed.changes()
        assertEquals(buildJsonObject { put("fields", buildJsonObject { put("2", JsonNull) }) }, changes.body)
        assertFalse(changes.needsForm)
        assertTrue(draft.changes().isEmpty)
    }

    @Test
    fun `a labelled field goes with its label and wording`() {
        val draft = draftOf(field("1", "phone", JsonPrimitive("555"), labels, labelId = 1))
        val typed = draft.update(FieldPath("1")) { FieldDraft.Labelled("556", 2, "Pager") }

        val body = typed.changes().body
        assertEquals(JsonPrimitive("556"), body["fields"]?.jsonObject?.get("1"))
        assertEquals(JsonPrimitive(2), body["labels"]?.jsonObject?.get("1"))
        assertEquals(JsonPrimitive("Pager"), body["label_wordings"]?.jsonObject?.get("1"))
    }

    @Test
    fun `a date goes with its unknown year and month, and a new reminder with the stored zone and name`() {
        val stored = ReminderInput("yearly", 1, "09:00", timezone = "Europe/Paris", name = "Cake")
        val draft = draftOf(field("1", "recurring_date", JsonPrimitive("1968-04-08"), reminder = stored))
        val typed =
            draft.update(FieldPath("1")) {
                (it as FieldDraft.Date).copy(yearUnknown = true, reminder = it.reminder.copy(interval = 5, time = "07:15"))
            }

        val body = typed.changes().body
        assertEquals(JsonPrimitive(true), body["year_is_unknown"]?.jsonObject?.get("1"))
        assertEquals(JsonPrimitive(false), body["month_is_unknown"]?.jsonObject?.get("1"))
        val reminder =
            buildJsonObject {
                put("cadence", "yearly")
                put("interval", 5)
                put("time", "07:15")
                put("timezone", "Europe/Paris")
                put("name", "Cake")
            }
        assertEquals(reminder, body["reminders"]?.jsonObject?.get("1"))
    }

    @Test
    fun `a reminder changed alone sends only the reminder, and one switched off sends null`() {
        val draft = draftOf(field("1", "date", JsonPrimitive("2026-12-24"), reminder = ReminderInput("once", 1, "09:00")))
        val typed = draft.update(FieldPath("1")) { (it as FieldDraft.Date).copy(reminder = ReminderDraft(on = false)) }

        assertEquals(buildJsonObject { put("reminders", buildJsonObject { put("1", JsonNull) }) }, typed.changes().body)
    }

    @Test
    fun `a reminder switched on and off again sends nothing`() {
        val draft = draftOf(field("1", "date", JsonPrimitive("2026-12-24")))
        val typed = draft.update(FieldPath("1")) { (it as FieldDraft.Date).copy(reminder = ReminderDraft(on = false, interval = 2)) }

        assertTrue(typed.changes().isEmpty)
    }

    @Test
    fun `new choices go with the ticked items`() {
        val draft = draftOf(field("1", "multiselect", JsonArray(emptyList()), FieldOffer(takesNewChoices = true)))
        val typed = draft.update(FieldPath("1")) { FieldDraft.Choices(listOf(3), listOf("Jokes")) }

        val body = typed.changes().body
        assertEquals(JsonArray(listOf(JsonPrimitive(3))), body["fields"]?.jsonObject?.get("1"))
        assertEquals(JsonArray(listOf(JsonPrimitive("Jokes"))), body["new_choices"]?.jsonObject?.get("1"))
    }

    @Test
    fun `a picked file is sent as a form part, and a removed one is emptied`() {
        val file = FieldFile("f1", "cv.pdf")
        val picked = PickedFile("content://cv2", "cv2.pdf", "application/pdf", 10)
        val draft = draftOf(field("1", "file", file = file), field("2", "image", file = file))
        val typed =
            draft
                .update(FieldPath("1")) { FieldDraft.File(picked = picked) }
                .update(FieldPath("2")) { FieldDraft.File() }

        val changes = typed.changes()
        assertEquals(mapOf("fields[1]" to picked), changes.files)
        assertEquals(listOf("fields[2]"), changes.removedFiles)
        assertTrue(changes.needsForm)
        assertTrue(changes.body.isEmpty())
    }

    @Test
    fun `rows go whole, with their id, labels and unknown years`() {
        val name = field("11", "text")
        val phone = field("12", "phone", offer = labels)
        val born = field("13", "recurring_date")
        val stored =
            FieldRow(
                "100",
                listOf(
                    name.copy(input = FieldInput(JsonPrimitive("Ross"))),
                    phone.copy(input = FieldInput(JsonPrimitive("555"), labelId = 1)),
                    born,
                ),
            )
        val draft = draftOf(repeater(name, phone, born, rows = listOf(stored)))
        val typed =
            draft
                .update(FieldPath("10", 0, "13")) { FieldDraft.Date("1967-10-18", yearUnknown = true) }
                .update(FieldPath("10")) { (it as FieldDraft.Rows).copy(rows = it.rows + newRow(draft.items[0].field)) }

        val rows =
            typed
                .changes()
                .body["fields"]
                ?.jsonObject
                ?.get("10") as JsonArray
        val first = rows[0].jsonObject
        assertEquals(JsonPrimitive(100), first["id"])
        assertEquals(JsonPrimitive("Ross"), first["values"]?.jsonObject?.get("11"))
        assertEquals(JsonPrimitive(1), first["labels"]?.jsonObject?.get("12"))
        assertEquals(JsonNull, first["label_wordings"]?.jsonObject?.get("12"))
        assertEquals(JsonPrimitive(true), first["unknown_year"]?.jsonObject?.get("13"))
        assertNull(rows[1].jsonObject["id"])
    }

    @Test
    fun `values are sent in the shape the save takes`() {
        assertEquals(JsonPrimitive(BigDecimal("2.5")), valueJson(FieldDraft.Number("2,50")))
        assertEquals(JsonPrimitive(BigDecimal("1200")), valueJson(FieldDraft.Number("1.2e3")))
        assertEquals(JsonNull, valueJson(FieldDraft.Number("")))
        assertEquals(JsonPrimitive(75L), valueJson(FieldDraft.Duration("1", "15")))
        assertEquals(JsonPrimitive(30L), valueJson(FieldDraft.Duration("", "30")))
        assertEquals(JsonNull, valueJson(FieldDraft.Duration("", "")))
        assertEquals(JsonNull, valueJson(FieldDraft.Duration("x", "1")))
        assertEquals(JsonPrimitive(false), valueJson(FieldDraft.YesNo(false)))
        assertEquals(JsonNull, valueJson(FieldDraft.YesNo(null)))
        assertEquals(JsonNull, valueJson(FieldDraft.Choice(null)))
        assertEquals(JsonPrimitive("e1"), valueJson(FieldDraft.Relation(employer)))
        assertEquals(JsonNull, valueJson(FieldDraft.Relation(null)))
        assertEquals(JsonNull, valueJson(FieldDraft.Date("")))
        assertEquals(JsonNull, valueJson(FieldDraft.Address()))
        assertEquals(JsonNull, valueJson(FieldDraft.Rows()))
    }

    @Test
    fun `a country not on the list is sent by name`() {
        val address =
            valueJson(
                FieldDraft.Address(parts = mapOf("city" to "Paris"), countryCode = "FR", countryName = "Atlantis"),
            ).jsonObject

        assertEquals(JsonPrimitive("Paris"), address["city"])
        assertEquals(JsonPrimitive(""), address["country"])
        assertEquals(JsonPrimitive("Atlantis"), address["country_name"])
        assertEquals(JsonPrimitive("FR"), valueJson(FieldDraft.Address(countryCode = "FR")).jsonObject["country"])
    }

    @Test
    fun `form parts use bracketed keys, booleans as 1 or 0 and empty for null`() {
        val body =
            buildJsonObject {
                put(
                    "fields",
                    buildJsonObject {
                        put("1", "text")
                        put("2", JsonNull)
                        put("3", JsonArray(emptyList()))
                        put("4", JsonArray(listOf(buildJsonObject { put("values", buildJsonObject { put("5", true) }) })))
                    },
                )
                put("year_is_unknown", buildJsonObject { put("6", false) })
                put("labels", JsonObject(emptyMap()))
            }

        assertEquals(
            listOf(
                "fields[1]" to "text",
                "fields[2]" to "",
                "fields[3]" to "",
                "fields[4][0][values][5]" to "1",
                "year_is_unknown[6]" to "0",
                "labels" to "",
            ),
            formParts(body),
        )
        assertEquals(listOf("a" to "true"), formParts(buildJsonObject { put("a", "true") }))
    }

    // Checks before sending

    @Test
    fun `a required field emptied is refused, an untouched one is not checked`() {
        val draft = draftOf(field("1", "text", JsonPrimitive("a"), required = true), field("2", "text", required = true))
        val typed = draft.update(FieldPath("1")) { FieldDraft.Text(" ") }

        assertEquals(mapOf(FieldPath("1") to CheckMessage.Required), checkDraft(typed))
    }

    @Test
    fun `numbers, durations, emails and web addresses are checked`() {
        val draft =
            draftOf(
                field("1", "number", offer = FieldOffer(min = 0.0, max = 10.0)),
                field("2", "number"),
                field("3", "duration"),
                field("4", "email", offer = FieldOffer()),
                field("5", "url"),
                field("6", "email", offer = labels),
                field("7", "number", offer = FieldOffer(min = 0.0)),
            )
        val typed =
            draft
                .update(FieldPath("1")) { FieldDraft.Number("11") }
                .update(FieldPath("2")) { FieldDraft.Number("abc") }
                .update(FieldPath("3")) { FieldDraft.Duration("0", "0") }
                .update(FieldPath("4")) { FieldDraft.Text("chandler") }
                .update(FieldPath("5")) { FieldDraft.Text("bing.com") }
                .update(FieldPath("6")) { FieldDraft.Labelled("c@") }
                .update(FieldPath("7")) { FieldDraft.Number("4,5") }

        assertEquals(
            mapOf(
                FieldPath("1") to CheckMessage.OutOfRange(0.0, 10.0),
                FieldPath("2") to CheckMessage.NotANumber,
                FieldPath("3") to CheckMessage.BadDuration,
                FieldPath("4") to CheckMessage.NotAnEmail,
                FieldPath("5") to CheckMessage.NotAWebAddress,
                FieldPath("6") to CheckMessage.NotAnEmail,
            ),
            checkDraft(typed),
        )
    }

    @Test
    fun `good values pass the checks`() {
        val draft = draftOf(field("1", "email", offer = FieldOffer()), field("2", "url"), field("3", "duration"), field("4", "number"))
        val typed =
            draft
                .update(FieldPath("1")) { FieldDraft.Text("c@bing.com") }
                .update(FieldPath("2")) { FieldDraft.Text("https://bing.com") }
                .update(FieldPath("3")) { FieldDraft.Duration("1", "") }
                .update(FieldPath("4")) { FieldDraft.Number(" ") }

        assertTrue(checkDraft(typed).isEmpty())
    }

    @Test
    fun `rows are counted and their fields checked`() {
        val child = field("11", "email", offer = FieldOffer(), required = true)
        val draft =
            draftOf(repeater(child, rows = listOf(FieldRow("100", listOf(child.copy(input = FieldInput(JsonPrimitive("c@bing.com"))))))))
        val row = newRow(draft.items[0].field)
        val tooMany = draft.update(FieldPath("10")) { (it as FieldDraft.Rows).copy(rows = it.rows + row + row) }
        val none = draft.update(FieldPath("10")) { FieldDraft.Rows() }

        val found = checkDraft(tooMany)
        assertEquals(CheckMessage.TooManyRows(2), found[FieldPath("10")])
        assertEquals(CheckMessage.Required, found[FieldPath("10", 1, "11")])
        assertEquals(mapOf(FieldPath("10") to CheckMessage.TooFewRows(1)), checkDraft(none))
    }

    @Test
    fun `a picked file is checked against the size and kinds offered`() {
        val offer = FieldOffer(acceptedTypes = listOf("image/*", "application/pdf"), maxFileSize = 100)

        fun picked(
            type: String,
            size: Long = 10,
        ) = PickedFile("content://x", "x", type, size)

        assertNull(checkFile(offer, picked("image/png")))
        assertNull(checkFile(offer, picked("APPLICATION/PDF")))
        assertEquals(CheckMessage.FileKindRefused, checkFile(offer, picked("text/plain")))
        assertEquals(CheckMessage.FileTooLarge(100), checkFile(offer, picked("image/png", 101)))
        assertNull(checkFile(FieldOffer(), picked("text/plain")))
        assertNull(checkFile(offer, null))
        assertNull(checkFile(null, picked("text/plain")))

        val draft = draftOf(field("1", "file", offer = offer))
        val typed = draft.update(FieldPath("1")) { FieldDraft.File(picked = picked("text/plain")) }
        assertEquals(mapOf(FieldPath("1") to CheckMessage.FileKindRefused), checkDraft(typed))
    }

    @Test
    fun `empty values of every kind count as missing when required`() {
        val kinds =
            listOf(
                field("1", "boolean", required = true, value = JsonPrimitive(true)) to FieldDraft.YesNo(null),
                field("2", "select", required = true, value = JsonPrimitive(1)) to FieldDraft.Choice(null),
                field("3", "multiselect", required = true, value = JsonArray(listOf(JsonPrimitive(1)))) to FieldDraft.Choices(),
                field("4", "date", required = true, value = JsonPrimitive("2026-01-01")) to FieldDraft.Date(""),
                field(
                    "5",
                    "relation",
                    offer = FieldOffer(relation = RelationTarget(RecordKind.Contact)),
                    required = true,
                    record = employer,
                ) to
                    FieldDraft.Relation(null),
                field("6", "address", required = true, value = buildJsonObject { put("city", "Paris") }) to FieldDraft.Address(),
                field("7", "number", required = true, value = JsonPrimitive(1)) to FieldDraft.Number(""),
                field("8", "duration", required = true, value = JsonPrimitive(1)) to FieldDraft.Duration(),
                field("9", "phone", offer = labels, required = true, value = JsonPrimitive("1")) to FieldDraft.Labelled(""),
            )
        kinds.forEach { (shown, empty) ->
            val draft = draftOf(shown)
            val typed = draft.update(FieldPath(shown.id)) { empty }
            assertEquals(shown.type, CheckMessage.Required, checkDraft(typed)[FieldPath(shown.id)])
        }
        val file = draftOf(field("1", "file", required = true, file = FieldFile("f", "x")))
        assertEquals(CheckMessage.Required, checkDraft(file.update(FieldPath("1")) { FieldDraft.File() })[FieldPath("1")])
    }

    // The instance's refusals

    @Test
    fun `refusals are mapped to their field, row child or the section`() {
        val child = field("11", "text")
        val draft =
            draftOf(field("1", "text"), field("2", "phone", offer = labels), repeater(child, rows = listOf(FieldRow("100", listOf(child)))))
        val invalid =
            ApiResult.Invalid(
                "The given data was invalid.",
                linkedMapOf(
                    "fields.1" to "Too long.",
                    "fields.1.city" to "Ignored, the field has one already.",
                    "labels.2" to "Pick a label.",
                    "fields.10.0.values.11" to "Required.",
                    "fields" to "The section changed.",
                    "fields.99" to "Not ours.",
                ),
            )

        val refused = refusedBy(invalid, draft)
        assertEquals(
            mapOf(
                FieldPath("1") to CheckMessage.Instance("Too long."),
                FieldPath("2") to CheckMessage.Instance("Pick a label."),
                FieldPath("10", 0, "11") to CheckMessage.Instance("Required."),
            ),
            refused.fields,
        )
        assertEquals("The section changed.", refused.section)
    }

    @Test
    fun `a refusal naming no field shows its message above the fields`() {
        val refused = refusedBy(ApiResult.Invalid("Something is wrong."), draftOf(field("1", "text")))

        assertTrue(refused.fields.isEmpty())
        assertEquals("Something is wrong.", refused.section)
    }

    @Test
    fun `focus goes to the first field in template order, then row order`() {
        val draft = draftOf(field("1", "text"), field("2", "text"), repeater(field("11", "text")))

        assertEquals(FieldPath("1"), firstInOrder(draft, listOf(FieldPath("10", 1, "11"), FieldPath("2"), FieldPath("1"))))
        assertEquals(FieldPath("10", 0, "11"), firstInOrder(draft, listOf(FieldPath("10", 1, "11"), FieldPath("10", 0, "11"))))
        assertNull(firstInOrder(draft, emptyList()))
    }

    @Test
    fun `small helpers`() {
        assertEquals("Work", itemLabel(labels, 1))
        assertNull(itemLabel(labels, 9))
        assertNull(itemLabel(null, 1))
        assertEquals(BigDecimal("3.14"), numberOf(" 3,14 "))
        assertNull(numberOf(""))
        assertNull(durationMinutes(FieldDraft.Duration("1", "x")))
        assertEquals(listOf("street", "extended", "po_box", "city", "region", "postal_code"), addressParts)
    }
}
