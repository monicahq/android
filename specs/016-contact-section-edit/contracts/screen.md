# Contract: Screens

## Pencil in a section header (ContactPageScreen.kt)

- `BlockHeader(…) { EditSectionButton(...) }` on each section of a template tab whose draft would
  hold at least one editable field (`sectionIsEditable(section)`, pure, tested).
- `IconButton` 48 × 48 dp, pencil icon (`R.drawable.ic_edit`, new vector), `contentDescription` =
  "Edit %s" (section title).
- Active only when the pages part is `Loaded` with `staleSince == null`. Inactive otherwise; the stale
  notice of the contact screen then adds "Editing needs a connection."
- Tap → `ContactActions.onEditSection(sectionId)` → navigate to
  `ContactSectionEditDestination(vaultId, contactId, sectionId)` (`entry.ifOnTop`).

## Route

```kotlin
@Serializable data class ContactSectionEditDestination(val vaultId: String, val contactId: String, val sectionId: String)
```

`dialog<ContactSectionEditDestination>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false,
decorFitsSystemWindows = false))` in `SignedInApp.kt`. On `saved` or on closing a `gone` editor:
`previousBackStackEntry.savedStateHandle[CONTACT_EDITED] = true`, then `popBackStack()`.

## Editor (SectionEditScreen.kt, stateless)

```text
Scaffold
├── TopAppBar
│   ├── navigationIcon: Close (contentDescription "Close")           → onClose
│   ├── title: "Edit %s" (heading)
│   └── action: TextButton "Save" (inactive while saving; progress in its place)  → onSave
└── LazyColumn (imePadding, scroll to focused field)
    ├── section error notice (role: alert, live region polite)
    └── one item per DraftItem, in template order:
        ├── Layout: heading (heading semantics), help (info icon decorative), divider (hidden)
        ├── ReadOnly: name, current value, reason line ("Hidden", "Edit this field on the web for now.")
        └── Editable: input of its kind (spec table "Inputs by type"); label = field name, " (required)"
            suffix when required; supportingText = help text, bounds, or error; isError when error
```

Dialogs: discard ("Discard changes?" – "Keep editing" / "Discard"), date picker, time picker,
country search, record search, "This section no longer exists" (OK).

## Accessibility contract

- Every input labelled by its field's name; error text in `supportingText` and announced
  (`error(…)` semantics); first error focused (`FocusRequester` per field path).
- Radio group and chips group: `selectableGroup()` with the field name as heading of the group.
- Yes/No segmented buttons: role RadioButton, state selected.
- Row card: "Row %1$d of %2$s", remove button "Remove row %1$d"; after removal a polite announcement.
- 48 dp targets; light and dark; largest font: inputs and rows stack, nothing cut.

## Strings (EN, FR, from Monica's `lang/*.json` where present)

Edit %s · Save · Close · Cancel · Discard changes? · Keep editing · Discard · (required) ·
I do not know the year · Remind me · Every · Once · week(s) · month(s) · year(s) · At · Add a row ·
Remove row %d · Add a choice · Add · Change · Clear · Replace · Remove · Choose a country ·
Search · No results · Hours · Minutes · Not answered · Yes · No · Editing needs a connection. ·
Edit this field on the web for now. · This section no longer exists. · Uploads are unavailable on this
account for now. · validation messages (required, number, between, email, url, file size, file kind,
rows).
