/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.knowledge

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Cached
import com.monicahq.android.offline.OfflineCopy
import com.monicahq.android.offline.Owner
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/**
 * A vault's Knowledge, read from `GET /vaults/{v}/knowledge/folders` and `…/notes`, joined into its
 * Contents, and one note from `…/notes/{note}` (specs/020-knowledge-folders-notes/contracts/api.md).
 * Read only. The Contents and every note read are kept in the offline copy (research R6).
 *
 * The client is taken from [sessions] at each call and never kept, as in the other repositories.
 */
class KnowledgeRepository(
    private val sessions: SessionManager,
    private val offlineCopy: OfflineCopy,
    private val clock: () -> Long = System::currentTimeMillis,
    private val locale: () -> Locale = Locale::getDefault,
) {
    /** The Contents kept on the phone, shown before (or instead of) the instance's answer. */
    suspend fun cachedContents(vaultId: String): Cached<KnowledgeContents>? {
        val kept = offlineCopy.knowledge.contents(vaultId) ?: return null
        // Content that cannot be read back (an older format) is no copy.
        val contents = runCatching { knowledgeJson.decodeFromString(KnowledgeContents.serializer(), kept.value) }.getOrNull()
        return contents?.let { Cached(it, kept.syncedAt) }
    }

    /**
     * The vault's Contents: its folders and its notes, asked at the same time and joined. Both must
     * answer. A vault the instance no longer knows leaves the copy.
     */
    suspend fun contents(vaultId: String): ApiResult<KnowledgeContents> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val (folders, notes) =
            coroutineScope {
                val folders = async { client.get("/api/v1/vaults/$vaultId/knowledge/folders", ::parseFolders) }
                val notes = async { client.get("/api/v1/vaults/$vaultId/knowledge/notes", ::parseNotes) }
                folders.await() to notes.await()
            }
        val failure = folders.failure() ?: notes.failure()
        if (failure != null) {
            if (failure == ApiResult.NotFound) offlineCopy.vaults.remove(owner, vaultId)
            return failure
        }
        val contents =
            joinContents(
                (folders as ApiResult.Success).value,
                (notes as ApiResult.Success).value,
                titleOrder(locale()),
            )
        keepContents(owner, vaultId, contents, clock())
        return ApiResult.Success(contents)
    }

    /** The note kept on the phone, when it was read before. */
    suspend fun cachedNote(
        vaultId: String,
        noteId: String,
    ): Cached<KnowledgeNote>? {
        val kept = offlineCopy.knowledge.note(vaultId, noteId) ?: return null
        val note = runCatching { knowledgeJson.decodeFromString(KnowledgeNote.serializer(), kept.value) }.getOrNull()
        return note?.let { Cached(it, kept.syncedAt) }
    }

    /** The note read whole, and kept. A note the instance no longer knows leaves the copy and the Contents. */
    suspend fun note(
        vaultId: String,
        noteId: String,
    ): ApiResult<KnowledgeNote> {
        val owner = owner() ?: return ApiResult.Discarded
        val client = sessions.apiClient() ?: return ApiResult.Discarded
        val result = client.get("/api/v1/vaults/$vaultId/knowledge/notes/$noteId", ::parseNote)
        when (result) {
            is ApiResult.Success -> {
                val content = knowledgeJson.encodeToString(KnowledgeNote.serializer(), result.value)
                offlineCopy.knowledge.replaceNote(owner, vaultId, noteId, content, clock())
            }

            ApiResult.NotFound -> {
                offlineCopy.knowledge.removeNote(owner, vaultId, noteId)
                // Kept as answered when it was: only the note leaves it.
                cachedContents(vaultId)?.let { keepContents(owner, vaultId, it.value.withoutNote(noteId), it.syncedAt) }
            }

            else -> {
                Unit
            }
        }
        return result
    }

    private suspend fun keepContents(
        owner: Owner,
        vaultId: String,
        contents: KnowledgeContents,
        syncedAt: Long,
    ) {
        val content = knowledgeJson.encodeToString(KnowledgeContents.serializer(), contents)
        offlineCopy.knowledge.replaceContents(owner, vaultId, content, contents.noteIds, syncedAt)
    }

    /** Whom an answer will be kept for; taken before the call, so a later sign-out drops the write. */
    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }
}

/** The failure of a call, or null when it succeeded. */
private fun ApiResult<*>.failure(): ApiResult<KnowledgeContents>? =
    when (this) {
        is ApiResult.Success -> null
        is ApiResult.Failed -> this
        ApiResult.SessionEnded -> ApiResult.SessionEnded
        ApiResult.Discarded -> ApiResult.Discarded
        ApiResult.NotFound -> ApiResult.NotFound
        is ApiResult.Invalid -> this
    }
