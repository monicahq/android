package com.monicahq.android.vault

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours

/** Connects [VaultsScreen] to its view model; reloads the list each time it is shown again. */
@Composable
fun VaultsRoute(
    accountInitials: String?,
    onAccountClick: () -> Unit,
    onVaultClick: (String) -> Unit,
    onNewVault: (hasVaults: Boolean) -> Unit,
    viewModel: VaultsViewModel = viewModel(factory = VaultsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.onShown()
        onPauseOrDispose {}
    }
    VaultsScreen(
        uiState = uiState,
        accountInitials = accountInitials,
        onAccountClick = onAccountClick,
        onVaultClick = onVaultClick,
        onNewVault = { onNewVault((uiState.content as? VaultsContent.Loaded)?.vaults?.isNotEmpty() == true) },
        onRefresh = viewModel::refresh,
        onTryAgain = viewModel::tryAgain,
        onRefreshErrorShown = viewModel::refreshErrorShown,
    )
}

/**
 * Where the person lands once signed in: every vault of the account, the empty state when there is
 * none, and a way to create one. Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultsScreen(
    uiState: VaultsUiState,
    accountInitials: String?,
    onAccountClick: () -> Unit,
    onVaultClick: (String) -> Unit,
    onNewVault: () -> Unit,
    onRefresh: () -> Unit,
    onTryAgain: () -> Unit,
    onRefreshErrorShown: () -> Unit,
    modifier: Modifier = Modifier,
    /** The time the opened lines are counted from; tests fix it. */
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.vaults_refresh_failed)
    LaunchedEffect(uiState.refreshError) {
        if (uiState.refreshError != null) {
            snackbarHostState.showSnackbar(refreshFailed, withDismissAction = true, duration = SnackbarDuration.Long)
            onRefreshErrorShown()
        }
    }
    val listState = rememberLazyListState()
    val title = stringResource(R.string.vaults_title)
    val vaults = (uiState.content as? VaultsContent.Loaded)?.vaults
    Scaffold(
        // Announced when the app arrives here after signing in.
        modifier = modifier.fillMaxSize().semantics { paneTitle = title },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopBar(
                initials = accountInitials,
                onAccountClick = onAccountClick,
                // The line appears once cards pass under the bar, as in the design.
                showLine = vaults != null && listState.canScrollBackward,
            )
        },
        floatingActionButton = {
            if (!vaults.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onNewVault,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.vaults_new), modifier = Modifier.padding(start = 10.dp))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (val state = uiState.content) {
            VaultsContent.Loading -> {
                Loading(content)
            }

            is VaultsContent.Failed -> {
                Failed(state.error, onTryAgain, content)
            }

            is VaultsContent.Loaded if state.vaults.isEmpty() -> {
                Column(content) {
                    // An empty list from the copy may be out of date too: said so as for any list.
                    StaleNotice(
                        staleSince = uiState.staleSince,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp),
                    )
                    Empty(onNewVault, Modifier.weight(1f))
                }
            }

            is VaultsContent.Loaded -> {
                val refreshLabel = stringResource(R.string.vaults_refresh)
                Column(content) {
                    // Outside the list: visible and announced even when the list is scrolled.
                    StaleNotice(
                        staleSince = uiState.staleSince,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp),
                    )
                    PullToRefreshBox(isRefreshing = uiState.refreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = listState,
                            // The pull gesture has an alternative in TalkBack's and Switch Access's
                            // actions, on the list and on each card (TalkBack focuses the cards).
                            modifier =
                                Modifier.fillMaxSize().semantics {
                                    customActions =
                                        listOf(
                                            CustomAccessibilityAction(refreshLabel) {
                                                onRefresh()
                                                true
                                            },
                                        )
                                },
                            // The bottom space keeps the floating button from hiding the last card.
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item { Title(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) }
                            items(state.vaults, key = { it.id }) { vault ->
                                VaultCard(
                                    vault = vault,
                                    avatars = uiState.avatars,
                                    now = now(),
                                    onClick = { onVaultClick(vault.id) },
                                    onRefresh = onRefresh,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    initials: String?,
    onAccountClick: () -> Unit,
    showLine: Boolean,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp)) {
            AccountButton(initials, onAccountClick, Modifier.align(Alignment.CenterStart))
            Image(
                painter = painterResource(R.drawable.ic_logo),
                // Decorative: the screen's title says where the person is.
                contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(width = 30.dp, height = 27.dp),
            )
        }
        HorizontalDivider(color = if (showLine) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.background)
    }
}

/** The person's initials in a circle, or a person icon when their name has no letters. */
@Composable
private fun AccountButton(
    initials: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.account_button)
    Box(
        modifier =
            modifier
                // Grows with the initials at the largest font size; the round shape becomes a pill.
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(6.dp)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    // Grows into a pill rather than cutting the letters at the largest font size.
                    .sizeIn(minWidth = 36.dp, minHeight = 36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(horizontal = 6.dp)
                    // The button's name says what it is; the letters would only repeat it.
                    .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (initials != null) {
                Text(initials, fontSize = 13.sp, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            } else {
                Icon(painterResource(R.drawable.ic_person), contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun Title(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.vaults_title),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * One vault: its square, its name, its badge when it is the default and, when the instance gives
 * them, when it was opened, its faces and its dates this month (otherwise its number of contacts).
 * One control for TalkBack, read as "Personal, Opened 3 days ago, Default vault, 25 contacts, 2
 * dates this month".
 */
@Composable
private fun VaultCard(
    vault: Vault,
    avatars: Map<String, Avatar>,
    now: Long,
    onClick: () -> Unit,
    onRefresh: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val refreshLabel = stringResource(R.string.vaults_refresh)
    val contacts =
        if (vault.contactCount == 0) {
            stringResource(R.string.vault_no_contacts)
        } else {
            pluralStringResource(R.plurals.vault_contacts, vault.contactCount, vault.contactCount)
        }
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier =
            Modifier.fillMaxWidth().semantics {
                role = Role.Button
                customActions =
                    listOf(
                        CustomAccessibilityAction(refreshLabel) {
                            onRefresh()
                            true
                        },
                    )
            },
    ) {
        Column {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                VaultSquare(vault, Modifier.size(44.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(vault.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = if (vault.hasCardDetails) openedLine(vault.lastVisitedAt, now) else contacts,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vault.isDefault) DefaultBadge()
            }
            if (vault.hasCardDetails) {
                Faces(
                    vault = vault,
                    avatars = avatars,
                    contacts = contacts,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
                vault.upcomingReminderCount?.let { DatesThisMonth(it) }
            }
        }
    }
}

/** "Opened 3 days ago", or "Not opened yet"; counted from [now], so a copy kept for days stays right. */
@Composable
private fun openedLine(
    lastVisitedAt: Long?,
    now: Long,
): String =
    if (lastVisitedAt == null) {
        stringResource(R.string.vault_not_opened)
    } else {
        stringResource(R.string.vault_opened, relativeTime(lastVisitedAt, now))
    }

/** What one face shows: the photo when there is one that can be read, else initials, else a person shape. */
private sealed interface FaceContent {
    data class Photo(
        val image: ImageBitmap,
    ) : FaceContent

    data class Initials(
        val letters: String,
    ) : FaceContent

    data object Person : FaceContent
}

/**
 * What a card's faces row shows, as words: "photo", the initials, or "person" for each face, then
 * the line after them. Set only for UI tests: accessibility services never see custom keys, and
 * TalkBack hears the number of contacts instead.
 */
internal val ShownFaces = SemanticsPropertyKey<List<String>>("ShownFaces")
private var SemanticsPropertyReceiver.shownFaces by ShownFaces

/** Up to four faces, then "and N more"; "Nobody in it yet" when there is none. Wraps at large font sizes. */
@Composable
private fun Faces(
    vault: Vault,
    avatars: Map<String, Avatar>,
    contacts: String,
    modifier: Modifier = Modifier,
) {
    val faces = vault.faces.orEmpty()
    val contents = faces.map { face -> faceContent(face, face.avatarUrl?.let { avatars[it] }) }
    val line =
        when {
            faces.isEmpty() -> stringResource(R.string.vault_nobody_yet)
            vault.moreFaces > 0 -> pluralStringResource(R.plurals.vault_more_faces, vault.moreFaces, vault.moreFaces)
            else -> null
        }
    FlowRow(
        modifier =
            modifier.fillMaxWidth().clearAndSetSemantics {
                // The faces say who is in it; TalkBack hears how many instead.
                contentDescription = contacts
                shownFaces =
                    contents.map {
                        when (it) {
                            is FaceContent.Photo -> "photo"
                            is FaceContent.Initials -> it.letters
                            FaceContent.Person -> "person"
                        }
                    } + listOfNotNull(line)
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        contents.forEach { FaceCircle(it) }
        if (line != null) {
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = if (faces.isEmpty()) 0.dp else 2.dp),
            )
        }
    }
}

@Composable
private fun faceContent(
    face: Face,
    avatar: Avatar?,
): FaceContent {
    val image =
        remember(avatar) {
            avatar?.let { runCatching { BitmapFactory.decodeByteArray(it.bytes, 0, it.bytes.size)?.asImageBitmap() }.getOrNull() }
        }
    val initials = remember(face.name) { personInitials(face.name) }
    return when {
        image != null -> FaceContent.Photo(image)
        initials != null -> FaceContent.Initials(initials)
        else -> FaceContent.Person
    }
}

/** One face in a circle, decorative: its row speaks for it. */
@Composable
private fun FaceCircle(content: FaceContent) {
    Box(
        modifier =
            Modifier
                // Grows into a pill rather than cutting the letters at the largest font size.
                .sizeIn(minWidth = 30.dp, minHeight = 30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                // The muted text colour: the outline reaches 3:1 in light and dark, where outlineVariant does not.
                .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when (content) {
            is FaceContent.Photo -> {
                Image(content.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(30.dp))
            }

            is FaceContent.Initials -> {
                Text(
                    text = content.letters,
                    fontSize = 11.sp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            FaceContent.Person -> {
                Icon(
                    painterResource(R.drawable.ic_person),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** The footer: how many dates the vault holds before the month is out, read as one sentence. */
@Composable
private fun DatesThisMonth(count: Int) {
    val spoken = pluralStringResource(R.plurals.vault_dates_this_month_spoken, count, count)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 16.dp,
                    vertical = 10.dp,
                ).clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(R.string.vault_dates_this_month),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The vault's initial on its tinted square. Hidden from TalkBack: the name says it. */
@Composable
internal fun VaultSquare(
    vault: Vault,
    modifier: Modifier = Modifier,
) {
    val colours = vault.colour.colours()
    Box(
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(colours.tint).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(vaultInitial(vault.name), color = colours.initial, fontSize = 16.sp, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DefaultBadge() {
    // "Default" alone could be heard as "default contacts".
    val description = stringResource(R.string.vault_default_description)
    Box(
        modifier =
            Modifier
                .heightIn(min = 24.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .padding(horizontal = 10.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.vault_default),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

@Composable
private fun Loading(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.vaults_loading)
    Column(modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
        Title()
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = label })
        }
    }
}

@Composable
private fun Failed(
    error: AuthError,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Title()
        Text(
            text = stringResource(error.message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            // Said when it replaces the loading indicator.
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onTryAgain,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.vaults_try_again))
        }
    }
}

@Composable
private fun Empty(
    onNewVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
        Title()
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_vault),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.vaults_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.vaults_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Button(onClick = onNewVault, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.vaults_new), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

private val previewVaults =
    listOf(
        Vault(
            "1",
            "Personal",
            null,
            VaultColour.Blue,
            isDefault = true,
            contactCount = 25,
            lastVisitedAt = System.currentTimeMillis() - 3 * 86_400_000L,
            faces = listOf(Face("a", "Pam Beesly"), Face("b", "Dwight Schrute"), Face("c", "Jim Halpert"), Face("d", "Angela Martin")),
            upcomingReminderCount = 2,
        ),
        Vault(
            "2",
            "Family",
            null,
            VaultColour.Green,
            isDefault = false,
            contactCount = 2,
            lastVisitedAt = System.currentTimeMillis() - 3_600_000L,
            faces = listOf(Face("e", "Marie Curie"), Face("f", "Pierre Curie")),
            upcomingReminderCount = 0,
        ),
        Vault("3", "Work", null, VaultColour.Amber, isDefault = false, contactCount = 0, faces = emptyList(), upcomingReminderCount = 0),
        // An instance older than the card details.
        Vault("4", "Club", null, VaultColour.Teal, isDefault = false, contactCount = 1),
    )

@Preview(name = "Light", showSystemUi = true)
@Preview(name = "Dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultsScreenPreview() {
    MonicaTheme {
        VaultsScreen(VaultsUiState(VaultsContent.Loaded(previewVaults)), "JD", {}, {}, {}, {}, {}, {})
    }
}

@Preview(name = "Not up to date, light", showSystemUi = true)
@Preview(name = "Not up to date, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultsScreenStalePreview() {
    MonicaTheme {
        VaultsScreen(
            VaultsUiState(VaultsContent.Loaded(previewVaults), staleSince = System.currentTimeMillis() - 3 * 3_600_000L),
            "JD",
            {},
            {},
            {},
            {},
            {},
            {},
        )
    }
}

@Preview(name = "Empty, light", showSystemUi = true)
@Preview(name = "Empty, dark", showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VaultsScreenEmptyPreview() {
    MonicaTheme {
        VaultsScreen(VaultsUiState(VaultsContent.Loaded(emptyList())), "JD", {}, {}, {}, {}, {}, {})
    }
}
