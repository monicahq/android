package com.monicahq.android.contact

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.monicahq.android.R
import com.monicahq.android.vault.VaultColour

// A page of the contact's own template, and the Relationships tab (FR-009, FR-010). The template
// decides the pages, sections and fields; the instance writes each value as the web shows it, so
// the app draws whatever it receives, whatever the field's type (research R3).

@Composable
internal fun TemplatePageView(
    page: TemplatePage,
    name: String,
) {
    if (page.sections.isEmpty()) {
        Card { EmptyLine(stringResource(R.string.contact_empty_page, name)) }
        return
    }
    page.sections.forEach { section ->
        Card {
            BlockHeader(R.drawable.ic_template, VaultColour.Slate, section.title)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            section.fields.forEachIndexed { index, field ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
                FieldView(field)
            }
        }
    }
}

/** A field: its label, then what [fieldDisplay] says to show. */
@Composable
private fun FieldView(field: FieldShown) {
    val display = fieldDisplay(field)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (display is FieldDisplay.Rows) Modifier else Modifier.semantics(mergeDescendants = true) {})
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(field.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when (display) {
            is FieldDisplay.Text -> Value(display.text)
            is FieldDisplay.File -> Value(display.name)
            is FieldDisplay.Rows -> display.rows.forEach { RowView(it) }
            FieldDisplay.Hidden -> Muted(stringResource(R.string.contact_hidden))
            FieldDisplay.NotRecorded -> Muted(stringResource(R.string.contact_not_recorded))
        }
    }
}

/** One row of a repeating field, as a sub-card holding its own fields. */
@Composable
private fun RowView(row: FieldRow) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp)),
    ) {
        row.fields.forEachIndexed { index, field ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            FieldView(field)
        }
    }
}

@Composable
private fun Value(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Every relationship, grouped by its type, each person opening their page unless partial. */
@Composable
internal fun RelationshipsTab(
    state: PartState,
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
                    links.forEach { PersonLine(it.other, it.other.role, actions.onContact) }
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
                            FieldShown("f1", "Nickname", "text", "Chan"),
                            FieldShown("f2", "Birthday", "date", "April 8, 1968"),
                            FieldShown("f3", "Gender", "hologram", "Man"),
                            FieldShown("f4", "Secret", "text", isHidden = true),
                            FieldShown("f5", "Pronouns", "text"),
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
                        "Contact",
                        listOf(
                            FieldShown(
                                "f6",
                                "Phone numbers",
                                "repeater",
                                rows =
                                    listOf(
                                        FieldRow(
                                            "r1",
                                            listOf(
                                                FieldShown("f7", "Number", "phone", "+1 570 555 0162 (Work)", reach = "+1 570 555 0162"),
                                            ),
                                        ),
                                        FieldRow("r2", listOf(FieldShown("f7", "Number", "phone", "+1 570 555 0199"))),
                                    ),
                            ),
                            FieldShown("f8", "Email", "email", "chandler@example.com", reach = "chandler@example.com"),
                            FieldShown("f9", "Address", "address", "90 Bedford Street\nApartment 19\nNew York, NY 10014"),
                            FieldShown("f10", "CV", "file", fileName = "chandler-cv.pdf"),
                        ),
                    ),
                ),
            ),
            TemplatePage("p3", "work", "Work", emptyList()),
        ),
    )
