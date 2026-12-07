# Contract: Edit screen, navigation and semantics

## Route

```kotlin
@Serializable data class ContactEditDestination(val vaultId: String, val contactId: String)
@Serializable data class PeopleDestination(val vaultId: String, val deletedName: String? = null)  // new optional argument
```

| From | Event | Navigation |
|---|---|---|
| Contact screen | Edit tapped (`ContactActions.onEdit`) | `navigate(ContactEditDestination(v, c))`, guarded by `ifOnTop` |
| Edit screen | `closed` | `popBackStack()` |
| Edit screen | `edited` | `previousBackStackEntry.savedStateHandle["contact_edited"] = true` before closing, and at once for photo/partial/template |
| Contact screen | `contact_edited` seen | `ContactViewModel.edited()`, flag cleared |
| Edit screen | `deleted = name` | `showVault(v)` then `navigate(PeopleDestination(v, deletedName = name))` |

## Sections, in order

1. Header: title "Edit contact" (heading), "What the template does not decide about :name.", stale notice when from the copy.
2. **Photo** (heading): face 72 dp, explanation, "Choose a photo", "Take a photo", "Remove the photo" (when a photo), progress, message.
3. **Change the name** (heading): seven labelled fields (Nickname with help "What they are actually called.", "Name before marriage"), optional note on other ways, Cancel and "Save the name".
4. **Template** (heading, when shown): "Template used for :name", current name (+ "Version :number"), the list (radio semantics, current checked), "Read more"/"Show less" with five consequences, preview card with "Change template" and Cancel.
5. **Keep :name as a partial contact** (heading, when full): lead, three lines, "Make a partial contact" (inactive with reason).
6. **Delete contact** (heading): explanation or refusal, "Delete the contact" (error colour plus the word "Delete"; inactive with reason).

## Dialogs

| Dialog | Title | Body | Confirm | Dismiss |
|---|---|---|---|---|
| Discard | "Discard your changes?" (new) | — | "Discard" | "Keep editing" |
| Remove photo | "Remove the photo of :name?" | "They are drawn as their initials again." | "Remove the photo" | "Cancel" |
| Make partial | "Make :name a partial contact?" | web body + optional "no relationship" line | "Make a partial contact" | "Cancel" |
| Delete | "Delete :name?" | "Their relationships, reminders and life events go with them to the trash of this vault, where they wait 30 days and can be restored." | "Delete the contact" | "Cancel" |

## Semantics

- Each section title is a heading; fields use `OutlinedTextField` labels; an error sets `isError` and
  `error` semantics and is announced; the first field in error takes focus after a refused save.
- Inactive buttons are focusable and read with their reason (`stateDescription` or a merged reason
  text), as the web's `aria-describedby`.
- Progress in a section is announced (live region polite) and the action's button shows it.
