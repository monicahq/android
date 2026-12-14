# Research: Bottom menu without labels

## Hide the text but keep the name

- **Decision**: pass no `label` to each `NavigationBarItem` and give the icon the old string as
  `contentDescription` (the Add item's plus icon too).
- **Rationale**: `NavigationBarItem` merges its children's semantics and sets the Tab role,
  selected and disabled states; an icon with a description is announced as the item's name. With
  no label, Material centres the icon and reserves no text space.
- **Alternatives**: keep the label but `alwaysShowLabel = false` (still shows it on the current
  item, so the problem stays on one place); `clearAndSetSemantics` on the item (more code, risk of
  losing the Tab role).

## Telling the current place without bold text

- **Decision**: keep the indicator pill behind the selected icon, plus the selected state read by
  TalkBack.
- **Rationale**: the pill is a shape cue and is Material's own pattern; the removed bold was only a
  helper for the label.
- **Alternatives**: filled versus outlined icons (new assets for little gain).

## Tests

- **Decision**: none new. The change is purely visual and the bar has no logic; it is already left
  out of coverage. Previews cover light, dark, French and 2x font.
