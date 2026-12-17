# Spec: Photos readable offline

Contacts' photos were kept in memory only (specs/005-vaults-list-details, R4), so offline, or after
the app was closed, every face showed initials. This breaks principle VIII (readable offline).

## Requirements

- A photo already seen shows offline and after a restart, with the screen's stale notice.
- A photo less than an hour old is not fetched again; an older one is, and the old one stays if that fails.
- A photo removed on the instance (404) is dropped from the copy.
- Photos live in the offline copy only: encrypted, per instance and account, never backed up, erased at
  every session end and after 30 days without contact.
- A screen shows the photos memory already has from its first frame, with no flash of initials.
- The signed-in person's own photo (account button, Profile) and the pictures held by image fields of
  a contact's pages are kept the same way.

## Decisions

- The copy keeps the photo addresses (`avatarUrl`) it used to drop, so rows can ask for their photo.
- One table `photos` (address, kind, bytes, time received): the latest 200 faces and the latest 30
  field pictures, the oldest of each kind dropped first, so large pictures never push faces out.
- The person's own photo address is the `photo` part of the account copy (empty: no photo).
- The app is not released: the table is added to schema version 7 in place, with no migration.
