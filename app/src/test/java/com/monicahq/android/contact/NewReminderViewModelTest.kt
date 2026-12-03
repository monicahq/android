package com.monicahq.android.contact

import androidx.lifecycle.SavedStateHandle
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

class NewReminderViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica()
    private val graph = TestGraph()
    private val store = ViewModelStore()
    private var created = 0

    /** 2026-12-03 10:30 UTC: the 3rd in Paris and New York. */
    private val now = ZonedDateTime.parse("2026-12-03T10:30:00Z").toInstant().toEpochMilli()

    private val remindersPath = "/api/v1/vaults/vault-1/contacts/c1/reminders"

    @After
    fun tearDown() {
        store.clear()
        monica.close()
    }

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle()): NewReminderViewModel {
        val factory =
            viewModelFactory {
                initializer {
                    NewReminderViewModel("vault-1", "c1", graph.contactRepository, saved, clock = { now }, systemZone = { "Europe/Paris" })
                }
            }
        return ViewModelProvider.create(store, factory)["${created++}", NewReminderViewModel::class]
    }

    private suspend fun signedIn() {
        graph.signIn(monica)
        monica.addVaults("Personal")
        monica.contactPages["vault-1/c1"] = ContactRepositoryTest.chandler()
        monica.requests.clear()
    }

    private suspend fun NewReminderViewModel.await(predicate: (NewReminderUiState) -> Boolean): NewReminderUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(predicate) } }

    /** Open, with the person's own zone answered. */
    private suspend fun opened(saved: SavedStateHandle = SavedStateHandle()): NewReminderViewModel =
        viewModel(saved).also {
            it.open("Chandler Bing")
            it.await { state -> state.timeZone == "America/New_York" }
        }

    private fun NewReminderViewModel.fill() {
        onNameChange("Ask how the new job is going")
        onDateChange(LocalDate.of(2026, 12, 8))
    }

    private fun sent(): Map<String, String> =
        Json
            .parseToJsonElement(
                monica
                    .requestsTo(remindersPath)
                    .single()
                    .body
                    ?.utf8()
                    .orEmpty(),
            ).jsonObject
            .mapValues { it.value.toString().trim('"') }

    private fun refuse(vararg fields: Pair<String, String>) {
        val errors = fields.joinToString(",") { (key, message) -> "\"$key\":[\"$message\"]" }
        monica.overrides[remindersPath] = { FakeMonica.json("""{"message":"Refused.","errors":{$errors}}""", code = 422) }
    }

    // US1: open, fill, add

    @Test
    fun `the sheet opens empty, at nine, in the phone's zone until the instance answers`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/me"] =
                { FakeMonica.delayed(FakeMonica.json("""{"data":{"attributes":{"timezone":"Asia/Tokyo"}}}"""), 300) }
            val viewModel = viewModel()

            viewModel.open("Chandler Bing")

            val first = viewModel.uiState.value
            assertTrue(first.open)
            assertEquals("Chandler Bing", first.contactName)
            assertEquals("", first.name)
            assertNull(first.startsOn)
            assertEquals(ReminderCadence.Once, first.cadence)
            assertEquals(LocalTime.of(9, 0), first.time)
            assertEquals("Europe/Paris", first.timeZone)
            assertEquals(LocalDate.of(2026, 12, 3), first.firstSelectableDay)
            assertFalse(first.canAdd)
            assertEquals("Asia/Tokyo", viewModel.await { it.timeZone == "Asia/Tokyo" }.timeZone)
        }

    @Test
    fun `the phone's zone stays when the instance cannot say the person's`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 503) }
            val viewModel = viewModel()

            viewModel.open("Chandler Bing")
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (monica.requestsTo("/api/v1/me").isEmpty()) Thread.sleep(10) } }

            assertEquals("Europe/Paris", viewModel.uiState.value.timeZone)
        }

    @Test
    fun `a reminder can be added once it says something and has a date`() =
        runTest {
            signedIn()
            val viewModel = opened()

            viewModel.onNameChange("   ")
            viewModel.onDateChange(LocalDate.of(2026, 12, 8))
            assertFalse(viewModel.uiState.value.canAdd)
            viewModel.onNameChange("Ask how the new job is going")
            assertTrue(viewModel.uiState.value.canAdd)
        }

    @Test
    fun `what the reminder says stops at 255 characters`() =
        runTest {
            signedIn()
            val viewModel = opened()

            viewModel.onNameChange("😀".repeat(300))

            assertEquals(
                255,
                viewModel.uiState.value.name
                    .codePointCount(0, viewModel.uiState.value.name.length),
            )
        }

    @Test
    fun `adding sends the reminder once, closes the sheet and says it is added`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()
            viewModel.add()

            val state = viewModel.await { it.added }
            assertFalse(state.open)
            assertEquals("", state.name)
            assertEquals(
                mapOf(
                    "name" to "Ask how the new job is going",
                    "starts_on" to "2026-12-08",
                    "cadence" to "once",
                    "time" to "09:00",
                    "timezone" to "America/New_York",
                ),
                sent(),
            )
            viewModel.addedShown()
            assertFalse(viewModel.uiState.value.added)
        }

    @Test
    fun `nothing is sent while the form is incomplete`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.onNameChange("Ask how the new job is going")

            viewModel.add()

            assertTrue(monica.requestsTo(remindersPath).isEmpty())
            assertTrue(viewModel.uiState.value.open)
        }

    @Test
    fun `closing drops what was typed, but not while the reminder is being sent`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = { FakeMonica.delayed(FakeMonica.json("""{"data":{}}""", code = 201), 300) }
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()
            viewModel.close()
            assertTrue(viewModel.uiState.value.open)
            assertTrue(viewModel.uiState.value.saving)
            viewModel.onNameChange("Changed while sending")
            assertEquals("Ask how the new job is going", viewModel.uiState.value.name)
            viewModel.await { it.added }

            viewModel.open("Chandler Bing")
            viewModel.onNameChange("Something else")
            viewModel.close()
            assertEquals(NewReminderUiState(), viewModel.uiState.value)
        }

    @Test
    fun `opening twice keeps what was typed`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()

            viewModel.open("Chandler Bing")

            assertEquals("Ask how the new job is going", viewModel.uiState.value.name)
        }

    @Test
    fun `the sheet comes back as it was after a rotation or the process being stopped`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            val first = opened(saved)
            first.fill()
            first.onCadenceChange(ReminderCadence.Monthly)
            first.onIntervalChange("3")
            first.toggleTime()
            first.onTimeChange(LocalTime.of(18, 30))
            first.onTimeZoneChange("Asia/Tokyo")

            val again = viewModel(saved).uiState.value

            assertEquals(first.uiState.value, again)
            assertTrue(again.open)
        }

    @Test
    fun `a closed sheet stays closed after a rotation`() =
        runTest {
            signedIn()
            val saved = SavedStateHandle()
            opened(saved).close()

            assertFalse(viewModel(saved).uiState.value.open)
        }

    // US2: repeat

    @Test
    fun `a repeating reminder sends its interval, a once one does not`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()
            viewModel.onCadenceChange(ReminderCadence.Monthly)
            viewModel.onIntervalChange("3")

            viewModel.add()
            viewModel.await { it.added }

            assertEquals("monthly", sent()["cadence"])
            assertEquals("3", sent()["interval"])
        }

    @Test
    fun `going back to Once forgets the interval`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()
            viewModel.onCadenceChange(ReminderCadence.Weekly)
            viewModel.onIntervalChange("0")
            assertTrue(viewModel.uiState.value.intervalInvalid)
            assertFalse(viewModel.uiState.value.canAdd)

            viewModel.onCadenceChange(ReminderCadence.Once)
            assertFalse(viewModel.uiState.value.intervalInvalid)
            viewModel.add()
            viewModel.await { it.added }

            assertNull(sent()["interval"])
        }

    @Test
    fun `an interval keeps at most three characters`() =
        runTest {
            signedIn()
            val viewModel = opened()

            viewModel.onIntervalChange("12345")

            assertEquals("123", viewModel.uiState.value.intervalText)
        }

    // US3: time and zone

    @Test
    fun `a chosen time and zone are sent, and the calendar follows the zone`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()

            viewModel.toggleTime()
            assertTrue(viewModel.uiState.value.timeOpen)
            viewModel.onTimeChange(LocalTime.of(18, 30))
            viewModel.onTimeZoneChange("Pacific/Kiritimati")
            assertEquals(LocalDate.of(2026, 12, 4), viewModel.uiState.value.firstSelectableDay)
            viewModel.toggleTime()
            assertFalse(viewModel.uiState.value.timeOpen)
            viewModel.onDateChange(LocalDate.of(2026, 12, 8))
            viewModel.add()
            viewModel.await { it.added }

            assertEquals("18:30", sent()["time"])
            assertEquals("Pacific/Kiritimati", sent()["timezone"])
        }

    @Test
    fun `a zone the person chose is not replaced by a late answer from the instance`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/me"] = {
                FakeMonica.delayed(FakeMonica.json("""{"data":{"attributes":{"timezone":"America/New_York"}}}"""), 300)
            }
            val viewModel = viewModel()
            viewModel.open("Chandler Bing")

            viewModel.onTimeZoneChange("Asia/Tokyo")
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (monica.requestsTo("/api/v1/me").isEmpty()) Thread.sleep(10) } }
            withContext(Dispatchers.Default) { Thread.sleep(500) }

            assertEquals("Asia/Tokyo", viewModel.uiState.value.timeZone)
            assertTrue(viewModel.uiState.value.timeZoneChosen)
        }

    // US4: refusals

    @Test
    fun `each refusal shows under its field and the form is kept`() =
        runTest {
            signedIn()
            refuse(
                "name" to "Say what the reminder is about.",
                "starts_on" to "A reminder cannot start in the past.",
                "interval" to "A reminder cannot come back that many times over.",
                "time" to "The time for this reminder has already passed today.",
                "timezone" to "This is not a time zone the application knows.",
            )
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()
            val state = viewModel.await { !it.saving && it.fieldErrors.isNotEmpty() }

            assertEquals(ReminderField.entries.toSet(), state.fieldErrors.keys)
            assertEquals(ReminderField.Name, state.focusField)
            assertEquals("The time for this reminder has already passed today.", state.fieldErrors[ReminderField.Time])
            assertNull(state.generalError)
            assertTrue(state.open)
            assertTrue(state.timeOpen)
            assertEquals("Ask how the new job is going", state.name)
        }

    @Test
    fun `the focus goes to the first field refused, in the form's order, once`() =
        runTest {
            signedIn()
            refuse("timezone" to "This is not a time zone the application knows.", "starts_on" to "A reminder cannot start in the past.")
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()
            assertEquals(ReminderField.StartsOn, viewModel.await { it.focusField != null }.focusField)

            viewModel.focusMoved()
            assertNull(viewModel.uiState.value.focusField)
        }

    @Test
    fun `editing a field clears what the instance said about it, and only it`() =
        runTest {
            signedIn()
            refuse("name" to "Say what the reminder is about.", "starts_on" to "A reminder cannot start in the past.")
            val viewModel = opened()
            viewModel.fill()
            viewModel.add()
            viewModel.await { it.fieldErrors.isNotEmpty() }

            viewModel.onNameChange("Call about the flat")

            assertEquals(setOf(ReminderField.StartsOn), viewModel.uiState.value.fieldErrors.keys)
        }

    @Test
    fun `a refusal naming no field of the form shows above the buttons`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = { FakeMonica.json("""{"message":"This contact is archived.","errors":{}}""", code = 422) }
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()

            assertEquals("This contact is archived.", viewModel.await { it.generalError != null }.generalError)
        }

    @Test
    fun `a refusal about another field shows as the instance put it`() =
        runTest {
            signedIn()
            refuse("cadence" to "The selected cadence is invalid.")
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()

            val state = viewModel.await { it.generalError != null }
            assertEquals("The selected cadence is invalid.", state.generalError)
            assertTrue(state.fieldErrors.isEmpty())
        }

    @Test
    fun `offline, the form is kept and can be sent again`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = { FakeMonica.json("{}", code = 503) }
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()
            val failed = viewModel.await { it.connectionError != null }
            assertEquals(AuthError.Unavailable, failed.connectionError)
            assertTrue(failed.canAdd)

            monica.overrides.remove(remindersPath)
            viewModel.add()
            val added = viewModel.await { it.added }
            assertNull(added.connectionError)
        }

    @Test
    fun `a key not allowed to write says so`() =
        runTest {
            signedIn()
            monica.overrides[remindersPath] = { FakeMonica.json("""{"message":"Forbidden."}""", code = 403) }
            val viewModel = opened()
            viewModel.fill()

            viewModel.add()

            assertEquals(AuthError.NotAllowed, viewModel.await { it.connectionError != null }.connectionError)
        }

    @Test
    fun `a contact gone closes the sheet and says so`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()
            monica.contactPages.remove("vault-1/c1")

            viewModel.add()

            val state = viewModel.await { it.contactGone }
            assertFalse(state.open)
            viewModel.contactGoneShown()
            assertFalse(viewModel.uiState.value.contactGone)
        }

    @Test
    fun `the session ending closes the sheet without a message`() =
        runTest {
            signedIn()
            val viewModel = opened()
            viewModel.fill()
            monica.validAccessToken = null
            monica.validRefreshToken = null

            viewModel.add()

            val state = viewModel.await { !it.open }
            assertEquals(NewReminderUiState(), state)
        }
}
