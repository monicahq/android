/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.offline

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.monicahq.android.account.AccountPart
import com.monicahq.android.auth.TokenCipher
import com.monicahq.android.contact.ContactPart
import com.monicahq.android.contact.ContactPartContent
import com.monicahq.android.contact.PeopleFilter
import com.monicahq.android.contact.PeopleList
import com.monicahq.android.vault.Face
import com.monicahq.android.vault.SectionContent
import com.monicahq.android.vault.SectionKind
import com.monicahq.android.vault.Vault
import com.monicahq.android.vault.VaultColour
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The offline copy in a Room database encrypted by SQLCipher, in [directory] (inside
 * `noBackupFilesDir`, which Android never backs up or transfers). The database passphrase is kept
 * encrypted by [cipher], a Keystore key of its own: erasing destroys that key first, so the files
 * are unreadable even before they are deleted (specs/004-offline-reading/research.md, R2).
 *
 * Every operation holds [mutex]: an erase can never interleave with a write, and a write for an
 * owner that is no longer current is dropped.
 */
class RoomOfflineCopy(
    private val context: Context,
    private val directory: File,
    private val cipher: TokenCipher,
    private val dispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
    /**
     * Folders that hold instance data outside the database, such as the files opened from a contact
     * (specs/011-contact-template-pages, research R8): erased with the copy, so erasure stays in one place.
     */
    private val erasedWith: List<File> = emptyList(),
) : OfflineCopy {
    init {
        // SQLCipher's native code, needed before the first database is opened. Loading twice is a no-op.
        System.loadLibrary("sqlcipher")
    }

    private val mutex = Mutex()
    private val passphrase = Passphrase(File(directory, KEY_FILE), cipher)
    private val databaseFile = File(directory, DATABASE_FILE)

    private var database: OfflineDatabase? = null
    private var owner: Owner? = null

    /** Read without the lock to skip most calls cheaply; written under it. */
    @Volatile
    private var lastContactWritten = 0L

    private var lastSeen = 0L

    override suspend fun openOrErase(
        owner: Owner,
        now: Long,
    ) = withContext(dispatcher) {
        mutex.withLock {
            if (this@RoomOfflineCopy.owner == owner && database != null && isFresh(now)) return@withLock
            try {
                openLocked(owner, now)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // A copy that cannot be opened or created (full disk, broken Keystore) is no copy:
                // erased, and the app works online without one. Writes are dropped, reads find nothing.
                eraseLocked()
            }
            this@RoomOfflineCopy.owner = owner
        }
    }

    private suspend fun openLocked(
        owner: Owner,
        now: Long,
    ) {
        closeLocked()
        val existing = if (passphrase.exists() || databaseFile.exists()) openExistingLocked() else null
        val meta = existing?.let { runCatching { it.sessionMeta().get() }.getOrNull() }
        if (existing != null && meta != null && meta.belongsTo(owner)) {
            database = existing
            lastContactWritten = meta.lastContactAt
            lastSeen = meta.lastSeenAt
            if (isFresh(now)) {
                seen(existing, owner, now)
                return
            }
        }
        existing?.close()
        database = null
        eraseLocked()
        val created = build(passphrase.create())
        database = created
        lastContactWritten = now
        lastSeen = now
        created.sessionMeta().upsert(
            SessionMetaEntity(instanceUrl = owner.instanceUrl, userId = owner.userId, lastContactAt = now, lastSeenAt = now),
        )
    }

    /** Fresh: confirmed by the instance within 30 days, and the clock never went back. */
    private fun isFresh(now: Long) = now >= lastContactWritten && now >= lastSeen && now - lastContactWritten <= MAX_AGE

    private suspend fun seen(
        db: OfflineDatabase,
        owner: Owner,
        now: Long,
    ) {
        lastSeen = maxOf(lastSeen, now)
        db.sessionMeta().upsert(
            SessionMetaEntity(
                instanceUrl = owner.instanceUrl,
                userId = owner.userId,
                lastContactAt = lastContactWritten,
                lastSeenAt = lastSeen,
            ),
        )
    }

    override suspend fun erase() = withContext(dispatcher) { mutex.withLock { eraseLocked() } }

    /** Closes the database and forgets the owner, keeping the files: what the end of the process does. */
    internal suspend fun close() =
        withContext(dispatcher) {
            mutex.withLock {
                closeLocked()
                owner = null
            }
        }

    override suspend fun contacted(now: Long) {
        // Recorded at most once an hour: far finer than the 30-day limit, and no write per request.
        if (now >= lastContactWritten && now - lastContactWritten < CONTACT_INTERVAL) return
        withContext(dispatcher) {
            mutex.withLock {
                val current = owner ?: return@withLock
                val db = database ?: return@withLock
                lastContactWritten = now
                runCatching { seen(db, current, now) }
            }
        }
    }

    override val vaults: VaultCopy =
        object : VaultCopy {
            override suspend fun all(): Cached<List<Vault>>? =
                read { db ->
                    val syncedAt = db.syncMeta().get(VAULTS)?.syncedAt ?: return@read null
                    Cached(db.vaults().all().map { it.toVault() }, syncedAt)
                }

            override suspend fun one(id: String): Cached<Vault>? =
                read { db ->
                    val row = db.vaults().byServerId(id) ?: return@read null
                    val syncedAt = (db.syncMeta().get(vaultResource(id)) ?: db.syncMeta().get(VAULTS))?.syncedAt ?: return@read null
                    Cached(row.toVault(), syncedAt)
                }

            override suspend fun replaceAll(
                owner: Owner,
                vaults: List<Vault>,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.vaults()
                val answer = vaults.mapIndexed { position, vault -> vault.toEntity(position, now) }
                val plan = planCollection(dao.all(), answer) { row, localId -> row.copy(localId = localId) }
                dao.delete(plan.deletions)
                dao.upsert(plan.upserts)
                // A vault no longer listed takes its dashboard and its people lists with it.
                db.sections().deleteForVaultsOtherThan(vaults.map { it.id })
                db.people().deleteForVaultsOtherThan(vaults.map { it.id })
                db.contactParts().deleteForVaultsOtherThan(vaults.map { it.id })
                db.knowledgeParts().deleteForVaultsOtherThan(vaults.map { it.id })
                db.syncMeta().upsert(SyncMetaEntity(VAULTS, now))
            }

            override suspend fun replaceOne(
                owner: Owner,
                vault: Vault,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.vaults()
                val current = dao.byServerId(vault.id)
                val plan =
                    planOne(
                        current,
                        vault.toEntity(current?.position ?: Int.MAX_VALUE, now),
                    ) { row, localId -> row.copy(localId = localId) }
                dao.upsert(plan.upserts)
                db.syncMeta().upsert(SyncMetaEntity(vaultResource(vault.id), now))
            }

            override suspend fun remove(
                owner: Owner,
                id: String,
            ) = write(owner) { db ->
                val dao = db.vaults()
                dao.delete(planRemoval(dao.byServerId(id)).deletions)
                db.sections().deleteForVault(id)
                db.people().deleteForVault(id)
                db.contactParts().deleteForVault(id)
                db.knowledgeParts().deleteForVault(id)
                db.syncMeta().delete(vaultResource(id))
            }
        }

    override val sections: SectionCopy =
        object : SectionCopy {
            override suspend fun one(
                vaultId: String,
                kind: SectionKind,
            ): Cached<SectionContent>? =
                read { db ->
                    val row = db.sections().byLocalId(sectionId(vaultId, kind)) ?: return@read null
                    // Content that cannot be read back (an older format) is no copy.
                    val content = runCatching { sectionsJson.decodeFromString<SectionContent>(row.content) }.getOrNull()
                    content?.takeIf { it.kind == kind }?.let { Cached(it, row.syncedAt) }
                }

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                content: SectionContent,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.sections()
                val id = sectionId(vaultId, content.kind)
                val row =
                    VaultSectionEntity(
                        localId = id,
                        serverId = id,
                        syncState = SyncState.Synced.stored,
                        serverUpdatedAt = null,
                        syncedAt = now,
                        vaultId = vaultId,
                        kind = content.kind.stored,
                        content = sectionsJson.encodeToString(content),
                    )
                dao.upsert(planOne(dao.byLocalId(id), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
            }
        }

    override val people: PeopleCopy =
        object : PeopleCopy {
            override suspend fun one(
                vaultId: String,
                filter: PeopleFilter,
            ): Cached<PeopleList>? =
                read { db ->
                    val row = db.people().byLocalId(peopleId(vaultId, filter)) ?: return@read null
                    // Content that cannot be read back (an older format) is no copy.
                    val list = runCatching { sectionsJson.decodeFromString<PeopleList>(row.content) }.getOrNull()
                    list?.takeIf { it.filter == filter }?.let { Cached(it, row.syncedAt) }
                }

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                list: PeopleList,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.people()
                val id = peopleId(vaultId, list.filter)
                val row =
                    PeopleListEntity(
                        localId = id,
                        serverId = id,
                        syncState = SyncState.Synced.stored,
                        serverUpdatedAt = null,
                        syncedAt = now,
                        vaultId = vaultId,
                        filter = list.filter.stored,
                        content = sectionsJson.encodeToString(list),
                    )
                dao.upsert(planOne(dao.byLocalId(id), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
            }
        }

    override val contacts: ContactCopy =
        object : ContactCopy {
            override suspend fun one(
                vaultId: String,
                contactId: String,
                part: ContactPart,
            ): Cached<ContactPartContent>? =
                read { db ->
                    val row = db.contactParts().byLocalId(contactPartId(vaultId, contactId, part)) ?: return@read null
                    // Content that cannot be read back (an older format) is no copy.
                    val content = runCatching { sectionsJson.decodeFromString<ContactPartContent>(row.content) }.getOrNull()
                    content?.takeIf { it.part == part }?.let { Cached(it, row.syncedAt) }
                }

            override suspend fun replace(
                owner: Owner,
                vaultId: String,
                contactId: String,
                content: ContactPartContent,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.contactParts()
                val id = contactPartId(vaultId, contactId, content.part)
                val row =
                    ContactPartEntity(
                        localId = id,
                        serverId = id,
                        syncState = SyncState.Synced.stored,
                        serverUpdatedAt = null,
                        syncedAt = now,
                        vaultId = vaultId,
                        contactId = contactId,
                        part = content.part.stored,
                        content = sectionsJson.encodeToString(content),
                    )
                dao.upsert(planOne(dao.byLocalId(id), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
            }

            override suspend fun remove(
                owner: Owner,
                vaultId: String,
                contactId: String,
            ) = write(owner) { db -> db.contactParts().deleteForContact(vaultId, contactId) }
        }

    override val account: AccountCopy =
        object : AccountCopy {
            override suspend fun one(part: AccountPart): Cached<String>? =
                read { db -> db.accountParts().byLocalId(part.stored)?.let { Cached(it.content, it.syncedAt) } }

            override suspend fun replace(
                owner: Owner,
                part: AccountPart,
                content: String,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.accountParts()
                val row =
                    AccountPartEntity(
                        localId = part.stored,
                        serverId = part.stored,
                        syncState = SyncState.Synced.stored,
                        serverUpdatedAt = null,
                        syncedAt = now,
                        content = content,
                    )
                dao.upsert(planOne(dao.byLocalId(part.stored), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
            }
        }

    override val knowledge: KnowledgeCopy =
        object : KnowledgeCopy {
            override suspend fun contents(vaultId: String): Cached<String>? =
                read { db -> db.knowledgeParts().byLocalId(contentsId(vaultId))?.let { Cached(it.content, it.syncedAt) } }

            override suspend fun replaceContents(
                owner: Owner,
                vaultId: String,
                content: String,
                noteIds: Set<String>,
                syncedAt: Long,
            ) = write(owner) { db ->
                val dao = db.knowledgeParts()
                val id = contentsId(vaultId)
                val row = knowledgePart(id, vaultId, noteId = null, content, syncedAt)
                dao.upsert(planOne(dao.byLocalId(id), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
                dao.deleteNotesOtherThan(vaultId, noteIds.toList())
            }

            override suspend fun note(
                vaultId: String,
                noteId: String,
            ): Cached<String>? =
                read { db ->
                    db.knowledgeParts().byLocalId(noteId(vaultId, noteId))?.let { Cached(it.content, it.syncedAt) }
                }

            override suspend fun replaceNote(
                owner: Owner,
                vaultId: String,
                noteId: String,
                content: String,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.knowledgeParts()
                val id = noteId(vaultId, noteId)
                val row = knowledgePart(id, vaultId, noteId, content, now)
                dao.upsert(planOne(dao.byLocalId(id), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
            }

            override suspend fun removeNote(
                owner: Owner,
                vaultId: String,
                noteId: String,
            ) = write(owner) { db -> db.knowledgeParts().deleteNote(vaultId, noteId) }
        }

    override val photos: PhotoCopy =
        object : PhotoCopy {
            override suspend fun one(url: String): Cached<ByteArray>? =
                read { db -> db.photos().byLocalId(url)?.let { Cached(it.content, it.syncedAt) } }

            override suspend fun replace(
                owner: Owner,
                url: String,
                kind: PhotoKind,
                bytes: ByteArray,
                now: Long,
            ) = write(owner) { db ->
                val dao = db.photos()
                val row =
                    PhotoEntity(
                        localId = url,
                        serverId = url,
                        syncState = SyncState.Synced.stored,
                        serverUpdatedAt = null,
                        syncedAt = now,
                        kind = kind.stored,
                        content = bytes,
                    )
                dao.upsert(planOne(dao.byLocalId(url), row) { answer, localId -> answer.copy(localId = localId) }.upserts)
                dao.deleteOlderThanLatest(kind.stored, kind.kept)
            }

            override suspend fun remove(
                owner: Owner,
                url: String,
            ) = write(owner) { db -> db.photos().delete(url) }
        }

    private suspend fun <T> read(block: suspend (OfflineDatabase) -> T?): T? =
        withContext(dispatcher) {
            mutex.withLock {
                // Checked on every read too: an app left open offline for 30 days loses its copy.
                if (database != null && !isFresh(clock())) eraseLocked()
                val db = database ?: return@withLock null
                // A copy that cannot be read is no copy: the screen asks the instance instead.
                runCatching { block(db) }.getOrNull()
            }
        }

    private suspend fun write(
        owner: Owner,
        block: suspend (OfflineDatabase) -> Unit,
    ) = withContext(dispatcher) {
        mutex.withLock {
            // An answer for a session that has ended since is dropped: it must not recreate data.
            if (owner != this@RoomOfflineCopy.owner) return@withLock
            val db = database ?: return@withLock
            runCatching { db.withTransaction { block(db) } }
        }
        Unit
    }

    private fun openExistingLocked(): OfflineDatabase? {
        var opened: OfflineDatabase? = null
        return runCatching {
            val candidate = build(passphrase.read())
            opened = candidate
            // Opening for real checks the key: a wrong or lost key throws here.
            candidate.openHelper.writableDatabase
            candidate
        }.getOrElse {
            opened?.close()
            null
        }
    }

    private fun build(key: ByteArray): OfflineDatabase {
        directory.mkdirs()
        return Room
            .databaseBuilder(context, OfflineDatabase::class.java, databaseFile.absolutePath)
            .openHelperFactory(SupportOpenHelperFactory(key))
            .build()
    }

    /** Forgets the database first, so nothing can use it even if closing fails. */
    private fun closeLocked() {
        val open = database
        database = null
        runCatching { open?.close() }
    }

    private fun eraseLocked() {
        owner = null
        lastContactWritten = 0L
        lastSeen = 0L
        closeLocked()
        // The key first: from here on, whatever is still on disk cannot be decrypted.
        runCatching { cipher.destroyKey() }
        if (!directory.deleteRecursively()) {
            // Whatever could not be deleted is unreadable without the key; the next start tries again.
            directory.walkBottomUp().forEach { runCatching { it.delete() } }
        }
        erasedWith.forEach { folder -> runCatching { folder.deleteRecursively() } }
    }

    private fun SessionMetaEntity.belongsTo(owner: Owner) = instanceUrl == owner.instanceUrl && userId == owner.userId

    companion object {
        const val DATABASE_FILE = "offline.db"
        const val KEY_FILE = "offline.key"

        /** The copy is erased after this long without any answer from the instance (spec FR-013). */
        val MAX_AGE = TimeUnit.DAYS.toMillis(30)
        val CONTACT_INTERVAL = TimeUnit.HOURS.toMillis(1)

        private const val VAULTS = "vaults"

        private fun vaultResource(id: String) = "vault:$id"

        private fun peopleId(
            vaultId: String,
            filter: PeopleFilter,
        ) = "$vaultId:${filter.stored}"

        private fun contactPartId(
            vaultId: String,
            contactId: String,
            part: ContactPart,
        ) = "$vaultId:$contactId:${part.stored}"

        private fun contentsId(vaultId: String) = "$vaultId:contents"

        private fun noteId(
            vaultId: String,
            noteId: String,
        ) = "$vaultId:note:$noteId"

        private fun knowledgePart(
            id: String,
            vaultId: String,
            noteId: String?,
            content: String,
            syncedAt: Long,
        ) = KnowledgePartEntity(
            localId = id,
            serverId = id,
            syncState = SyncState.Synced.stored,
            serverUpdatedAt = null,
            syncedAt = syncedAt,
            vaultId = vaultId,
            noteId = noteId,
            content = content,
        )

        private fun sectionId(
            vaultId: String,
            kind: SectionKind,
        ) = "$vaultId:${kind.stored}"
    }
}

private fun Vault.toEntity(
    position: Int,
    now: Long,
) = VaultEntity(
    localId = id,
    serverId = id,
    syncState = SyncState.Synced.stored,
    serverUpdatedAt = serverUpdatedAt,
    syncedAt = now,
    name = name,
    description = description,
    colour = colour.apiValue,
    isDefault = isDefault,
    contactCount = contactCount,
    position = position,
    lastVisitedAt = lastVisitedAt,
    upcomingReminderCount = upcomingReminderCount,
    faces = faces?.let { faces -> facesJson.encodeToString(faces.map { KeptFace(it.id, it.name, it.avatarUrl) }) },
)

private fun VaultEntity.toVault() =
    Vault(
        id = serverId ?: localId,
        name = name,
        description = description,
        colour = VaultColour.fromApi(colour),
        isDefault = isDefault,
        contactCount = contactCount,
        serverUpdatedAt = serverUpdatedAt,
        lastVisitedAt = lastVisitedAt,
        // Unreadable faces are no faces: the card shows what it showed before them.
        faces =
            faces?.let { json ->
                runCatching { facesJson.decodeFromString<List<KeptFace>>(json).map { Face(it.id, it.name, it.avatarUrl) } }.getOrNull()
            },
        upcomingReminderCount = upcomingReminderCount,
    )

/** A face as the copy keeps it. */
@Serializable
private data class KeptFace(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
)

private val facesJson = Json { ignoreUnknownKeys = true }

private val sectionsJson = Json { ignoreUnknownKeys = true }
