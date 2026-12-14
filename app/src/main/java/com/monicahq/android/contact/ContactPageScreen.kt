/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.contact

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.monicahq.android.R
import com.monicahq.android.ui.theme.MonicaTheme
import com.monicahq.android.ui.theme.colours
import com.monicahq.android.vault.FaceCircle
import com.monicahq.android.vault.FaceShown
import com.monicahq.android.vault.VaultColour
import com.monicahq.android.vault.personInitials

// A page of the contact's own template, and the Relationships tab (FR-009, FR-010 of 009). The
// template decides the pages, sections and fields; each field is drawn by what [fieldDisplay] says,
// as the design "13 Contact tab" shows (specs/011-contact-template-pages). The design's purple type
// tags are annotations for its reader and are not drawn.

/** What a page's fields need from the screen besides the page itself. */
internal data class FieldContext(
    val pictures: Map<String, Avatar> = emptyMap(),
    /** The id of the file being downloaded: its row shows progress and takes no second tap. */
    val openingFile: String? = null,
    val actions: ContactActions = ContactActions(),
    /** Where focus goes back once a picture opened from this thumbnail closes, by content address. */
    val pictureFocus: (String) -> FocusRequester? = { null },
    /** The pages were read from the instance: each section's pencil is active (specs/016). */
    val canEdit: Boolean = false,
)

@Composable
internal fun TemplatePageView(
    page: TemplatePage,
    name: String,
    context: FieldContext = FieldContext(),
) {
    if (page.sections.isEmpty()) {
        Card { EmptyLine(stringResource(R.string.contact_empty_page, name)) }
        return
    }
    val editable =
        page.sections
            .filter { sectionIsEditable(it) }
            .map { it.id }
            .toSet()
    if (editable.isNotEmpty() && !context.canEdit) {
        Text(
            stringResource(R.string.section_edit_needs_connection),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    page.sections.forEach { section ->
        Card {
            BlockHeader(R.drawable.ic_template, VaultColour.Slate, section.title) {
                if (section.id in editable) EditSectionButton(section.title, context.canEdit) { context.actions.onEditSection(section.id) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            section.fields.forEachIndexed { index, field ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
                FieldView(field, context)
            }
        }
    }
}

/** The pencil of a section's heading; inactive while the page shows its copy (research R10). */
@Composable
private fun EditSectionButton(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.section_edit_open, title)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.semantics { contentDescription = description }) {
        Icon(painterResource(R.drawable.ic_edit), contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/** A field: a heading, help or divider on its own; any other its name (and label pill), then its value. */
@Composable
private fun FieldView(
    field: FieldShown,
    context: FieldContext,
) {
    when (val display = fieldDisplay(field)) {
        is FieldDisplay.Heading -> {
            Text(
                display.text,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).semantics { heading() },
            )
        }

        is FieldDisplay.Help -> {
            HelpLine(display.text)
        }

        FieldDisplay.Divider -> {
            // A thin line only: the separators around it already part the fields, TalkBack skips it.
            HorizontalDivider(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clearAndSetSemantics {},
                thickness = 2.dp,
                color = MaterialTheme.colorScheme.outline,
            )
        }

        else -> {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .fieldAction(display, context)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // A picture's name is read with its thumbnail, not as a stop of its own.
                Box(if (display is FieldDisplay.Picture) Modifier.clearAndSetSemantics {} else Modifier) { FieldName(field) }
                FieldValue(field, display, context)
            }
        }
    }
}

@Composable
private fun HelpLine(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(14.dp),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The field's name, and the label the person chose ("Mobile", "Home") as a pill. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldName(field: FieldShown) {
    // The pill goes under the name when both do not fit, so neither is ever cut.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        field.tag?.let { tag ->
            Text(
                tag,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

/**
 * What tapping a field does, if anything, as one TalkBack item: its name, label and value read
 * together, then the action ("Call +1 212 555 0198"). A field that does nothing is still one item.
 */
@Composable
private fun Modifier.fieldAction(
    display: FieldDisplay,
    context: FieldContext,
): Modifier {
    val actions = context.actions
    val action =
        when (display) {
            is FieldDisplay.Link -> {
                val label =
                    when (display.kind) {
                        LinkKind.Phone -> stringResource(R.string.contact_field_call, display.text)
                        LinkKind.Email -> stringResource(R.string.contact_field_write, display.text)
                        LinkKind.Url -> stringResource(R.string.contact_field_open_link, display.text)
                    }
                Modifier.clickable(onClickLabel = label, role = Role.Button) { actions.onOpenUri(display.kind, display.uri) }
            }

            is FieldDisplay.Address -> {
                val label = stringResource(R.string.contact_field_directions, display.lines.joinToString(", "))
                Modifier.clickable(onClickLabel = label, role = Role.Button) { actions.onOpenUri(null, display.uri) }
            }

            is FieldDisplay.Relation -> {
                val id = display.contactToOpen
                if (id == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    val label = stringResource(R.string.contact_field_open_contact, display.record.name)
                    Modifier.clickable(onClickLabel = label, role = Role.Button) { actions.onContact(id) }
                }
            }

            is FieldDisplay.File -> {
                if (display.file.contentUrl == null) {
                    // An older instance gives no address: nothing to open, so not a button.
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    val label = stringResource(R.string.contact_field_open_file, display.file.name)
                    val downloading = stringResource(R.string.contact_field_downloading)
                    val opening = context.openingFile == display.file.id
                    Modifier
                        .semantics {
                            if (opening) {
                                stateDescription = downloading
                                liveRegion = LiveRegionMode.Polite
                            }
                        }.clickable(enabled = context.openingFile == null, onClickLabel = label, role = Role.Button) {
                            actions.onOpenFile(display.file)
                        }
                }
            }

            // Rows and pictures act through their own parts.
            is FieldDisplay.Rows, is FieldDisplay.Picture -> {
                Modifier
            }

            else -> {
                Modifier.semantics(mergeDescendants = true) {}
            }
        }
    return then(action)
}

/** The value, drawn by type. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldValue(
    field: FieldShown,
    display: FieldDisplay,
    context: FieldContext,
) {
    when (display) {
        is FieldDisplay.Text -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Value(display.text, Modifier.weight(1f, fill = false))
                if (field.reminder != null) {
                    Icon(
                        painterResource(R.drawable.ic_reminder),
                        // The instance's sentence says what the reminder does; the short words when it has none.
                        contentDescription = field.reminder ?: stringResource(R.string.contact_field_reminder_set),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        is FieldDisplay.Paragraph -> {
            Value(display.text)
        }

        is FieldDisplay.YesNo -> {
            Text(
                stringResource(if (display.isYes) R.string.contact_field_yes else R.string.contact_field_no),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        is FieldDisplay.Link -> {
            val icon =
                when (display.kind) {
                    LinkKind.Phone -> R.drawable.ic_phone
                    LinkKind.Email -> R.drawable.ic_email
                    LinkKind.Url -> R.drawable.ic_link
                }
            ActionValue(icon) {
                Text(
                    display.text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        is FieldDisplay.Chips -> {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                display.choices.forEach { choice ->
                    Text(
                        choice,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier =
                            Modifier
                                .heightIn(min = 28.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        is FieldDisplay.Address -> {
            ActionValue(R.drawable.ic_place) { Value(display.lines.joinToString("\n")) }
        }

        is FieldDisplay.Relation -> {
            RelationValue(display)
        }

        is FieldDisplay.File -> {
            FileValue(display, opening = context.openingFile == display.file.id)
        }

        is FieldDisplay.Picture -> {
            Thumbnail(field.label, display.file, context)
        }

        is FieldDisplay.Rows -> {
            display.rows.forEach { RowView(it, context) }
        }

        FieldDisplay.Hidden -> {
            Muted(stringResource(R.string.contact_hidden))
        }

        FieldDisplay.NotRecorded -> {
            Muted(stringResource(R.string.contact_not_recorded))
        }

        // Drawn by FieldView without a name.
        is FieldDisplay.Heading, is FieldDisplay.Help, FieldDisplay.Divider -> {
            Unit
        }
    }
}

/** A value beside a round icon, as the design draws links and addresses; the row is at least 48 dp. */
@Composable
private fun ActionValue(
    icon: Int,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.weight(1f)) { content() }
        RoundIcon(icon)
    }
}

@Composable
private fun RoundIcon(icon: Int) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
    }
}

/** A linked person (their face) or record (a square icon), its name, what it is, and a chevron when it opens. */
@Composable
private fun RelationValue(display: FieldDisplay.Relation) {
    val record = display.record
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (record.kind == RecordKind.Contact) {
            val initials = record.initials ?: personInitials(record.name)
            // The name follows: the initials are not read.
            Box(Modifier.clearAndSetSemantics {}) {
                FaceCircle(
                    if (initials == null) FaceShown.Person else FaceShown.Initials(initials),
                    size = 36.dp,
                    colours = faceColour(record.avatarColour).colours(),
                )
            }
        } else {
            val colours = VaultColour.Slate.colours()
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(colours.tint), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_organization),
                    contentDescription = null,
                    tint = colours.initial,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                record.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val line = if (record.kind == RecordKind.Contact) stringResource(R.string.contact_field_record_contact) else record.entityType
            if (line != null) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (display.contactToOpen != null) Chevron()
    }
}

/** A document tile with the extension, the name, its kind and size, and a chevron. */
@Composable
private fun FileValue(
    display: FieldDisplay.File,
    opening: Boolean,
) {
    val context = LocalContext.current
    val file = display.file
    val size = file.size?.let { Formatter.formatShortFileSize(context, it) }
    val kind = display.extension
    val line =
        when {
            kind != null && size != null -> stringResource(R.string.contact_field_file_line, kind, size)
            else -> kind ?: size
        }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface,
            // Grows with the font; the line below already says the kind, so TalkBack skips the tile.
            modifier = Modifier.sizeIn(minWidth = 36.dp, minHeight = 42.dp).clearAndSetSemantics {},
        ) {
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 5.dp),
            ) {
                Text(
                    kind.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (line != null) {
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (opening) {
            // The row says "Downloading" itself.
            CircularProgressIndicator(Modifier.size(16.dp).clearAndSetSemantics {}, strokeWidth = 2.dp)
        } else if (file.contentUrl != null) {
            Chevron()
        }
    }
}

@Composable
private fun Chevron() {
    Icon(
        painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
    )
}

/** A square thumbnail a third of the width, as the design's grid; it opens the picture full screen. */
@Composable
private fun Thumbnail(
    name: String,
    file: FieldFile,
    context: FieldContext,
) {
    val url = file.contentUrl ?: return
    val picture = context.pictures[url]
    val image = remember(picture) { picture?.let { decode(it.bytes, THUMBNAIL_PIXELS) } }
    val label = stringResource(R.string.contact_field_open_photo, file.name)
    // A file name rarely says what a photo shows: the field's name comes first.
    val description = stringResource(R.string.contact_field_photo_description, name, file.name)
    val unavailable = stringResource(R.string.contact_field_photo_unavailable)
    val focus = context.pictureFocus(url)
    Box(
        modifier =
            Modifier
                .fillMaxWidth(fraction = 1f / 3)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .clickable(onClickLabel = label, role = Role.Button) { context.actions.onOpenPicture(url) }
                .semantics {
                    contentDescription = description
                    if (image == null) stateDescription = unavailable
                },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            // Said by the thumbnail's state.
            Text(
                unavailable,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(6.dp).clearAndSetSemantics {},
            )
        }
    }
}

/** The picture full screen on a dark background, with its name and a close button; back closes it too. */
@Composable
internal fun PictureViewer(
    file: FieldFile,
    picture: Avatar?,
    onClose: () -> Unit,
) {
    val image = remember(picture) { picture?.let { decode(it.bytes, FULL_PIXELS) } }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // A photo reads best on dark: the theme's dark colours, whatever the phone's setting.
        MonicaTheme(darkTheme = true) { ViewerContent(file, image, onClose) }
    }
}

@Composable
private fun ViewerContent(
    file: FieldFile,
    image: ImageBitmap?,
    onClose: () -> Unit,
) {
    val onDark = MaterialTheme.colorScheme.onBackground
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.contact_field_close_photo),
                    tint = onDark,
                )
            }
            Text(
                file.name,
                style = MaterialTheme.typography.titleMedium,
                color = onDark,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            if (image != null) {
                Image(image, contentDescription = file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                Text(stringResource(R.string.contact_field_photo_unavailable), color = onDark)
            }
        }
    }
}

/** One row of a repeating field, as a card: its first answer as title, the others in two columns. */
@Composable
private fun RowView(
    row: FieldRow,
    context: FieldContext,
) {
    val card = rowCard(row)
    val oneColumn = LocalDensity.current.fontScale >= LARGE_FONT
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        card.title?.let { title ->
            Box(Modifier.fieldAction(fieldDisplay(title), context)) {
                RowTitle(title, fieldDisplay(title), context)
            }
        }
        rowLines(card.others, oneColumn).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                line.forEach { answer ->
                    RowAnswer(answer, context, Modifier.weight(1f))
                }
                if (line.size == 1 && !oneColumn && !isWide(fieldDisplay(line.first()))) Box(Modifier.weight(1f))
            }
        }
    }
}

/** The title of a row card: a short value in strong text, else the value drawn as usual. */
@Composable
private fun RowTitle(
    field: FieldShown,
    display: FieldDisplay,
    context: FieldContext,
) {
    if (display is FieldDisplay.Text) {
        Text(display.text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FieldName(field)
            FieldValue(field, display, context)
        }
    }
}

@Composable
private fun RowAnswer(
    field: FieldShown,
    context: FieldContext,
    modifier: Modifier,
) {
    when (val display = fieldDisplay(field)) {
        is FieldDisplay.Heading, is FieldDisplay.Help, FieldDisplay.Divider -> {
            Box(modifier) { FieldView(field, context) }
        }

        else -> {
            Column(modifier.fieldAction(display, context), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FieldName(field)
                FieldValue(field, display, context)
            }
        }
    }
}

/** The answers of a row card, two by two; a long one (and every one at large font) takes a whole line. */
private fun rowLines(
    answers: List<FieldShown>,
    oneColumn: Boolean,
): List<List<FieldShown>> =
    buildList {
        var pending: FieldShown? = null
        answers.forEach { answer ->
            val wide = oneColumn || isWide(fieldDisplay(answer))
            when {
                wide -> {
                    pending?.let { add(listOf(it)) }
                    pending = null
                    add(listOf(answer))
                }

                pending == null -> {
                    pending = answer
                }

                else -> {
                    add(listOf(pending, answer))
                    pending = null
                }
            }
        }
        pending?.let { add(listOf(it)) }
    }

private fun isWide(display: FieldDisplay): Boolean =
    display !is FieldDisplay.Text && display !is FieldDisplay.YesNo && display !is FieldDisplay.NotRecorded &&
        display !is FieldDisplay.Hidden

@Composable
private fun Value(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** [bytes] as an image no larger than about [pixels] on its longest side, so a large photo does not fill memory. */
private fun decode(
    bytes: ByteArray,
    pixels: Int,
): ImageBitmap? =
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= pixels) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()

private const val THUMBNAIL_PIXELS = 360
private const val FULL_PIXELS = 2048

/** From this font scale, a row card's answers go one per line. */
private const val LARGE_FONT = 1.5f

/** Every relationship, grouped by its type, each person opening their page unless partial. */
@Composable
internal fun RelationshipsTab(
    state: PartState,
    photos: Map<String, Avatar>,
    actions: ContactActions,
) {
    val title = stringResource(R.string.contact_tab_relationships)
    Card {
        BlockHeader(R.drawable.ic_people, VaultColour.Plum, title) {
            InactiveButton(stringResource(R.string.contact_add), stringResource(R.string.contact_add_relationship))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        when (state) {
            PartState.Loading -> {
                BlockLoading(title)
            }

            is PartState.Failed -> {
                BlockFailed(title, state.error) { actions.onRetry(ContactPart.Relationships) }
            }

            is PartState.Loaded -> {
                val relationships = state.content as? ContactRelationships ?: return@Card
                if (relationships.links.isEmpty()) {
                    EmptyLine(stringResource(R.string.contact_no_relationships))
                    return@Card
                }
                relationshipGroups(relationships).forEach { (type, links) ->
                    GroupLabel(stringResource(R.string.contact_group_label, type, links.size))
                    links.forEach { PersonLine(it.other, it.other.role, photos, actions.onContact) }
                }
            }

            PartState.Unavailable -> {
                Unit
            }
        }
    }
}

// Preview data, shared with ContactScreen's previews.

internal val previewPages =
    ContactPages(
        listOf(
            TemplatePage(
                "p1",
                "general",
                "General",
                listOf(
                    PageSection(
                        "s1",
                        "Identity",
                        listOf(
                            FieldShown("f0", "Identity", "heading", holdsValue = false),
                            FieldShown("f1", "Nickname", "text", "Chan Chan Man"),
                            FieldShown(
                                "f2",
                                "Birthday",
                                "recurring_date",
                                "08/04/1968",
                                reminder = "You will be reminded on the day, every year, at 09:00 America/New_York.",
                            ),
                            FieldShown("f3", "Gender", "hologram", "Male"),
                            FieldShown("f4", "Has pets", "boolean", "Yes", isTrue = true),
                            FieldShown("f5", "Organ donor", "boolean"),
                            FieldShown(
                                "f6",
                                "Interests",
                                "multiselect",
                                "Jokes, Foosball",
                                choices = listOf("Jokes", "Foosball", "Baywatch", "Thanksgiving"),
                            ),
                            FieldShown("f7", "Notes", "textarea", "Met Monica at Thanksgiving, 1987.\nStill not a fan of Thanksgiving."),
                            FieldShown("f8", "Secret", "text", isHidden = true),
                            FieldShown("f9", "Pronouns", "text"),
                            FieldShown("f10", "Divider", "divider", holdsValue = false),
                        ),
                    ),
                ),
            ),
            TemplatePage(
                "p2",
                "ways-to-connect",
                "Ways to connect",
                listOf(
                    PageSection(
                        "s2",
                        "Ways to connect",
                        listOf(
                            FieldShown(
                                "f11",
                                "Help",
                                "help",
                                holdsValue = false,
                                helpText = "Tap a number to call, an address to get directions.",
                            ),
                            FieldShown("f12", "Phone", "phone", "+1 212 555 0198", tag = "Mobile", raw = "+12125550198"),
                            FieldShown(
                                "f13",
                                "Email",
                                "email",
                                "chandler.bing@example.com",
                                tag = "Personal",
                                raw = "chandler.bing@example.com",
                            ),
                            FieldShown("f14", "Website", "url", "chandlerbing.example.com", raw = "chandlerbing.example.com"),
                            FieldShown(
                                "f15",
                                "Address",
                                "address",
                                "15 Yemen Road, New York",
                                tag = "Home",
                                addressLines = listOf("15 Yemen Road", "Apartment 20", "New York, NY 10014", "United States"),
                            ),
                            FieldShown(
                                "f16",
                                "Partner",
                                "relation",
                                "Monica Geller",
                                record = LinkedRecord(RecordKind.Contact, "c2", "Monica Geller", "MG", "#c0392b"),
                            ),
                            FieldShown(
                                "f17",
                                "Employer",
                                "relation",
                                "Ad agency",
                                record = LinkedRecord(RecordKind.Entity, "e1", "Ad agency", entityType = "Organization"),
                            ),
                            FieldShown(
                                "f18",
                                "Lease",
                                "file",
                                file = FieldFile("d1", "apartment-20-lease.pdf", "application/pdf", 245_760, "https://example.com/c"),
                            ),
                            FieldShown(
                                "f19",
                                "Photo",
                                "image",
                                file = FieldFile("d2", "montauk.jpg", "image/jpeg", 1_024, "https://example.com/p"),
                            ),
                            FieldShown(
                                "f20",
                                "Vaccines",
                                "repeater",
                                rows =
                                    listOf(
                                        FieldRow(
                                            "r1",
                                            listOf(
                                                FieldShown("f21", "Vaccine", "text", "Flu"),
                                                FieldShown("f22", "Date", "date", "12/10/2026"),
                                                FieldShown("f23", "Dose", "number", "1"),
                                                FieldShown("f24", "Clinic", "text", "Westchester Medical"),
                                                FieldShown("f25", "Next dose", "text"),
                                            ),
                                        ),
                                    ),
                            ),
                        ),
                    ),
                ),
            ),
            TemplatePage("p3", "work", "Work", emptyList()),
        ),
    )
