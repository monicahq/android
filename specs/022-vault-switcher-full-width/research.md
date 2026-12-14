# Research: Full-width vault switcher menu

## R1. How to make the menu span the window

- **Decision**: replace `DropdownMenu` by a `Popup` with `PopupProperties(focusable = true,
  usePlatformDefaultWidth = false)`, content `Surface(Modifier.fillMaxWidth())`.
- **Rationale**: `DropdownMenu` sizes itself to its content (`IntrinsicSize`) and clamps to the
  anchor; a `fillMaxWidth` modifier does not make it wider than its items. With
  `usePlatformDefaultWidth = false` the popup window can use the whole window width. `focusable =
  true` keeps dismissal on outside tap and back, and moves accessibility focus into the popup.
- **Alternatives**: `DropdownMenu` with a fixed width from `LocalConfiguration` (breaks in
  split-screen and rotation, still offset by the anchor); a `ModalBottomSheet` (changes the
  interaction the person asked to keep, and covers the bottom bar); drawing the menu inside the
  screen's `Box` (each of the 4 screens would need layout changes).

## R2. Where it sits

- **Decision**: emit the `Popup` as the last child of the `VaultTopBar` `Column`, after the divider.
  Its anchor is then the zero-size point at the bottom edge of the bar, and a position provider puts
  the popup at `x = 0`, `y = anchorBounds.top`.
- **Rationale**: the menu opens directly under the top bar whatever the font size, and the same
  code serves the 4 screens using `VaultTopBar`.
- **Alternatives**: anchor on the pill with a computed offset (fragile with large fonts).

## R3. Height and scrolling

- **Decision**: content in a `Column` with `verticalScroll` and `heightIn(max = 60% of the window
  height)`; the bottom of the popup is clamped by the window.
- **Rationale**: FR-005; many vaults or large fonts scroll instead of overflowing.

## R4. Semantics and focus

- **Decision**: keep `DropdownMenuItem` for entries (role, 48 dp minimum, `selected` state), keep
  the heading semantics on the title. Closing returns focus to the switcher, which stays composed.
- **Rationale**: FR-006; no regression compared to today.

## R5. Testing

- **Decision**: the position provider is a small public class tested on the JVM (x is 0 whatever
  the anchor, y follows the anchor, independent of window width). Open, choose and dismiss logic is
  already in `VaultViewModelTest` and the other ViewModel tests; they stay unchanged.
