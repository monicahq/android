/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Fetches the photos of the rows on a screen, each at most once at a time, in [scope] so leaving
 * the screen cancels them (specs/007-people-list/research.md, R11). Photos are kept in the
 * screen's state only, never on disk.
 */
class PhotoFetcher(
    private val avatars: AvatarRepository,
    private val scope: CoroutineScope,
    private val onPhoto: (url: String, avatar: Avatar) -> Unit,
) {
    /** Addresses being fetched, so a reload while they arrive does not ask twice. */
    private val fetching = mutableSetOf<String>()

    /** Fetches every address of [urls] not already in [shown] nor being fetched. */
    fun fetch(
        urls: List<String>,
        shown: Set<String>,
    ) {
        val missing = urls.distinct().filter { it !in shown && it !in fetching }
        // What memory already has is shown at once, so a screen opens with its faces, not their initials.
        val toFetch = missing.filter { url -> avatars.peek(url)?.also { onPhoto(url, it) } == null }
        fetching += toFetch
        toFetch.forEach { url ->
            scope.launch {
                try {
                    avatars.avatar(url)?.let { onPhoto(url, it) }
                } finally {
                    fetching -= url
                }
            }
        }
    }
}
