/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.icu.text.DateFormat
import android.icu.util.TimeZone
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.monicahq.android.R
import com.monicahq.android.auth.AuthError
import com.monicahq.android.ui.StaleNotice
import com.monicahq.android.ui.relativeTime
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.DatePrecision
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.VaultNavigationBar
import com.monicahq.android.vault.VaultTab
import com.monicahq.android.vault.faceShown
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date

/** Connects [ContactScreen] to its view model, and hands the quick actions to the phone's apps. */
@Composable
fun ContactRoute(
    vaultId: String,
    contactId: String,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onPeople: () -> Unit,
    onKnowledge: () -> Unit,
    onContact: (String) -> Unit,
    onEdit: () -> Unit = {},
    /** Opens the editor of one section, by its id. */
    onEditSection: (String) -> Unit = {},
    /** Opens the whole timeline, given the name the contact is shown under. */
    onTimeline: (String) -> Unit = {},
    /** The contact was changed from their edit screen: read again, then [onEditedSeen]. */
    edited: Boolean = false,
    onEditedSeen: () -> Unit = {},
    viewModel: ContactViewModel =
        viewModel(key = "contact-$vaultId-$contactId", factory = ContactViewModel.factory(vaultId, contactId)),
    addReminder: AddReminderViewModel =
        viewModel(key = "add-reminder-$vaultId-$contactId", factory = AddReminderViewModel.factory(vaultId, contactId)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val adding by addReminder.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val addFocus = remember { FocusRequester() }
    LaunchedEffect(edited) {
        if (edited) {
            viewModel.edited()
            onEditedSeen()
        }
    }
    // Accepted: close the sheet, read the reminders again and say so.
    LaunchedEffect(adding.added) {
        if (adding.added) {
            viewModel.reminderAdded()
            addReminder.addedShown()
        }
    }
    // Focus goes back to the Add button that opened the sheet.
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(adding.open) {
        if (wasOpen && !adding.open) {
            withFrameNanos {}
            // The button is gone when the contact or its Overview went away meanwhile: nothing to focus.
            runCatching { addFocus.requestFocus() }
        }
        wasOpen = adding.open
    }
    ContactScreen(
        uiState = uiState,
        actions =
            ContactActions(
                onBack = onBack,
                onDashboard = onDashboard,
                onPeople = onPeople,
                onKnowledge = onKnowledge,
                onContact = onContact,
                onEdit = onEdit,
                onWholeTimeline = { (uiState.header as? HeaderState.Loaded)?.header?.name?.let(onTimeline) },
                onQuickAction = { action ->
                    val uri = actionUri(action, uiState.reach) ?: return@ContactActions
                    val intent =
                        when (action) {
                            QuickAction.Call -> Intent(Intent.ACTION_DIAL, uri.toUri())
                            QuickAction.Message, QuickAction.Email -> Intent(Intent.ACTION_SENDTO, uri.toUri())
                        }
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        viewModel.noAppFor(action)
                    }
                },
                onMessageShown = viewModel::messageShown,
                onTryAgain = viewModel::tryAgain,
                onRetry = viewModel::retry,
                onToggleFavourite = viewModel::toggleFavourite,
                onSelectTab = viewModel::selectTab,
                onReminderFilter = viewModel::selectReminderFilter,
                onAddReminder = { (uiState.header as? HeaderState.Loaded)?.let { addReminder.open(it.header.name) } },
                addReminderFocus = addFocus,
                onOpenUri = { kind, uri ->
                    val intent = Intent(if (kind == LinkKind.Phone) Intent.ACTION_DIAL else Intent.ACTION_VIEW, uri.toUri())
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        viewModel.noAppForField()
                    }
                },
                onOpenFile = viewModel::openFile,
                onOpenPicture = viewModel::openPicture,
                onClosePicture = viewModel::closePicture,
                onEditSection = onEditSection,
            ),
    )
    // A downloaded file goes to the phone's own app for it, read only, through the FileProvider.
    LaunchedEffect(uiState.fileToOpen) {
        val saved = uiState.fileToOpen ?: return@LaunchedEffect
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", saved.path)
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, saved.mimeType ?: context.contentResolver.getType(uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.noAppForField()
        }
        viewModel.fileHandled()
    }
    if (adding.open) {
        AddReminderSheet(
            state = adding,
            actions =
                AddReminderActions(
                    onNameChange = addReminder::onNameChange,
                    onDateChange = addReminder::onDateChange,
                    onRepeatChange = addReminder::onRepeatChange,
                    onTimeChange = addReminder::onTimeChange,
                    onAdd = addReminder::add,
                    onClose = addReminder::close,
                ),
        )
    }
}

/** Everything the contact screen can ask for. */
data class ContactActions(
    val onBack: () -> Unit = {},
    val onDashboard: () -> Unit = {},
    val onPeople: () -> Unit = {},
    val onKnowledge: () -> Unit = {},
    /** Opens another contact of the vault: a family member, a relationship. */
    val onContact: (String) -> Unit = {},
    /** Opens the contact's edit screen (specs/014-contact-edit). */
    val onEdit: () -> Unit = {},
    /** Opens the contact's whole timeline (specs/015-contact-timeline). */
    val onWholeTimeline: () -> Unit = {},
    val onQuickAction: (QuickAction) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onRetry: (ContactPart) -> Unit = {},
    val onSelectTab: (String) -> Unit = {},
    val onReminderFilter: (ReminderFilter) -> Unit = {},
    /** Marks the contact as a favourite, or takes the mark off (specs/012-contact-favourite). */
    val onToggleFavourite: () -> Unit = {},
    /** Opens the "Add a reminder" sheet (specs/010-add-contact-reminder). */
    val onAddReminder: () -> Unit = {},
    /** Where focus goes back once the sheet closes: the Reminders card's Add button. */
    val addReminderFocus: FocusRequester? = null,
    /** Opens a field's link or address in the phone's app for it; [LinkKind.Phone] dials, nothing is called. */
    val onOpenUri: (LinkKind?, String) -> Unit = { _, _ -> },
    /** Downloads a field's file and hands it to an app. */
    val onOpenFile: (FieldFile) -> Unit = {},
    /** Shows a field's picture full screen, by its content address. */
    val onOpenPicture: (String) -> Unit = {},
    val onClosePicture: () -> Unit = {},
    /** Opens the editor of one section of a template tab, by its id (specs/016-contact-section-edit). */
    val onEditSection: (String) -> Unit = {},
)

/**
 * One contact, as in the design "11 Contact": the top bar, the header, the quick actions, the facts,
 * then the tabs of the contact's own template between Overview and Relationships. Writing (Edit,
 * More, Add, answering a reminder) is shown inactive until the app writes (FR-011). Stateless.
 */
@Composable
fun ContactScreen(
    uiState: ContactUiState,
    actions: ContactActions,
    modifier: Modifier = Modifier,
    /** The time relative times are counted from; previews fix it. */
    now: () -> Long = System::currentTimeMillis,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val text =
        when (uiState.message) {
            is ContactMessage.NoAppFor -> stringResource(R.string.contact_no_app)
            ContactMessage.ReminderAdded -> stringResource(R.string.reminder_add_added)
            ContactMessage.NoAppForField -> stringResource(R.string.contact_no_app)
            ContactMessage.FileUnavailable -> stringResource(R.string.contact_field_file_failed)
            ContactMessage.NotAvailableOffline -> stringResource(R.string.contact_field_not_offline)
            ContactMessage.FavouriteAdded -> stringResource(R.string.contact_favourite_added)
            ContactMessage.FavouriteRemoved -> stringResource(R.string.contact_favourite_removed)
            is ContactMessage.FavouriteFailed -> stringResource(uiState.message.error.message)
            is ContactMessage.FavouriteRefused -> uiState.message.message
            null -> null
        }
    LaunchedEffect(uiState.message) {
        if (text != null) {
            snackbarHostState.showSnackbar(text, withDismissAction = true, duration = SnackbarDuration.Long)
            actions.onMessageShown()
        }
    }
    // Focus goes back to the thumbnail a picture was opened from once the viewer closes.
    val pictureFocus = remember { mutableMapOf<String, FocusRequester>() }
    var shownPicture by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.openedPicture) {
        val closed = shownPicture
        if (closed != null && uiState.openedPicture == null) {
            withFrameNanos {}
            // The thumbnail is gone when its page went away meanwhile: nothing to focus.
            runCatching { pictureFocus[closed]?.requestFocus() }
        }
        shownPicture = uiState.openedPicture
    }
    val header = (uiState.header as? HeaderState.Loaded)?.header
    val name = header?.name ?: stringResource(R.string.contact_loading)
    Scaffold(
        modifier = modifier.fillMaxSize().semantics { paneTitle = name },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { ContactTopBar(header?.name, actions.onBack, onEdit = actions.onEdit.takeIf { header != null }) },
        bottomBar = {
            VaultNavigationBar(
                VaultTab.People,
                onDashboard = actions.onDashboard,
                onPeople = actions.onPeople,
                onKnowledge = actions.onKnowledge,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val content = Modifier.padding(padding).fillMaxSize()
        when (val state = uiState.header) {
            HeaderState.Loading -> {
                val loading = stringResource(R.string.contact_loading)
                Box(content, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.semantics { contentDescription = loading })
                }
            }

            HeaderState.NotFound -> {
                Message(stringResource(R.string.contact_not_found), stringResource(R.string.contact_go_back), actions.onBack, content)
            }

            is HeaderState.Failed -> {
                Message(stringResource(state.error.message), stringResource(R.string.contact_try_again), actions.onTryAgain, content)
            }

            is HeaderState.Loaded -> {
                ContactContent(uiState, state.header, actions, now(), content) { url -> pictureFocus.getOrPut(url) { FocusRequester() } }
            }
        }
    }
    uiState.openedPictureFile?.let { file ->
        PictureViewer(file, uiState.pictures[file.contentUrl], actions.onClosePicture)
    }
}

@Composable
private fun ContactTopBar(
    name: String?,
    onBack: () -> Unit,
    /** Null until the contact is shown. */
    onEdit: (() -> Unit)?,
) {
    Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.contact_back),
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = name.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            TextButton(onClick = { onEdit?.invoke() }, enabled = onEdit != null, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.contact_edit), modifier = Modifier.padding(start = 6.dp))
            }
            // Writing more comes later: shown, inactive (FR-011).
            IconButton(onClick = {}, enabled = false) {
                Icon(
                    painterResource(R.drawable.ic_more),
                    contentDescription = stringResource(R.string.contact_more_options),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ContactContent(
    uiState: ContactUiState,
    header: ContactHeader,
    actions: ContactActions,
    now: Long,
    modifier: Modifier = Modifier,
    pictureFocus: (String) -> FocusRequester? = { null },
) {
    val tabs = uiState.tabs
    val selected = uiState.selectedTab
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "stale") {
            StaleNotice(uiState.staleSince, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp), now = now)
        }
        item(key = "header") { Header(header, uiState.avatar, uiState.savingFavourite, actions.onToggleFavourite) }
        if (uiState.quickActions.isNotEmpty()) {
            item(key = "actions") { QuickActions(uiState.quickActions, actions.onQuickAction) }
        }
        item(key = "facts") { Facts(header, uiState.reminders, now) }
        stickyHeader(key = "tabs") { Tabs(tabs, selected, actions.onSelectTab) }
        item(key = "tab:${selected.key}") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (selected) {
                    ContactTab.Overview -> {
                        Overview(uiState, header.name, actions, now)
                    }

                    is ContactTab.Page -> {
                        TemplatePageView(
                            selected.page,
                            header.name,
                            FieldContext(uiState.pictures, uiState.openingFile, actions, pictureFocus, uiState.canEditSections),
                        )
                    }

                    is ContactTab.Relationships -> {
                        RelationshipsTab(uiState.part(ContactPart.Relationships), uiState.pictures, actions)
                    }
                }
                // The pages part failing shows only on the tabs that need it.
                if (selected !is ContactTab.Relationships) {
                    (uiState.part(ContactPart.Pages) as? PartState.Failed)?.let { failed ->
                        if (selected is ContactTab.Page || uiState.pages == null) {
                            BlockFailed(stringResource(R.string.contact_template), failed.error) { actions.onRetry(ContactPart.Pages) }
                        }
                    }
                }
            }
        }
    }
}

/** The face with its favourite star, the name as the screen's heading, age and template, and the badges. */
@Composable
private fun Header(
    header: ContactHeader,
    avatar: Avatar?,
    savingFavourite: Boolean,
    onToggleFavourite: () -> Unit,
) {
    val subtitle =
        header.age?.let {
            stringResource(R.string.contact_subtitle, pluralStringResource(R.plurals.contact_age, it, it), header.templateName.orEmpty())
        } ?: header.templateName
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Room around the face so the star's whole 48 dp target sits inside it, the face still centred.
        Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
            // The face is decorative: the name's heading says who it is.
            Box(Modifier.clearAndSetSemantics {}) {
                FaceCircle(
                    face = faceShown(header.name, avatar),
                    size = 96.dp,
                    colours = faceColour(header.avatarColour).colours(),
                    initialsSize = 32.sp,
                )
            }
            FavouriteStar(
                isFavourite = header.isFavourite,
                saving = savingFavourite,
                onToggle = onToggleFavourite,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
        Text(
            text = header.name,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp).semantics { heading() },
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        val badges =
            listOfNotNull(
                R.string.contact_you.takeIf { header.isMe },
                R.string.contact_partial.takeIf { header.isPartial },
                R.string.contact_archived.takeIf { header.isArchived },
            )
        if (badges.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                badges.forEach { WordBadge(stringResource(it)) }
            }
        }
    }
}

/**
 * The star on the face's corner, as on the web: outlined on a plain disc when the contact is not a
 * favourite, filled on amber when they are (specs/012-contact-favourite, research R6). A 48 dp
 * toggle with one name, "Favourite", whose on/off state says whether the contact is one. While the
 * instance answers, it is disabled, says it is saving, and a ring replaces the star.
 */
@Composable
private fun FavouriteStar(
    isFavourite: Boolean,
    saving: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val amber = VaultColour.Amber.colours().initial
    val label = stringResource(R.string.contact_favourite)
    val savingText = stringResource(R.string.contact_favourite_saving)
    IconToggleButton(
        checked = isFavourite,
        onCheckedChange = { onToggle() },
        enabled = !saving,
        modifier = modifier.semantics { if (saving) stateDescription = savingText },
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (isFavourite) amber else MaterialTheme.colorScheme.background)
                .border(
                    if (isFavourite) 2.dp else 1.dp,
                    if (isFavourite) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (saving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = if (isFavourite) MaterialTheme.colorScheme.background else amber,
                )
            }
            Icon(
                painterResource(if (isFavourite) R.drawable.ic_star else R.drawable.ic_star_outline),
                contentDescription = label,
                tint = if (isFavourite) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant,
                // Kept in the tree while saving, so the button keeps its name.
                modifier = Modifier.size(16.dp).alpha(if (saving) 0f else 1f),
            )
        }
    }
}

/** Call, Message and Email when the contact holds a phone or an email; Life event, inactive. */
@Composable
private fun QuickActions(
    shown: List<QuickAction>,
    onAction: (QuickAction) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        shown.forEach { action ->
            val (icon, label) =
                when (action) {
                    QuickAction.Call -> R.drawable.ic_phone to R.string.contact_call
                    QuickAction.Message -> R.drawable.ic_message to R.string.contact_message
                    QuickAction.Email -> R.drawable.ic_email to R.string.contact_email
                }
            QuickActionButton(icon, stringResource(label), enabled = true, onClick = { onAction(action) }, Modifier.weight(1f))
        }
        QuickActionButton(
            R.drawable.ic_life_event,
            stringResource(R.string.contact_life_event),
            enabled = false,
            onClick = {},
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickActionButton(
    icon: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 72.dp), shape = RoundedCornerShape(12.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

/** Last in touch, Reminders waiting for an answer and the template, one per row. */
@Composable
private fun Facts(
    header: ContactHeader,
    reminders: ContactReminders?,
    now: Long,
) {
    val lastInTouch = header.lastInTouchAt?.let { relativeTime(it, now) } ?: stringResource(R.string.contact_never)
    val waiting =
        reminders?.let {
            val count = awaitingAnswer(it.dates)
            if (count ==
                0
            ) {
                stringResource(R.string.contact_none_waiting)
            } else {
                pluralStringResource(R.plurals.contact_awaiting_answer, count, count)
            }
        }
    Card(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Fact(R.drawable.ic_clock, stringResource(R.string.contact_last_in_touch), lastInTouch)
        if (waiting != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fact(R.drawable.ic_reminder, stringResource(R.string.contact_reminders_fact), waiting)
        }
        header.templateName?.let {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fact(R.drawable.ic_template, stringResource(R.string.contact_template), it)
        }
    }
}

@Composable
private fun Fact(
    icon: Int,
    label: String,
    value: String,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** Overview, the template's pages and Relationships; stays on top while the tab scrolls. */
@Composable
private fun Tabs(
    tabs: List<ContactTab>,
    selected: ContactTab,
    onSelect: (String) -> Unit,
) {
    PrimaryScrollableTabRow(
        selectedTabIndex = tabs.indexOfFirst { it.key == selected.key }.coerceAtLeast(0),
        containerColor = MaterialTheme.colorScheme.background,
        edgePadding = 8.dp,
    ) {
        tabs.forEach { tab ->
            val label =
                when (tab) {
                    ContactTab.Overview -> stringResource(R.string.contact_tab_overview)
                    is ContactTab.Page -> tab.page.label
                    is ContactTab.Relationships -> stringResource(R.string.contact_tab_relationships)
                }
            val isSelected = tab.key == selected.key
            // The count says what it counts.
            val counted =
                tab.count?.let {
                    when (tab) {
                        is ContactTab.Relationships -> pluralStringResource(R.plurals.contact_relationship_count, it, it)
                        else -> pluralStringResource(R.plurals.contact_filled_fields, it, it)
                    }
                }
            val spoken = counted?.let { stringResource(R.string.contact_tab_with_count, label, it) } ?: label
            Tab(
                selected = isSelected,
                onClick = { if (!isSelected) onSelect(tab.key) },
                modifier = Modifier.heightIn(min = 48.dp),
                text = {
                    Row(
                        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                        tab.count?.let { CountBadge(it) }
                    }
                },
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// Pieces shared by the tabs.

/** The bordered card of the dashboard. */
@Composable
internal fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

/** A block's heading: a round tinted icon, the title, and what trails (an inactive Add). */
@Composable
internal fun BlockHeader(
    icon: Int,
    colour: VaultColour,
    title: String,
    trailing: @Composable () -> Unit = {},
) {
    val colours = colour.colours()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(colours.tint), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = colours.initial, modifier = Modifier.size(16.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing()
    }
}

/**
 * An active Add in a block's heading, outlined as the design draws it. It reads [description]
 * ("Add a reminder") and takes focus back through [focus] when what it opened closes.
 */
@Composable
internal fun AddButton(
    label: String,
    description: String,
    onClick: () -> Unit,
    focus: FocusRequester?,
) {
    OutlinedButton(
        onClick = onClick,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier =
            Modifier
                .padding(end = 8.dp)
                .heightIn(min = 48.dp)
                .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .semantics { contentDescription = description },
    ) {
        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(14.dp))
        // The button says [description] instead.
        Text(label, modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {})
    }
}

/** An inactive Add: writing comes later (FR-011). */
@Composable
internal fun InactiveButton(
    label: String,
    /** What it adds, said in full: "Add a reminder" rather than "Add". */
    description: String = label,
) {
    TextButton(onClick = {}, enabled = false, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }) {
        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(14.dp))
        // The button says [description] instead.
        Text(label, modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {})
    }
}

@Composable
internal fun BlockLoading(title: String) {
    val label = stringResource(R.string.dashboard_section_loading, title)
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = label }, strokeWidth = 2.dp)
    }
}

/** A block or tab that could not be loaded and has no copy: the error, with Try again. */
@Composable
internal fun BlockFailed(
    title: String,
    error: AuthError,
    onTryAgain: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.contact_block_error, title) + " " + stringResource(error.message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onTryAgain,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.contact_try_again))
        }
    }
}

/** A block's empty line. */
@Composable
internal fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
    )
}

/** A word in a small outlined pill: You, Archived, Overdue, Left. Never colour alone. */
@Composable
internal fun WordBadge(
    text: String,
    strong: Boolean = false,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal,
        color = if (strong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .border(1.dp, if (strong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
internal fun CountBadge(count: Int) {
    Text(
        text = count.toString(),
        style = MaterialTheme.typography.labelSmall,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** A person of the vault: face, name and a line; a button opening them unless partial. */
@Composable
internal fun PersonLine(
    person: LinkedPerson,
    line: String?,
    photos: Map<String, Avatar>,
    onContact: (String) -> Unit,
) {
    val description =
        listOfNotNull(
            person.name,
            line,
            stringResource(R.string.contact_partial).takeIf { person.isPartial },
        ).joinToString(", ")
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(
                    if (person.isPartial) {
                        Modifier.clearAndSetSemantics { contentDescription = description }
                    } else {
                        Modifier
                            .clickable(role = Role.Button) { onContact(person.id) }
                            .clearAndSetSemantics {
                                contentDescription = description
                                role = Role.Button
                            }
                    },
                ).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FaceCircle(
            faceShown(person.name, person.avatarUrl?.let { photos[it] }),
            size = 32.dp,
            colours = person.avatarColour?.let { faceColour(it).colours() },
        )
        Column(Modifier.weight(1f)) {
            Text(person.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (line != null) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (person.isPartial) {
            WordBadge(stringResource(R.string.contact_partial))
        } else {
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/**
 * A date of the instance ("2026-12-01") in the phone's language, as precise as it was recorded:
 * "Dec 1, 2026", "December 2026", "2026". A date that cannot be read shows as written.
 */
@Composable
internal fun dateText(
    iso: String,
    precision: DatePrecision = DatePrecision.Day,
): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val skeleton =
        when (precision) {
            DatePrecision.Day, DatePrecision.Unknown -> "yMMMd"
            DatePrecision.Month -> "yMMMM"
            DatePrecision.Year, DatePrecision.Decade -> "y"
        }
    val format = DateFormat.getInstanceForSkeleton(skeleton, LocalConfiguration.current.locales[0])
    format.timeZone = TimeZone.GMT_ZONE
    return format.format(Date.from(date.atStartOfDay().toInstant(ZoneOffset.UTC)))
}

@Composable
private fun Message(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        OutlinedButton(
            onClick = onAction,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(action)
        }
    }
}

// Previews

private const val CONTACT_PREVIEW_NOW = 1_796_256_000_000L // 2026-12-03

internal val previewHeader =
    ContactHeader(
        id = "c1",
        name = "Chandler Bing",
        initials = "CB",
        avatarColour = "#a855f7",
        isFavourite = true,
        age = 58,
        templateName = "Family",
        lastInTouchAt = CONTACT_PREVIEW_NOW - 3 * 86_400_000L,
    )

internal val previewParts: Map<ContactPart, PartState> =
    mapOf(
        ContactPart.Pages to PartState.Loaded(previewPages),
        ContactPart.Reminders to PartState.Loaded(previewReminders),
        ContactPart.Relationships to PartState.Loaded(previewRelationships),
        ContactPart.Groups to PartState.Loaded(previewGroups),
        ContactPart.Timeline to PartState.Loaded(previewTimeline),
    )

@Composable
private fun Preview(state: ContactUiState) {
    MonicaTheme { ContactScreen(state, ContactActions(), now = { CONTACT_PREVIEW_NOW }) }
}

@Preview(name = "Loaded, light", showBackground = true, heightDp = 1600)
@Preview(name = "Loaded, dark", showBackground = true, heightDp = 1600, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ContactScreenLoadedPreview() = Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts))

@Preview(name = "French", locale = "fr", showBackground = true, heightDp = 1600)
@Composable
private fun ContactScreenFrenchPreview() = Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts))

@Preview(name = "Star: not a favourite, light", showBackground = true, heightDp = 500)
@Preview(name = "Star: not a favourite, dark", showBackground = true, heightDp = 500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Star: not a favourite, French, largest font", locale = "fr", showBackground = true, heightDp = 700, fontScale = 2f)
@Composable
private fun ContactScreenNotFavouritePreview() =
    Preview(ContactUiState(header = HeaderState.Loaded(previewHeader.copy(isFavourite = false)), parts = previewParts))

@Preview(name = "Star: saving a favourite, light", showBackground = true, heightDp = 500)
@Preview(name = "Star: saving a favourite, dark", showBackground = true, heightDp = 500, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ContactScreenSavingFavouritePreview() =
    Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts, savingFavourite = true))

@Preview(name = "Star: saving, not a favourite", showBackground = true, heightDp = 500)
@Composable
private fun ContactScreenSavingNotFavouritePreview() =
    Preview(
        ContactUiState(header = HeaderState.Loaded(previewHeader.copy(isFavourite = false)), parts = previewParts, savingFavourite = true),
    )

@Preview(name = "Me, partial, archived, no age, no actions", showBackground = true, heightDp = 900)
@Composable
private fun ContactScreenBadgesPreview() =
    Preview(
        ContactUiState(
            header =
                HeaderState.Loaded(
                    previewHeader.copy(
                        isFavourite = false,
                        isMe = true,
                        isPartial = true,
                        isArchived = true,
                        age = null,
                        lastInTouchAt = null,
                    ),
                ),
            parts = previewParts + (ContactPart.Pages to PartState.Loaded(ContactPages(emptyList()))),
        ),
    )

@Preview(name = "Offline", showBackground = true, heightDp = 1200)
@Composable
private fun ContactScreenOfflinePreview() =
    Preview(
        ContactUiState(
            header = HeaderState.Loaded(previewHeader, staleSince = CONTACT_PREVIEW_NOW - 3_600_000),
            parts = previewParts.mapValues { (_, it) -> (it as PartState.Loaded).copy(staleSince = CONTACT_PREVIEW_NOW - 7_200_000) },
        ),
    )

@Preview(name = "Offline, parts never opened", showBackground = true, heightDp = 1200)
@Composable
private fun ContactScreenOfflinePartialPreview() =
    Preview(
        ContactUiState(
            header = HeaderState.Loaded(previewHeader, staleSince = CONTACT_PREVIEW_NOW - 3_600_000),
            parts = ContactUiState.LISTED_PARTS.associateWith { PartState.Failed(AuthError.Unavailable) },
        ),
    )

@Preview(name = "Some blocks loading or failed, groups off", showBackground = true, heightDp = 1200)
@Composable
private fun ContactScreenPartsPreview() =
    Preview(
        ContactUiState(
            header = HeaderState.Loaded(previewHeader),
            parts =
                previewParts +
                    mapOf(
                        ContactPart.Reminders to PartState.Loading,
                        ContactPart.Timeline to PartState.Failed(AuthError.ServerError),
                        ContactPart.Groups to PartState.Unavailable,
                    ),
        ),
    )

@Preview(name = "A template page", showBackground = true, heightDp = 1400)
@Composable
private fun ContactScreenPagePreview() =
    Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts, savedTab = "p1"))

@Preview(name = "Every field type, light", showBackground = true, heightDp = 2400)
@Preview(name = "Every field type, dark", showBackground = true, heightDp = 2400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Every field type, French", locale = "fr", showBackground = true, heightDp = 2400)
@Preview(name = "Every field type, largest font", showBackground = true, heightDp = 3600, fontScale = 2f)
@Composable
private fun ContactScreenFieldsPreview() =
    Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts, savedTab = "p2", openingFile = "d1"))

@Preview(name = "Every field type, offline", showBackground = true, heightDp = 2400)
@Composable
private fun ContactScreenFieldsOfflinePreview() =
    Preview(
        ContactUiState(
            header = HeaderState.Loaded(previewHeader, staleSince = CONTACT_PREVIEW_NOW - 3_600_000),
            parts = previewParts.mapValues { (_, it) -> (it as PartState.Loaded).copy(staleSince = CONTACT_PREVIEW_NOW - 7_200_000) },
            savedTab = "p2",
        ),
    )

@Preview(name = "A picture full screen", showBackground = true)
@Composable
private fun ContactScreenPicturePreview() =
    Preview(
        ContactUiState(
            header = HeaderState.Loaded(previewHeader),
            parts = previewParts,
            savedTab = "p2",
            openedPicture = "https://example.com/p",
        ),
    )

@Preview(name = "Relationships", showBackground = true, heightDp = 1200)
@Composable
private fun ContactScreenRelationshipsPreview() =
    Preview(ContactUiState(header = HeaderState.Loaded(previewHeader), parts = previewParts, savedTab = ContactTab.RELATIONSHIPS))

@Preview(name = "Loading", showBackground = true)
@Composable
private fun ContactScreenLoadingPreview() = Preview(ContactUiState())

@Preview(name = "Failed", showBackground = true)
@Composable
private fun ContactScreenFailedPreview() = Preview(ContactUiState(header = HeaderState.Failed(AuthError.Unavailable)))

@Preview(name = "Not found", showBackground = true)
@Composable
private fun ContactScreenNotFoundPreview() = Preview(ContactUiState(header = HeaderState.NotFound))
