/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.offline

import com.monicahq.android.account.AccountPart
import com.monicahq.android.contact.ContactPart
import com.monicahq.android.contact.ContactPartContent
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.PeopleList
import com.monicahq.android.vault.SectionContent
import com.monicahq.android.vault.SectionKind
import com.monicahq.android.vault.Vault
import java.util.concurrent.ConcurrentHashMap

/**
 * The offline copy in memory, with the real rules: owner check on writes, the 30-day and clock
 * checks on opening, the update rule of [planCollection]. [onErase] lets a test see the app's state
 * at the moment of the erasure.
 */
class FakeOfflineCopy : OfflineCopy {
    var owner: Owner? = null
        private set
    var lastContactAt: Long? = null
        private set
    var erasures = 0
        private set

    /** Simulates a copy that cannot be opened (lost key, damaged file). */
    var unreadable = false

    /** Simulates opening that throws (full disk, broken Keystore). */
    var failOnOpen = false

    /** Makes erasing take time, so a test can cancel its caller meanwhile. */
    var eraseDelayMillis = 0L

    var onErase: () -> Unit = {}

    private var storedOwner: Owner? = null
    private val rows = mutableListOf<VaultEntityLike>()
    private val syncedAt = ConcurrentHashMap<String, Long>()

    /** The dashboard sections, by vault id and kind, as the real copy keeps them. */
    private val sectionRows = ConcurrentHashMap<Pair<String, SectionKind>, Cached<SectionContent>>()

    /** The People lists, by vault id and filter, as the real copy keeps them. */
    private val peopleRows = ConcurrentHashMap<Pair<String, PeopleFilter>, Cached<PeopleList>>()

    /** The parts of contact pages, by vault id, contact id and part, as the real copy keeps them. */
    private val contactRows = ConcurrentHashMap<Triple<String, String, ContactPart>, Cached<ContactPartContent>>()

    /** The parts of the account's logs, by stored id, as the real copy keeps them. */
    private val accountRows = ConcurrentHashMap<String, Cached<String>>()

    /** The vaults' Knowledge, by vault id and note id (null for the Contents), as the real copy keeps it. */
    private val knowledgeRows = ConcurrentHashMap<Pair<String, String>, Cached<String>>()

    /** The contacts' photos, by address, as the real copy keeps them. */
    private val photoRows = ConcurrentHashMap<String, Cached<ByteArray>>()
    private val photoKinds = ConcurrentHashMap<String, PhotoKind>()

    /** How many photos are kept. */
    val photoCount: Int get() = photoRows.size

    /** How many notes are kept, for every vault. */
    val knowledgeNoteCount: Int get() = knowledgeRows.keys.count { it.second != CONTENTS }

    /** How many parts of the logs are kept. */
    val accountPartCount: Int get() = accountRows.size

    /** How many contact parts are kept, for every vault. */
    val contactPartCount: Int get() = contactRows.size

    /** True when something is kept, open or not. */
    val hasData: Boolean
        get() =
            storedOwner != null || rows.isNotEmpty() || syncedAt.isNotEmpty() || sectionRows.isNotEmpty() || peopleRows.isNotEmpty() ||
                contactRows.isNotEmpty() || accountRows.isNotEmpty() || knowledgeRows.isNotEmpty() || photoRows.isNotEmpty()

    /** How many People lists are kept, for every vault. */
    val peopleListCount: Int get() = peopleRows.size

    /** How many dashboard sections are kept, for every vault. */
    val sectionCount: Int get() = sectionRows.size

    /** Pretends a copy for [owner] was left on disk by an earlier run, and the app just started: nothing is open. */
    fun leaveOnDisk(
        owner: Owner,
        lastContactAt: Long,
        vaults: List<Vault> = emptyList(),
        syncedAt: Long = lastContactAt,
    ) {
        this.owner = null
        storedOwner = owner
        this.lastContactAt = lastContactAt
        rows.clear()
        rows += vaults.mapIndexed { i, v -> VaultEntityLike(v, i) }
        if (vaults.isNotEmpty()) this.syncedAt["vaults"] = syncedAt
    }

    override suspend fun openOrErase(
        owner: Owner,
        now: Long,
    ) {
        if (failOnOpen) throw java.io.IOException("disk full")
        if (this.owner == owner) return
        val last = lastContactAt
        val usable =
            !unreadable && storedOwner == owner && last != null && now >= last && now - last <= RoomOfflineCopy.MAX_AGE
        if (!usable) {
            erase()
            lastContactAt = now
        }
        storedOwner = owner
        this.owner = owner
    }

    override suspend fun erase() {
        if (eraseDelayMillis > 0) kotlinx.coroutines.delay(eraseDelayMillis)
        onErase()
        erasures++
        owner = null
        storedOwner = null
        lastContactAt = null
        rows.clear()
        syncedAt.clear()
        sectionRows.clear()
        peopleRows.clear()
        contactRows.clear()
        accountRows.clear()
        knowledgeRows.clear()
        photoRows.clear()
        photoKinds.clear()
    }

    override suspend fun contacted(now: Long) {
        if (owner != null) lastContactAt = now
    }

    override val vaults: VaultCopy =
        object : VaultCopy {
            override suspend fun all(): Cached<List<Vault>>? {
                if (owner == null) return null
                val time = syncedAt["vaults"] ?: return null
                return Cached(rows.sortedBy { it.position }.map { it.vault }, time)
            }

            override suspend fun one(id: String): Cached<Vault>? {
                if (owner == null) return null
                val row = rows.firstOrNull { it.serverId == id } ?: return null
                val time = syncedAt["vault:$id"] ?: syncedAt["vaults"] ?: return null
                return Cached(row.vault, time)
            }

            override suspend fun replaceAll(
                owner: Owner,
                vaults: List<Vault>,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                val plan = planCollection(rows.toList(), vaults.mapIndexed { i, v -> VaultEntityLike(v, i) }) { row, _ -> row }
                rows.removeAll { it.localId in plan.deletions }
                plan.upserts.forEach { upsert -> rows.removeAll { it.localId == upsert.localId } }
                rows += plan.upserts
                val listed = vaults.map { it.id }.toSet()
                sectionRows.keys.removeAll { it.first !in listed }
                peopleRows.keys.removeAll { it.first !in listed }
                contactRows.keys.removeAll { it.first !in listed }
                knowledgeRows.keys.removeAll { it.first !in listed }
                syncedAt["vaults"] = now
            }

            override suspend fun replaceOne(
                owner: Owner,
                vault: Vault,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                val current = rows.firstOrNull { it.serverId == vault.id }
                val plan = planOne(current, VaultEntityLike(vault, current?.position ?: Int.MAX_VALUE)) { row, _ -> row }
                plan.upserts.forEach { upsert -> rows.removeAll { it.localId == upsert.localId } }
                rows += plan.upserts
                syncedAt["vault:${vault.id}"] = now
            }

            override suspend fun remove(
                owner: Owner,
                id: String,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                val plan = planRemoval(rows.firstOrNull { it.serverId == id })
                rows.removeAll { it.localId in plan.deletions }
                sectionRows.keys.removeAll { it.first == id }
                peopleRows.keys.removeAll { it.first == id }
                contactRows.keys.removeAll { it.first == id }
                knowledgeRows.keys.removeAll { it.first == id }
                syncedAt.remove("vault:$id")
            }
        }

    override val sections: SectionCopy =
        object : SectionCopy {
            override suspend fun one(
                vaultId: String,
                kind: SectionKind,
            ): Cached<SectionContent>? = if (owner == null) null else sectionRows[vaultId to kind]

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                content: SectionContent,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                sectionRows[vaultId to content.kind] = Cached(content, now)
            }
        }

    override val people: PeopleCopy =
        object : PeopleCopy {
            override suspend fun one(
                vaultId: String,
                filter: PeopleFilter,
            ): Cached<PeopleList>? = if (owner == null) null else peopleRows[vaultId to filter]

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                list: PeopleList,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                peopleRows[vaultId to list.filter] = Cached(list, now)
            }
        }

    override val contacts: ContactCopy =
        object : ContactCopy {
            override suspend fun one(
                vaultId: String,
                contactId: String,
                part: ContactPart,
            ): Cached<ContactPartContent>? = if (owner == null) null else contactRows[Triple(vaultId, contactId, part)]

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                contactId: String,
                content: ContactPartContent,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                contactRows[Triple(vaultId, contactId, content.part)] = Cached(content, now)
            }

            override suspend fun remove(
                owner: Owner,
                vaultId: String,
                contactId: String,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                contactRows.keys.removeAll { it.first == vaultId && it.second == contactId }
            }
        }

    override val account: AccountCopy =
        object : AccountCopy {
            override suspend fun one(part: AccountPart): Cached<String>? = if (owner == null) null else accountRows[part.stored]

            override suspend fun replace(
                owner: Owner,
                part: AccountPart,
                content: String,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                accountRows[part.stored] = Cached(content, now)
            }
        }

    override val photos: PhotoCopy =
        object : PhotoCopy {
            override suspend fun one(url: String): Cached<ByteArray>? = if (owner == null) null else photoRows[url]

            override suspend fun replace(
                owner: Owner,
                url: String,
                kind: PhotoKind,
                bytes: ByteArray,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                photoRows[url] = Cached(bytes, now)
                photoKinds[url] = kind
                photoRows.entries
                    .filter { photoKinds[it.key] == kind }
                    .sortedByDescending { it.value.syncedAt }
                    .drop(kind.kept)
                    .forEach {
                        photoRows.remove(it.key)
                        photoKinds.remove(it.key)
                    }
            }

            override suspend fun remove(
                owner: Owner,
                url: String,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                photoRows.remove(url)
            }
        }

    override val knowledge: KnowledgeCopy =
        object : KnowledgeCopy {
            override suspend fun contents(vaultId: String): Cached<String>? =
                if (owner ==
                    null
                ) {
                    null
                } else {
                    knowledgeRows[vaultId to CONTENTS]
                }

            override suspend fun replaceContents(
                owner: Owner,
                vaultId: String,
                content: String,
                noteIds: Set<String>,
                syncedAt: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                knowledgeRows[vaultId to CONTENTS] = Cached(content, syncedAt)
                knowledgeRows.keys.removeAll { it.first == vaultId && it.second != CONTENTS && it.second !in noteIds }
            }

            override suspend fun note(
                vaultId: String,
                noteId: String,
            ): Cached<String>? = if (owner == null) null else knowledgeRows[vaultId to noteId]

            override suspend fun replaceNote(
                owner: Owner,
                vaultId: String,
                noteId: String,
                content: String,
                now: Long,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                knowledgeRows[vaultId to noteId] = Cached(content, now)
            }

            override suspend fun removeNote(
                owner: Owner,
                vaultId: String,
                noteId: String,
            ) {
                if (owner != this@FakeOfflineCopy.owner) return
                knowledgeRows.remove(vaultId to noteId)
            }
        }

    private data class VaultEntityLike(
        val vault: Vault,
        val position: Int,
        override val syncState: String = SyncState.Synced.stored,
    ) : SyncedRow {
        override val localId: String get() = vault.id
        override val serverId: String get() = vault.id
    }
}

/** The key of a vault's Contents among its kept notes: no note id is ever empty. */
private const val CONTENTS = ""
