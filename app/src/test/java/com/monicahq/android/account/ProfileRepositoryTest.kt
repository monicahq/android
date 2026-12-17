/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.auth.AuthError
import com.monicahq.android.auth.SessionState
import com.monicahq.android.auth.SignOutReason
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {
    private val monica = FakeMonica().apply { profileEndpoints = true }
    private val graph = TestGraph()
    private val repository get() = graph.profileRepository

    @After
    fun tearDown() = monica.close()

    private suspend fun profile() = checkNotNull(repository.profile.first())

    @Test
    fun `nobody signed in has no profile`() =
        runTest {
            graph.sessionManager.load()

            assertNull(repository.profile.first())
            assertEquals(ApiResult.Discarded, repository.refresh())
        }

    @Test
    fun `before the instance is asked, the person kept with the session shows`() =
        runTest {
            graph.signIn(monica)

            val profile = profile()
            assertEquals("Jane Doe", profile.user.name)
            assertEquals(ProfileFeatures.none, profile.features)
            assertFalse(profile.isCopy)
            assertFalse(repository.answered())
        }

    @Test
    fun `a refresh keeps the person with the session and what the instance offers`() =
        runTest {
            graph.signIn(monica)
            monica.person = monica.person.copy(firstName = "Janet", emailVerified = false, photo = byteArrayOf(1), hasSubscription = true)
            graph.now += 1_000

            assertTrue(repository.refresh() is ApiResult.Success)

            val profile = profile()
            assertEquals("Janet Doe", profile.user.name)
            assertEquals("Janet", profile.user.firstName)
            assertFalse(profile.user.emailVerified)
            assertEquals(graph.now, profile.user.syncedAt)
            assertEquals("${monica.url}/api/v1/me/photo/96", profile.photoUrl)
            assertEquals(ProfileFeatures(available = true, uploads = true, hasPassword = true, hasSubscription = true), profile.features)
            assertTrue(repository.answered())
            assertEquals(
                "Janet Doe",
                graph.store
                    .session()
                    ?.user
                    ?.name,
            )
            assertEquals("Janet Doe", (graph.sessionManager.state.value as SessionState.SignedIn).user.name)
        }

    @Test
    fun `an older instance offers the name only`() =
        runTest {
            monica.profileEndpoints = false
            graph.signIn(monica)

            assertTrue(repository.refresh() is ApiResult.Success)

            assertEquals(ProfileFeatures.none, profile().features)
            assertTrue(repository.answered())
        }

    @Test
    fun `offline, the copy kept with the session shows and says so`() =
        runTest {
            graph.signIn(monica)
            repository.refresh()
            monica.close()

            assertTrue(repository.refresh() is ApiResult.Failed)

            val profile = profile()
            assertEquals("Jane Doe", profile.user.name)
            assertTrue(profile.isCopy)
            // What the instance offered is still known from the earlier answer.
            assertTrue(profile.features.available)
        }

    @Test
    fun `the names are saved together and the session follows`() =
        runTest {
            graph.signIn(monica)

            val result = repository.saveName("Janet", "Smith")

            assertEquals("Janet Smith", (result as ApiResult.Success).value.user.name)
            assertEquals(
                """{"first_name":"Janet","last_name":"Smith"}""",
                monica
                    .requestsTo("/api/v1/me")
                    .last()
                    .body
                    ?.utf8(),
            )
            assertEquals(
                "Janet Smith",
                graph.store
                    .session()
                    ?.user
                    ?.name,
            )
        }

    @Test
    fun `a refused name carries the instance's message for its field`() =
        runTest {
            graph.signIn(monica)

            val result = repository.saveName(" ", "Smith")

            assertEquals("The first name field is required.", (result as ApiResult.Invalid).fields["first_name"])
            assertEquals(
                "Jane Doe",
                graph.store
                    .session()
                    ?.user
                    ?.name,
            )
        }

    @Test
    fun `opened offline after a restart, the photo address kept on the phone is used`() =
        runTest {
            graph.signIn(monica)
            monica.person = monica.person.copy(photo = byteArrayOf(1))
            repository.refresh()
            val restarted =
                ProfileRepository(graph.sessionManager, graph.avatarRepository, copy = graph.offlineCopy.account, clock = { graph.now })
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 500) }

            restarted.refresh()

            val profile = checkNotNull(restarted.profile.first())
            assertEquals("${monica.url}/api/v1/me/photo/96", profile.photoUrl)
            assertTrue(profile.isCopy)
        }

    @Test
    fun `opened offline after a restart, a person without photo has none`() =
        runTest {
            graph.signIn(monica)
            repository.refresh()
            val restarted =
                ProfileRepository(graph.sessionManager, graph.avatarRepository, copy = graph.offlineCopy.account, clock = { graph.now })
            monica.overrides["/api/v1/me"] = { FakeMonica.json("{}", code = 500) }

            restarted.refresh()

            assertNull(checkNotNull(restarted.profile.first()).photoUrl)
        }

    @Test
    fun `a photo is sent in the photo field and its address is kept`() =
        runTest {
            graph.signIn(monica)

            val result = repository.putPhoto(byteArrayOf(1, 2, 3), "image/png")

            assertEquals("${monica.url}/api/v1/me/photo/96", (result as ApiResult.Success).value.photoUrl)
            val request = monica.requestsTo("/api/v1/me/photo").single()
            assertEquals("POST", request.method)
            assertTrue(
                request.body
                    ?.utf8()
                    .orEmpty()
                    .contains("""name="photo"; filename="photo.png""""),
            )
            assertEquals("${monica.url}/api/v1/me/photo/96", profile().photoUrl)
        }

    @Test
    fun `a photo refused because uploads are off answers not found`() =
        runTest {
            monica.person = monica.person.copy(uploadsAvailable = false)
            graph.signIn(monica)

            assertEquals(ApiResult.NotFound, repository.putPhoto(byteArrayOf(1), "image/jpeg"))
        }

    @Test
    fun `the photo is removed and the initials come back`() =
        runTest {
            monica.person = monica.person.copy(photo = byteArrayOf(1))
            graph.signIn(monica)
            repository.refresh()

            assertTrue(repository.removePhoto() is ApiResult.Success)

            assertEquals("DELETE", monica.requestsTo("/api/v1/me/photo").single().method)
            assertNull(profile().photoUrl)
        }

    @Test
    fun `the email is changed with the password and waits for its confirmation`() =
        runTest {
            graph.signIn(monica)

            val result = repository.changeEmail("new@example.com", FakeMonica.PASSWORD)

            val user = (result as ApiResult.Success).value.user
            assertEquals("new@example.com", user.email)
            assertFalse(user.emailVerified)
            assertEquals(
                """{"email":"new@example.com","password":"${FakeMonica.PASSWORD}"}""",
                monica
                    .requestsTo("/api/v1/me/email")
                    .single()
                    .body
                    ?.utf8(),
            )
            assertEquals(
                "new@example.com",
                graph.store
                    .session()
                    ?.user
                    ?.email,
            )
        }

    @Test
    fun `a wrong password, an invalid or taken address are refused on their field`() =
        runTest {
            graph.signIn(monica)

            val wrong = repository.changeEmail("new@example.com", "nope") as ApiResult.Invalid
            assertEquals(FakeMonica.WRONG_PASSWORD, wrong.fields["password"])
            val invalid = repository.changeEmail("nope", FakeMonica.PASSWORD) as ApiResult.Invalid
            assertTrue(invalid.fields.containsKey("email"))
            val taken = repository.changeEmail(FakeMonica.TAKEN_EMAIL, FakeMonica.PASSWORD) as ApiResult.Invalid
            assertTrue(taken.fields.containsKey("email"))
            assertEquals(
                "jane@example.com",
                graph.store
                    .session()
                    ?.user
                    ?.email,
            )
        }

    @Test
    fun `too many password checks are said as such`() =
        runTest {
            graph.signIn(monica)
            monica.overrides["/api/v1/me/email"] = { FakeMonica.json("{}", code = 429) }

            assertEquals(ApiResult.Failed(AuthError.TooManyRequests), repository.changeEmail("new@example.com", FakeMonica.PASSWORD))
        }

    @Test
    fun `deleting the account with the password ends the session without revoking it`() =
        runTest {
            graph.signIn(monica)

            assertEquals(ApiResult.Success(Unit), repository.deleteAccount(FakeMonica.PASSWORD))

            assertTrue(monica.accountDeleted)
            assertEquals(
                """{"password":"${FakeMonica.PASSWORD}"}""",
                monica
                    .requestsTo("/api/v1/me")
                    .last()
                    .body
                    ?.utf8(),
            )
            assertEquals(SessionState.SignedOut(SignOutReason.AccountDeleted), graph.sessionManager.state.value)
            assertNull(graph.store.session())
            assertTrue(monica.requestsTo("/oauth/revoke").isEmpty())
            assertNull(repository.profile.first())
        }

    @Test
    fun `a refused deletion keeps the account and the session`() =
        runTest {
            graph.signIn(monica)

            val wrong = repository.deleteAccount("nope") as ApiResult.Invalid

            assertEquals(FakeMonica.WRONG_PASSWORD, wrong.fields["password"])
            assertFalse(monica.accountDeleted)
            assertTrue(graph.sessionManager.state.value is SessionState.SignedIn)
        }

    @Test
    fun `an account without a password is told so by the instance`() =
        runTest {
            monica.person = monica.person.copy(password = null)
            graph.signIn(monica)

            val refused = repository.deleteAccount("anything") as ApiResult.Invalid

            assertEquals(FakeMonica.NO_PASSWORD, refused.fields["password"])
        }

    @Test
    fun `offline, a change is a failure and nothing is kept`() =
        runTest {
            graph.signIn(monica)
            monica.close()

            assertTrue(repository.saveName("Janet", "Doe") is ApiResult.Failed)
            assertEquals(
                "Jane Doe",
                graph.store
                    .session()
                    ?.user
                    ?.name,
            )
        }

    // Preferences (specs/018)

    private suspend fun storedPreferences() =
        checkNotNull(
            graph.store
                .session()
                ?.user
                ?.preferences,
        )

    @Test
    fun `a preference is saved alone, and the person kept with the session follows`() =
        runTest {
            monica.preferencesEndpoints = true
            graph.signIn(monica)

            val answer = repository.savePreferences(PreferencesChange.Date(DateFormat.YearFirst)) as ApiResult.Success

            assertEquals(
                DateFormat.YearFirst,
                answer.value.user.preferences
                    ?.dateFormat,
            )
            assertEquals(DateFormat.YearFirst, storedPreferences().dateFormat)
            assertEquals(
                """{"date_format":"Y-m-d"}""",
                monica
                    .requestsTo("/api/v1/me/preferences")
                    .single()
                    .body
                    ?.utf8(),
            )
            assertEquals("24", monica.person.timeFormat)
        }

    @Test
    fun `a refused preference keeps what was stored, with the instance's words`() =
        runTest {
            monica.preferencesEndpoints = true
            graph.signIn(monica)

            val refused = repository.savePreferences(PreferencesChange.Locale("xx")) as ApiResult.Invalid

            assertEquals("The selected locale is invalid.", refused.fields["locale"])
            assertEquals("en", monica.person.locale)
        }

    @Test
    fun `an older instance answers not found to the new routes`() =
        runTest {
            graph.signIn(monica)

            assertEquals(ApiResult.NotFound, repository.savePreferences(PreferencesChange.Time(TimeFormat.Twelve)))
            assertEquals(ApiResult.NotFound, repository.languages())
            assertEquals(ApiResult.NotFound, repository.timezones())
            assertTrue(repository.saveVaultList(false) is ApiResult.Success)
            assertTrue(repository.saveTimezone("Europe/Lisbon") is ApiResult.Success)
        }

    @Test
    fun `the time zone and the vault list are saved`() =
        runTest {
            graph.signIn(monica)

            val zone = repository.saveTimezone("Europe/Lisbon") as ApiResult.Success
            assertEquals("Europe/Lisbon", zone.value.user.timezone)
            assertEquals(
                "Europe/Lisbon",
                graph.store
                    .session()
                    ?.user
                    ?.timezone,
            )

            val list = repository.saveVaultList(false) as ApiResult.Success
            assertFalse(checkNotNull(list.value.user.preferences).showsVaultList)
            assertFalse(storedPreferences().showsVaultList)
        }

    @Test
    fun `a zone the instance does not know is refused with its words`() =
        runTest {
            graph.signIn(monica)

            val refused = repository.saveTimezone("Etc/GMT+3") as ApiResult.Invalid

            assertEquals(FakeMonica.UNKNOWN_ZONE, refused.fields["timezone"])
            assertEquals("Europe/Paris", monica.person.timezone)
        }

    @Test
    fun `the lists describe the person's language and zone in the copy, and the descriptions follow a change`() =
        runTest {
            monica.preferencesEndpoints = true
            graph.signIn(monica)
            repository.refresh()

            val languages = repository.languages() as ApiResult.Success
            val zones = repository.timezones() as ApiResult.Success

            assertEquals(listOf("en", "fr_FR"), languages.value.map { it.code })
            assertEquals(4, zones.value.size)
            assertEquals("English", storedPreferences().language?.label)
            assertEquals("Paris, France", storedPreferences().place)

            repository.savePreferences(PreferencesChange.Locale("fr_FR"))
            repository.saveTimezone("Europe/Lisbon")

            assertEquals("Français", storedPreferences().language?.label)
            assertEquals("Lisbon, Portugal", storedPreferences().place)
        }

    @Test
    fun `offline, the lists and the preferences fail and nothing is kept`() =
        runTest {
            monica.preferencesEndpoints = true
            graph.signIn(monica)
            monica.close()

            assertTrue(repository.languages() is ApiResult.Failed)
            assertTrue(repository.timezones() is ApiResult.Failed)
            assertTrue(repository.savePreferences(PreferencesChange.Links(false)) is ApiResult.Failed)
        }

    @Test
    fun `nobody signed in sends nothing`() =
        runTest {
            graph.sessionManager.load()

            assertEquals(ApiResult.Discarded, repository.languages())
            assertEquals(ApiResult.Discarded, repository.timezones())
            assertEquals(ApiResult.Discarded, repository.saveTimezone("Europe/Lisbon"))
            assertEquals(ApiResult.Discarded, repository.saveVaultList(true))
            assertEquals(ApiResult.Discarded, repository.savePreferences(PreferencesChange.Links(true)))
        }
}
