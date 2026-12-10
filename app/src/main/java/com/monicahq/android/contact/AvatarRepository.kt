/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/** A picture as the instance served it: a contact's small photo (WebP, 96 pixels square), or a field's image. */
class Avatar(
    val bytes: ByteArray,
) {
    /** Equal by content, so the same photo fetched again changes nothing on screen. */
    override fun equals(other: Any?): Boolean = other is Avatar && bytes.contentEquals(other.bytes)

    override fun hashCode(): Int = bytes.contentHashCode()
}

/**
 * Contacts' photos, fetched with the session from the addresses the instance gives (they answer only
 * to its token). They are held in memory only, never on disk nor in the offline copy, so nothing is
 * left to erase when the session ends (specs/005-vaults-list-details/research.md, R4).
 *
 * A photo is kept for an hour, as the instance allows, and the memory belongs to one session: a new
 * session, even for the same person, starts empty.
 */
class AvatarRepository(
    private val sessions: SessionManager,
    private val clock: () -> Long = System::currentTimeMillis,
    /** How many pictures are kept; the oldest goes past it. */
    private val maxEntries: Int = MAX_ENTRIES,
) {
    private class Entry(
        val avatar: Avatar,
        val fetchedAt: Long,
    )

    private val mutex = Mutex()

    /** In order of use, least recent first, so the oldest goes past [MAX_ENTRIES]. */
    private val memory = LinkedHashMap<String, Entry>(16, 0.75f, true)

    /** The session [memory] belongs to. */
    private var owner: ApiClient? = null

    /** The photo at [url], or null when there is none, it cannot be fetched, or nobody is signed in. */
    suspend fun avatar(url: String): Avatar? {
        val client = sessions.apiClient()
        val now = clock()
        mutex.withLock {
            if (client !== owner) {
                memory.clear()
                owner = client
            }
            val kept = memory[url]
            if (kept != null && now >= kept.fetchedAt && now - kept.fetchedAt <= MAX_AGE) return kept.avatar
        }
        client ?: return null
        val result = client.getImage(url) as? ApiResult.Success ?: return null
        val avatar = Avatar(result.value)
        mutex.withLock {
            // Kept only for the session that asked: one that ended meanwhile gets nothing written.
            if (owner === client && sessions.apiClient() === client) {
                memory[url] = Entry(avatar, now)
                if (memory.size > maxEntries) memory.remove(memory.keys.first())
            }
        }
        return avatar
    }

    /** Drops the photo kept for [url]: it changed on the instance, and the next ask fetches it again. */
    suspend fun forget(url: String) {
        mutex.withLock { memory.remove(url) }
    }

    companion object {
        /** As the instance's `Cache-Control: private, max-age=3600`. */
        val MAX_AGE = TimeUnit.HOURS.toMillis(1)

        /** Four faces on up to fifty vaults; a few hundred kilobytes at most. */
        const val MAX_ENTRIES = 200
    }
}
