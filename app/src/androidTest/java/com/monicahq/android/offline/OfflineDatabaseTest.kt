/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.offline

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.monicahq.android.account.AccountPart
import com.monicahq.android.auth.KeystoreTokenCipher
import com.monicahq.android.contact.ContactHeader
import com.monicahq.android.contact.ContactPart
import com.monicahq.android.contact.ContactPartContent
import com.monicahq.android.contact.ContactTimeline
import com.monicahq.android.contact.LifeEventShown
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.PeopleList
import com.monicahq.android.contact.PersonListed
import com.monicahq.android.vault.DatePrecision
import com.monicahq.android.vault.Face
import com.monicahq.android.vault.FavouritesSection
import com.monicahq.android.vault.PersonRow
import com.monicahq.android.vault.SectionContent
import com.monicahq.android.vault.SectionKind
import com.monicahq.android.vault.TimelineEntry
import com.monicahq.android.vault.TimelineSection
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultColour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** The real copy: SQLCipher, the Keystore and the files (spec 004, FR-001, FR-008–FR-015). */
@RunWith(AndroidJUnit4::class)
class OfflineDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val directory = File(context.noBackupFilesDir, "offline-test-${UUID.randomUUID()}")
    private val cipher = KeystoreTokenCipher("monica_offline_test")
    private val now = 1_800_000_000_000L

    /** The phone's clock as the copy sees it: set by each test, never the device's real time. */
    private var time = now

    private fun newCopy() = RoomOfflineCopy(context, directory, cipher, Dispatchers.IO, clock = { time })

    private val copy = newCopy()

    private val jane = Owner("https://monica.test", "7")

    private val personal =
        Vault("v1", "Personal secret name", "A very private description", VaultColour.Blue, isDefault = true, contactCount = 3)
    private val family = Vault("v2", "Family", null, VaultColour.Green, isDefault = false, contactCount = 1)
    private val work = Vault("v3", "Work", null, VaultColour.Amber, isDefault = false, contactCount = 0)

    @After
    fun tearDown() {
        runBlocking { copy.erase() }
        directory.deleteRecursively()
    }

    private fun databaseFile() = File(directory, RoomOfflineCopy.DATABASE_FILE)

    @Test
    fun theListReadsBackInTheInstancesOrder() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.vaults.replaceAll(jane, listOf(work, personal, family), now)

            assertEquals(listOf(work, personal, family), copy.vaults.all()?.value)
            assertEquals(now, copy.vaults.all()?.syncedAt)
        }

    @Test
    fun aNewAnswerReplacesTheCopyEntirely() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family, work), now)

            copy.vaults.replaceAll(jane, listOf(family.copy(name = "Famille"), personal), now + 1)

            assertEquals(listOf(family.copy(name = "Famille"), personal), copy.vaults.all()?.value)
        }

    @Test
    fun oneVaultIsKnownFromTheListAndLeavesWhenGone() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family), now)

            assertEquals(Cached(family, now), copy.vaults.one("v2"))

            copy.vaults.remove(jane, "v2")
            assertNull(copy.vaults.one("v2"))
            assertEquals(listOf(personal), copy.vaults.all()?.value)
        }

    @Test
    fun aWriteForAnotherOwnerIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.vaults.replaceAll(Owner("https://elsewhere.test", "7"), listOf(personal), now)

            assertNull(copy.vaults.all())
        }

    @Test
    fun theFilesAreUnreadableWithoutTheKey() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)
            copy.contacted(now + RoomOfflineCopy.CONTACT_INTERVAL)

            val bytes =
                directory
                    .walk()
                    .filter { it.isFile }
                    .map { it.readBytes() }
                    .toList()
            val header = databaseFile().readBytes().copyOfRange(0, 16)

            assertFalse(String(header, Charsets.US_ASCII).startsWith("SQLite format 3"))
            for (content in bytes) {
                assertFalse(String(content, Charsets.ISO_8859_1).contains("Personal secret name"))
                assertFalse(String(content, Charsets.ISO_8859_1).contains("A very private description"))
            }
        }

    @Test
    fun theCopyLivesWhereAndroidNeverBacksUp() {
        assertTrue(databaseFile().canonicalPath.startsWith(context.noBackupFilesDir.canonicalPath))
    }

    @Test
    fun erasingDestroysTheKeyThePassphraseAndEveryFile() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)
            val wrappedPassphrase = File(directory, RoomOfflineCopy.KEY_FILE).readBytes()

            copy.erase()

            assertFalse(directory.exists())
            assertTrue(runCatching { cipher.decrypt(wrappedPassphrase) }.isFailure)
            assertNull(copy.vaults.all())
        }

    @Test
    fun erasingAlsoRemovesTheFilesOpenedFromAContact() =
        runBlocking {
            val opened = File(context.cacheDir, "opened-files-test-${UUID.randomUUID()}")
            val lease = File(File(opened, "d1"), "lease.pdf").apply { parentFile?.mkdirs() }
            lease.writeText("Beets sold: 1,042")
            val withFiles = RoomOfflineCopy(context, directory, cipher, Dispatchers.IO, clock = { time }, erasedWith = listOf(opened))
            withFiles.openOrErase(jane, now)

            withFiles.erase()

            assertFalse(opened.exists())
        }

    @Test
    fun aCopyWhoseKeyWasLostIsErasedAndReopenedEmpty() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)
            copy.close()
            // The Keystore lost the key (phone reset, security change): the files stay, unreadable.
            cipher.destroyKey()

            val restarted = newCopy()
            restarted.openOrErase(jane, now)

            assertNull(restarted.vaults.all())
            restarted.erase()
        }

    @Test
    fun aCopyIsKeptForTheSameOwnerAcrossARestart() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)
            copy.close()

            time = now + RoomOfflineCopy.MAX_AGE
            val restarted = newCopy()
            restarted.openOrErase(jane, now + RoomOfflineCopy.MAX_AGE)

            assertEquals(listOf(personal), restarted.vaults.all()?.value)
            restarted.erase()
        }

    @Test
    fun aCopyIsErasedAtRestartForAnotherOwnerAfter30DaysOrWithAClockGoneBack() =
        runBlocking {
            for ((owner, at) in listOf(
                Owner("https://monica.test", "8") to now,
                jane to now + RoomOfflineCopy.MAX_AGE + 1,
                jane to now - 1,
            )) {
                time = now
                copy.openOrErase(jane, now)
                copy.vaults.replaceAll(jane, listOf(personal), now)
                copy.close()

                time = at
                val restarted = newCopy()
                restarted.openOrErase(owner, at)

                assertNull("$owner at $at", restarted.vaults.all())
                restarted.erase()
            }
        }

    @Test
    fun everyTableIsGoneAfterErasingIncludingOnesAddedLater() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)

            copy.erase()

            // Nothing is left to open: no file means no table, whatever tables later versions add.
            assertFalse(databaseFile().exists())
            assertTrue(directory.listFiles().isNullOrEmpty())
        }

    @Test
    fun aClockSetBackBetweenTwoOpeningsErasesTheCopy() =
        runBlocking {
            val tenDays = 10 * 24 * 3_600_000L
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)
            copy.close()
            // Opened ten days later (still fresh), then the clock is set back five days.
            time = now + tenDays
            newCopy().apply {
                openOrErase(jane, now + tenDays)
                close()
            }

            time = now + tenDays / 2
            val restarted = newCopy()
            restarted.openOrErase(jane, now + tenDays / 2)

            assertNull(restarted.vaults.all())
            restarted.erase()
        }

    @Test
    fun aCopyLeftOpenPast30DaysIsErasedOnTheNextRead() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)

            time = now + RoomOfflineCopy.MAX_AGE + 1

            assertNull(copy.vaults.all())
            assertFalse(directory.exists())
        }

    // Card details (specs/005-vaults-list-details)

    private val detailed =
        personal.copy(
            lastVisitedAt = now - 3_600_000L,
            faces =
                listOf(
                    Face("c1", "Pam Beesly", "https://monica.test/api/v1/vaults/v1/contacts/c1/avatar"),
                    Face("c2", "Dwight Schrute"),
                ),
            upcomingReminderCount = 2,
        )

    @Test
    fun theCardDetailsReadBackWithTheirPhotoAddress() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.vaults.replaceAll(jane, listOf(detailed), now)

            val kept =
                copy.vaults
                    .all()
                    ?.value
                    ?.single()
            assertEquals(detailed, kept)
            assertEquals(kept, copy.vaults.one("v1")?.value)
        }

    @Test
    fun noFacesAndEmptyFacesStayApart() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.vaults.replaceAll(jane, listOf(personal, family.copy(faces = emptyList(), upcomingReminderCount = 0)), now)

            val (older, empty) = checkNotNull(copy.vaults.all()).value
            assertNull(older.faces)
            assertNull(older.upcomingReminderCount)
            assertEquals(emptyList<Face>(), empty.faces)
            assertEquals(0, empty.upcomingReminderCount)
        }

    @Test
    fun aVersionOneCopyMigratesAndReadsBackWithoutDetails() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                "INSERT INTO vaults (local_id, server_id, sync_state, server_updated_at, synced_at, name, description, colour, " +
                    "is_default, contact_count, position) VALUES ('v1', 'v1', 'synced', NULL, 1, 'Personal', NULL, '#3f5fd0', 1, 3, 0)",
            )
        }

        helper.runMigrationsAndValidate(name, 2, true).use { db ->
            db.query("SELECT name, last_visited_at, upcoming_reminder_count, faces FROM vaults").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals("Personal", row.getString(0))
                assertTrue(row.isNull(1))
                assertTrue(row.isNull(2))
                assertTrue(row.isNull(3))
            }
        }
        context.deleteDatabase(name)
    }

    @Test
    fun aVersionTwoCopyMigratesWithAnEmptySectionsTable() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 2).use { db ->
            db.execSQL(
                "INSERT INTO vaults (local_id, server_id, sync_state, server_updated_at, synced_at, name, description, colour, " +
                    "is_default, contact_count, position) VALUES ('v1', 'v1', 'synced', NULL, 1, 'Personal', NULL, '#3f5fd0', 1, 3, 0)",
            )
        }

        helper.runMigrationsAndValidate(name, 3, true).use { db ->
            db.query("SELECT name FROM vaults").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals("Personal", row.getString(0))
            }
            db.query("SELECT COUNT(*) FROM vault_sections").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(0, row.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }

    // The dashboard's sections (spec 006, FR-019–FR-022)

    private val timeline =
        TimelineSection(
            716,
            listOf(TimelineEntry("e1", "Trip to London", listOf("Phoebe Buffay"), "2026-11-28", DatePrecision.Day)),
        )

    private val favourites =
        FavouritesSection(1, listOf(PersonRow("c1", "Rachel Green", avatarUrl = "https://monica.test/api/v1/vaults/v1/contacts/c1/avatar")))

    @Test
    fun aSectionReadsBackWithItsPhotoAddresses() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)

            copy.sections.replace(jane, "v1", timeline, now)
            copy.sections.replace(jane, "v1", favourites, now + 1)

            assertEquals(Cached<SectionContent>(timeline, now), copy.sections.one("v1", SectionKind.Timeline))
            assertEquals(
                Cached<SectionContent>(favourites, now + 1),
                copy.sections.one("v1", SectionKind.Favourites),
            )
            assertNull(copy.sections.one("v1", SectionKind.Recent))
        }

    @Test
    fun aSectionForAnotherOwnerIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.sections.replace(Owner("https://elsewhere.test", "7"), "v1", timeline, now)

            assertNull(copy.sections.one("v1", SectionKind.Timeline))
        }

    @Test
    fun theSectionsOfAVaultLeaveWithIt() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family, work), now)
            copy.sections.replace(jane, "v1", timeline, now)
            copy.sections.replace(jane, "v2", timeline, now)
            copy.sections.replace(jane, "v3", timeline, now)

            // Gone from the list, then gone on its own.
            copy.vaults.replaceAll(jane, listOf(personal, work), now + 1)
            copy.vaults.remove(jane, "v3")

            assertEquals(Cached<SectionContent>(timeline, now), copy.sections.one("v1", SectionKind.Timeline))
            assertNull(copy.sections.one("v2", SectionKind.Timeline))
            assertNull(copy.sections.one("v3", SectionKind.Timeline))
        }

    @Test
    fun aVersionThreeCopyMigratesWithAnEmptyPeopleTable() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 3).use { db ->
            db.execSQL(
                "INSERT INTO vaults (local_id, server_id, sync_state, server_updated_at, synced_at, name, description, colour, " +
                    "is_default, contact_count, position) VALUES ('v1', 'v1', 'synced', NULL, 1, 'Personal', NULL, '#3f5fd0', 1, 3, 0)",
            )
            db.execSQL(
                "INSERT INTO vault_sections (local_id, server_id, sync_state, server_updated_at, synced_at, vault_id, kind, content) " +
                    "VALUES ('v1:timeline', 'v1:timeline', 'synced', NULL, 1, 'v1', 'timeline', '{}')",
            )
        }

        helper.runMigrationsAndValidate(name, 4, true).use { db ->
            db.query("SELECT COUNT(*) FROM vault_sections").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(1, row.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM people_lists").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(0, row.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }

    // The People lists (spec 007, FR-013–FR-016)

    private val everybody =
        PeopleList(
            PeopleFilter.Everybody,
            listOf(
                PersonListed(
                    "c1",
                    "Rachel Green",
                    avatarUrl = "https://monica.test/api/v1/vaults/v1/contacts/c1/avatar",
                    colour = VaultColour.Teal,
                    isFavourite = true,
                    details = listOf("rachel@example.com", "+1 555 0100"),
                    lastSpokeAt = 1_799_000_000_000L,
                ),
            ),
            total = 130,
            nextPage = 2,
        )

    @Test
    fun aPeopleListReadsBackWithItsPhotoAddresses() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)

            copy.people.replace(jane, "v1", everybody, now)

            assertEquals(Cached(everybody, now), copy.people.one("v1", PeopleFilter.Everybody))
            assertNull(copy.people.one("v1", PeopleFilter.Favourites))
        }

    @Test
    fun aPeopleListForAnotherOwnerIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.people.replace(Owner("https://elsewhere.test", "7"), "v1", everybody, now)

            assertNull(copy.people.one("v1", PeopleFilter.Everybody))
        }

    @Test
    fun thePeopleListsOfAVaultLeaveWithIt() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family, work), now)
            copy.people.replace(jane, "v1", everybody, now)
            copy.people.replace(jane, "v2", everybody, now)
            copy.people.replace(jane, "v3", everybody, now)

            copy.vaults.replaceAll(jane, listOf(personal, work), now + 1)
            copy.vaults.remove(jane, "v3")

            assertEquals(Cached(everybody, now), copy.people.one("v1", PeopleFilter.Everybody))
            assertNull(copy.people.one("v2", PeopleFilter.Everybody))
            assertNull(copy.people.one("v3", PeopleFilter.Everybody))
        }
    // The parts of contact pages (spec 009, FR-012)

    private val chandler =
        ContactHeader(
            "c1",
            "Chandler Bing",
            avatarUrl = "https://monica.test/api/v1/vaults/v1/contacts/c1/avatar",
            isFavourite = true,
            age = 58,
            templateName = "Basic contact",
        )

    private val chandlerTimeline =
        ContactTimeline(listOf(LifeEventShown("e1", "A walk", "2010-05-15", DatePrecision.Day, participants = listOf("Monica"))), 5)

    @Test
    fun aContactPartReadsBackWithItsPhotoAddress() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal), now)

            copy.contacts.replace(jane, "v1", "c1", chandler, now)
            copy.contacts.replace(jane, "v1", "c1", chandlerTimeline, now + 1)

            assertEquals(
                Cached<ContactPartContent>(chandler, now),
                copy.contacts.one("v1", "c1", ContactPart.Contact),
            )
            assertEquals(Cached<ContactPartContent>(chandlerTimeline, now + 1), copy.contacts.one("v1", "c1", ContactPart.Timeline))
            assertNull(copy.contacts.one("v1", "c1", ContactPart.Pages))
        }

    @Test
    fun aPhotoReadsBackAsKeptAndTheOldestGoPastTheLimit() =
        runBlocking {
            copy.openOrErase(jane, now)

            repeat(
                PhotoKind.Face.kept + 1,
            ) { n -> copy.photos.replace(jane, "https://monica.test/p$n", PhotoKind.Face, byteArrayOf(n.toByte()), now + n) }

            assertNull(copy.photos.one("https://monica.test/p0"))
            val last = checkNotNull(copy.photos.one("https://monica.test/p${PhotoKind.Face.kept}"))
            assertEquals(listOf(PhotoKind.Face.kept.toByte()), last.value.toList())
            assertEquals(now + PhotoKind.Face.kept, last.syncedAt)
            copy.photos.remove(jane, "https://monica.test/p1")
            assertNull(copy.photos.one("https://monica.test/p1"))
        }

    @Test
    fun picturesAndFacesAreLimitedApart() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.photos.replace(jane, "https://monica.test/face", PhotoKind.Face, byteArrayOf(1), now)

            repeat(PhotoKind.Picture.kept + 1) { n ->
                copy.photos.replace(jane, "https://monica.test/pic$n", PhotoKind.Picture, byteArrayOf(2), now + 1 + n)
            }

            assertNotNull(copy.photos.one("https://monica.test/face"))
            assertNull(copy.photos.one("https://monica.test/pic0"))
            assertNotNull(copy.photos.one("https://monica.test/pic${PhotoKind.Picture.kept}"))
        }

    @Test
    fun aPhotoForAnotherOwnerIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.photos.replace(Owner("https://elsewhere.test", "7"), "https://monica.test/p", PhotoKind.Face, byteArrayOf(1), now)

            assertNull(copy.photos.one("https://monica.test/p"))
        }

    @Test
    fun aContactPartForAnotherOwnerIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.contacts.replace(Owner("https://elsewhere.test", "7"), "v1", "c1", chandler, now)

            assertNull(copy.contacts.one("v1", "c1", ContactPart.Contact))
        }

    @Test
    fun theContactPartsLeaveWithTheirContactAndTheirVault() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family, work), now)
            copy.contacts.replace(jane, "v1", "c1", chandler, now)
            copy.contacts.replace(jane, "v1", "c2", chandler.copy(id = "c2"), now)
            copy.contacts.replace(jane, "v2", "c3", chandler.copy(id = "c3"), now)
            copy.contacts.replace(jane, "v3", "c4", chandler.copy(id = "c4"), now)

            copy.contacts.remove(jane, "v1", "c2")
            // Gone from the list, then gone on its own.
            copy.vaults.replaceAll(jane, listOf(personal, work), now + 1)
            copy.vaults.remove(jane, "v3")

            assertEquals(chandler.copy(avatarUrl = null), copy.contacts.one("v1", "c1", ContactPart.Contact)?.value)
            assertNull(copy.contacts.one("v1", "c2", ContactPart.Contact))
            assertNull(copy.contacts.one("v2", "c3", ContactPart.Contact))
            assertNull(copy.contacts.one("v3", "c4", ContactPart.Contact))
        }

    @Test
    fun aVersionFourCopyMigratesWithAnEmptyContactPartsTable() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 4).use { db ->
            db.execSQL(
                "INSERT INTO people_lists (local_id, server_id, sync_state, server_updated_at, synced_at, vault_id, filter, content) " +
                    "VALUES ('v1:everybody', 'v1:everybody', 'synced', NULL, 1, 'v1', 'everybody', '{}')",
            )
        }

        helper.runMigrationsAndValidate(name, 5, true).use { db ->
            db.query("SELECT COUNT(*) FROM people_lists").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(1, row.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM contact_parts").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(0, row.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }

    // The account's logs (spec 019, research R4)

    @Test
    fun anAccountPartReadsBackAndIsReplaced() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.account.replace(jane, AccountPart.Activity, """{"items":[]}""", now)
            copy.account.replace(jane, AccountPart.Email("42"), """{"id":"42"}""", now)
            copy.account.replace(jane, AccountPart.Activity, """{"items":[1]}""", now + 1)

            assertEquals(Cached("""{"items":[1]}""", now + 1), copy.account.one(AccountPart.Activity))
            assertEquals(Cached("""{"id":"42"}""", now), copy.account.one(AccountPart.Email("42")))
            assertNull(copy.account.one(AccountPart.Emails))
        }

    @Test
    fun anAccountPartForAnotherOwnerIsDroppedAndErasureTakesTheRest() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.account.replace(jane, AccountPart.LatestEmails, "{}", now)

            copy.account.replace(Owner("https://elsewhere.test", "7"), AccountPart.Activity, "{}", now)
            assertNull(copy.account.one(AccountPart.Activity))

            copy.erase()
            copy.openOrErase(jane, now)
            assertNull(copy.account.one(AccountPart.LatestEmails))
        }

    @Test
    fun aVersionFiveCopyMigratesWithAnEmptyAccountTable() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 5).use { db ->
            db.execSQL(
                "INSERT INTO vaults (local_id, server_id, sync_state, server_updated_at, synced_at, name, description, colour, " +
                    "is_default, contact_count, position) VALUES ('v1', 'v1', 'synced', NULL, 1, 'Personal', NULL, '#3f5fd0', 1, 3, 0)",
            )
        }

        helper.runMigrationsAndValidate(name, 6, true).use { db ->
            db.query("SELECT name FROM vaults").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals("Personal", row.getString(0))
            }
            db.query("SELECT COUNT(*) FROM account_parts").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(0, row.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }

    // The vaults' Knowledge (spec 020, research R6)

    @Test
    fun theKnowledgeContentsAndNotesReadBackAndNotesNoLongerListedGo() =
        runBlocking {
            copy.openOrErase(jane, now)

            copy.knowledge.replaceContents(jane, "v1", """{"folders":[]}""", setOf("n1", "n2"), now)
            copy.knowledge.replaceNote(jane, "v1", "n1", """{"id":"n1"}""", now)
            copy.knowledge.replaceNote(jane, "v1", "n2", """{"id":"n2"}""", now)
            copy.knowledge.replaceNote(jane, "v2", "n3", """{"id":"n3"}""", now)

            assertEquals(Cached("""{"folders":[]}""", now), copy.knowledge.contents("v1"))
            assertEquals(Cached("""{"id":"n1"}""", now), copy.knowledge.note("v1", "n1"))

            // A new Contents without n2: its copy goes; the other vault's notes stay.
            copy.knowledge.replaceContents(jane, "v1", """{"folders":[1]}""", setOf("n1"), now + 1)
            assertEquals(Cached("""{"folders":[1]}""", now + 1), copy.knowledge.contents("v1"))
            assertNull(copy.knowledge.note("v1", "n2"))
            assertEquals(Cached("""{"id":"n3"}""", now), copy.knowledge.note("v2", "n3"))

            copy.knowledge.removeNote(jane, "v1", "n1")
            assertNull(copy.knowledge.note("v1", "n1"))
            assertEquals(Cached("""{"folders":[1]}""", now + 1), copy.knowledge.contents("v1"))
        }

    @Test
    fun theKnowledgePartsLeaveWithTheirVaultAndAnotherOwnersWriteIsDropped() =
        runBlocking {
            copy.openOrErase(jane, now)
            copy.vaults.replaceAll(jane, listOf(personal, family, work), now)
            copy.knowledge.replaceContents(jane, "v1", "{}", emptySet(), now)
            copy.knowledge.replaceContents(jane, "v2", "{}", setOf("n2"), now)
            copy.knowledge.replaceNote(jane, "v2", "n2", "{}", now)
            copy.knowledge.replaceContents(jane, "v3", "{}", emptySet(), now)

            copy.vaults.replaceAll(jane, listOf(personal, work), now + 1)
            copy.vaults.remove(jane, "v3")
            copy.knowledge.replaceNote(Owner("https://elsewhere.test", "7"), "v1", "n9", "{}", now)

            assertEquals(Cached("{}", now), copy.knowledge.contents("v1"))
            assertNull(copy.knowledge.contents("v2"))
            assertNull(copy.knowledge.note("v2", "n2"))
            assertNull(copy.knowledge.contents("v3"))
            assertNull(copy.knowledge.note("v1", "n9"))

            copy.erase()
            copy.openOrErase(jane, now)
            assertNull(copy.knowledge.contents("v1"))
        }

    @Test
    fun aVersionSixCopyMigratesWithAnEmptyKnowledgeTable() {
        val name = "migration-test-${UUID.randomUUID()}"
        val helper =
            MigrationTestHelper(
                InstrumentationRegistry.getInstrumentation(),
                OfflineDatabase::class.java,
            )
        helper.createDatabase(name, 6).use { db ->
            db.execSQL(
                "INSERT INTO account_parts (local_id, server_id, sync_state, server_updated_at, synced_at, content) " +
                    "VALUES ('activity', 'activity', 'synced', NULL, 1, '{}')",
            )
        }

        helper.runMigrationsAndValidate(name, 7, true).use { db ->
            db.query("SELECT COUNT(*) FROM account_parts").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(1, row.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM knowledge_parts").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(0, row.getInt(0))
            }
        }
        context.deleteDatabase(name)
    }
}
