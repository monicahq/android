# Contract: the Preferences screen

## Layout (top to bottom, scrolling)

1. **Top bar**: menu button (opens the drawer, "Open the menu" as on Profile), title "Preferences".
2. **Offline notice** (`StaleNotice`) when showing the copy.
3. **Note** (R9): "These preferences apply to Monica on the web and to the emails it sends. This app
   follows your phone's language and formats."
4. **Language and formats** (heading). Five rows, each: title, current value on its own line (so a
   long one never squeezes the title at the largest font), description:
   - Language: "The language the application is shown in." → current label.
   - Time format: "How a time of day is written." → label ("24-hour").
   - Date format: "The order the parts of a date are written in." → option name and example
     ("Year first · 2026-12-21", or "Follow the language · …").
   - Number format: "The separators between the thousands and before the decimals." → option name
     and example.
   - Links: "What a link to a vault or a person is written with. Turning names off keeps the ones you
     have already saved working." → "Readable names" / "Identifiers".
   - Footer: the preview "It is :time on :date where you are, in :language."
   - When unavailable (R6): rows disabled, line "Update your Monica instance to change this here."
5. **Vaults** (heading, help button "Help about the list of vaults"): row "Show the list of vaults",
   "When this is off, you go straight to your default vault.", a switch.
6. **Time zone** (heading, help button "Help about the time zone"):
   - "Your time zone" caption, the zone id, ":offset · :clock now".
   - The sentence "Set to :place. Dates and reminders are written in :timezone." (or the fallback).
   - Search field "Search a city or a country", supporting text "Type a city, or a country to see its
     cities.", clear button "Clear the search".
   - Results below the field (not a popup), at most 8 as on the web: name ("Lisbon, Portugal"), zone
     id, clock, offset; the
     current one marked with a check and stated ("selected"); "No city by that name. Try the country
     instead." when nothing matches.
   - Button "Use my device".

## Choices

Each Language and formats row opens a modal bottom sheet titled like the web's menu ("Interface
language", "Time format", "Date format", "Number format", "Links"), listing radio options: label and
example (monospace hint as on the web) — date and number start with "Follow the language" and the
language's example; languages show label and region. Choosing saves and closes. The help buttons open
a dialog with the web's title and answer and an OK button.

## States

| State | Shows |
|---|---|
| Loading | progress, announced |
| Failed | connection error with Retry, as other screens |
| Ready online | everything enabled per `can*` |
| Ready copy (offline) | notice with date; every control disabled; a line "You need a connection to change this." |
| Sending (per section) | that section's controls disabled, a small progress in its heading row |
| Saved | snackbar with the web's confirmation (two lines), polite announcement |
| Refused / failed | message under the section, announced (assertive), previous value shown |
| Older instance | Language and formats + search disabled with the update line; Vaults and Use my device on |

## Accessibility

- Section titles are headings; rows are single focusable elements: "Date format, Year first ·
  2026-12-21, The order…, button"; the switch row is one toggleable element with its state (the
  offline reason is the visible line below, never in place of On/Off).
- Language names are marked with their own language, so TalkBack reads "Français" in French.
- Options in sheets: `selectableGroup`, each `RadioButton` row `Role.RadioButton`, selected state.
- Search results: each a button "Lisbon, Portugal, Europe/Lisbon, 13:05, +00:00", with
  "selected" for the current; result count announced politely as the query changes.
- 48 dp targets, contrast in light and dark (no alpha-faded text for disabled: use the theme's
  disabled colours that keep 4.5:1 for explanatory text), largest font wraps, no animation needed
  beyond the platform's sheet (which respects reduced motion).
- Confirmations and errors announced once (live regions), focus not stolen.

## Previews

Ready online (light, dark), offline copy, older instance, each sheet, search with results, search
with no result, refusal shown, help dialog — in English; one in French at largest font.
