# Contract: The timeline screen

## Route

```kotlin
@Serializable
data class ContactTimelineDestination(val vaultId: String, val contactId: String, val contactName: String)
```

Pushed above `ContactDestination` from the Overview's "See the whole timeline" (now active, shown only
when `timeline.total > timeline.events.size`, as today). Back pops to the contact; the contact's
scroll position is kept by the back stack.

`ContactRoute` gains `onTimeline: (contactName: String) -> Unit`; `ContactActions` gains
`seeWholeTimeline`.

## Layout (top to bottom)

1. **Top bar**: Back (named "Back"), title "Timeline" with the contact's name under it (or
   "{name}'s timeline" when the bar is narrow). Refresh accessibility action on the list.
2. **Stale notice** (existing component) when shown from the copy: "Not up to date · since {date}".
3. **Filters row**: `FilterChip` "Period: {choice}" and `FilterChip` "Event type: {choice}", each
   selected when set; "Clear filters" text button when any is set. Event type chip inactive while its
   types are loading or unavailable.
4. **Count line**: "{period} · {n entries}" (e.g. "All · 42 entries", "2023 · 3 entries"), polite live
   region so a filter change is announced.
5. **List** (`LazyColumn`, inside `PullToRefreshBox`): for each section a heading row
   ("Upcoming" or the year, with ":count entry|:count entries"), then its life events, drawn with the
   Overview's `LifeEventRow` (made `internal`). End of list: a progress row while loading more, a
   "Try again" row after a failure, or "Connect to load the rest of the timeline" when shown from the
   copy with more to load.

## States

| State | Shows |
|---|---|
| Loading, no copy | centred progress, announced "Loading" |
| Loaded | as above |
| Loaded, stale | notice; further pages not asked; filter choice says "Filtering needs a connection" (snackbar) |
| Empty, no filter | "Nothing on {first name}’s timeline yet" + the web's line (`contact_no_timeline` family) |
| Empty, filtered | "Nothing matches" + the web's period line + "Clear filters" |
| Failed, no copy | the existing connection error with "Try again" |
| Contact not found | the contact screen's not-found message with "Back" |

## Sheets

`ModalBottomSheet`, title = the chip's name, list of `RadioButton` rows (whole row clickable,
`Role.RadioButton`, `selected` state, ≥ 48 dp):

- **Period**: All · n, Upcoming · n, Past · n, heading "Years", then each year · n.
- **Event type**: All event types, then per category a heading and its types.

Choosing closes the sheet and reloads from page 1; the same choice again closes it only.

## Strings (en / fr, from the web's `lang/en.json`, `lang/fr_FR.json` where it has them)

`timeline_title` Timeline / Chronologie · `timeline_period` Period / Période ·
`timeline_event_type` Event type / Type d’événement · `timeline_all` All / Tout ·
`timeline_all_event_types` All event types / Tous les types d’événement ·
`timeline_upcoming` Upcoming / À venir · `timeline_past` Past / Passé · `timeline_years` Years / Années ·
`timeline_clear_filters` Clear filters / Effacer les filtres ·
`timeline_empty_title` Nothing on %1$s’s timeline yet · `timeline_empty_line` (web line) ·
`timeline_nothing_matches` (reuse People's "Nothing matches") ·
`timeline_filter_needs_connection`, `timeline_more_needs_connection` (written in both languages) ·
`contact_timeline_entries` plural (existing). Exact French for missing ones is copied from
`lang/fr_FR.json` during implementation.

## Accessibility

Section headings `heading()`; each life event one merged node; chips read "Period, All, button";
radio rows read name, count, selected; the count line is a polite live region; end rows announce
"Loading more" / the error; Refresh as a custom action on the list; no colour-only state; all targets
≥ 48 dp; text wraps at 200 %.
