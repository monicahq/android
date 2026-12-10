/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.auth

import com.monicahq.android.FakeMonica
import com.monicahq.android.TestGraph
import com.monicahq.android.contact.ContactHeader
import com.monicahq.android.contact.ContactPart
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.PeopleList
import com.monicahq.android.contact.PersonListed
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Owner
import com.monicahq.android.offline.RoomOfflineCopy
import com.monicahq.android.vault.DatePrecision
import com.monicahq.android.vault.SectionKind
import com.monicahq.android.vault.TimelineEntry
import com.monicahq.android.vault.TimelineSection
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultColour
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

/** The offline copy lives exactly as long as the session (spec 004, User Story 3; constitution VIII). */
class SessionOfflineCopyTest {
    private val monica = FakeMonica()
    private val other = FakeMonica(tokenPrefix = "b-")
    private val graph = TestGraph()
    private val sessions get() = graph.sessionManager
    private val copy get() = graph.offlineCopy

    /** The app's state at each erasure: it must never already be signed out. */
    private val statesAtErase = mutableListOf<SessionState>()

    private val jane get() = Owner(monica.url, "7")
    private val personal = Vault("v1", "Personal", null, VaultColour.Blue, isDefault = true, contactCount = 3)

    @After
    fun tearDown() {
        monica.close()
        other.close()
    }

    private suspend fun signedIn() {
        graph.signIn(monica)
        copy.onErase = { statesAtErase += sessions.state.value }
        statesAtErase.clear()
    }

    private fun restarted() = SessionManager(graph.store, graph.tokenClient, graph.http, copy, clock = { graph.now })

    private fun assertErasedBeforeSignedOut() {
        assertTrue("the copy was not erased", statesAtErase.isNotEmpty())
        assertTrue("erased after SignedOut was published: $statesAtErase", statesAtErase.none { it is SessionState.SignedOut })
        assertTrue(sessions.state.value is SessionState.SignedOut)
        assertFalse(copy.hasData)
    }

    @Test
    fun `signing in opens the copy for that account on that instance`() =
        runTest {
            signedIn()

            assertEquals(jane, copy.owner)
        }

    @Test
    fun `signing out erases the copy before the welcome screen`() =
        runTest {
            signedIn()

            sessions.logOut()

            assertErasedBeforeSignedOut()
        }

    @Test
    fun `signing out with the instance unreachable still erases the copy`() =
        runTest {
            signedIn()
            monica.close()

            sessions.logOut()

            assertErasedBeforeSignedOut()
        }

    @Test
    fun `a refused renewal erases the copy before the welcome screen`() =
        runTest {
            signedIn()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null

            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())

            assertErasedBeforeSignedOut()
            assertEquals(SessionState.SignedOut(SignOutReason.Revoked), sessions.state.value)
        }

    /** A dashboard section kept on the phone, as the vault screen leaves it (spec 006, FR-022). */
    private suspend fun withASection() {
        copy.vaults.replaceAll(jane, listOf(personal), graph.now)
        copy.sections.replace(
            jane,
            "v1",
            TimelineSection(1, listOf(TimelineEntry("e1", "Trip", emptyList(), "2026-11-01", DatePrecision.Day))),
            graph.now,
        )
        assertEquals(1, copy.sectionCount)
    }

    @Test
    fun `the dashboard sections are erased with the copy at sign-out and when the session ends`() =
        runTest {
            signedIn()
            withASection()
            sessions.logOut()
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.sectionCount)

            signedIn()
            withASection()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null
            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.sectionCount)
        }

    @Test
    fun `switching instance never shows the first instance's sections`() =
        runTest {
            signedIn()
            withASection()

            graph.signIn(other)

            assertNull(copy.sections.one("v1", SectionKind.Timeline))
        }

    /** A People list kept on the phone, as the People screen leaves it (spec 007, FR-016). */
    private suspend fun withAPeopleList() {
        copy.vaults.replaceAll(jane, listOf(personal), graph.now)
        copy.people.replace(
            jane,
            "v1",
            PeopleList(PeopleFilter.Everybody, listOf(PersonListed("c1", "Rachel Green", colour = VaultColour.Blue)), 1, null),
            graph.now,
        )
        assertEquals(1, copy.peopleListCount)
    }

    @Test
    fun `the people lists are erased with the copy at sign-out and when the session ends`() =
        runTest {
            signedIn()
            withAPeopleList()
            sessions.logOut()
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.peopleListCount)

            signedIn()
            withAPeopleList()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null
            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.peopleListCount)
        }

    @Test
    fun `switching instance never shows the first instance's people`() =
        runTest {
            signedIn()
            withAPeopleList()

            graph.signIn(other)

            assertNull(copy.people.one("v1", PeopleFilter.Everybody))
        }

    /** A contact's part kept on the phone, as the contact screen leaves it (spec 009, FR-015). */
    private suspend fun withAContactPart() {
        copy.vaults.replaceAll(jane, listOf(personal), graph.now)
        copy.contacts.replace(jane, "v1", "c1", ContactHeader("c1", "Chandler Bing"), graph.now)
        assertEquals(1, copy.contactPartCount)
    }

    @Test
    fun `the contact parts are erased with the copy at sign-out and when the session ends`() =
        runTest {
            signedIn()
            withAContactPart()
            sessions.logOut()
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.contactPartCount)

            signedIn()
            withAContactPart()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null
            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.contactPartCount)
        }

    @Test
    fun `switching instance never shows the first instance's contacts`() =
        runTest {
            signedIn()
            withAContactPart()

            graph.signIn(other)

            assertNull(copy.contacts.one("v1", "c1", ContactPart.Contact))
        }

    @Test
    fun `the contact parts go with a copy older than 30 days without contact`() =
        runTest {
            signedIn()
            withAContactPart()
            copy.leaveOnDisk(jane, lastContactAt = graph.now - TimeUnit.DAYS.toMillis(30) - 1, vaults = listOf(personal))

            restarted().load()

            assertEquals(0, copy.contactPartCount)
        }

    private suspend fun withKnowledge() {
        copy.knowledge.replaceContents(jane, "v1", "{}", setOf("n1"), graph.now)
        copy.knowledge.replaceNote(jane, "v1", "n1", "{}", graph.now)
        assertEquals(1, copy.knowledgeNoteCount)
    }

    @Test
    fun `the vaults' Knowledge is erased with the copy at sign-out and when the session ends`() =
        runTest {
            signedIn()
            withKnowledge()
            sessions.logOut()
            assertErasedBeforeSignedOut()
            assertEquals(0, copy.knowledgeNoteCount)

            signedIn()
            withKnowledge()
            monica.validAccessToken = "rotated-elsewhere"
            monica.validRefreshToken = null
            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())
            assertErasedBeforeSignedOut()
            assertNull(copy.knowledge.contents("v1"))
        }

    @Test
    fun `switching instance never shows the first instance's Knowledge`() =
        runTest {
            signedIn()
            withKnowledge()

            graph.signIn(other)

            assertNull(copy.knowledge.contents("v1"))
            assertNull(copy.knowledge.note("v1", "n1"))
        }

    @Test
    fun `an expired session erases the copy before the welcome screen`() =
        runTest {
            signedIn()
            graph.now += TimeUnit.DAYS.toMillis(31)
            monica.validRefreshToken = null

            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())

            assertErasedBeforeSignedOut()
            assertEquals(SessionState.SignedOut(SignOutReason.Expired), sessions.state.value)
        }

    @Test
    fun `a session the instance rejects erases the copy before the welcome screen`() =
        runTest {
            signedIn()
            monica.overrides["/api/v1/me"] = { FakeMonica.json("""{"message":"Unauthenticated."}""", code = 401) }

            assertEquals(ApiResult.SessionEnded, checkNotNull(sessions.apiClient()).me())

            assertErasedBeforeSignedOut()
        }

    @Test
    fun `a copy left by a run that died during sign-out is erased at start`() =
        runTest {
            copy.leaveOnDisk(jane, lastContactAt = graph.now, vaults = listOf(personal))

            sessions.load()

            assertEquals(SessionState.SignedOut(), sessions.state.value)
            assertFalse(copy.hasData)
        }

    @Test
    fun `a fresh copy of the same account is kept at start`() =
        runTest {
            signedIn()
            copy.leaveOnDisk(jane, lastContactAt = graph.now - TimeUnit.DAYS.toMillis(30), vaults = listOf(personal))
            val erasuresBefore = copy.erasures

            restarted().load()

            assertEquals(erasuresBefore, copy.erasures)
            assertEquals(listOf(personal), copy.vaults.all()?.value)
        }

    @Test
    fun `a copy older than 30 days without contact is erased at start`() =
        runTest {
            signedIn()
            copy.leaveOnDisk(jane, lastContactAt = graph.now - TimeUnit.DAYS.toMillis(30) - 1, vaults = listOf(personal))

            restarted().load()

            assertNull(copy.vaults.all())
            assertEquals(jane, copy.owner)
        }

    @Test
    fun `a clock set before the last contact erases the copy at start`() =
        runTest {
            signedIn()
            copy.leaveOnDisk(jane, lastContactAt = graph.now + TimeUnit.MINUTES.toMillis(1), vaults = listOf(personal))

            restarted().load()

            assertNull(copy.vaults.all())
        }

    @Test
    fun `a copy of another account is erased at start`() =
        runTest {
            signedIn()
            copy.leaveOnDisk(Owner(monica.url, "someone-else"), lastContactAt = graph.now, vaults = listOf(personal))

            restarted().load()

            assertNull(copy.vaults.all())
            assertEquals(jane, copy.owner)
        }

    @Test
    fun `a copy that cannot be read is erased at start`() =
        runTest {
            signedIn()
            copy.leaveOnDisk(jane, lastContactAt = graph.now, vaults = listOf(personal))
            copy.unreadable = true

            restarted().load()

            assertNull(copy.vaults.all())
        }

    @Test
    fun `signing in to another instance never sees the first one's copy`() =
        runTest {
            copy.leaveOnDisk(jane, lastContactAt = graph.now, vaults = listOf(personal))

            graph.signIn(other)

            assertEquals(Owner(other.url, "7"), copy.owner)
            assertNull(copy.vaults.all())
        }

    @Test
    fun `an answer from the instance confirms the copy`() =
        runTest {
            signedIn()
            graph.now += TimeUnit.DAYS.toMillis(2)

            checkNotNull(sessions.apiClient()).me()

            assertEquals(graph.now, copy.lastContactAt)
        }

    @Test
    fun `an unreachable instance does not confirm the copy`() =
        runTest {
            signedIn()
            val before = copy.lastContactAt
            graph.now += TimeUnit.DAYS.toMillis(2)
            monica.close()

            checkNotNull(sessions.apiClient()).me()

            assertEquals(before, copy.lastContactAt)
        }

    @Test
    fun `the 30-day limit is the one the real copy uses`() {
        assertEquals(TimeUnit.DAYS.toMillis(30), RoomOfflineCopy.MAX_AGE)
    }

    @Test
    fun `signing out still erases the copy when its caller is cancelled meanwhile`() =
        runTest {
            signedIn()
            copy.eraseDelayMillis = 1_000

            val signingOut = launch { sessions.logOut() }
            advanceTimeBy(500)
            signingOut.cancel()
            advanceUntilIdle()

            assertErasedBeforeSignedOut()
        }

    @Test
    fun `a copy that cannot be opened never stops signing in`() =
        runTest {
            copy.failOnOpen = true

            graph.signIn(monica)

            assertTrue(sessions.state.value is SessionState.SignedIn)
            assertFalse(copy.hasData)
        }

    @Test
    fun `a copy that cannot be opened never stops the app from starting`() =
        runTest {
            signedIn()
            copy.failOnOpen = true

            val restarted = restarted()
            restarted.load()

            assertTrue(restarted.state.value is SessionState.SignedIn)
            assertFalse(copy.hasData)
        }
}
