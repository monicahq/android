# Research: Client certificate (mTLS) for an instance

## R1. Where the certificate comes from

- **Decision**: `android.security.KeyChain`. `choosePrivateKeyAlias(activity, callback, keyTypes,
  issuers, uri, alias)` shows the system chooser (and lets the person install a certificate);
  `getPrivateKey` and `getCertificateChain` return the key at connection time. The app stores only
  the alias.
- **Rationale**: it is what the issue prefers, it keeps the key in the system store (FR-003), and
  access is granted to the app by the system when the person picks the certificate.
- **Alternatives**: importing a `.p12` with a file picker (the app would store a private key and a
  password: rejected, more code and a worse security story); Android Keystore only (cannot hold a
  certificate someone else issued).
- **Notes**: `KeyChain.getPrivateKey` blocks and must not run on the main thread: it runs on OkHttp's
  threads during the handshake. It returns null when the alias was removed or access was withdrawn,
  which is the "unavailable" case (FR-007). Passing the instance host as `uri` and `port` to the
  chooser narrows its list to certificates usable there.

## R2. Presenting it with OkHttp

- **Decision**: an `X509ExtendedKeyManager` (`ClientCertificateKeyManager`) in an `SSLContext` used
  by `OkHttpClient.Builder.sslSocketFactory(factory, trustManager)`. The trust manager is the
  platform's default, so the server's certificate is validated exactly as today. The key manager
  answers `chooseClientAlias` with the alias only when the socket's handshake peer host and port equal
  the selected instance's, and answers null otherwise.
- **Rationale**: this is the supported OkHttp way; the shared client keeps its timeouts and its no
  redirect rule.
- **Alternatives**: one client per instance (SessionManager, TokenEndpointClient and ApiClient all
  take the client at construction, so every one would have to be rebuilt on a change: more code for
  the same guarantee); a custom `Interceptor` (cannot take part in the TLS handshake).
- **Fail closed**: if the peer host is unknown (Conscrypt gives no handshake session), no
  certificate is presented. To be verified on a device (quickstart, step 6); if it fails there, the
  fallback is to compare `socket.inetAddress.hostName` after resolving once, not to present blindly.

## R3. Selection state and start-up order

- **Decision**: an in-memory `@Volatile` selection (host, port, alias) owned by the key manager,
  loaded from the stored choice in `MonicaApplication.onCreate` **before** `sessionManager.load()`
  in the same coroutine, and replaced when the choice is saved or dropped.
- **Rationale**: renewal at start-up would otherwise race the load and fail with "certificate
  required".
- **Alternatives**: reading DataStore from the key manager (blocking inside a handshake: rejected).

## R4. Checking a candidate before saving (FR-006)

- **Decision**: `InstanceChecker.check(input, alias)` derives a client from the shared one with a key
  manager selecting the candidate (host and port of the normalised address, alias given). Nothing
  global changes until the sheet saves. The check also drives the chooser's error cases.
- **Rationale**: the sheet already checks before saving; only the client differs.
- **Alternatives**: saving first and rolling back (breaks "a failed check changes nothing").

## R5. Telling a certificate refusal from a dead server

Three shapes exist, and all must map to the new errors:

1. **TLS alert**: the proxy closes the handshake (`certificate_required`, `bad_certificate`,
   `unknown_ca`, `certificate_expired`; with TLS 1.3 it can surface on the first read as an
   `SSLException` or a `SocketException`). Today `AuthError.from` turns any `SSLException` into
   `Certificate` (the *server's* certificate). The server-side failure is a validation failure
   (`CertPathValidatorException` in the cause chain); a client-certificate failure is a handshake
   alert without one. **Decision**: a handshake `SSLException` without a `CertPathValidatorException`
   or `CertificateException` cause, while talking to an instance, is a client certificate problem:
   required if none selected, rejected if one was.
2. **HTTP refusal by the proxy**: nginx answers `400` ("No required SSL certificate was sent"),
   Cloudflare `403`/`496`, others `495`/`496`. **Decision**: during the check, a `400`, `403`, `495`
   or `496` answer to `/api/v1/status` that is not Monica's JSON is treated as required (none
   selected) or rejected (one selected). Elsewhere these codes keep their present meaning.
3. **Key unavailable**: `KeyChain` returns null: the key manager presents nothing and the handshake
   fails as in 1; the app first asks the system store whether the alias still resolves and, if
   not, reports unavailable. 

- **Rationale**: matching on text is avoided where a type exists; text is read only to tell alerts
  apart and is never stored (existing rule of `AuthError`).
- **Known limit (found in tests)**: on the JDK's TLS 1.3, a server that requires a certificate and
  gets none can close the connection before the client reads its alert; the client then sees a
  broken pipe, which is `Unreachable`, not `CertificateRequired`. A *refused* certificate does come back
  as `certificate_unknown` and maps to rejected. Whether Android's Conscrypt names the alert for a
  missing certificate must be checked on a device; if it does not, the sheet still offers the choice
  whenever the address is self-hosted, so the person is not stuck.
- **Verification**: JVM tests with `mockwebserver3` (`requireClientAuth`, `okhttp-tls`) cover 1 with
  none, a wrong and a valid certificate under the JVM's TLS stack; Conscrypt differences are checked
  by hand against a real proxy (quickstart).

## R6. Not a session error (FR-008)

- **Decision**: the three errors are connection errors. `SessionManager` already keeps the person
  signed in on network errors (`specs/002`, User Story 3); the new errors take the same path as
  `Unreachable`. No test may find `logOut`, `endLocked` or an offline-copy erase on that path.

## R7. Where the choice is stored

- **Decision**: the `auth` DataStore (already excluded by `backup_rules.xml` and
  `data_extraction_rules.xml`), two keys: the alias and the instance address it belongs to. It is
  read as "the alias, if the instance address equals the saved one", so a change of instance makes the
  choice vanish even if a write were missed (FR-009). Signing out keeps it (spec).
- **Alternatives**: the `settings` DataStore (not excluded from backups: would need new exclusions and
  would stop restoring the instance address); the Keystore-encrypted token store (no secret here).

## R8. Browser sign-in (FR-010)

- **Decision**: no attempt to give the certificate to the browser. The sheet says the browser must
  also use it. A refusal returning to the app, or a browser that never returns, is covered by the
  existing "cancelled" state; the message for it is not changed.
- **Rationale**: Custom Tabs and browsers pick client certificates by their own settings; the app has
  no way to inject one, and a WebView is forbidden (Principle V).

## R9. Hiding it for the hosted service

- **Decision**: `showsCertificateChoice(url)` is false for `HOSTED_INSTANCE_URL` (the hosted
  service) and for plain `http`, true otherwise. It compares with the hosted address, not with
  `DEFAULT_INSTANCE_URL`, so debug builds (default `https://monica.test`) can still try the feature on
  their local instance. The sheet's state exposes `showCertificate` and drops the alias when it
  becomes false (FR-001, FR-012, FR-012a).
- **Rationale**: one pure function, unit tested; the screen only reads a boolean.
