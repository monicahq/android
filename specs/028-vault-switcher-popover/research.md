# Research: Vault switcher popover

## R1. How wide, how placed

- **Decision**: width = min(screen width − 2 × 16dp, 560dp); the card is centred horizontally; its top
  is the bottom edge of the top bar (the popup anchor, unchanged).
- **Rationale**: the spec asks for "almost full width" with equal margins; the name sits in the middle
  of the bar, so centring is equivalent to "under the name" and stays symmetric in RTL. 560dp keeps
  tablets and landscape comfortable (FR-003).
- **Alternatives**: align the card's left edge with the name (unbalanced margins, off-screen risk);
  `DropdownMenu` (width capped by Material, the reason the menu was changed in spec 45).

## R2. Where the width comes from

- **Decision**: a pure function `vaultMenuWidthDp(screenWidthDp)` called with
  `LocalConfiguration.current.screenWidthDp` (the file already reads `screenHeightDp` that way).
- **Rationale**: testable on the JVM, no layout measuring, popup stays `usePlatformDefaultWidth = false`.
- **Alternatives**: transparent full-width popup with padded card (margin taps would not dismiss it).

## R3. Corners and shadow

- **Decision**: `RoundedCornerShape(16.dp)` on the `Surface`, keep `shadowElevation = 4.dp`, drop the
  bottom divider that closed the full-width band.
- **Rationale**: a floating card, not a band (FR-004).
