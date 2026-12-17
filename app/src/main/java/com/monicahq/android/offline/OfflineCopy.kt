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

/** Whom the offline copy belongs to: one account on one instance. */
data class Owner(
    val instanceUrl: String,
    val userId: String,
)

/** Something read from the offline copy, and when the instance last answered it. */
data class Cached<T>(
    val value: T,
    /** Milliseconds, phone clock. */
    val syncedAt: Long,
)

/**
 * The copy of what the instance answered, kept on the phone so screens can be read offline
 * (constitution, principle VIII; specs/004-offline-reading/contracts/offline-copy.md).
 *
 * Only `SessionManager` opens and erases it: the copy lives exactly as long as the session. Every
 * write names the [Owner] it was made for and is dropped unless that owner is still the current
 * one, so an answer arriving after a sign-out never recreates data.
 */
interface OfflineCopy {
    /**
     * Opens the copy for [owner]. Erases it first when it belongs to someone else, cannot be read,
     * or has not been confirmed by the instance for more than 30 days (or the clock went back
     * before the last confirmation).
     */
    suspend fun openOrErase(
        owner: Owner,
        now: Long,
    )

    /** Erases everything: the key first, so what is left on disk is unreadable at once, then the files. */
    suspend fun erase()

    /** The instance answered an authenticated request: the copy is still the session's. */
    suspend fun contacted(now: Long)

    val vaults: VaultCopy

    val sections: SectionCopy

    val people: PeopleCopy

    val contacts: ContactCopy

    val account: AccountCopy

    val knowledge: KnowledgeCopy

    val photos: PhotoCopy
}

/**
 * Pictures from the instance, by the address it gave, each with the time it served it
 * (specs/030-offline-photos/data-model.md). Of each [PhotoKind] only the latest few are kept.
 */
interface PhotoCopy {
    /** The photo last received, or null when never received. */
    suspend fun one(url: String): Cached<ByteArray>?

    /** Keeps the photo as the instance served it at [now], dropping the oldest of its [kind] past [PhotoKind.kept]. */
    suspend fun replace(
        owner: Owner,
        url: String,
        kind: PhotoKind,
        bytes: ByteArray,
        now: Long,
    )

    /** The photo changed on the instance, or was removed. */
    suspend fun remove(
        owner: Owner,
        url: String,
    )
}

/** What a picture is, so that large ones do not push faces out of the copy. */
enum class PhotoKind(
    val stored: String,
    /** How many are kept: faces are small (a few kilobytes), field pictures are not. */
    val kept: Int,
) {
    /** A contact's or the person's photo: WebP, 96 pixels square. */
    Face("face", 200),

    /** The image held by a field of a contact's template pages. */
    Picture("picture", 30),
}

/**
 * The vaults' Knowledge: one Contents per vault, and each note read whole once opened, as JSON, each
 * with the time the instance answered it (specs/020-knowledge-folders-notes/data-model.md). The
 * knowledge package reads and writes the JSON; content it cannot read back is no copy.
 */
interface KnowledgeCopy {
    /** The vault's Contents last received, or null when never received. */
    suspend fun contents(vaultId: String): Cached<String>?

    /**
     * Replaces the vault's Contents with the instance's answer, kept as answered at [syncedAt]. The
     * notes kept that are not in [noteIds] go with it: deleted on the web, or gone with their folder.
     */
    suspend fun replaceContents(
        owner: Owner,
        vaultId: String,
        content: String,
        noteIds: Set<String>,
        syncedAt: Long,
    )

    /** The note last read, or null when never read. */
    suspend fun note(
        vaultId: String,
        noteId: String,
    ): Cached<String>?

    /** Replaces the note with the instance's answer. */
    suspend fun replaceNote(
        owner: Owner,
        vaultId: String,
        noteId: String,
        content: String,
        now: Long,
    )

    /** The instance says the note no longer exists. */
    suspend fun removeNote(
        owner: Owner,
        vaultId: String,
        noteId: String,
    )
}

/**
 * The account's logs and emails sent, one JSON document per [AccountPart], each with the time the
 * instance answered it (specs/019-account-logs/data-model.md). The account package reads and writes
 * the JSON; content it cannot read back is no copy.
 */
interface AccountCopy {
    /** The part last received, or null when never received. */
    suspend fun one(part: AccountPart): Cached<String>?

    /** Replaces the part with the instance's answer. */
    suspend fun replace(
        owner: Owner,
        part: AccountPart,
        content: String,
        now: Long,
    )
}

/**
 * The parts of the contacts' pages, one per vault, contact and part, each with the time the instance
 * answered it (specs/009-contact-page/data-model.md). Photo addresses are never kept.
 */
interface ContactCopy {
    /** The part last received, or null when never received or unreadable. */
    suspend fun one(
        vaultId: String,
        contactId: String,
        part: ContactPart,
    ): Cached<ContactPartContent>?

    /** Replaces the part with the instance's answer. */
    suspend fun replace(
        owner: Owner,
        vaultId: String,
        contactId: String,
        content: ContactPartContent,
        now: Long,
    )

    /** The instance says the contact no longer exists: every part of it goes. */
    suspend fun remove(
        owner: Owner,
        vaultId: String,
        contactId: String,
    )
}

/**
 * The People screen's lists, one per vault and filter, each with the time the instance answered it
 * (specs/007-people-list/data-model.md). Searches are never kept, nor photo addresses.
 */
interface PeopleCopy {
    /** The list last received, or null when never received or unreadable. */
    suspend fun one(
        vaultId: String,
        filter: PeopleFilter,
    ): Cached<PeopleList>?

    /** Replaces the list with the instance's answer, every page loaded so far. */
    suspend fun replace(
        owner: Owner,
        vaultId: String,
        list: PeopleList,
        now: Long,
    )
}

/**
 * The sections of the vaults' dashboards, one per vault and kind, each with the time the instance
 * answered it (specs/006-vault-detail/data-model.md). Photo addresses are never kept.
 */
interface SectionCopy {
    /** The section last received, or null when never received or unreadable. */
    suspend fun one(
        vaultId: String,
        kind: SectionKind,
    ): Cached<SectionContent>?

    /** Replaces the section with the instance's answer. */
    suspend fun replace(
        owner: Owner,
        vaultId: String,
        content: SectionContent,
        now: Long,
    )
}

/** The vaults part of the copy. */
interface VaultCopy {
    /** The vault list, in the instance's order, or null when it was never received. */
    suspend fun all(): Cached<List<Vault>>?

    /** One vault, with the time it (or the list holding it) was last received; null when unknown. */
    suspend fun one(id: String): Cached<Vault>?

    /** Replaces the list with a complete answer from the instance (specs/004 data-model.md, "Update rule"). */
    suspend fun replaceAll(
        owner: Owner,
        vaults: List<Vault>,
        now: Long,
    )

    /** Replaces one vault with the instance's answer. */
    suspend fun replaceOne(
        owner: Owner,
        vault: Vault,
        now: Long,
    )

    /** The instance says this vault no longer exists. */
    suspend fun remove(
        owner: Owner,
        id: String,
    )
}
