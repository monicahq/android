# Data Model: Client certificate (mTLS) for an instance

## CertificateChoice (stored, `auth` DataStore)

| Field | Type | Rule |
|-------|------|------|
| `client_certificate_alias` | string, optional | The system's name for the certificate. Never the certificate or key. |
| `client_certificate_instance` | string, optional | Normalised address the alias was chosen for. |

- Read as `alias` only when `instance` equals the saved instance address; otherwise "none".
- Written together with the saved address on a successful save (alias or cleared).
- Cleared when the instance changes, when the default instance is restored, and never on sign-out.
- Excluded from backups and transfers (same file as the session).

## CertificateSelection (memory only)

`host`, `port`, `alias`. Loaded at start from the stored choice and the saved address, replaced at
save. The key manager presents the alias only to a peer with this host and port.

## InstanceSheetState (adds)

| Field | Meaning |
|-------|---------|
| `certificateAlias: String?` | The alias in the draft, null for none. |
| `showCertificate: Boolean` | True for a self-hosted https address; false for the default instance or plain http. |
| `error` | May now be `CertificateRequired`, `CertificateRejected` or `CertificateUnavailable`. |

### Transitions

- Choose (alias from the chooser) → `certificateAlias = alias`, error cleared.
- Chooser cancelled → unchanged.
- Remove → `certificateAlias = null`.
- Draft changes to the default instance or to `http` → `showCertificate = false`, alias dropped.
- Draft changes to a self-hosted address → `showCertificate = true`, alias as it was.
- Save → check with the alias; success saves address + alias; failure keeps everything.

## AuthError (adds)

`CertificateRequired`, `CertificateRejected`, `CertificateUnavailable`: connection errors, with a
message and an action "Choose a certificate".
