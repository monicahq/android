# Contract: Knowledge and note screens

Stateless composables drawing their `UiState`, with previews of every state in light and dark.
Wording is the web's (`lang/en.json`, `lang/fr_FR.json`) unless marked *app*; French in brackets.

## Navigation

- `VaultNavigationBar(current, onDashboard, onPeople, onKnowledge)`: Knowledge is a `Place`, selected
  on `KnowledgeDestination` and `NoteDestination`. Things and Add contact stay disabled.
- Dashboard → Knowledge: push `KnowledgeDestination(vaultId)`.
- People → Knowledge: pop People, push Knowledge. Knowledge → People: pop Knowledge, push People.
- Knowledge → Dashboard: pop to `VaultDestination`.
- Contact page → Knowledge: `showVault(vaultId)`, push Knowledge.
- Knowledge → note: push `NoteDestination(vaultId, noteId, title)`. Back (top bar and system) returns.
- Note → Dashboard / People: as from Knowledge, the note leaving with it.
- Switcher on Knowledge → another vault: its dashboard, then its Knowledge.

## Knowledge screen (one `LazyColumn`, `PullToRefreshBox`)

Top bar: `VaultTopBar` (vault name and switcher, account button), as People.

1. `StaleNotice(staleSince)` when shown from the copy.
2. Heading **Knowledge** (Connaissances); under it the summary
   `knowledge_summary` = "%1$s, %2$s, %3$s" (":folders, :notes, :lists") built from plurals
   `knowledge_folders` ("%d folder" / "%d folders"; "%d dossier" / "%d dossiers"), `knowledge_notes`
   ("%d note" / "%d notes"), `knowledge_lists` ("%d list" / "%d lists"; "%d liste" / "%d listes").
3. Per folder: its name (heading), its count `knowledge_folder_count` ("%d note or list" /
   "%d notes and lists"; "%d note ou liste" / "%d notes et listes"), then its documents, or
   "Nothing in this folder yet." (Rien dans ce dossier pour l’instant.).
4. Note row (`ListItem`, clickable, role Button, ≥ 48 dp): decorative note icon, title (wraps),
   supporting "Note · Edited 2 days ago" (`knowledge_note` "Note", `knowledge_edited` "Edited %s" /
   "Modifié %s"); no date when unknown. One TalkBack element; exact moment in its state description.
5. List row (not clickable, content at reduced alpha with text contrast still ≥ 4.5:1): decorative
   list icon, title, supporting "List · Not in the app yet" (`knowledge_list` "List" / "Liste";
   *app* `knowledge_not_in_app` "Not in the app yet" / "Pas encore dans l'app"). One element.
6. No folder: heading "Nothing in Knowledge yet" (Rien dans les Connaissances pour l’instant) and
   "Knowledge is for everything you want to remember that is not a person or a possession: the paint
   colours in the kitchen, the books you have read, the plan for a trip." (French from the web).
7. Loading: progress with "Loading Knowledge" (*app*, "Chargement des Connaissances"), announced.
8. Failed with no copy: the error message (shared `AuthError` text) and **Try again**, announced.
9. Refresh failed with something shown: a snackbar with the message, announced; content stays.

## Note screen (`LazyColumn` in a `SelectionContainer`, `PullToRefreshBox`)

Top bar: `TopAppBar` with Back ("Back to Knowledge", *app*, "Retour aux Connaissances") and no title
(the title is in the content, as a heading). Bottom: `VaultNavigationBar(Knowledge)`.

1. `StaleNotice` when from the copy.
2. Title (headline, heading), then "Note · {folder} · Edited 2 days ago".
3. Blocks:
   - Heading: sizes from `headlineSmall` (1) down to `titleSmall` (4–6), heading semantics.
   - Paragraph: `bodyLarge`; spans bold, italic, monospace on surface variant, strikethrough; links
     underlined in `primary`, `LinkAnnotation.Url` (opens the browser).
   - List item: indent 16 dp per depth; "•", "n.", or a task box icon (decorative) with the text
     prefixed for TalkBack by "Done" / "Not done" (*app*, "Terminé" / "Pas terminé").
   - Quote: start border 4 dp in `outlineVariant`, indent per depth.
   - Code: monospace, surface variant background, horizontal scroll, lines kept.
   - Rule: `HorizontalDivider`, hidden from TalkBack.
   - Table row: cells side by side with equal weight, wrapping; header row bold; read as one element
     "header: cell, header: cell".
4. Empty body: "This note is empty." (*app*, "Cette note est vide.").
5. Loading: the row's title, then progress, announced.
6. Failed (offline never read, or other error): the message and **Try again**.
7. Not found: "This note no longer exists." (*app*, "Cette note n'existe plus."), announced, with
   **Go back**.

## Accessibility (both)

Headings as above; rows read whole; nothing told by colour alone; live regions for loading, errors,
stale notice and not found; touch targets ≥ 48 dp; text at 200% wraps (code blocks scroll); link and
dimmed text contrast checked in light and dark; Refresh also reachable without the gesture (TalkBack
custom action on the list, as People).
