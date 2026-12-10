/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import com.monicahq.android.contact.Avatar

/**
 * What a vault card shows besides its square, its name and its badge. Decided here, as a pure
 * function tested on the JVM, so the screen only draws it (constitution, principle IV).
 */
data class VaultCardContent(
    /** The line under the name. */
    val subtitle: CardSubtitle,
    /** Up to four faces; null on a card without the details (an instance older than Monica PR #8062). */
    val faces: List<FaceShown>?,
    /** The words after the faces, if any. */
    val facesLine: FacesLine?,
    /** The footer's count; null leaves the footer out. */
    val datesThisMonth: Int?,
)

sealed interface CardSubtitle {
    /** Today's card: "25 contacts", or "No contacts". */
    data class Contacts(
        val count: Int,
    ) : CardSubtitle

    /** "Not opened yet". */
    data object NotOpened : CardSubtitle

    /** "Opened 3 days ago", counted from now when drawn. */
    data class Opened(
        val at: Long,
    ) : CardSubtitle
}

sealed interface FaceShown {
    /** The photo; [initials] (or a person shape when null) stand in if it cannot be read. */
    data class Photo(
        val avatar: Avatar,
        val initials: String?,
    ) : FaceShown

    data class Initials(
        val letters: String,
    ) : FaceShown

    /** A name without letters. */
    data object Person : FaceShown
}

sealed interface FacesLine {
    /** "Nobody in it yet". */
    data object Nobody : FacesLine

    /** "and N more": contacts beyond the faces shown, counted as the web does. */
    data class More(
        val count: Int,
    ) : FacesLine
}

/** The card of [vault], with the photos fetched so far in [avatars] (by address). */
fun vaultCardContent(
    vault: Vault,
    avatars: Map<String, Avatar>,
): VaultCardContent {
    val faces = vault.faces ?: return VaultCardContent(CardSubtitle.Contacts(vault.contactCount), null, null, null)
    return VaultCardContent(
        subtitle = vault.lastVisitedAt?.let { CardSubtitle.Opened(it) } ?: CardSubtitle.NotOpened,
        faces = faces.map { face -> faceShown(face.name, face.avatarUrl?.let { avatars[it] }) },
        facesLine =
            when {
                faces.isEmpty() -> FacesLine.Nobody
                vault.moreFaces > 0 -> FacesLine.More(vault.moreFaces)
                else -> null
            },
        datesThisMonth = vault.upcomingReminderCount,
    )
}

/** A person's face: the photo when there is one, else their initials, else a person shape. */
internal fun faceShown(
    name: String,
    avatar: Avatar?,
): FaceShown {
    val initials = personInitials(name)
    return when {
        avatar != null -> FaceShown.Photo(avatar, initials)
        initials != null -> FaceShown.Initials(initials)
        else -> FaceShown.Person
    }
}
