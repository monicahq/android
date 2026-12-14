/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.monicahq.android.account.AccountViewModel
import com.monicahq.android.account.EmailsSentRoute
import com.monicahq.android.account.LogsRoute
import com.monicahq.android.account.PreferencesRoute
import com.monicahq.android.account.ProfileRoute
import com.monicahq.android.account.SettingsEntry
import com.monicahq.android.account.SettingsMenuActions
import com.monicahq.android.account.SettingsMenuSheet
import com.monicahq.android.account.SignOutDialog
import com.monicahq.android.contact.Avatar
import com.monicahq.android.contact.ContactEditRoute
import com.monicahq.android.contact.ContactRoute
import com.monicahq.android.contact.ContactTimelineRoute
import com.monicahq.android.contact.PeopleRoute
import com.monicahq.android.contact.SectionEditRoute
import com.monicahq.android.knowledge.KnowledgeRoute
import com.monicahq.android.knowledge.NoteRoute
import com.monicahq.android.search.SearchRoute
import com.monicahq.android.vault.NewVaultRoute
import com.monicahq.android.vault.VaultNavigationBar
import com.monicahq.android.vault.VaultRoute
import com.monicahq.android.vault.VaultsRoute
import com.monicahq.android.welcome.InstanceSheetRoute
import com.monicahq.android.welcome.InstanceSheetViewModel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.serialization.Serializable

/** The vault list, where the person lands once signed in. */
@Serializable
data object VaultsDestination

/** One vault, by its id. */
@Serializable
data class VaultDestination(
    val id: String,
)

/**
 * The people of one vault; above its dashboard, so back returns to it. [deletedName] names a
 * contact just deleted, said once (specs/014-contact-edit).
 */
@Serializable
data class PeopleDestination(
    val vaultId: String,
    val deletedName: String? = null,
)

/** The search of one vault; above its dashboard, so back returns to it. */
@Serializable
data class SearchDestination(
    val vaultId: String,
)

/** One contact of a vault; above the screen it was opened from, so back returns to it. */
@Serializable
data class ContactDestination(
    val vaultId: String,
    val contactId: String,
)

/** The edit screen of a contact; above their page, which reads them again after a change. */
@Serializable
data class ContactEditDestination(
    val vaultId: String,
    val contactId: String,
)

/**
 * The editor of one section of a contact's page, a full-screen dialog above it; their page reads them
 * again after a save (specs/016-contact-section-edit, research R3).
 */
@Serializable
data class ContactSectionEditDestination(
    val vaultId: String,
    val contactId: String,
    val sectionId: String,
)

/** The whole timeline of a contact, above their page; titled with the name their page shows. */
@Serializable
data class ContactTimelineDestination(
    val vaultId: String,
    val contactId: String,
    val contactName: String,
)

/** The Knowledge of one vault; above its dashboard, so back returns to it (specs/020). */
@Serializable
data class KnowledgeDestination(
    val vaultId: String,
)

/** One note of a vault's Knowledge, above Knowledge; [title] shows at once while it loads. */
@Serializable
data class NoteDestination(
    val vaultId: String,
    val noteId: String,
    val title: String,
)

/** The person's profile, opened from the settings menu above the screen it was opened from. */
@Serializable
data class ProfileDestination(
    val vaultId: String? = null,
)

/** The person's preferences, opened from the settings menu above the screen it was opened from. */
@Serializable
data class PreferencesDestination(
    val vaultId: String? = null,
)

/** The account's logs, opened from the settings menu above the screen it was opened from. */
@Serializable
data class LogsDestination(
    val vaultId: String? = null,
)

/** Every email sent on behalf of the account, above Logs. */
@Serializable
data class EmailsSentDestination(
    val vaultId: String? = null,
)

/** Set on the contact's entry when their edit screen changed them (research R8). */
private const val CONTACT_EDITED = "contact_edited"

/** The vault creation form; the default option is offered only when the account has vaults. */
@Serializable
data class NewVaultDestination(
    val hasVaults: Boolean,
)

/**
 * Everything shown while signed in. It is dropped when the session ends: the next sign-in starts
 * from a new back stack with new screens, and the account's view model forgets its open menu or
 * dialog (see [AccountViewModel]). The settings menu is a drawer around every screen
 * (specs/017-settings-menu-profile/contracts/screen.md).
 */
@Composable
fun SignedInApp(
    accountViewModel: AccountViewModel = viewModel(factory = AccountViewModel.Factory),
    instanceSheetViewModel: InstanceSheetViewModel = viewModel(factory = InstanceSheetViewModel.Factory),
) {
    val account by accountViewModel.uiState.collectAsStateWithLifecycle()
    val instanceSheet by instanceSheetViewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    // The view model says whether the menu is open; the drawer follows it, and tells it when a swipe,
    // the scrim or Back closed it.
    LaunchedEffect(account.menuOpen) { if (account.menuOpen) drawerState.open() else drawerState.close() }
    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.currentValue }
            .drop(1)
            .filter { it == DrawerValue.Closed }
            .collect { accountViewModel.closeMenu() }
    }
    val top by navController.currentBackStackEntryAsState()
    val current =
        when {
            top?.destination?.hasRoute<ProfileDestination>() == true -> SettingsEntry.Profile
            top?.destination?.hasRoute<PreferencesDestination>() == true -> SettingsEntry.Preferences
            top?.destination?.hasRoute<LogsDestination>() == true -> SettingsEntry.Logs
            top?.destination?.hasRoute<EmailsSentDestination>() == true -> SettingsEntry.Logs
            else -> null
        }
    LaunchedEffect(current) { accountViewModel.setCurrent(current) }
    ModalNavigationDrawer(
        drawerContent = {
            SettingsMenuSheet(
                uiState = account,
                drawerState = drawerState,
                actions =
                    SettingsMenuActions(
                        onEntry = { entry ->
                            accountViewModel.closeMenu()
                            // The vault of the screen underneath: its bottom menu stays on the settings screen.
                            val vault = navController.currentBackStackEntry?.vaultId()
                            when (entry) {
                                SettingsEntry.Profile -> {
                                    navController.navigate(ProfileDestination(vault)) { launchSingleTop = true }
                                }

                                SettingsEntry.Preferences -> {
                                    navController.navigate(
                                        PreferencesDestination(vault),
                                    ) { launchSingleTop = true }
                                }

                                SettingsEntry.Logs -> {
                                    navController.navigate(LogsDestination(vault)) { launchSingleTop = true }
                                }

                                else -> {
                                    Unit
                                }
                            }
                        },
                        onInstanceSettings = {
                            accountViewModel.openInstanceSettings()
                            instanceSheetViewModel.open()
                        },
                        onSignOut = accountViewModel::askSignOut,
                    ),
            )
        },
        drawerState = drawerState,
        // Only while open: an edge swipe never fights the system Back gesture.
        gesturesEnabled = account.menuOpen,
    ) {
        SignedInNavHost(navController, accountViewModel, account.initials, account.photo)
    }
    if (account.confirmSignOut) {
        SignOutDialog(onConfirm = accountViewModel::confirmSignOut, onDismiss = accountViewModel::dismissSignOut)
    }
    instanceSheet?.let { InstanceSheetRoute(state = it, viewModel = instanceSheetViewModel) }
}

private const val ENTER_MILLIS = 150
private const val EXIT_MILLIS = 90

@Composable
private fun SignedInNavHost(
    navController: NavHostController,
    accountViewModel: AccountViewModel,
    accountInitials: String?,
    accountPhoto: Avatar?,
) {
    NavHost(
        navController = navController,
        startDestination = VaultsDestination,
        // Short fades: the library default (700 ms) makes every screen change feel slow.
        enterTransition = { fadeIn(tween(ENTER_MILLIS)) },
        exitTransition = { fadeOut(tween(EXIT_MILLIS)) },
    ) {
        composable<VaultsDestination> { entry ->
            VaultsRoute(
                accountInitials = accountInitials,
                accountPhoto = accountPhoto,
                onAccountClick = accountViewModel::openMenu,
                onVaultClick = { id -> entry.ifOnTop { navController.navigate(VaultDestination(id)) } },
                onNewVault = { hasVaults -> entry.ifOnTop { navController.navigate(NewVaultDestination(hasVaults)) } },
            )
        }
        composable<VaultDestination> { entry ->
            VaultRoute(
                vaultId = entry.toRoute<VaultDestination>().id,
                accountInitials = accountInitials,
                accountPhoto = accountPhoto,
                onAccountClick = accountViewModel::openMenu,
                // Another vault replaces this one: back still leads to the list.
                onOpenVault = { id ->
                    entry.ifOnTop { navController.navigate(VaultDestination(id)) { popUpTo<VaultsDestination>() } }
                },
                onAllVaults = { entry.ifOnTop { navController.popBackStack(VaultsDestination, inclusive = false) } },
                onPeople = {
                    val id = entry.toRoute<VaultDestination>().id
                    entry.ifOnTop { navController.navigate(PeopleDestination(id)) }
                },
                onKnowledge = {
                    val id = entry.toRoute<VaultDestination>().id
                    entry.ifOnTop { navController.navigate(KnowledgeDestination(id)) }
                },
                onSearch = {
                    val id = entry.toRoute<VaultDestination>().id
                    entry.ifOnTop { navController.navigate(SearchDestination(id)) }
                },
                onContact = { contactId ->
                    val id = entry.toRoute<VaultDestination>().id
                    entry.ifOnTop { navController.navigate(ContactDestination(id, contactId)) }
                },
                onBack = { entry.ifOnTop { navController.popBackStack() } },
            )
        }
        composable<SearchDestination> { entry ->
            SearchRoute(
                vaultId = entry.toRoute<SearchDestination>().vaultId,
                onBack = { entry.ifOnTop { navController.popBackStack() } },
                // The person found may be in another vault: their page is in their own.
                onContact = { vaultId, contactId -> entry.ifOnTop { navController.navigate(ContactDestination(vaultId, contactId)) } },
            )
        }
        composable<PeopleDestination> { entry ->
            PeopleRoute(
                vaultId = entry.toRoute<PeopleDestination>().vaultId,
                deletedName = entry.toRoute<PeopleDestination>().deletedName,
                accountInitials = accountInitials,
                accountPhoto = accountPhoto,
                onAccountClick = accountViewModel::openMenu,
                // Another vault's people, above that vault's dashboard: back leads to it, then to the list.
                onOpenVault = { id ->
                    entry.ifOnTop {
                        navController.navigate(VaultDestination(id)) { popUpTo<VaultsDestination>() }
                        navController.navigate(PeopleDestination(id))
                    }
                },
                onAllVaults = { entry.ifOnTop { navController.popBackStack(VaultsDestination, inclusive = false) } },
                onDashboard = { entry.ifOnTop { navController.popBackStack() } },
                onKnowledge = {
                    val vaultId = entry.toRoute<PeopleDestination>().vaultId
                    entry.ifOnTop { navController.showPlace(vaultId, KnowledgeDestination(vaultId)) }
                },
                onContact = { contactId ->
                    val vaultId = entry.toRoute<PeopleDestination>().vaultId
                    entry.ifOnTop { navController.navigate(ContactDestination(vaultId, contactId)) }
                },
            )
        }
        composable<ContactDestination> { entry ->
            val route = entry.toRoute<ContactDestination>()
            val edited by entry.savedStateHandle.getStateFlow(CONTACT_EDITED, false).collectAsStateWithLifecycle()
            ContactRoute(
                vaultId = route.vaultId,
                contactId = route.contactId,
                onBack = { entry.ifOnTop { navController.popBackStack() } },
                onDashboard = { entry.ifOnTop { navController.showVault(route.vaultId) } },
                onPeople = {
                    entry.ifOnTop {
                        if (!navController.popBackStack(PeopleDestination(route.vaultId), inclusive = false)) {
                            navController.showPlace(route.vaultId, PeopleDestination(route.vaultId))
                        }
                    }
                },
                onKnowledge = { entry.ifOnTop { navController.showPlace(route.vaultId, KnowledgeDestination(route.vaultId)) } },
                // Another person of the vault, above this one: back walks back through them.
                onContact = { contactId -> entry.ifOnTop { navController.navigate(ContactDestination(route.vaultId, contactId)) } },
                onEdit = { entry.ifOnTop { navController.navigate(ContactEditDestination(route.vaultId, route.contactId)) } },
                onEditSection = { sectionId ->
                    entry.ifOnTop { navController.navigate(ContactSectionEditDestination(route.vaultId, route.contactId, sectionId)) }
                },
                onTimeline = { name ->
                    entry.ifOnTop { navController.navigate(ContactTimelineDestination(route.vaultId, route.contactId, name)) }
                },
                edited = edited,
                onEditedSeen = { entry.savedStateHandle[CONTACT_EDITED] = false },
            )
        }
        composable<KnowledgeDestination> { entry ->
            val vaultId = entry.toRoute<KnowledgeDestination>().vaultId
            KnowledgeRoute(
                vaultId = vaultId,
                accountInitials = accountInitials,
                accountPhoto = accountPhoto,
                onAccountClick = accountViewModel::openMenu,
                // Another vault's Knowledge, above that vault's dashboard: back leads to it, then to the list.
                onOpenVault = { id ->
                    entry.ifOnTop {
                        navController.navigate(VaultDestination(id)) { popUpTo<VaultsDestination>() }
                        navController.navigate(KnowledgeDestination(id))
                    }
                },
                onAllVaults = { entry.ifOnTop { navController.popBackStack(VaultsDestination, inclusive = false) } },
                onSearch = { entry.ifOnTop { navController.navigate(SearchDestination(vaultId)) } },
                onDashboard = { entry.ifOnTop { navController.showVault(vaultId) } },
                onPeople = { entry.ifOnTop { navController.showPlace(vaultId, PeopleDestination(vaultId)) } },
                onNote = { noteId, title -> entry.ifOnTop { navController.navigate(NoteDestination(vaultId, noteId, title)) } },
            )
        }
        composable<NoteDestination> { entry ->
            val route = entry.toRoute<NoteDestination>()
            NoteRoute(
                vaultId = route.vaultId,
                noteId = route.noteId,
                title = route.title,
                onBack = { entry.ifOnTop { navController.popBackStack() } },
                onDashboard = { entry.ifOnTop { navController.showVault(route.vaultId) } },
                onPeople = { entry.ifOnTop { navController.showPlace(route.vaultId, PeopleDestination(route.vaultId)) } },
            )
        }
        composable<ContactTimelineDestination> { entry ->
            val route = entry.toRoute<ContactTimelineDestination>()
            ContactTimelineRoute(
                vaultId = route.vaultId,
                contactId = route.contactId,
                contactName = route.contactName,
                onBack = { entry.ifOnTop { navController.popBackStack() } },
            )
        }
        composable<ContactEditDestination> { entry ->
            val route = entry.toRoute<ContactEditDestination>()
            ContactEditRoute(
                vaultId = route.vaultId,
                contactId = route.contactId,
                onEdited = { navController.previousBackStackEntry?.savedStateHandle?.set(CONTACT_EDITED, true) },
                onClosed = { entry.ifOnTop { navController.popBackStack() } },
                // Back from People leads to the dashboard, never to the contact deleted.
                onDeleted = { name ->
                    entry.ifOnTop {
                        navController.showVault(route.vaultId)
                        navController.navigate(PeopleDestination(route.vaultId, deletedName = name))
                    }
                },
            )
        }
        dialog<ContactSectionEditDestination>(
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { entry ->
            val route = entry.toRoute<ContactSectionEditDestination>()
            SectionEditRoute(
                vaultId = route.vaultId,
                contactId = route.contactId,
                sectionId = route.sectionId,
                onEdited = { navController.previousBackStackEntry?.savedStateHandle?.set(CONTACT_EDITED, true) },
                onClosed = { if (navController.currentBackStackEntry == entry) navController.popBackStack() },
            )
        }
        composable<ProfileDestination> { entry ->
            ProfileRoute(
                onOpenMenu = accountViewModel::openMenu,
                bottomBar = { SettingsBottomBar(entry, navController) },
            )
        }
        composable<PreferencesDestination> { entry ->
            PreferencesRoute(
                onOpenMenu = accountViewModel::openMenu,
                bottomBar = { SettingsBottomBar(entry, navController) },
            )
        }
        composable<LogsDestination> { entry ->
            LogsRoute(
                onOpenMenu = accountViewModel::openMenu,
                onBrowseAll = {
                    val vault = entry.toRoute<LogsDestination>().vaultId
                    entry.ifOnTop { navController.navigate(EmailsSentDestination(vault)) { launchSingleTop = true } }
                },
                bottomBar = { SettingsBottomBar(entry, navController) },
            )
        }
        composable<EmailsSentDestination> { entry ->
            EmailsSentRoute(
                onBack = { entry.ifOnTop { navController.popBackStack() } },
                bottomBar = { SettingsBottomBar(entry, navController) },
            )
        }
        composable<NewVaultDestination> { entry ->
            NewVaultRoute(
                offerDefault = entry.toRoute<NewVaultDestination>().hasVaults,
                onDone = { entry.ifOnTop { navController.popBackStack() } },
            )
        }
    }
}

/** The vault of the screen this entry shows, if it has one (see [vaultIdOf]). */
private fun NavBackStackEntry.vaultId(): String? {
    val destination = destination
    val route: Any? =
        when {
            destination.hasRoute<VaultDestination>() -> toRoute<VaultDestination>()
            destination.hasRoute<PeopleDestination>() -> toRoute<PeopleDestination>()
            destination.hasRoute<SearchDestination>() -> toRoute<SearchDestination>()
            destination.hasRoute<ContactDestination>() -> toRoute<ContactDestination>()
            destination.hasRoute<ContactEditDestination>() -> toRoute<ContactEditDestination>()
            destination.hasRoute<ContactSectionEditDestination>() -> toRoute<ContactSectionEditDestination>()
            destination.hasRoute<ContactTimelineDestination>() -> toRoute<ContactTimelineDestination>()
            destination.hasRoute<KnowledgeDestination>() -> toRoute<KnowledgeDestination>()
            destination.hasRoute<NoteDestination>() -> toRoute<NoteDestination>()
            destination.hasRoute<ProfileDestination>() -> toRoute<ProfileDestination>()
            destination.hasRoute<PreferencesDestination>() -> toRoute<PreferencesDestination>()
            destination.hasRoute<LogsDestination>() -> toRoute<LogsDestination>()
            destination.hasRoute<EmailsSentDestination>() -> toRoute<EmailsSentDestination>()
            else -> null
        }
    return route?.let(::vaultIdOf)
}

/**
 * The vault's bottom menu under a settings screen, with no place selected; nothing when the screen
 * was opened with no vault.
 */
@Composable
private fun SettingsBottomBar(
    entry: NavBackStackEntry,
    navController: NavHostController,
) {
    val vaultId = remember(entry) { entry.vaultId() } ?: return
    // Hidden while the keyboard is open: the screen already makes room for the keyboard, and the bar
    // would take more of the little space left to the field being typed in.
    if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) return
    VaultNavigationBar(
        current = null,
        onDashboard = { entry.ifOnTop { navController.showVault(vaultId) } },
        onPeople = { entry.ifOnTop { navController.showPlace(vaultId, PeopleDestination(vaultId)) } },
        onKnowledge = { entry.ifOnTop { navController.showPlace(vaultId, KnowledgeDestination(vaultId)) } },
    )
}

/** Back to the dashboard of [vaultId], or to it above the vault list when it is not on the stack. */
private fun NavHostController.showVault(vaultId: String) {
    if (!popBackStack(VaultDestination(vaultId), inclusive = false)) {
        navigate(VaultDestination(vaultId)) { popUpTo<VaultsDestination>() }
    }
}

/** One of the vault's places ([place]: People or Knowledge), alone above its dashboard, as the bar's places are. */
private fun NavHostController.showPlace(
    vaultId: String,
    place: Any,
) {
    showVault(vaultId)
    navigate(place)
}

/**
 * Runs [action] only while this screen is the one on top and settled. A second tap while it
 * animates away would otherwise open a screen twice, or go back twice and leave an empty screen.
 */
private fun NavBackStackEntry.ifOnTop(action: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) action()
}
