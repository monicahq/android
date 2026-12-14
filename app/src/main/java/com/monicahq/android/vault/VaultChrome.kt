/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.vault

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.monicahq.android.R
import com.monicahq.android.contact.Avatar
import com.monicahq.android.ui.theme.MonicaTheme

// The chrome every screen of a vault shares (specs/007-people-list/research.md, R11): the account
// and the vault switcher on top, the vault's places at the bottom.

/** What the vault switcher shows and can ask for. */
data class VaultSwitcherState(
    val vault: Vault?,
    val open: Boolean,
    /** Every vault of the account; filled when the menu opens. */
    val vaults: List<Vault>,
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
    val onOpenVault: (String) -> Unit,
    val onAllVaults: () -> Unit,
)

/** The trailing button of the top bar: disabled, as in the design, until its screen exists. */
data class TopBarButton(
    val icon: Int,
    val label: Int,
    /** Null while the screen it leads to does not exist yet. */
    val onClick: (() -> Unit)? = null,
)

@Composable
fun VaultTopBar(
    switcher: VaultSwitcherState,
    accountInitials: String?,
    /** The person's photo on the account button, once fetched (specs/017). */
    accountPhoto: Avatar? = null,
    onAccountClick: () -> Unit,
    trailing: TopBarButton,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        // A row, not fixed paddings: the account pill grows with the font and never covers the switcher.
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountButton(accountInitials, onAccountClick, photo = accountPhoto)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                switcher.vault?.let { VaultSwitcher(switcher, it) }
            }
            IconButton(onClick = trailing.onClick ?: {}, enabled = trailing.onClick != null) {
                Icon(
                    painterResource(trailing.icon),
                    contentDescription = stringResource(trailing.label),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Last child: its anchor is the bottom edge of the bar, so the menu opens right under it.
        val vault = switcher.vault
        if (switcher.open && vault != null) {
            Popup(
                popupPositionProvider = VaultMenuPosition(),
                onDismissRequest = switcher.onClose,
                properties = PopupProperties(focusable = true, usePlatformDefaultWidth = false),
            ) {
                VaultMenu(switcher, vault)
            }
        }
    }
}

/** Centres the vault menu in the window, at the bottom edge of the top bar (its anchor). */
class VaultMenuPosition : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset((windowSize.width - popupContentSize.width) / 2, anchorBounds.top)
}

/** The current vault's square and name; opens the menu of every vault. */
@Composable
private fun VaultSwitcher(
    switcher: VaultSwitcherState,
    vault: Vault,
) {
    val label = stringResource(R.string.dashboard_switch_vault, vault.name)
    val state = stringResource(if (switcher.open) R.string.dashboard_expanded else R.string.dashboard_collapsed)
    val chevron by animateFloatAsState(if (switcher.open) 180f else 0f, label = "chevron")
    Box {
        Row(
            modifier =
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(
                        if (switcher.open) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                    ).clickable(role = Role.DropdownList, onClick = switcher.onOpen)
                    .padding(start = 6.dp, end = 10.dp)
                    .clearAndSetSemantics {
                        contentDescription = label
                        stateDescription = state
                        // The vault's name is the screen's title.
                        heading()
                    },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VaultSquare(vault, Modifier.size(28.dp))
            Text(
                text = vault.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                painterResource(R.drawable.ic_chevron_down),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(16.dp).rotate(chevron),
            )
        }
    }
}

/** The width of the vault menu: the screen minus a margin on each side, up to a maximum. */
fun vaultMenuWidthDp(screenWidthDp: Int): Int = (screenWidthDp - 2 * MENU_MARGIN_DP).coerceIn(0, MENU_MAX_WIDTH_DP)

private const val MENU_MARGIN_DP = 16
private const val MENU_MAX_WIDTH_DP = 560

/** Every vault of the account and the way to the list of vaults, in a card almost as wide as the window. */
@Composable
private fun VaultMenu(
    switcher: VaultSwitcherState,
    vault: Vault,
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * MENU_MAX_HEIGHT_SHARE).dp
    Surface(
        modifier = Modifier.width(vaultMenuWidthDp(LocalConfiguration.current.screenWidthDp).dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 4.dp,
    ) {
        Column {
            Column(Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.dashboard_your_vaults).uppercase(LocalConfiguration.current.locales[0]),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp).semantics { heading() },
                )
                switcher.vaults.forEach { item ->
                    VaultMenuItem(item, current = item.id == vault.id, onClick = { switcher.onOpenVault(item.id) })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.dashboard_all_vaults), style = MaterialTheme.typography.bodyLarge) },
                    onClick = switcher.onAllVaults,
                    leadingIcon = {
                        Icon(
                            painterResource(R.drawable.ic_vault),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        Icon(
                            painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                )
            }
        }
    }
}

private const val MENU_MAX_HEIGHT_SHARE = 0.6f

@Composable
private fun VaultMenuItem(
    vault: Vault,
    current: Boolean,
    onClick: () -> Unit,
) {
    val contacts =
        if (vault.contactCount == 0) {
            stringResource(R.string.vault_no_contacts)
        } else {
            pluralStringResource(R.plurals.vault_contacts, vault.contactCount, vault.contactCount)
        }
    val details =
        if (vault.isDefault) {
            contacts + stringResource(R.string.dashboard_vault_details_separator) + stringResource(R.string.vault_default)
        } else {
            contacts
        }
    DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    vault.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        onClick = onClick,
        leadingIcon = { VaultSquare(vault, Modifier.size(36.dp)) },
        trailingIcon =
            if (current) {
                { Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
                null
            },
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(if (current) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background)
                .semantics { selected = current },
    )
}

/** The places of a vault that exist on Android. */
enum class VaultTab { Dashboard, People, Knowledge }

/**
 * The vault's places, as in the design. Dashboard, People and Knowledge work; Add contact and Things
 * lead to screens that do not exist yet and are shown disabled.
 */
@Composable
fun VaultNavigationBar(
    current: VaultTab?,
    onDashboard: () -> Unit,
    onPeople: () -> Unit,
    onKnowledge: () -> Unit,
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        Place(R.drawable.ic_dashboard, R.string.dashboard_tab_dashboard, current == VaultTab.Dashboard, onDashboard)
        Place(R.drawable.ic_people, R.string.dashboard_tab_people, current == VaultTab.People, onPeople)
        NavigationBarItem(
            selected = false,
            onClick = {},
            enabled = false,
            icon = {
                Box(
                    Modifier
                        .size(width = 56.dp, height = 32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = DISABLED_ALPHA)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_plus),
                        contentDescription = stringResource(R.string.dashboard_tab_add),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )
        Disabled(R.drawable.ic_things, R.string.dashboard_tab_things)
        Place(R.drawable.ic_knowledge, R.string.dashboard_tab_knowledge, current == VaultTab.Knowledge, onKnowledge)
    }
}

/** A place that works: selected when it is the current one, which a tap then leaves as it is. */
@Composable
private fun RowScope.Place(
    icon: Int,
    label: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = { if (!selected) onClick() },
        // No visible text: the icon carries the name. The current place has a bar under its icon, high
        // contrast and a shape, since the pill alone is too faint to tell it by.
        icon = {
            val barColour = MaterialTheme.colorScheme.onSurface
            Icon(
                painterResource(icon),
                contentDescription = stringResource(label),
                modifier =
                    Modifier
                        .size(22.dp)
                        .drawBehind {
                            if (selected) {
                                val width = CURRENT_BAR_WIDTH.toPx()
                                drawRoundRect(
                                    color = barColour,
                                    topLeft = Offset((size.width - width) / 2, size.height + CURRENT_BAR_GAP.toPx()),
                                    size = Size(width, CURRENT_BAR_HEIGHT.toPx()),
                                    cornerRadius = CornerRadius(CURRENT_BAR_HEIGHT.toPx() / 2),
                                )
                            }
                        },
            )
        },
        colors =
            NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                indicatorColor = MaterialTheme.colorScheme.outlineVariant,
            ),
    )
}

@Composable
private fun RowScope.Disabled(
    icon: Int,
    label: Int,
) {
    NavigationBarItem(
        selected = false,
        onClick = {},
        enabled = false,
        icon = { Icon(painterResource(icon), contentDescription = stringResource(label), modifier = Modifier.size(22.dp)) },
    )
}

private val CURRENT_BAR_WIDTH = 16.dp
private val CURRENT_BAR_HEIGHT = 3.dp
private val CURRENT_BAR_GAP = 8.dp

/** Material's opacity for disabled content. */
private const val DISABLED_ALPHA = 0.38f

private val previewMenuVaults =
    listOf(
        Vault("1", "Personal", null, VaultColour.Teal, isDefault = true, contactCount = 24),
        Vault("2", "Family", null, VaultColour.Teal, isDefault = false, contactCount = 1),
        Vault("3", "Club", null, VaultColour.Teal, isDefault = false, contactCount = 0),
    )

private val previewLongNameVaults =
    previewMenuVaults +
        List(8) { Vault("l$it", "A vault with a very long name number $it, longer than a line", null, VaultColour.Teal, false, it) }

@Composable
private fun OpenMenuPreview(vaults: List<Vault>) {
    MonicaTheme {
        VaultTopBar(
            switcher = VaultSwitcherState(vaults[0], true, vaults, {}, {}, {}, {}),
            accountInitials = "JD",
            onAccountClick = {},
            trailing = TopBarButton(R.drawable.ic_chevron_right, R.string.dashboard_all_vaults),
        )
    }
}

@Preview(name = "Menu, light", showSystemUi = true)
@Preview(name = "Menu, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultMenuPreview() = OpenMenuPreview(previewMenuVaults)

@Preview(name = "Menu, wide window", widthDp = 840, heightDp = 600)
@Composable
private fun VaultMenuWidePreview() = OpenMenuPreview(previewMenuVaults)

@Preview(name = "Menu, long names and large font", showSystemUi = true, fontScale = 2f)
@Composable
private fun VaultMenuLongNamesPreview() = OpenMenuPreview(previewLongNameVaults)

@Composable
private fun NavigationBarPreview() {
    MonicaTheme { VaultNavigationBar(VaultTab.People, {}, {}, {}) }
}

@Preview(name = "Bottom menu, light")
@Preview(name = "Bottom menu, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Bottom menu, large font", fontScale = 2f)
@Preview(name = "Bottom menu, French", locale = "fr")
@Composable
private fun VaultNavigationBarPreview() = NavigationBarPreview()

@Preview(name = "Bottom menu, no current place, light")
@Preview(name = "Bottom menu, no current place, dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultNavigationBarNoPlacePreview() {
    MonicaTheme { VaultNavigationBar(null, {}, {}, {}) }
}
