# Feature Specification: Faster screen transitions

**Feature Branch**: `2026-12-14-screen-transition-speed`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "the visual transition effect between screens is too pronounced. It feels like the app is super slow."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Moving between screens feels instant (Priority: P1)

When I open a vault, a contact or any other screen, and when I go back, the change of screen is short and subtle. I get to the new content without waiting for a long cross-fade, so the app feels fast.

**Why this priority**: The transition runs on every navigation in the app. A long one makes the whole app feel slow, even though the content is ready.

**Independent Test**: Open a vault, then a contact, then press back twice. Every change of screen completes in a fraction of a second and never makes me wait for the new screen to be readable.

**Acceptance Scenarios**:

1. **Given** the vaults list, **When** I open a vault, **Then** the vault screen is fully visible and usable in well under half a second.
2. **Given** a contact page, **When** I go back, **Then** the previous screen is fully visible and usable in well under half a second.
3. **Given** any screen reached by navigation, **When** I move to another one, **Then** the old and the new screen are never both visibly half-faded for a noticeable time.

---

### User Story 2 - The transition still shows where I am going (Priority: P2)

The transition stays smooth and not abrupt: it is quick but still tells me a screen changed, and it is the same everywhere in the app.

**Why this priority**: Removing the animation altogether would feel jarring. The goal is shorter and subtler, not none.

**Independent Test**: Navigate through the main screens and check that all changes of screen share the same short, soft effect, with no flash or jump.

**Acceptance Scenarios**:

1. **Given** any two screens connected by navigation, **When** I go forward and then back, **Then** both directions use the same short effect.
2. **Given** a screen that shows data being loaded, **When** I arrive on it, **Then** there is no flicker caused by the transition.

---

### User Story 3 - People who reduce motion get no animation (Priority: P2)

If I asked my phone to remove or reduce animations, changes of screen happen without any animated effect.

**Why this priority**: Required by the project's accessibility rules (reduced motion).

**Independent Test**: Turn off animations in the system settings, navigate between screens: the screens change immediately.

**Acceptance Scenarios**:

1. **Given** system animations are turned off, **When** I navigate, **Then** the new screen appears immediately with no effect.

### Edge Cases

- Fast repeated taps or back presses: the app stays responsive and ends on the expected screen.
- Back gesture in progress: the preview of the previous screen is not slowed down by this change.
- Screens opened from a notification or on app start: no long fade from a blank screen.
- Slow device: the effect stays short and never delays the content.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The visual effect when moving to another screen MUST be noticeably shorter and subtler than today, so the new screen is readable and usable in well under half a second.
- **FR-002**: The same effect MUST apply to every change of screen inside the signed-in app, forward and back.
- **FR-003**: The effect MUST NOT delay the display of content that is already available.
- **FR-004**: When the system setting that removes animations is on, changes of screen MUST happen without an animated effect.
- **FR-005**: The change MUST NOT alter which screen is shown, the back behaviour, or the state kept when going back.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: On every change of screen, the new screen is fully visible in 300 ms or less.
- **SC-002**: The person who reported the slowness confirms by hand that the app no longer feels slow when navigating.
- **SC-003**: With system animations turned off, 100% of changes of screen are immediate.

## Assumptions

- The current effect is the platform navigation library's default fade, which lasts long enough to feel slow; only its duration and style change here, not the navigation itself.
- The welcome and sign-in screens, if outside the signed-in navigation, get the same effect if they share it; otherwise they are left as they are.
- No new text, no new data and no server change: nothing to translate and nothing to keep offline.
- Per the project rules there are no UI tests: the chosen timing is a single value that can be checked in a unit test if kept in a plain class, and is otherwise checked by hand on a device.
