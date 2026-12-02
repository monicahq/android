# Quickstart: People List

Use this guide to check the feature by hand. Automated coverage is the JVM tests listed in
[plan.md](plan.md).

## Prerequisites

- A Monica instance (local `../monica` or a test account) with one vault holding:
  - more than 50 people, a few of them favourites;
  - two partial contacts;
  - a contact with two email addresses;
  - a contact you never spoke with;
  - your own contact.
- A second vault, so you can try the switcher.
- An emulator or device with TalkBack, plus Accessibility Scanner installed.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # migration 3 → 4 and people_lists round trip
```

## Scenarios

1. **Open People.** Open a vault, then tap People in the bottom bar.
   - **Expect:** the count matches the web people screen. "Favourites (n)" comes first, then
     "Everybody else (m)". The second lines read "email · phone". Last spoke is on the right, "Not
     yet" for the contact you never spoke with, and nothing for your own contact, which has "You".
2. **Scroll.** Scroll to the end.
   - **Expect:** more people load near the bottom. Nobody appears twice, and the last person is the
     web's last.
3. **Search.** Type `pam`, then `zzz`, then clear the field.
   - **Expect:** only matches show with their count; then "Nothing matches"; then the whole list
     again.
4. **Filters.** Tap Favourites, then Partial contacts.
   - **Expect:** favourites without headers; the partial contacts with "Partial contact". The chip
     counts match the web's.
5. **Tabs.** Tap Dashboard, then People, then press Back.
   - **Expect:** the dashboard, then People, then the dashboard again.
6. **Switcher.** On People, switch to the second vault, then press Back.
   - **Expect:** People of the second vault, then its dashboard.
7. **Offline.** Open People and each chip online. Turn on airplane mode, relaunch, and open People.
   - **Expect:** the same lists and counts with "not up to date". Typing a search says "Searching
     needs a connection." Faces show initials.
8. **Refresh.** Turn airplane mode off and pull down.
   - **Expect:** the notice disappears and the list reloads.
9. **Inactive controls.** Tap statistics, "Sorted by name", a row, Add contact, Things and Knowledge.
   - **Expect:** nothing happens. TalkBack says "disabled" for each.
10. **Accessibility.** Use TalkBack on the whole screen, then set the largest font and display size,
    then switch to dark theme, then run Accessibility Scanner.
    - **Expect:** with TalkBack, the headings are read as headings, each row as one item, and the
      chips as selected or not. At the largest sizes, nothing overlaps and the chips scroll. In dark
      theme, the contrast passes. Accessibility Scanner reports no issue.
11. **French.** Switch the phone to French.
    - **Expect:** every text is in French, including "Tout le monde", "Favoris", "Contacts partiels"
      and "Dernier échange".
