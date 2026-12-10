/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.monicahq.android.R

/** The groups of the settings menu, in the web app's order (specs/017-settings-menu-profile). */
enum class SettingsGroup(
    @param:StringRes val caption: Int,
) {
    You(R.string.settings_group_you),
    ContactsAndTypes(R.string.settings_group_contacts),
    Possessions(R.string.settings_group_possessions),
    Account(R.string.settings_group_account),
}

/**
 * Every settings screen of the web app, as the menu lists them. [built] says whether the app has the
 * screen yet: the others are shown disabled, "Coming soon" (research R2). A later feature enables its
 * entry by building its screen and flipping [built].
 */
enum class SettingsEntry(
    val group: SettingsGroup,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val built: Boolean = false,
) {
    Profile(SettingsGroup.You, R.string.settings_profile, R.drawable.ic_profile, built = true),
    SecurityAndAccess(SettingsGroup.You, R.string.settings_security, R.drawable.ic_lock),
    Preferences(SettingsGroup.You, R.string.settings_preferences, R.drawable.ic_settings, built = true),
    Notifications(SettingsGroup.You, R.string.settings_notifications, R.drawable.ic_reminder),
    Logs(SettingsGroup.You, R.string.settings_logs, R.drawable.ic_timeline, built = true),
    ExportAndImport(SettingsGroup.You, R.string.settings_export_import, R.drawable.ic_file),
    ContactsAndMore(SettingsGroup.ContactsAndTypes, R.string.settings_contacts_more, R.drawable.ic_organization),
    KeepInTouch(SettingsGroup.ContactsAndTypes, R.string.settings_keep_in_touch, R.drawable.ic_calendar_repeat),
    Templates(SettingsGroup.ContactsAndTypes, R.string.settings_templates, R.drawable.ic_template),
    ValueLists(SettingsGroup.ContactsAndTypes, R.string.settings_value_lists, R.drawable.ic_list),
    RelationshipTypes(SettingsGroup.ContactsAndTypes, R.string.settings_relationship_types, R.drawable.ic_relationship),
    LifeEventTypes(SettingsGroup.ContactsAndTypes, R.string.settings_life_event_types, R.drawable.ic_life_event),
    Locations(SettingsGroup.Possessions, R.string.settings_locations, R.drawable.ic_place),
    PossessionTypes(SettingsGroup.Possessions, R.string.settings_possession_types, R.drawable.ic_tag),
    PossessionTags(SettingsGroup.Possessions, R.string.settings_possession_tags, R.drawable.ic_hash),
    PossessionConditions(SettingsGroup.Possessions, R.string.settings_possession_conditions, R.drawable.ic_star_outline),
    Billing(SettingsGroup.Account, R.string.settings_billing, R.drawable.ic_coin),
}

/** The menu's entries under their group, groups and entries in order. */
fun settingsMenu(): List<Pair<SettingsGroup, List<SettingsEntry>>> =
    SettingsGroup.entries.map { group -> group to SettingsEntry.entries.filter { it.group == group } }
