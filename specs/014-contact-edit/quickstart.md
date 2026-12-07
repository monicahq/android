# Quickstart: Edit and Delete a Contact

## Prerequisites

A Monica instance with a signed-in debug build, a vault with: a full contact with a photo, a full
contact without one, the Me contact, an archived contact, a contact with no relationship, and at least
two active contact templates (one with two published versions).

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

## By hand

| # | Story | Steps | Expected |
|---|---|---|---|
| 1 | US1 | Contact → Edit; change last name; Save the name | Contact screen shows the new name; web agrees |
| 2 | US1 | Edit; type a 60-character prefix; save | Instance's message under Prefix; text kept |
| 3 | US1 | Edit; change a field; back | "Discard your changes?"; Keep editing keeps it |
| 4 | US1 | Airplane mode; Edit; change; save | "cannot be reached", text kept |
| 5 | US2 | Edit a test contact; Delete the contact; confirm | People opens without them, message shown; back → dashboard |
| 6 | US2 | Edit the Me contact | Delete inactive with the web's sentence |
| 7 | US3 | Choose a photo (< 5 MB) | Face updates here, on the contact screen, in People after refresh |
| 8 | US3 | Choose a > 5 MB photo | "The photo must be under 5 MB.", nothing sent |
| 9 | US3 | Take a photo with the camera | Uploaded; the camera file is gone from the cache |
| 10 | US3 | Remove the photo; confirm | Initials back |
| 11 | US4 | Make a partial contact; confirm | "Partial contact" badge; section gone |
| 12 | US4 | Edit an archived contact | Button inactive with the web's sentence |
| 13 | US5 | Choose another template | Preview groups shown; Change template → new tabs on the contact screen |
| 14 | US5 | Account with one template | Template section absent |

## Accessibility

TalkBack through every section and dialog; an error announced and focused; inactive buttons read
with their reason; largest font and display size; dark theme; keyboard (Tab, Enter) and Switch Access;
Accessibility Scanner; `accessibility-reviewer` agent.
