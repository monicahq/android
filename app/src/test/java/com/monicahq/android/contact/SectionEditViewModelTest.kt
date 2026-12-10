/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SectionEditViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val store = ViewModelStore()
    private val files = FakePhotoSource()
    private val savePath = "/api/v1/vaults/vault-1/contacts/c1/sections/s1"

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private var created = 0

    private fun viewModel(
        sectionId: String = "s1",
        handle: SavedStateHandle = SavedStateHandle(),
    ): SectionEditViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    SectionEditViewModel(
                        "vault-1",
                        "c1",
                        sectionId,
                        graph.contactRepository,
                        graph.searchRepository,
                        files,
                        handle,
                    )
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", SectionEditViewModel::class]
    }

    private suspend fun SectionEditViewModel.awaitState(predicate: (SectionEditUiState) -> Boolean): SectionEditUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    private suspend fun SectionEditViewModel.ready(): SectionEditUiState = awaitState { !it.loading }

    private fun SectionEditViewModel.value(path: FieldPath): FieldDraft? = uiState.value.draft?.valueAt(path)

    private fun json(text: String) = Json.parseToJsonElement(text)

    private fun offered(
        offer: String,
        input: String? = null,
        required: Boolean = false,
        reminder: String? = null,
    ): JsonObject =
        buildJsonObject {
            put("is_required", required)
            put("offer", json(offer))
            input?.let { put("input", json(it)) }
            reminder?.let { put("reminder_input", json(it)) }
        }

    private val child = ContactJson.field("13", "Name", "text", extra = offered("{}", required = true))

    /** A section holding one field of each kind the editor knows. */
    private val work =
        ContactJson.section(
            "s1",
            "Work",
            ContactJson.field("1", "Job", "text", "Chef", extra = offered("{}", """{"value":"Chef"}""", required = true)),
            ContactJson.field(
                "2",
                "Email",
                "email",
                extra =
                    offered(
                        """{"items":[{"id":31,"label":"Work"},{"id":32,"label":"Other","takes_wording":true}]}""",
                        """{"value":"c@bing.com","label_id":31}""",
                    ),
            ),
            ContactJson.field("3", "Years", "number", extra = offered("""{"min":0,"max":10}""")),
            ContactJson.field("4", "Commute", "duration", extra = offered("{}")),
            ContactJson.field("5", "Remote", "boolean", extra = offered("{}")),
            ContactJson.field("6", "Team", "select", extra = offered("""{"items":[{"id":1,"label":"Data"},{"id":2,"label":"Finance"}]}""")),
            ContactJson.field(
                "7",
                "Skills",
                "multiselect",
                extra =
                    offered(
                        """{"items":[{"id":1,"label":"Jokes"},{"id":2,"label":"Old","is_active":false}],"takes_new_choices":true}""",
                        """{"value":[2]}""",
                    ),
            ),
            ContactJson.field("8", "Office", "address", extra = offered("""{"items":[]}""")),
            ContactJson.field(
                "9",
                "Started",
                "recurring_date",
                extra = offered("""{"takes_reminder":true,"year_may_be_unknown":true}""", """{"value":"1994-09-22"}"""),
            ),
            ContactJson.field(
                "10",
                "Employer",
                "relation",
                extra = offered("""{"relation":{"target":"entity","entity_type":{"id":"et1","name":"Organization"}}}"""),
            ),
            ContactJson.field(
                "11",
                "CV",
                "file",
                fileName = "cv.pdf",
                extra = offered("""{"accepted_mime_types":["application/pdf"],"max_file_size":100}"""),
            ),
            ContactJson.field(
                "12",
                "Colleagues",
                "repeater",
                rows = listOf(listOf(ContactJson.field("13", "Name", "text", "Ross", extra = offered("{}", """{"value":"Ross"}""")))),
                extra =
                    buildJsonObject {
                        put(
                            "offer",
                            buildJsonObject {
                                put("rows_max", 2)
                                put("fields", kotlinx.serialization.json.JsonArray(listOf(child)))
                            },
                        )
                    },
            ),
        )

    /** Signed in with Chandler's pages read, as the contact's screen leaves them before the editor opens. */
    private suspend fun signedIn() {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] =
            FakeMonica.ContactFixture(
                contact = ContactJson.contact("c1", "Chandler Bing"),
                pages = ContactJson.pages(ContactJson.page("p1", "Work", work)),
            )
        graph.contactRepository.part("vault-1", "c1", ContactPart.Pages)
        monica.overrides[savePath] = { FakeMonica.json("""{"data":${ContactJson.contact("c1", "Chandler Bing")}}""") }
        monica.requests.clear()
    }

    private fun saved() = monica.requestsTo(savePath)

    private fun sentFields(): JsonObject =
        Json
            .parseToJsonElement(
                saved()
                    .single()
                    .body
                    ?.utf8()
                    .orEmpty(),
            ).jsonObject

    // Opening (US1)

    @Test
    fun `the editor opens on the section kept, every field filled, nothing changed`() =
        runTest {
            signedIn()
            val vm = viewModel()

            val ui = vm.ready()

            val draft = ui.draft ?: error("no draft")
            assertEquals("Work", draft.title)
            assertEquals(12, draft.values.size)
            assertEquals(FieldDraft.Text("Chef"), draft.values["1"])
            assertEquals(FieldDraft.Labelled("c@bing.com", 31), draft.values["2"])
            assertFalse(draft.isChanged)
            assertTrue(monica.requests.isEmpty())
        }

    @Test
    fun `a section no longer there says so, and closing it reads the page again`() =
        runTest {
            signedIn()
            val vm = viewModel("gone")

            assertTrue(vm.ready().gone)
            vm.goneSeen()

            assertTrue(vm.uiState.value.edited)
            assertTrue(vm.uiState.value.closed)
        }

    // Typing (US1, US2)

    @Test
    fun `each input takes what is typed or picked`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()

            vm.setText(FieldPath("1"), "Statistician")
            vm.setText(FieldPath("2"), "chandler@bing.com")
            vm.setLabel(FieldPath("2"), 32)
            vm.setWording(FieldPath("2"), "Home")
            vm.setText(FieldPath("3"), "4")
            vm.setDuration(FieldPath("4"), "1h", "3x0")
            vm.setYesNo(FieldPath("5"), false)
            vm.pick(FieldPath("6"), 2)
            vm.setAddressPart(FieldPath("8"), "city", "New York")
            vm.setLabel(FieldPath("8"), 5)
            vm.setWording(FieldPath("8"), "Loft")
            vm.setDate(FieldPath("9"), LocalDate.of(1995, 1, 2))
            vm.setYearUnknown(FieldPath("9"), true)
            vm.setReminderOn(FieldPath("9"), true)
            vm.setRepeat(FieldPath("9"), "yearly", 5)
            vm.setReminderTime(FieldPath("9"), LocalTime.of(7, 5))
            // An input of another kind ignores what does not fit it.
            vm.setText(FieldPath("5"), "nope")
            vm.setYesNo(FieldPath("1"), true)

            assertEquals(FieldDraft.Text("Statistician"), vm.value(FieldPath("1")))
            assertEquals(FieldDraft.Labelled("chandler@bing.com", 32, "Home"), vm.value(FieldPath("2")))
            assertEquals(FieldDraft.Number("4"), vm.value(FieldPath("3")))
            assertEquals(FieldDraft.Duration("1", "30"), vm.value(FieldPath("4")))
            assertEquals(FieldDraft.YesNo(false), vm.value(FieldPath("5")))
            assertEquals(FieldDraft.Choice(2), vm.value(FieldPath("6")))
            val office = vm.value(FieldPath("8")) as FieldDraft.Address
            assertEquals("New York", office.parts["city"])
            assertEquals(5L, office.labelId)
            assertEquals("Loft", office.wording)
            assertEquals(
                FieldDraft.Date("1995-01-02", yearUnknown = true, reminder = ReminderDraft(true, "yearly", 5, "07:05")),
                vm.value(FieldPath("9")),
            )
            vm.setDate(FieldPath("9"), null)
            assertEquals("", (vm.value(FieldPath("9")) as FieldDraft.Date).date)
        }

    @Test
    fun `a multiple choice ticks offered items, keeps an old one only to untick, and takes new wordings`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()
            val skills = FieldPath("7")

            vm.toggle(skills, 1)
            vm.toggle(skills, 2)
            vm.toggle(skills, 2)
            vm.addNewChoice(skills, " Sarcasm ")
            vm.addNewChoice(skills, "sarcasm")
            vm.addNewChoice(skills, "   ")
            vm.addNewChoice(skills, "JOKES")

            assertEquals(FieldDraft.Choices(listOf(1), listOf("Sarcasm")), vm.value(skills))
            vm.removeNewChoice(skills, "Sarcasm")
            vm.toggle(skills, 1)
            vm.addNewChoice(skills, "jokes")
            assertEquals(FieldDraft.Choices(listOf(1)), vm.value(skills))
        }

    @Test
    fun `typed values come back after the process was stopped, where they still fit`() =
        runTest {
            signedIn()
            val handle = SavedStateHandle()
            val first = viewModel(handle = handle)
            first.ready()
            first.setText(FieldPath("1"), "Statistician")
            first.setYesNo(FieldPath("5"), true)

            handle["section_draft"] =
                handle
                    .get<String>(
                        "section_draft",
                    ).orEmpty()
                    .replace(""""5":{"type":"yes_no","answer":true}""", """"5":{"type":"text","text":"x"}""")
            val again = viewModel(handle = handle)
            again.ready()

            assertEquals(FieldDraft.Text("Statistician"), again.value(FieldPath("1")))
            assertEquals(FieldDraft.YesNo(null), again.value(FieldPath("5")))

            handle["section_draft"] = "not json"
            val broken = viewModel(handle = handle)
            assertFalse(broken.ready().draft?.isChanged ?: true)
        }

    // Closing

    @Test
    fun `closing without a change closes, with one asks first`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()

            vm.setText(FieldPath("1"), "Statistician")
            vm.close()
            assertTrue(vm.uiState.value.askDiscard)
            vm.keepEditing()
            assertFalse(vm.uiState.value.askDiscard)
            assertFalse(vm.uiState.value.closed)
            vm.close()
            vm.discard()

            assertTrue(vm.uiState.value.closed)
            assertFalse(vm.uiState.value.edited)
            assertTrue(saved().isEmpty())

            val untouched = viewModel()
            untouched.ready()
            untouched.close()
            assertTrue(untouched.uiState.value.closed)
        }

    // Saving (US1)

    @Test
    fun `saving with nothing changed closes without writing`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()

            vm.save()

            assertTrue(vm.uiState.value.closed)
            assertTrue(saved().isEmpty())
        }

    @Test
    fun `saving sends only what changed, then closes and the page reads again`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()
            vm.setText(FieldPath("1"), "Statistician")
            vm.setText(FieldPath("3"), "4,5")

            vm.save()
            val ui = vm.awaitState { it.closed }

            assertTrue(ui.edited)
            assertFalse(ui.saving)
            assertEquals(
                buildJsonObject {
                    put("1", "Statistician")
                    put("3", JsonPrimitive(java.math.BigDecimal("4.5")))
                },
                sentFields()["fields"],
            )
            assertEquals("PUT", saved().single().method)
        }

    @Test
    fun `what the app can tell is wrong is shown before sending, and typing clears it`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()
            vm.setText(FieldPath("1"), "")
            vm.setText(FieldPath("3"), "11")

            vm.save()

            val ui = vm.uiState.value
            assertEquals(mapOf(FieldPath("1") to CheckMessage.Required, FieldPath("3") to CheckMessage.OutOfRange(0.0, 10.0)), ui.errors)
            assertEquals(SectionMessage.FieldsToReview, ui.message)
            assertEquals(FieldPath("1"), ui.focus)
            assertEquals(1, ui.focusTick)
            assertTrue(saved().isEmpty())

            vm.setText(FieldPath("1"), "Chef!")
            assertEquals(SectionMessage.FieldsToReview, vm.uiState.value.message)
            vm.setText(FieldPath("3"), "1")
            assertTrue(
                vm.uiState.value.errors
                    .isEmpty(),
            )
            assertNull(vm.uiState.value.message)
        }

    @Test
    fun `the instance's refusal goes under its fields and above them`() =
        runTest {
            signedIn()
            monica.overrides[savePath] = {
                FakeMonica.json("""{"message":"Invalid.","errors":{"fields.2":["Taken."],"fields":["The section changed."]}}""", code = 422)
            }
            val vm = viewModel()
            vm.ready()
            vm.setText(FieldPath("2"), "ross@geller.com")

            vm.save()
            val ui = vm.awaitState { it.errors.isNotEmpty() }

            assertEquals(mapOf(FieldPath("2") to CheckMessage.Instance("Taken.")), ui.errors)
            assertEquals(SectionMessage.Instance("The section changed."), ui.message)
            assertEquals(FieldPath("2"), ui.focus)
            assertFalse(ui.saving)
            assertFalse(ui.closed)
        }

    @Test
    fun `an instance not reached keeps everything typed, and a contact gone says so`() =
        runTest {
            signedIn()
            monica.overrides[savePath] = { FakeMonica.json("""{"message":"Down"}""", code = 500) }
            val vm = viewModel()
            vm.ready()
            vm.setText(FieldPath("1"), "Statistician")

            vm.save()
            val ui = vm.awaitState { it.message is SectionMessage.NotReached }

            assertFalse(ui.saving)
            assertEquals(FieldDraft.Text("Statistician"), vm.value(FieldPath("1")))

            monica.overrides[savePath] = { FakeMonica.json("""{"message":"Gone"}""", code = 404) }
            vm.save()
            assertTrue(vm.awaitState { it.gone }.draft?.isChanged == true)
        }

    // Rows (US3)

    @Test
    fun `rows are added up to the most allowed, focused, and removed with their messages`() =
        runTest {
            signedIn()
            val vm = viewModel()
            vm.ready()

            vm.addRow("12")
            assertEquals(FieldPath("12", 1, "13"), vm.uiState.value.focus)
            vm.addRow("12")
            assertEquals(2, (vm.value(FieldPath("12")) as FieldDraft.Rows).rows.size)

            vm.save()
            assertEquals(CheckMessage.Required, vm.uiState.value.errors[FieldPath("12", 1, "13")])
            val tick = vm.uiState.value.focusTick
            vm.removeRow("12", 1)
            // Said aloud, and focus goes back to the field since the row's Remove button is gone.
            assertEquals(RowRemoved("12", 2), vm.uiState.value.rowRemoved)
            assertEquals(FieldPath("12"), vm.uiState.value.focus)
            assertEquals(tick + 1, vm.uiState.value.focusTick)
            vm.removeRow("12", 7)
            vm.removeRow("nope", 0)
            assertEquals(tick + 1, vm.uiState.value.focusTick)
            vm.addRow("nope")

            assertEquals(
                listOf("Ross"),
                (vm.value(FieldPath("12")) as FieldDraft.Rows).rows.map { (it.values["13"] as FieldDraft.Text).text },
            )
            assertTrue(
                vm.uiState.value.errors
                    .isEmpty(),
            )
            vm.setText(FieldPath("12", 0, "13"), "Ross Geller")
            vm.save()
            vm.awaitState { it.closed }
            val row = (sentFields()["fields"]?.jsonObject?.get("12") as kotlinx.serialization.json.JsonArray)[0].jsonObject
            assertEquals(JsonPrimitive("Ross Geller"), row["values"]?.jsonObject?.get("13"))
        }

    // Countries (US2)

    @Test
    fun `countries are read once, filtered without accents, and picked`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/countries"] = {
                FakeMonica.json("""{"data":[{"code":"CI","name":"Côte d’Ivoire"},{"code":"FR","name":"France"}]}""")
            }
            val vm = viewModel()
            vm.ready()

            vm.openCountries(FieldPath("8"))
            val picker = vm.awaitState { (it.picker as? Picker.Countries)?.countries != null }.picker as Picker.Countries
            vm.filterCountries("cote")
            assertEquals(listOf("CI"), (vm.uiState.value.picker as Picker.Countries).shown.map { it.code })
            assertEquals(2, picker.shown.size)
            vm.pickCountry(Country("FR", "France"))

            assertNull(vm.uiState.value.picker)
            assertEquals("FR", (vm.value(FieldPath("8")) as FieldDraft.Address).countryCode)
            vm.openCountries(FieldPath("8"))
            vm.pickCountry(null)
            assertEquals("", (vm.value(FieldPath("8")) as FieldDraft.Address).countryCode)
            assertEquals(1, monica.requestsTo("/api/v1/countries").size)
        }

    @Test
    fun `countries that cannot be read offer to try again`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/countries"] = { FakeMonica.json("""{"message":"Down"}""", code = 500) }
            val vm = viewModel()
            vm.ready()

            vm.openCountries(FieldPath("8"))
            vm.awaitState { (it.picker as? Picker.Countries)?.failed == true }
            monica.overrides["/api/v1/countries"] = { FakeMonica.json("""{"data":[{"code":"FR","name":"France"}]}""") }
            vm.retryCountries()

            val picker = vm.awaitState { (it.picker as? Picker.Countries)?.countries != null }.picker as Picker.Countries
            assertFalse(picker.failed)
            vm.closePicker()
            assertNull(vm.uiState.value.picker)
        }

    // Relations (US4)

    @Test
    fun `a relation searches its kind of record, leaves the contact out, and is picked or cleared`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/search"] = {
                FakeMonica.json(
                    """{"data":[{"group":"entity-type-et1","label":"Organization","results":[
                    {"type":"entity","id":"e1","name":"Central Perk"},{"type":"entity","id":"c1","name":"Chandler himself"}]}]}""",
                )
            }
            val vm = viewModel()
            vm.ready()
            val employer = FieldPath("10")

            vm.openRecords(employer)
            vm.searchRecords("c")
            assertFalse((vm.uiState.value.picker as Picker.Records).searching)
            vm.searchRecords("central")
            val picker = vm.awaitState { (it.picker as? Picker.Records)?.results?.isNotEmpty() == true }.picker as Picker.Records

            val perk = LinkedRecord(RecordKind.Entity, "e1", "Central Perk", entityType = "Organization")
            assertEquals(listOf(perk), picker.results)
            assertEquals(RelationTarget(RecordKind.Entity, "et1", "Organization"), picker.target)
            vm.pickRecord(perk)
            assertNull(vm.uiState.value.picker)
            assertEquals(FieldDraft.Relation(perk), vm.value(employer))
            vm.clearRelation(employer)
            assertEquals(FieldDraft.Relation(null), vm.value(employer))
            vm.openRecords(FieldPath("1"))
            assertNull(vm.uiState.value.picker)
        }

    @Test
    fun `a search that fails says so`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/vaults/vault-1/search"] = { FakeMonica.json("""{"message":"Down"}""", code = 500) }
            val vm = viewModel()
            vm.ready()

            vm.openRecords(FieldPath("10"))
            vm.searchRecords("central")

            assertTrue((vm.awaitState { (it.picker as? Picker.Records)?.failed == true }.picker as Picker.Records).results.isEmpty())
        }

    // Files (US4)

    @Test
    fun `a picked file is checked at once, and an unreadable one is marked`() =
        runTest {
            signedIn()
            files.files["content://notes.txt"] = ReadFile("notes.txt", "text/plain", 10, byteArrayOf(1))
            val vm = viewModel()
            vm.ready()

            vm.filePicked("11", null)
            vm.filePicked("11", "content://missing")
            assertEquals(CheckMessage.Unreadable, vm.awaitState { it.errors.isNotEmpty() }.errors[FieldPath("11")])
            vm.filePicked("11", "content://notes.txt")

            assertEquals(
                CheckMessage.FileKindRefused,
                vm
                    .awaitState {
                        it.errors[FieldPath("11")] == CheckMessage.FileKindRefused
                    }.errors[FieldPath("11")],
            )
            assertEquals("notes.txt", (vm.value(FieldPath("11")) as FieldDraft.File).picked?.name)
        }

    @Test
    fun `a new file is sent as a form, and a removed one can be kept again`() =
        runTest {
            signedIn()
            files.files["content://cv2.pdf"] = ReadFile("cv2.pdf", "application/pdf", 3, byteArrayOf(1, 2, 3))
            val vm = viewModel()
            vm.ready()
            val stored = (vm.value(FieldPath("11")) as FieldDraft.File).kept

            vm.removeFile("11")
            assertNull((vm.value(FieldPath("11")) as FieldDraft.File).kept)
            vm.keepFile("11")
            assertEquals(stored, (vm.value(FieldPath("11")) as FieldDraft.File).kept)
            vm.filePicked("11", "content://cv2.pdf")
            vm.awaitState { (it.draft?.valueAt(FieldPath("11")) as? FieldDraft.File)?.picked != null }
            vm.removeFile("11")
            assertEquals(FieldDraft.File(kept = stored), vm.value(FieldPath("11")))
            vm.filePicked("11", "content://cv2.pdf")
            vm.awaitState { (it.draft?.valueAt(FieldPath("11")) as? FieldDraft.File)?.picked != null }

            vm.save()
            vm.awaitState { it.closed }

            val sent = saved().single()
            assertEquals("POST", sent.method)
            assertTrue(
                sent.body
                    ?.utf8()
                    .orEmpty()
                    .contains("filename=\"cv2.pdf\""),
            )
        }

    @Test
    fun `a file that can no longer be read, or grew too large, stops the save`() =
        runTest {
            signedIn()
            files.files["content://cv2.pdf"] = ReadFile("cv2.pdf", "application/pdf", 3, byteArrayOf(1, 2, 3))
            val vm = viewModel()
            vm.ready()
            vm.filePicked("11", "content://cv2.pdf")
            vm.awaitState { (it.draft?.valueAt(FieldPath("11")) as? FieldDraft.File)?.picked != null }

            files.files["content://cv2.pdf"] = ReadFile("cv2.pdf", "application/pdf", 500, byteArrayOf(1))
            vm.save()
            assertEquals(CheckMessage.FileTooLarge(100), vm.awaitState { it.errors.isNotEmpty() }.errors[FieldPath("11")])

            files.files.clear()
            vm.save()
            assertEquals(
                CheckMessage.Unreadable,
                vm.awaitState { it.errors[FieldPath("11")] == CheckMessage.Unreadable }.errors[FieldPath("11")],
            )
            // Marked unreadable, the save asks for another file before trying again.
            vm.save()
            assertEquals(SectionMessage.FieldsToReview, vm.uiState.value.message)
            assertTrue(saved().isEmpty())
        }
}
