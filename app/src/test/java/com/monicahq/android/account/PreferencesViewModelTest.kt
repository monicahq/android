/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.viewModelScope
import com.monicahq.android.FakeMonica
import com.monicahq.android.MainDispatcherRule
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.ZonedDateTime

class PreferencesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monica = FakeMonica().apply { preferencesEndpoints = true }
    private val graph = TestGraph()
    private var deviceZone = "America/New_York"
    private val now = ZonedDateTime.parse("2026-12-07T13:05:00Z").toInstant().toEpochMilli()

    private val made = mutableListOf<PreferencesViewModel>()

    @After
    fun tearDown() {
        made.forEach { it.viewModelScope.cancel() }
        monica.close()
    }

    private suspend fun viewModel(signIn: Boolean = true): PreferencesViewModel {
        if (signIn) graph.signIn(monica)
        return PreferencesViewModel(graph.profileRepository, deviceZone = { deviceZone }, clock = { now }).also { made += it }
    }

    private suspend fun PreferencesViewModel.until(test: (PreferencesUiState) -> Boolean): PreferencesUiState =
        withContext(Dispatchers.Default) { withTimeout(5_000) { uiState.first(test) } }

    private suspend fun PreferencesViewModel.ready(test: (PreferencesUiState.Ready) -> Boolean = { true }): PreferencesUiState.Ready =
        until { it is PreferencesUiState.Ready && test(it) } as PreferencesUiState.Ready

    /** Ready, answered by the instance and with both lists. */
    private suspend fun PreferencesViewModel.loaded(): PreferencesUiState.Ready =
        ready { it.preferences.usesReadableAddresses != null && it.languages.isNotEmpty() && it.zones.isNotEmpty() }

    // Loading (US1)

    @Test
    fun `the preferences show once the instance answered, with its lists and the preview`() =
        runTest {
            monica.person = monica.person.copy(timeFormat = "12", dateFormat = "Y-m-d")
            val viewModel = viewModel()

            val state = viewModel.loaded()
            assertEquals(TimeFormat.Twelve, state.preferences.timeFormat)
            assertEquals(DateFormat.YearFirst, state.preferences.dateFormat)
            assertEquals("Europe/Paris", state.timezone)
            assertTrue(state.available)
            assertNull(state.staleSince)
            assertEquals(Preview("2:05 PM", "2026-12-07", "English"), state.preview)
            assertEquals("+01:00", state.offset)
            assertEquals(listOf(true, false), state.languageOptions.map { it.selected })
        }

    @Test
    fun `without a chosen language, the instance's default is the current one`() =
        runTest {
            monica.person = monica.person.copy(locale = null)
            val state = viewModel().loaded()

            assertEquals("en", state.language.code)
            assertTrue(state.languageOptions.first { it.value == "en" }.selected)
        }

    @Test
    fun `an older instance shows the values but offers only the switch and the device zone`() =
        runTest {
            monica.preferencesEndpoints = false
            val viewModel = viewModel()

            val state = viewModel.ready()
            assertFalse(state.available)
            assertFalse(state.canChangeFormats)
            assertFalse(state.canSearchZones)
            assertTrue(state.canChangeVaultList)
            assertTrue(state.canUseDevice)
        }

    @Test
    fun `without a dated copy, offline is a failure that can be tried again`() =
        runTest {
            graph.signIn(monica)
            graph.store.saveSession(checkNotNull(graph.store.session()).let { it.copy(user = it.user.copy(syncedAt = null)) })
            graph.sessionManager.load()
            monica.close()
            val viewModel = viewModel(signIn = false)

            assertEquals(PreferencesUiState.Failed(AuthError.Unreachable), viewModel.until { it is PreferencesUiState.Failed })
            viewModel.tryAgain()
            assertEquals(PreferencesUiState.Failed(AuthError.Unreachable), viewModel.until { it is PreferencesUiState.Failed })
        }

    // Language and formats (US2)

    @Test
    fun `a sheet opens and closes`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.openSheet(PreferenceSheet.DateFormat)
            assertEquals(PreferenceSheet.DateFormat, viewModel.ready().sheet)
            viewModel.closeSheet()
            assertEquals(PreferenceSheet.None, viewModel.ready().sheet)
        }

    @Test
    fun `a choice is saved at once, with the confirmation, and the preview follows`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()
            viewModel.openSheet(PreferenceSheet.DateFormat)

            viewModel.choose(PreferencesChange.Date(DateFormat.YearFirst))

            val saved = viewModel.ready { it.message == PreferencesMessage.PreferencesSaved }
            assertEquals(DateFormat.YearFirst, saved.preferences.dateFormat)
            assertEquals(PreferenceSheet.None, saved.sheet)
            assertEquals(Work.Idle, saved.formatsWork)
            assertEquals("2026-12-07", saved.preview.date)
            assertEquals("Y-m-d", monica.person.dateFormat)

            viewModel.messageShown()
            assertNull(viewModel.ready().message)
        }

    @Test
    fun `following the language again sends null, and each kind of choice reaches the instance`() =
        runTest {
            monica.person = monica.person.copy(dateFormat = "Y-m-d", numberFormat = "dot_comma")
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.choose(PreferencesChange.Date(null))
            viewModel.ready { it.preferences.dateFormat == null && it.formatsWork == Work.Idle }
            viewModel.choose(PreferencesChange.Number(null))
            viewModel.ready { it.preferences.numberFormat == null && it.formatsWork == Work.Idle }
            viewModel.choose(PreferencesChange.Time(TimeFormat.Twelve))
            viewModel.ready { it.preferences.timeFormat == TimeFormat.Twelve && it.formatsWork == Work.Idle }
            viewModel.choose(PreferencesChange.Links(false))
            viewModel.ready { it.preferences.usesReadableAddresses == false && it.formatsWork == Work.Idle }
            viewModel.choose(PreferencesChange.Locale("fr_FR"))
            val french = viewModel.ready { it.preferences.locale == "fr_FR" && it.formatsWork == Work.Idle }

            assertEquals("Français", french.preview.language)
            assertEquals(5, monica.requestsTo("/api/v1/me/preferences").size)
            assertEquals(FakeMonica.Person().copy(locale = "fr_FR", timeFormat = "12", readableAddresses = false), monica.person)
        }

    @Test
    fun `choosing what the person already has sends nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()
            viewModel.openSheet(PreferenceSheet.TimeFormat)

            viewModel.choose(PreferencesChange.Time(TimeFormat.TwentyFour))

            assertEquals(PreferenceSheet.None, viewModel.ready().sheet)
            assertTrue(monica.requestsTo("/api/v1/me/preferences").isEmpty())
        }

    @Test
    fun `while a choice is sent, the section takes no other`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()
            monica.overrides["/api/v1/me/preferences"] = {
                Thread.sleep(300)
                okResponse()
            }

            viewModel.choose(PreferencesChange.Time(TimeFormat.Twelve))
            val sending = viewModel.ready { it.formatsWork == Work.Sending }
            assertFalse(sending.canChangeFormats)
            viewModel.openSheet(PreferenceSheet.Language)
            assertEquals(PreferenceSheet.None, viewModel.ready().sheet)
        }

    private fun okResponse() =
        mockwebserver3.MockResponse
            .Builder()
            .code(200)
            .addHeader("Content-Type", "application/json")
            .body(
                """{"data":{"type":"user","id":"7","attributes":{"email":"jane@example.com","timezone":"Europe/Paris",""" +
                    """"time_format":"12","shows_vault_list":true,"uses_readable_addresses":true,"locale":"en"}}}""",
            ).build()

    @Test
    fun `a refused choice keeps the previous value and shows the instance's words`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.choose(PreferencesChange.Locale("xx"))

            val refused = viewModel.ready { it.error != null }
            assertEquals(PreferencesError.Refused(PreferenceSection.Formats, "The selected locale is invalid."), refused.error)
            assertEquals("en", refused.preferences.locale)
            assertEquals(Work.Idle, refused.formatsWork)
        }

    @Test
    fun `a choice that cannot reach the instance says so`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()
            monica.close()

            viewModel.choose(PreferencesChange.Time(TimeFormat.Twelve))

            val failed = viewModel.ready { it.error != null }
            assertTrue(failed.error is PreferencesError.Failed)
            assertEquals(PreferenceSection.Formats, failed.error?.section)
            assertEquals(TimeFormat.TwentyFour, failed.preferences.timeFormat)
        }

    // The time zone (US3)

    @Test
    fun `a search filters the zones, and says when none match`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.queryChanged("portugal")
            assertEquals(listOf("Lisbon, Portugal", "Madeira, Portugal"), viewModel.ready().results.map { it.name })
            viewModel.queryChanged("zzz")
            assertTrue(viewModel.ready().noResults)
            viewModel.clearQuery()
            assertEquals("", viewModel.ready().query)
            assertFalse(viewModel.ready().noResults)
        }

    @Test
    fun `a picked zone is saved, described and confirmed, and the search clears`() =
        runTest {
            val viewModel = viewModel()
            val state = viewModel.loaded()
            viewModel.queryChanged("lisb")

            viewModel.pickZone(state.zones.first { it.timezone == "Europe/Lisbon" })

            val saved = viewModel.ready { it.message == PreferencesMessage.TimezoneSaved }
            assertEquals("Europe/Lisbon", saved.timezone)
            assertEquals("Lisbon, Portugal", saved.preferences.place)
            assertEquals("", saved.query)
            assertEquals("Europe/Lisbon", monica.person.timezone)
        }

    @Test
    fun `use my device sends the phone's zone, and a refused one shows the instance's words`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.useDevice()
            assertEquals("America/New_York", viewModel.ready { it.message == PreferencesMessage.TimezoneSaved }.timezone)

            deviceZone = "Etc/GMT+3"
            viewModel.useDevice()
            val refused = viewModel.ready { it.error != null }
            assertEquals(PreferencesError.Refused(PreferenceSection.TimeZone, FakeMonica.UNKNOWN_ZONE), refused.error)
            assertEquals("America/New_York", refused.timezone)
        }

    @Test
    fun `on an older instance, the search is off but the device zone works`() =
        runTest {
            monica.preferencesEndpoints = false
            val viewModel = viewModel()
            viewModel.ready()

            viewModel.pickZone(TimeZoneEntry("Europe/Lisbon", "Lisbon", "Portugal"))
            viewModel.useDevice()

            assertEquals("America/New_York", viewModel.ready { it.message == PreferencesMessage.TimezoneSaved }.timezone)
            assertEquals(1, monica.requestsTo("/api/v1/me/timezone").size)
        }

    @Test
    fun `the help dialogs open and close`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.openHelp(PreferenceHelp.TimeZone)
            assertEquals(PreferenceHelp.TimeZone, viewModel.ready().help)
            viewModel.openHelp(PreferenceHelp.VaultList)
            assertEquals(PreferenceHelp.VaultList, viewModel.ready().help)
            viewModel.closeHelp()
            assertEquals(PreferenceHelp.None, viewModel.ready().help)
        }

    // The list of vaults (US4)

    @Test
    fun `the switch moves at once and is confirmed with the web's words`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.setVaultList(false)
            assertFalse(viewModel.ready().preferences.showsVaultList)
            assertEquals(PreferencesMessage.VaultListHidden, viewModel.ready { it.message != null }.message)
            assertFalse(monica.person.showsVaultList)

            viewModel.messageShown()
            viewModel.setVaultList(true)
            assertEquals(PreferencesMessage.VaultListShown, viewModel.ready { it.message != null }.message)
            assertTrue(monica.person.showsVaultList)
        }

    @Test
    fun `a switch that cannot reach the instance moves back`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()
            monica.close()

            viewModel.setVaultList(false)

            val failed = viewModel.ready { it.error != null }
            assertTrue(failed.preferences.showsVaultList)
            assertEquals(PreferenceSection.VaultList, failed.error?.section)
            assertEquals(Work.Idle, failed.vaultListWork)
        }

    @Test
    fun `setting the switch to where it is sends nothing`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            viewModel.setVaultList(true)

            assertTrue(monica.requestsTo("/api/v1/me/vault-list").isEmpty())
        }

    // Offline (US5)

    @Test
    fun `offline, the copy shows with its date, described, and takes no change`() =
        runTest {
            graph.signIn(monica)
            PreferencesViewModel(graph.profileRepository, clock = { now }).also { made += it }.loaded()
            val syncedAt =
                graph.store
                    .session()
                    ?.user
                    ?.syncedAt
            monica.close()

            val viewModel = viewModel(signIn = false)
            val state = viewModel.ready { it.staleSince != null }
            assertEquals(syncedAt, state.staleSince)
            assertEquals("English", state.language.label)
            assertEquals("Paris, France", state.preferences.place)
            assertFalse(state.canChangeFormats || state.canChangeVaultList || state.canSearchZones || state.canUseDevice)

            viewModel.openSheet(PreferenceSheet.Language)
            viewModel.choose(PreferencesChange.Time(TimeFormat.Twelve))
            viewModel.setVaultList(false)
            viewModel.useDevice()
            val after = viewModel.ready()
            assertEquals(PreferenceSheet.None, after.sheet)
            assertTrue(after.preferences.showsVaultList)
            assertNull(after.error)
        }

    @Test
    fun `after a sign-out, no preference is left on the phone`() =
        runTest {
            val viewModel = viewModel()
            viewModel.loaded()

            graph.sessionManager.logOut()

            assertTrue(graph.sessionManager.state.value !is SessionState.SignedIn)
            assertNull(graph.store.session())
        }
}
