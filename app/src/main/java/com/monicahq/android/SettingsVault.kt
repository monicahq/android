/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

/**
 * The vault a screen belongs to, so the settings screens opened above it can show that vault's bottom
 * menu (specs/026-settings-keep-bottom-bar, research R1). Null for the vault list and the screens
 * that belong to no vault.
 */
internal fun vaultIdOf(route: Any): String? =
    when (route) {
        is VaultDestination -> route.id
        is PeopleDestination -> route.vaultId
        is SearchDestination -> route.vaultId
        is ContactDestination -> route.vaultId
        is ContactEditDestination -> route.vaultId
        is ContactSectionEditDestination -> route.vaultId
        is ContactTimelineDestination -> route.vaultId
        is KnowledgeDestination -> route.vaultId
        is NoteDestination -> route.vaultId
        is ProfileDestination -> route.vaultId
        is PreferencesDestination -> route.vaultId
        is LogsDestination -> route.vaultId
        is EmailsSentDestination -> route.vaultId
        else -> null
    }
