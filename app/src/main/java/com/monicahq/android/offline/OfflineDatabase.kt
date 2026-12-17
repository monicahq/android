/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.offline

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert

/**
 * The offline copy's tables (specs/004-offline-reading/data-model.md). Every table holding instance
 * data has the five synchronisation columns. The schema is exported to `app/schemas/`: a new version
 * comes with a migration and its test, never a destructive fallback.
 *
 * Version 2 adds the vault card's details (specs/005-vaults-list-details/data-model.md); version 3
 * the sections of the vault dashboards (specs/006-vault-detail/data-model.md); version 4 the People
 * lists (specs/007-people-list/data-model.md); version 5 the parts of contact pages
 * (specs/009-contact-page/data-model.md); version 6 the account's logs and emails sent
 * (specs/019-account-logs/data-model.md); version 7 the vaults' Knowledge
 * (specs/020-knowledge-folders-notes/data-model.md), and the contacts' photos, in the same version since the app
 * was not released yet (specs/030-offline-photos/data-model.md).
 */
@Database(
    entities = [
        VaultEntity::class,
        VaultSectionEntity::class,
        PeopleListEntity::class,
        ContactPartEntity::class,
        AccountPartEntity::class,
        KnowledgePartEntity::class,
        PhotoEntity::class,
        SyncMetaEntity::class,
        SessionMetaEntity::class,
    ],
    version = 7,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
    ],
)
abstract class OfflineDatabase : RoomDatabase() {
    abstract fun vaults(): VaultDao

    abstract fun sections(): VaultSectionDao

    abstract fun people(): PeopleListDao

    abstract fun contactParts(): ContactPartDao

    abstract fun accountParts(): AccountPartDao

    abstract fun knowledgeParts(): KnowledgePartDao

    abstract fun photos(): PhotoDao

    abstract fun syncMeta(): SyncMetaDao

    abstract fun sessionMeta(): SessionMetaDao
}

@Entity(tableName = "vaults", indices = [Index(value = ["server_id"], unique = true)])
data class VaultEntity(
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    val name: String,
    val description: String?,
    val colour: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "contact_count") val contactCount: Int,
    /** The vault's place in the instance's answer, so the list reads back in the same order. */
    val position: Int,
    /** Milliseconds; null when never opened, not said, or kept before version 2. */
    @ColumnInfo(name = "last_visited_at") val lastVisitedAt: Long? = null,
    @ColumnInfo(name = "upcoming_reminder_count") val upcomingReminderCount: Int? = null,
    /** The faces as JSON `[{"id": "…", "name": "…"}]`, never their photo address; null when not said. */
    val faces: String? = null,
) : SyncedRow

@Dao
interface VaultDao {
    @Query("SELECT * FROM vaults ORDER BY position, server_id")
    suspend fun all(): List<VaultEntity>

    @Query("SELECT * FROM vaults WHERE server_id = :serverId")
    suspend fun byServerId(serverId: String): VaultEntity?

    @Upsert
    suspend fun upsert(rows: List<VaultEntity>)

    @Query("DELETE FROM vaults WHERE local_id IN (:localIds)")
    suspend fun delete(localIds: List<String>)
}

/** One section of one vault's dashboard, as JSON: always read and written whole (research R4). */
@Entity(
    tableName = "vault_sections",
    indices = [Index(value = ["server_id"], unique = true), Index(value = ["vault_id"])],
)
data class VaultSectionEntity(
    /** `{vaultId}:{kind}`: a section has no id of its own on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the endpoints give no version. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    /** One of `SectionKind.stored`. */
    val kind: String,
    /** The section as JSON, without any photo address. */
    val content: String,
) : SyncedRow

@Dao
interface VaultSectionDao {
    @Query("SELECT * FROM vault_sections WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): VaultSectionEntity?

    @Upsert
    suspend fun upsert(rows: List<VaultSectionEntity>)

    @Query("DELETE FROM vault_sections WHERE vault_id = :vaultId AND sync_state = 'synced'")
    suspend fun deleteForVault(vaultId: String)

    @Query("DELETE FROM vault_sections WHERE vault_id NOT IN (:vaultIds) AND sync_state = 'synced'")
    suspend fun deleteForVaultsOtherThan(vaultIds: List<String>)
}

/** One filter's list of one vault's People screen, as JSON: always read and written whole (research R9). */
@Entity(
    tableName = "people_lists",
    indices = [Index(value = ["server_id"], unique = true), Index(value = ["vault_id"])],
)
data class PeopleListEntity(
    /** `{vaultId}:{filter}`: a list has no id of its own on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the endpoint gives no version. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    /** One of `PeopleFilter.stored`. */
    val filter: String,
    /** The list as JSON, without any photo address. */
    val content: String,
) : SyncedRow

@Dao
interface PeopleListDao {
    @Query("SELECT * FROM people_lists WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): PeopleListEntity?

    @Upsert
    suspend fun upsert(rows: List<PeopleListEntity>)

    @Query("DELETE FROM people_lists WHERE vault_id = :vaultId AND sync_state = 'synced'")
    suspend fun deleteForVault(vaultId: String)

    @Query("DELETE FROM people_lists WHERE vault_id NOT IN (:vaultIds) AND sync_state = 'synced'")
    suspend fun deleteForVaultsOtherThan(vaultIds: List<String>)
}

/** One part of one contact's page, as JSON: always read and written whole (specs/009-contact-page, R6). */
@Entity(
    tableName = "contact_parts",
    indices = [Index(value = ["server_id"], unique = true), Index(value = ["vault_id"]), Index(value = ["contact_id"])],
)
data class ContactPartEntity(
    /** `{vaultId}:{contactId}:{part}`: a part has no id of its own on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the endpoints give no version. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    @ColumnInfo(name = "contact_id") val contactId: String,
    /** One of `ContactPart.stored`. */
    val part: String,
    /** The part as JSON, without any photo address. */
    val content: String,
) : SyncedRow

@Dao
interface ContactPartDao {
    @Query("SELECT * FROM contact_parts WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): ContactPartEntity?

    @Upsert
    suspend fun upsert(rows: List<ContactPartEntity>)

    @Query("DELETE FROM contact_parts WHERE vault_id = :vaultId AND contact_id = :contactId AND sync_state = 'synced'")
    suspend fun deleteForContact(
        vaultId: String,
        contactId: String,
    )

    @Query("DELETE FROM contact_parts WHERE vault_id = :vaultId AND sync_state = 'synced'")
    suspend fun deleteForVault(vaultId: String)

    @Query("DELETE FROM contact_parts WHERE vault_id NOT IN (:vaultIds) AND sync_state = 'synced'")
    suspend fun deleteForVaultsOtherThan(vaultIds: List<String>)
}

/**
 * One part of the account's logs, as JSON: always read and written whole, like [ContactPartEntity]
 * (specs/019-account-logs, research R4). The database is already the account's, so the part is the key.
 */
@Entity(tableName = "account_parts", indices = [Index(value = ["server_id"], unique = true)])
data class AccountPartEntity(
    /** One of `AccountPart.stored`: a part has no id of its own on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the endpoints give no version. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    val content: String,
) : SyncedRow

@Dao
interface AccountPartDao {
    @Query("SELECT * FROM account_parts WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): AccountPartEntity?

    @Upsert
    suspend fun upsert(rows: List<AccountPartEntity>)
}

/**
 * One part of a vault's Knowledge, as JSON: its Contents, or one note read whole. Always read and
 * written whole, like [ContactPartEntity] (specs/020-knowledge-folders-notes, research R6).
 */
@Entity(
    tableName = "knowledge_parts",
    indices = [Index(value = ["server_id"], unique = true), Index(value = ["vault_id"])],
)
data class KnowledgePartEntity(
    /** `{vaultId}:contents` or `{vaultId}:note:{noteId}`: a part has no id of its own on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the part is kept as the instance answered it. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    @ColumnInfo(name = "vault_id") val vaultId: String,
    /** The note a part holds; null for the Contents. */
    @ColumnInfo(name = "note_id") val noteId: String?,
    val content: String,
) : SyncedRow

@Dao
interface KnowledgePartDao {
    @Query("SELECT * FROM knowledge_parts WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): KnowledgePartEntity?

    @Upsert
    suspend fun upsert(rows: List<KnowledgePartEntity>)

    /** The notes of [vaultId] that the Contents no longer names go: deleted, or gone with their folder. */
    @Query(
        "DELETE FROM knowledge_parts WHERE vault_id = :vaultId AND note_id IS NOT NULL AND note_id NOT IN (:noteIds) AND sync_state = 'synced'",
    )
    suspend fun deleteNotesOtherThan(
        vaultId: String,
        noteIds: List<String>,
    )

    @Query("DELETE FROM knowledge_parts WHERE vault_id = :vaultId AND note_id = :noteId AND sync_state = 'synced'")
    suspend fun deleteNote(
        vaultId: String,
        noteId: String,
    )

    @Query("DELETE FROM knowledge_parts WHERE vault_id = :vaultId AND sync_state = 'synced'")
    suspend fun deleteForVault(vaultId: String)

    @Query("DELETE FROM knowledge_parts WHERE vault_id NOT IN (:vaultIds) AND sync_state = 'synced'")
    suspend fun deleteForVaultsOtherThan(vaultIds: List<String>)
}

/** A contact's photo as the instance served it, by its address: small, so it is kept as it came. */
@Entity(tableName = "photos", indices = [Index(value = ["server_id"], unique = true)])
data class PhotoEntity(
    /** The photo's address on the instance. */
    @PrimaryKey @ColumnInfo(name = "local_id") override val localId: String,
    @ColumnInfo(name = "server_id") override val serverId: String?,
    @ColumnInfo(name = "sync_state", defaultValue = "synced") override val syncState: String,
    /** Always null: the endpoint gives no version. */
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    /** One of `PhotoKind.stored`. */
    val kind: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val content: ByteArray,
) : SyncedRow

@Dao
interface PhotoDao {
    @Query("SELECT * FROM photos WHERE local_id = :localId")
    suspend fun byLocalId(localId: String): PhotoEntity?

    @Upsert
    suspend fun upsert(rows: List<PhotoEntity>)

    @Query("DELETE FROM photos WHERE local_id = :localId")
    suspend fun delete(localId: String)

    /** Of [kind], only the [keep] latest received stay. */
    @Query(
        "DELETE FROM photos WHERE kind = :kind AND local_id NOT IN " +
            "(SELECT local_id FROM photos WHERE kind = :kind ORDER BY synced_at DESC LIMIT :keep)",
    )
    suspend fun deleteOlderThanLatest(
        kind: String,
        keep: Int,
    )
}

/** When a collection (`vaults`) or a record (`vault:<id>`) was last answered by the instance. */
@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val resource: String,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
)

@Dao
interface SyncMetaDao {
    @Query("SELECT * FROM sync_meta WHERE resource = :resource")
    suspend fun get(resource: String): SyncMetaEntity?

    @Upsert
    suspend fun upsert(row: SyncMetaEntity)

    @Query("DELETE FROM sync_meta WHERE resource = :resource")
    suspend fun delete(resource: String)
}

/** Whom the copy belongs to and when the instance last answered: exactly one row. */
@Entity(tableName = "session_meta")
data class SessionMetaEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "instance_url") val instanceUrl: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "last_contact_at") val lastContactAt: Long,
    /** The latest time the phone's clock showed while the copy was open: a clock set back before it erases. */
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long,
)

@Dao
interface SessionMetaDao {
    @Query("SELECT * FROM session_meta WHERE id = 1")
    suspend fun get(): SessionMetaEntity?

    @Upsert
    suspend fun upsert(row: SessionMetaEntity)
}
