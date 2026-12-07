# Quickstart: Open a Contact from the Vault Dashboard

## Prerequisites

- A Monica instance with a vault holding at least one favourite contact and contacts opened on the web
  (so Recently viewed is not empty), and a signed-in debug build.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

All pass; no test is added or changed (research R4).

## By hand (emulator or device)

1. Open the vault: tap a row of Favourite people → that contact's screen opens. Back → the dashboard,
   same folded cards and scroll. (US1, FR-001, FR-005)
2. Tap a row of Recently viewed → that contact opens. (US2, FR-002)
3. Tap a row twice quickly → one contact screen; one back returns to the dashboard. (FR-007)
4. Tap a Timeline or Needs your attention row → nothing happens. (FR-008)
5. Fold Favourite people → its rows are gone; unfold → they open contacts again.
6. Airplane mode, relaunch, open the vault (copy shown with the notice): tap a contact opened before →
   its copy shows; tap one never opened on this phone → the contact screen's connection message.
7. Delete a favourite on the web, then tap it in the app without refreshing → "cannot be found" with a
   way back.
8. Back online, open a contact from the dashboard, come back and pull to refresh → it is first in
   Recently viewed (once the instance's queue has run).

## Accessibility

- TalkBack: each row is one item, "Phoebe Buffay, Button"; "Chandler Bing, Yesterday, Button";
  double tap opens it. Timeline rows are not announced as buttons.
- Hardware keyboard / Switch Access: Tab reaches each person row with a visible focus; Enter opens it.
- Largest font and display size: rows grow, nothing overlaps, the whole row stays the target.
- Accessibility Scanner on the dashboard: no touch target or label issue.
- Run the `accessibility-reviewer` agent on the change.
