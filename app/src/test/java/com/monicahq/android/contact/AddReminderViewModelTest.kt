/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** The "Add a reminder" sheet (specs/010-add-contact-reminder/data-model.md). */
class AddReminderViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val store = ViewModelStore()
    private var today = LocalDate.of(2026, 12, 3)
    private var timezone: String? = "Europe/Paris"
    private val path = "/api/v1/vaults/vault-1/contacts/c1/reminders"

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private suspend fun viewModel(): AddReminderViewModel {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] = FakeMonica.ContactFixture(contact = ContactJson.contact("c1", "Chandler Bing"))
        val factory =
            viewModelFactory {
                initializer { AddReminderViewModel("vault-1", "c1", graph.contactRepository, { timezone }, { today }) }
            }
        return ViewModelProvider.create(store, factory)[AddReminderViewModel::class].also { it.open("Chandler Bing") }
    }

    private fun AddReminderViewModel.fill(
        name: String = "Ask how the new job is going",
        date: LocalDate = LocalDate.of(2027, 1, 10),
    ) {
        onNameChange(name)
        onDateChange(date)
    }

    private suspend fun AddReminderViewModel.awaitAnswered(): AddReminderUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first { !it.saving } } }

    private fun posted() = monica.requestsTo(path).filter { it.method == "POST" }

    private fun refuse(body: String) {
        monica.overrides[path] = { FakeMonica.json(body, code = 422) }
    }

    // US1: add a reminder

    @Test
    fun `it opens empty, about the contact, once, at nine in the person's zone`() =
        runTest {
            val state = viewModel().uiState.value

            assertEquals(
                AddReminderUiState(open = true, contactName = "Chandler Bing", timezone = "Europe/Paris", today = today),
                state,
            )
            assertEquals(Repeat.Once, state.repeat)
            assertEquals(LocalTime.of(9, 0), state.time)
            assertFalse(state.canAdd)
        }

    @Test
    fun `it needs a name that is not only spaces, and a date`() =
        runTest {
            val viewModel = viewModel()

            viewModel.onNameChange("   ")
            viewModel.onDateChange(today)
            assertFalse(viewModel.uiState.value.canAdd)
            viewModel.add()
            assertTrue(posted().isEmpty())

            viewModel.onNameChange("Call him")
            assertTrue(viewModel.uiState.value.canAdd)
        }

    @Test
    fun `the name stops at 255 characters, an emoji counting as one, and its count shows near the end`() =
        runTest {
            val viewModel = viewModel()

            viewModel.onNameChange("🎂".repeat(300))

            val state = viewModel.uiState.value
            assertEquals(255, state.nameLength)
            assertTrue(state.nameCountShown)
            viewModel.onNameChange("a".repeat(229))
            assertFalse(viewModel.uiState.value.nameCountShown)
        }

    @Test
    fun `adding sends what the sheet shows, once, and says it was added`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            viewModel.onRepeatChange(Repeat.Monthly)
            viewModel.onTimeChange(LocalTime.of(18, 30))

            viewModel.add()
            viewModel.add()

            assertTrue(viewModel.awaitAnswered().added)
            assertEquals(1, posted().size)
            val body =
                Json
                    .parseToJsonElement(posted()[0].body?.utf8().orEmpty())
                    .jsonObject
                    .mapValues { it.value.jsonPrimitive.content }
            assertEquals("Ask how the new job is going", body["name"])
            assertEquals("2027-01-10", body["starts_on"])
            assertEquals("monthly", body["cadence"])
            assertEquals("18:30", body["time"])
            assertEquals("Europe/Paris", body["timezone"])

            viewModel.addedShown()
            assertEquals(AddReminderUiState(), viewModel.uiState.value)
        }

    @Test
    fun `without a known zone, the instance's own is used`() =
        runTest {
            timezone = null
            val viewModel = viewModel()
            viewModel.fill()

            viewModel.add()

            assertTrue(viewModel.awaitAnswered().added)
            assertFalse("timezone" in posted()[0].body?.utf8().orEmpty())
        }

    @Test
    fun `closing forgets everything, but not while sending`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            monica.overrides[path] = { FakeMonica.delayed(FakeMonica.json("""{"data":{}}""", 201), 300) }

            viewModel.add()
            viewModel.close()
            viewModel.onRepeatChange(Repeat.Yearly)
            assertTrue(viewModel.uiState.value.open)
            assertEquals(Repeat.Once, viewModel.uiState.value.repeat)
            viewModel.awaitAnswered()

            viewModel.addedShown()
            viewModel.open("Chandler Bing")
            viewModel.fill()
            viewModel.close()
            assertEquals(AddReminderUiState(), viewModel.uiState.value)
        }

    // US2: the pickers

    @Test
    fun `the date and the time are set from the pickers`() =
        runTest {
            val viewModel = viewModel()

            viewModel.onDateChange(LocalDate.of(2027, 2, 1))
            viewModel.onTimeChange(LocalTime.of(7, 45))

            assertEquals(LocalDate.of(2027, 2, 1), viewModel.uiState.value.date)
            assertEquals(LocalTime.of(7, 45), viewModel.uiState.value.time)
        }

    @Test
    fun `today is read when the sheet opens`() =
        runTest {
            val viewModel = viewModel()
            today = LocalDate.of(2026, 12, 4)

            viewModel.close()
            viewModel.open("Chandler Bing")

            assertEquals(LocalDate.of(2026, 12, 4), viewModel.uiState.value.today)
        }

    @Test
    fun `the picker offers today and later, never a day before`() {
        val today = LocalDate.of(2026, 12, 3)
        assertTrue(isSelectable(pickerMillis(today), today))
        assertTrue(isSelectable(pickerMillis(today.plusDays(1)), today))
        assertFalse(isSelectable(pickerMillis(today.minusDays(1)), today))
    }

    @Test
    fun `the picker's UTC midnight is the same calendar day in any zone`() {
        val millis =
            LocalDate
                .of(2027, 1, 10)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        assertEquals(LocalDate.of(2027, 1, 10), localDateFromPicker(millis))
        assertEquals(LocalDate.of(2027, 1, 10), localDateFromPicker(millis + 23 * 3_600_000))
        assertEquals(millis, pickerMillis(LocalDate.of(2027, 1, 10)))
    }

    @Test
    fun `each repeat has its own helper line`() {
        assertEquals(
            Repeat.entries.size,
            Repeat.entries
                .map { it.helper }
                .toSet()
                .size,
        )
    }

    // US3: refusals and failures

    @Test
    fun `a refusal goes under the field it names, and clears when that field changes`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            refuse(
                """{"message":"Invalid.","errors":{"name":["Say what the reminder is about."],""" +
                    """"starts_on":["A reminder cannot start in the past."],"time":["The time for this reminder has already passed today."]}}""",
            )

            viewModel.add()
            val state = viewModel.awaitAnswered()

            assertEquals("Say what the reminder is about.", state.nameError)
            assertEquals("A reminder cannot start in the past.", state.dateError)
            assertEquals("The time for this reminder has already passed today.", state.timeError)
            assertNull(state.generalError)
            assertEquals("Ask how the new job is going", state.name)

            viewModel.onNameChange("Call")
            viewModel.onDateChange(today)
            viewModel.onTimeChange(LocalTime.of(23, 0))
            val cleared = viewModel.uiState.value
            assertNull(cleared.nameError)
            assertNull(cleared.dateError)
            assertNull(cleared.timeError)
        }

    @Test
    fun `a refusal about another field, or about none, is shown above the buttons`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()

            refuse("""{"message":"Invalid.","errors":{"timezone":["This is not a time zone the application knows."]}}""")
            viewModel.add()
            assertEquals("This is not a time zone the application knows.", viewModel.awaitAnswered().generalError)

            refuse("""{"message":"This contact is archived, so a reminder about them would never be sent."}""")
            viewModel.add()
            assertEquals("This contact is archived, so a reminder about them would never be sent.", viewModel.awaitAnswered().generalError)
        }

    @Test
    fun `an unreachable instance keeps everything typed, and adding again sends again`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            viewModel.onRepeatChange(Repeat.Weekly)
            monica.overrides[path] = { FakeMonica.json("{}", 503) }

            viewModel.add()
            val failed = viewModel.awaitAnswered()

            assertEquals(AuthError.Unavailable, failed.connectionError)
            assertEquals("Ask how the new job is going", failed.name)
            assertEquals(Repeat.Weekly, failed.repeat)
            assertFalse(failed.added)

            monica.overrides.remove(path)
            viewModel.add()
            assertNull(viewModel.uiState.value.connectionError)
            assertTrue(viewModel.awaitAnswered().added)
            assertEquals(2, posted().size)
        }

    @Test
    fun `a contact gone meanwhile is a server error`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            monica.overrides[path] = { FakeMonica.json("""{"message":"Not found."}""", 404) }

            viewModel.add()

            assertEquals(AuthError.ServerError, viewModel.awaitAnswered().connectionError)
        }

    @Test
    fun `a session that ended stops sending and shows nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.fill()
            graph.sessionManager.logOut()

            viewModel.add()
            val state = viewModel.awaitAnswered()

            assertFalse(state.added)
            assertNull(state.connectionError)
            assertNull(state.generalError)
        }
}
