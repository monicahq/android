/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import com.monicahq.android.auth.SessionManager
import com.monicahq.android.auth.SessionState
import com.monicahq.android.network.ApiClient
import com.monicahq.android.network.ApiResult
import com.monicahq.android.offline.Owner
import com.monicahq.android.offline.PhotoCopy
import com.monicahq.android.offline.PhotoKind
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
 * to its token). A photo is looked for in memory, then in the offline copy [copy] (encrypted, erased
 * with the session, so a photo shows offline), then on the instance. One received less than an hour
 * ago, as the instance allows, is used as it is; an older one is fetched again, and when that fails
 * (offline) the older one is still shown (specs/030-offline-photos).
 *
 * The memory belongs to one session: a new session, even for the same person, starts empty.
 */
class AvatarRepository(
    private val sessions: SessionManager,
    private val clock: () -> Long = System::currentTimeMillis,
    /** How many pictures are kept in memory; the oldest goes past it. */
    private val maxEntries: Int = MAX_ENTRIES,
    /** Where photos are kept for offline reading; null for pictures kept in memory only. */
    private val copy: PhotoCopy? = null,
    private val kind: PhotoKind = PhotoKind.Face,
) {
    private class Entry(
        val avatar: Avatar,
        val fetchedAt: Long,
    )

    /** In order of use, least recent first, so the oldest goes past [maxEntries]. Guarded by itself. */
    private val memory = LinkedHashMap<String, Entry>(16, 0.75f, true)

    /** The session [memory] belongs to. */
    private var owner: ApiClient? = null

    /**
     * The photo at [url] when memory has it and it is not out of date, without waiting for anything:
     * what a screen shows from its first frame.
     */
    fun peek(url: String): Avatar? =
        synchronized(memory) {
            if (sessions.apiClient() !== owner) return null
            memory[url]?.takeIf { isFresh(it.fetchedAt, clock()) }?.avatar
        }

    /** The photo at [url], or null when there is none, it cannot be fetched, or nobody is signed in. */
    suspend fun avatar(url: String): Avatar? {
        val client = sessions.apiClient()
        val now = clock()
        val kept =
            synchronized(memory) {
                if (client !== owner) {
                    memory.clear()
                    owner = client
                }
                memory[url]
            }
        if (kept != null && isFresh(kept.fetchedAt, now)) return kept.avatar
        client ?: return null
        val stored = copy?.one(url)
        if (stored != null && isFresh(stored.syncedAt, now)) return keep(client, url, Avatar(stored.value), stored.syncedAt)
        val result = client.getImage(url)
        if (result is ApiResult.Success) {
            val avatar = Avatar(result.value)
            if (keep(client, url, avatar, now) != null) owner()?.let { copy?.replace(it, url, kind, result.value, now) }
            return avatar
        }
        if (result is ApiResult.NotFound) {
            // The photo was removed on the instance.
            forget(url)
            return null
        }
        // Offline or failing: the photo already kept, however old, beats initials.
        return stored?.let { Avatar(it.value) } ?: kept?.avatar
    }

    /** Drops the photo kept for [url]: it changed on the instance, and the next ask fetches it again. */
    suspend fun forget(url: String) {
        synchronized(memory) { memory.remove(url) }
        owner()?.let { copy?.remove(it, url) }
    }

    /** Kept in memory only for the session that asked: one that ended meanwhile gets nothing written. */
    private fun keep(
        client: ApiClient,
        url: String,
        avatar: Avatar,
        fetchedAt: Long,
    ): Avatar? =
        synchronized(memory) {
            if (owner !== client || sessions.apiClient() !== client) return null
            memory[url] = Entry(avatar, fetchedAt)
            if (memory.size > maxEntries) memory.remove(memory.keys.first())
            avatar
        }

    private fun isFresh(
        receivedAt: Long,
        now: Long,
    ) = now >= receivedAt && now - receivedAt <= MAX_AGE

    private fun owner(): Owner? = (sessions.state.value as? SessionState.SignedIn)?.let { Owner(it.instanceUrl, it.user.id) }

    companion object {
        /** As the instance's `Cache-Control: private, max-age=3600`. */
        val MAX_AGE = TimeUnit.HOURS.toMillis(1)

        /** Four faces on up to fifty vaults; a few hundred kilobytes at most. */
        const val MAX_ENTRIES = 200
    }
}
