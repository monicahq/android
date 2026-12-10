# Contract: default instance (`instance/Instance.kt`)

```kotlin
/** The hosted Monica service, used by release builds until the person chooses another instance. */
const val HOSTED_INSTANCE_URL = "https://my.monicahq.com"

/** The local test instance developers run, used by debug builds. */
const val LOCAL_INSTANCE_URL = "https://monica.test"

fun defaultInstanceUrl(debug: Boolean): String

val DEFAULT_INSTANCE_URL: String // defaultInstanceUrl(BuildConfig.DEBUG)
```

| Call | Result |
|------|--------|
| `defaultInstanceUrl(debug = false)` | `https://my.monicahq.com` |
| `defaultInstanceUrl(debug = true)` | `https://monica.test` |
| `normalizeInstanceUrl("", allowHttp)` | `DEFAULT_INSTANCE_URL` (unchanged behaviour) |
| `normalizeInstanceUrl("my.monicahq.com/", allowHttp = false)` | `https://my.monicahq.com` |
| `InstanceRepository.url` with nothing saved | `DEFAULT_INSTANCE_URL` (unchanged behaviour) |

Callers unchanged: `InstanceRepository`, `WelcomeUiState`, `InstanceSheetViewModel.resetDraft`.
