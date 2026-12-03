package com.monicahq.android.contact

import android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit
import android.icu.text.RelativeDateTimeFormatter.Direction
import android.icu.text.RelativeDateTimeFormatter.RelativeUnit
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.monicahq.android.R
import com.monicahq.android.ui.relativeFormatter
import com.monicahq.android.vault.AttentionCategory
import com.monicahq.android.vault.DatePrecision
import com.monicahq.android.vault.VaultColour
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// The Overview tab: the web's Reminders, Immediate family, Groups and Timeline blocks, each loading,
// failing and retrying on its own (FR-005 to FR-008, FR-013).

@Composable
internal fun Overview(
    uiState: ContactUiState,
    name: String,
    actions: ContactActions,
    now: Long,
) {
    RemindersBlock(uiState.part(ContactPart.Reminders), uiState.reminderFilter, uiState.canAddReminder, name, actions, now)
    FamilyBlock(uiState.part(ContactPart.Relationships), actions)
    // Groups switched off on the instance: the block is left out.
    if (uiState.part(ContactPart.Groups) != PartState.Unavailable) GroupsBlock(uiState.part(ContactPart.Groups), actions)
    TimelineBlock(uiState.part(ContactPart.Timeline), actions)
}

/** The Reminders block's Add, opening the sheet; the focus comes back here when it closes. */
@Composable
private fun AddButton(
    label: String,
    /** What it adds, said in full: "Add a reminder" rather than "Add". */
    description: String,
    actions: ContactActions,
) {
    val focus = actions.addReminderFocus?.let { Modifier.focusRequester(it) } ?: Modifier
    OutlinedButton(
        onClick = actions.onAddReminder,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier =
            focus
                .padding(end = 8.dp)
                .heightIn(min = 48.dp)
                .semantics { contentDescription = description },
    ) {
        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(14.dp))
        // The button says [description] instead.
        Text(label, modifier = Modifier.padding(start = 4.dp).clearAndSetSemantics {})
    }
}

/** What every block does while loading or failed; [content] draws it once loaded. */
@Composable
private inline fun <reified T : ContactPartContent> BlockBody(
    state: PartState,
    title: String,
    part: ContactPart,
    actions: ContactActions,
    content: @Composable (T) -> Unit,
) {
    when (state) {
        PartState.Loading -> BlockLoading(title)
        is PartState.Failed -> BlockFailed(title, state.error) { actions.onRetry(part) }
        is PartState.Loaded -> (state.content as? T)?.let { content(it) }
        PartState.Unavailable -> Unit
    }
}

// Reminders

@Composable
private fun RemindersBlock(
    state: PartState,
    filter: ReminderFilter,
    canAdd: Boolean,
    name: String,
    actions: ContactActions,
    now: Long,
) {
    val title = stringResource(R.string.contact_reminders)
    Card {
        BlockHeader(R.drawable.ic_reminder, VaultColour.Amber, title) {
            // The one write of the contact screen turned on (specs/010-contact-reminder-add); none on an archived contact.
            if (canAdd) AddButton(stringResource(R.string.contact_add), stringResource(R.string.contact_add_reminder), actions)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BlockBody<ContactReminders>(state, title, ContactPart.Reminders, actions) { reminders ->
            if (reminders.dates.isEmpty()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.contact_no_reminders, name),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stringResource(R.string.contact_no_reminders_line),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@BlockBody
            }
            ReminderChips(reminderCounts(reminders.dates), filter, actions.onReminderFilter)
            val shown = remindersShown(reminders.dates, filter)
            if (shown.isEmpty()) {
                EmptyLine(
                    stringResource(
                        when (filter) {
                            ReminderFilter.Overdue -> R.string.contact_nothing_overdue
                            ReminderFilter.Today -> R.string.contact_nothing_today
                            ReminderFilter.All, ReminderFilter.Upcoming -> R.string.contact_nothing_upcoming
                        },
                    ),
                )
            }
            shown.forEachIndexed { index, date ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
                ReminderRow(date, now)
            }
        }
    }
}

@Composable
private fun ReminderChips(
    counts: Map<ReminderFilter, Int>,
    selected: ReminderFilter,
    onFilter: (ReminderFilter) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReminderFilter.entries.forEach { filter ->
            val isSelected = filter == selected
            val count = counts[filter] ?: 0
            val name = stringResource(filter.label())
            val spoken =
                stringResource(R.string.contact_tab_with_count, name, pluralStringResource(R.plurals.contact_reminder_count, count, count))
            FilterChip(
                selected = isSelected,
                onClick = { onFilter(filter) },
                label = {
                    Row(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                        Text(count.toString(), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
                    }
                },
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp),
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        labelColor = MaterialTheme.colorScheme.onBackground,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                border =
                    FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        }
    }
}

private fun ReminderFilter.label(): Int =
    when (this) {
        ReminderFilter.All -> R.string.contact_filter_all
        ReminderFilter.Overdue -> R.string.contact_filter_overdue
        ReminderFilter.Today -> R.string.contact_filter_today
        ReminderFilter.Upcoming -> R.string.contact_filter_upcoming
    }

@Composable
private fun ReminderRow(
    date: ReminderDate,
    now: Long,
) {
    val overdue = date.category == AttentionCategory.Overdue
    val whenText = stringResource(R.string.contact_reminder_when, dateText(date.date), dayText(date.date, now))
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(date.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(whenText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                date.cadence?.let {
                    Text(
                        cadenceText(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Said in words, never by colour alone.
            if (overdue) WordBadge(stringResource(R.string.contact_overdue), strong = true)
        }
        if (overdue && date.canAnswer) {
            // Answering writes: shown, inactive (FR-011).
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val remembered = stringResource(R.string.contact_i_remembered_for, date.name)
                val forgot = stringResource(R.string.contact_i_forgot_for, date.name)
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remembered },
                ) {
                    Text(stringResource(R.string.contact_i_remembered), modifier = Modifier.clearAndSetSemantics {})
                }
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = forgot },
                ) {
                    Text(stringResource(R.string.contact_i_forgot), modifier = Modifier.clearAndSetSemantics {})
                }
            }
        }
    }
}

/** "today", "yesterday", "in 5 days", in the phone's language. */
@Composable
private fun dayText(
    iso: String,
    now: Long,
): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return ""
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(today, date)
    val formatter = relativeFormatter()
    return when {
        days == 0L -> formatter.format(Direction.THIS, AbsoluteUnit.DAY)
        days == -1L -> formatter.format(Direction.LAST, AbsoluteUnit.DAY)
        days == 1L -> formatter.format(Direction.NEXT, AbsoluteUnit.DAY)
        days < 0 -> formatter.format(-days.toDouble(), Direction.LAST, RelativeUnit.DAYS)
        else -> formatter.format(days.toDouble(), Direction.NEXT, RelativeUnit.DAYS)
    }
}

@Composable
private fun cadenceText(cadence: Cadence): String {
    val every = cadence.interval
    // Every 1 week reads "Weekly": its own string, so no language's plural rules have to cover it.
    return when (cadence.kind) {
        CadenceKind.Once -> {
            stringResource(R.string.contact_once)
        }

        CadenceKind.Weekly -> {
            if (every ==
                1
            ) {
                stringResource(R.string.contact_weekly)
            } else {
                pluralStringResource(R.plurals.contact_every_week, every, every)
            }
        }

        CadenceKind.Monthly -> {
            if (every ==
                1
            ) {
                stringResource(R.string.contact_monthly)
            } else {
                pluralStringResource(R.plurals.contact_every_month, every, every)
            }
        }

        CadenceKind.Yearly -> {
            if (every ==
                1
            ) {
                stringResource(R.string.contact_yearly)
            } else {
                pluralStringResource(R.plurals.contact_every_year, every, every)
            }
        }
    }
}

// Immediate family

@Composable
private fun FamilyBlock(
    state: PartState,
    actions: ContactActions,
) {
    val title = stringResource(R.string.contact_immediate_family)
    Card {
        BlockHeader(R.drawable.ic_family, VaultColour.Plum, title) {
            InactiveButton(stringResource(R.string.contact_add), stringResource(R.string.contact_add_family))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BlockBody<ContactRelationships>(state, title, ContactPart.Relationships, actions) { relationships ->
            val family = immediateFamily(relationships)
            if (family.isEmpty) {
                EmptyLine(stringResource(R.string.contact_no_family))
                return@BlockBody
            }
            FamilyGroup(R.string.contact_parents, family.parents, actions.onContact)
            FamilyGroup(R.string.contact_children, family.children, actions.onContact)
            FamilyGroup(R.string.contact_current_partner, family.partners, actions.onContact)
        }
    }
}

@Composable
private fun FamilyGroup(
    label: Int,
    people: List<LinkedPerson>,
    onContact: (String) -> Unit,
) {
    if (people.isEmpty()) return
    GroupLabel(stringResource(R.string.contact_group_label, stringResource(label), people.size))
    people.forEach { PersonLine(it, null, onContact) }
}

@Composable
internal fun GroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp).semantics { heading() },
    )
}

// Groups

@Composable
private fun GroupsBlock(
    state: PartState,
    actions: ContactActions,
) {
    val title = stringResource(R.string.contact_groups)
    Card {
        BlockHeader(R.drawable.ic_group, VaultColour.Teal, title) { InactiveButton(stringResource(R.string.contact_add_to_group)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BlockBody<ContactGroups>(state, title, ContactPart.Groups, actions) { groups ->
            if (groups.memberships.isEmpty()) {
                EmptyLine(stringResource(R.string.contact_no_groups))
                return@BlockBody
            }
            groups.memberships.forEachIndexed { index, membership ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MembershipRow(membership)
            }
        }
    }
}

@Composable
private fun MembershipRow(membership: Membership) {
    val span =
        when (val it = membershipSpan(membership)) {
            is MembershipSpan.Since -> stringResource(R.string.contact_since, dateText(it.date))
            is MembershipSpan.Between -> stringResource(R.string.contact_between, dateText(it.from), dateText(it.to))
            is MembershipSpan.Until -> stringResource(R.string.contact_until, dateText(it.date))
            MembershipSpan.None -> null
        }
    val line =
        listOfNotNull(membership.role, span).joinToString(stringResource(R.string.dashboard_vault_details_separator)).takeIf {
            it.isNotEmpty()
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics(mergeDescendants = true) {
                }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(membership.groupName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!membership.isCurrent) WordBadge(stringResource(R.string.contact_left))
    }
}

// Timeline

@Composable
private fun TimelineBlock(
    state: PartState,
    actions: ContactActions,
) {
    val title = stringResource(R.string.contact_timeline)
    Card {
        BlockHeader(R.drawable.ic_timeline, VaultColour.Blue, title) { InactiveButton(stringResource(R.string.contact_life_event)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BlockBody<ContactTimeline>(state, title, ContactPart.Timeline, actions) { timeline ->
            if (timeline.events.isEmpty()) {
                EmptyLine(stringResource(R.string.contact_no_timeline))
                return@BlockBody
            }
            timelineYears(timeline.events).forEach { year ->
                YearHeader(year)
                year.events.forEach { LifeEventRow(it) }
            }
            if (timeline.total > timeline.events.size) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Leads to a screen that does not exist yet: shown, inactive.
                TextButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.contact_see_whole_timeline))
                    Icon(
                        painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        modifier = Modifier.padding(start = 6.dp).size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun YearHeader(year: TimelineYear) {
    val entries = pluralStringResource(R.plurals.contact_timeline_entries, year.events.size, year.events.size)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(year.year.toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(entries, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LifeEventRow(event: LifeEventShown) {
    val with =
        event.participants
            .takeIf { it.isNotEmpty() }
            ?.let { stringResource(R.string.contact_with, it.joinToString(stringResource(R.string.dashboard_list_separator))) }
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_life_event),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 3.dp).size(16.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(event.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            val line = listOfNotNull(dateText(event.happenedOn, event.precision), event.location)
            Text(
                line.joinToString(stringResource(R.string.dashboard_vault_details_separator)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            event.narrative?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
            if (with != null) {
                FlowRow { Text(with, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

// Preview data, shared with ContactScreen's previews.

internal val previewReminders =
    ContactReminders(
        listOf(
            ReminderDate(
                "o1",
                "Call about the flat",
                "2026-12-01",
                AttentionCategory.Overdue,
                Cadence(CadenceKind.Monthly),
                canAnswer = true,
            ),
            ReminderDate("o2", "Chandler's birthday", "2026-12-03", AttentionCategory.Today, Cadence(CadenceKind.Yearly)),
            ReminderDate("o3", "Send the photos", "2026-12-08", AttentionCategory.Upcoming, Cadence(CadenceKind.Weekly, 3)),
            ReminderDate("o4", "Dinner at Monica's", "2026-12-20", AttentionCategory.Upcoming, Cadence(CadenceKind.Once)),
        ),
    )

internal val previewRelationships =
    ContactRelationships(
        "c1",
        listOf(
            Link("l1", "Parent", Behaviour.Parentage, true, false, LinkedPerson("p1", "Helena Bing", "parent")),
            Link("l2", "Parent", Behaviour.Parentage, true, false, LinkedPerson("p2", "Charles Bing", "parent")),
            Link("l3", "Parent", Behaviour.Parentage, true, true, LinkedPerson("p3", "Erica Bing", "child")),
            Link("l4", "Parent", Behaviour.Parentage, true, true, LinkedPerson("p4", "Jack Bing", "child", isPartial = true)),
            Link("l5", "Spouse", Behaviour.Romantic, true, true, LinkedPerson("p5", "Monica Geller", "spouse")),
            Link("l6", "Friend", Behaviour.Other, true, true, LinkedPerson("p6", "Joey Tribbiani", "friend")),
        ),
        total = 6,
    )

internal val previewGroups =
    ContactGroups(
        listOf(
            Membership("m1", "Central Perk regulars", joinedOn = "1994-09-22"),
            Membership("m2", "Apartment 20", role = "Tenant", joinedOn = "1999-11-04", leftOn = "2004-05-06", isCurrent = false),
        ),
    )

internal val previewTimeline =
    ContactTimeline(
        listOf(
            LifeEventShown("e1", "Moved to Westchester", "2004-05-06", DatePrecision.Day, "Westchester", null, listOf("Monica Geller")),
            LifeEventShown(
                "e2",
                "Wedding",
                "2001-05-17",
                DatePrecision.Day,
                "New York",
                "A small ceremony with friends.",
                listOf("Monica Geller"),
            ),
            LifeEventShown("e3", "Moved in with Monica", "2000-01-01", DatePrecision.Month),
        ),
        total = 12,
    )
