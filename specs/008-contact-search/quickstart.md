# Quickstart: Contact Search

Use this guide to check the feature by hand. The automated coverage is the JVM tests listed in
[plan.md](plan.md).

## Prerequisites

- A Monica instance with its search engine running (local `../monica` or a test account), and:
  - vault "Work" with more than 25 people. Dwight Schrute has the employer "Schrute Farms", Pam
    Beesly has an email, and one contact is archived;
  - vault "Family" holding a person absent from "Work", such as "Zoé Martin" (accented);
  - the web Search page open next to the phone, to compare results.
- An emulator or device with TalkBack, plus Accessibility Scanner installed.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

No device test: nothing new touches the Keystore or SQLCipher.

## Scenarios

1. **Open.** On "Work"'s dashboard, tap Search.
   - **Expect:** the field is focused with the keyboard up, "This vault" is chosen, and "Nothing
     searched yet" shows. Back returns to the dashboard.
2. **Find by a detail.** Type `farms`.
   - **Expect:** after a short pause, "1 result for “farms” in this vault". Dwight shows with
     "Employer · Schrute Farms", and "Farms" is highlighted. The web gives the same result.
3. **Too short.** Clear the field and type `d`.
   - **Expect:** "Type at least two letters or digits to search." No request is sent (check the
     instance's log or the network inspector).
4. **Paging.** Search a common letter pair (e.g. `an`) that finds more than 25 people, then scroll.
   - **Expect:** more people load near the end, nobody is shown twice, and the order matches the
     web's.
5. **Nothing found.** Search `zzzz`.
   - **Expect:** "Nothing matches “zzzz”" and "Try another spelling, or search every vault."
6. **Every vault.** Search `zoe`, then choose "Every vault".
   - **Expect:** nothing in this vault, then Zoé Martin with a "Family" badge and the count "in every
     vault". With `zzzz`, the hint becomes "Try another spelling or a shorter word."
7. **Archived.** Search the archived contact's name.
   - **Expect:** an "Archived" badge.
8. **Offline.** Open People on "Work" once online, then turn on airplane mode and search `pam`, then
   `farms`.
   - **Expect:** for `pam`, Pam shows under the offline notice with the copy's date. For `farms`,
     "Nobody kept on this phone matches “farms”." Then turn airplane mode off and tap Try again:
     Dwight shows and the notice is gone.
9. **Offline without a copy.** Sign out, sign in again, open a vault's dashboard without opening
   People, go offline, and search.
   - **Expect:** "Searching needs a connection." with Try again.
10. **Search engine down.** Stop the instance's search engine (e.g. Meilisearch/Typesense container)
    and search.
    - **Expect:** "Search is unavailable right now" and its explanation, not "Nothing matches".
11. **Keep the search.** Rotate the phone, then turn on "Don't keep activities" in the developer
    options, leave the app and come back.
    - **Expect:** the text and scope are still there, and the results come back.

## Accessibility (docs/accessibility.md)

- TalkBack: the field is announced "Search for" with its hint, and the help line is read. The scope
  is read as one of two options with its state. Each row is read as one item: name, "Archived", the
  vault, and where the words were found. The count line and each state are announced when they
  change.
- Largest font size and display size: nothing is cut off, and the field and scope row wrap.
- Dark theme: the highlighted words keep 4.5:1 contrast.
- French: every text is translated, and the curly quotes are right.
- Accessibility Scanner on each state: no issue.
