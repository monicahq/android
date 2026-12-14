# Internal contracts: Client certificate (mTLS) for an instance

No HTTP API changes: Monica's API is untouched and the proxy sits in front of it.

## `ClientCertificates` (system store)

```kotlin
interface ClientCertificates {
    /** Key and chain of [alias], or null when it is gone or access was withdrawn. Blocking. */
    fun material(alias: String): ClientCertificateMaterial?
}
```

- Real: `KeyChainCertificates(context)` calls `KeyChain.getPrivateKey` and `getCertificateChain`.
- Fake (tests): a map from alias to a `HeldCertificate` from `okhttp-tls`.
- The chooser (`KeyChain.choosePrivateKeyAlias`) needs an Activity: it is launched by the stateful
  entry composable and returns the alias through the lambda `onCertificateChosen(alias: String?)`.

## Key manager

`ClientCertificateKeyManager(certificates, selection)`:
- `chooseClientAlias(...)` returns the alias only if the handshake peer host and port equal the
  selection's, else null;
- `getPrivateKey` and `getCertificateChain` read `certificates.material(alias)`.

## InstanceChecker

`check(input: String, certificateAlias: String?): CheckResult`; failures use the new `AuthError`s.

## Sheet events (ViewModel)

`onCertificateChosen(alias: String?)`, `removeCertificate()`; existing `onDraftChange`, `save`,
`resetDraft`, `confirmSwitch` keep their meaning.
