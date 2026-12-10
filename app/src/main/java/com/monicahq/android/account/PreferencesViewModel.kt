/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
package com.monicahq.android.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.monicahq.android.MonicaApplication
import com.monicahq.android.network.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Preferences: the language, the formats, the links, the list of vaults and the time zone, as on the
 * web's preferences page (specs/018-account-preferences). Each choice is saved at once; the app's own
 * language and formats stay the phone's (FR-011). [deviceZone] is the phone's zone, for "Use my
 * device"; [clock] dates the examples, the clocks and the preview.
 */
class PreferencesViewModel(
    private val profiles: ProfileRepository,
    private val deviceZone: () -> String = { ZoneId.systemDefault().id },
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val state = MutableStateFlow<PreferencesUiState>(PreferencesUiState.Loading)
    val uiState: StateFlow<PreferencesUiState> = state.asStateFlow()

    /** The lists of the instance, kept until the screen is ready to show them. */
    private var languages: List<Language> = emptyList()
    private var zones: List<TimeZoneEntry> = emptyList()

    /** A new route answered 404: the instance is older than Monica's preferences endpoints (research R6). */
    private var routesMissing = false

    private var latest: Profile? = null

    init {
        viewModelScope.launch { profiles.profile.filterNotNull().collect(::show) }
        load()
    }

    /** The screen could not be read: ask again. */
    fun tryAgain() {
        state.value = PreferencesUiState.Loading
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val result = profiles.refresh()
            val profile = latest
            if (result is ApiResult.Failed && state.value is PreferencesUiState.Loading) {
                state.value =
                    if (profile?.user?.syncedAt != null) ready(profile.copy(isCopy = true)) else PreferencesUiState.Failed(result.error)
            }
        }
        viewModelScope.launch {
            listAnswered(profiles.languages()) { found -> languages = found }
        }
        viewModelScope.launch {
            listAnswered(profiles.timezones()) { found -> zones = found }
        }
    }

    private fun <T> listAnswered(
        result: ApiResult<List<T>>,
        keep: (List<T>) -> Unit,
    ) {
        when (result) {
            is ApiResult.Success -> keep(result.value)
            ApiResult.NotFound -> routesMissing = true
            else -> return
        }
        ready { it.copy(languages = languages, zones = zones, available = available(it.preferences)) }
    }

    private fun available(preferences: AccountPreferences): Boolean = preferences.usesReadableAddresses != null && !routesMissing

    /** The person changed: shown at once when a dated copy of the preferences is kept, else after the refresh. */
    private fun show(profile: Profile) {
        latest = profile
        val preferences = profile.user.preferences ?: AccountPreferences()
        state.update { current ->
            when (current) {
                is PreferencesUiState.Ready -> {
                    current.copy(
                        // The switch moved at once; the answer that settles it decides.
                        preferences =
                            if (current.vaultListWork == Work.Sending) {
                                preferences.copy(showsVaultList = current.preferences.showsVaultList)
                            } else {
                                preferences
                            },
                        timezone = profile.user.timezone,
                        available = available(preferences),
                        staleSince = staleSince(profile),
                        now = clock(),
                    )
                }

                else -> {
                    // A copy the instance confirmed (dated) shows at once; the one of the sign-in waits for the refresh.
                    if (profiles.answered() || (profile.user.preferences != null && profile.user.syncedAt != null)) {
                        ready(profile)
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun ready(profile: Profile): PreferencesUiState.Ready {
        val preferences = profile.user.preferences ?: AccountPreferences()
        return PreferencesUiState.Ready(
            preferences = preferences,
            timezone = profile.user.timezone,
            available = available(preferences),
            languages = languages,
            zones = zones,
            staleSince = staleSince(profile),
            now = clock(),
        )
    }

    private fun staleSince(profile: Profile): Long? = if (profile.isCopy) profile.user.syncedAt else null

    private fun ready(change: (PreferencesUiState.Ready) -> PreferencesUiState.Ready) {
        state.update { if (it is PreferencesUiState.Ready) change(it) else it }
    }

    private fun current(): PreferencesUiState.Ready? = state.value as? PreferencesUiState.Ready

    // Language and formats (US2)

    fun openSheet(sheet: PreferenceSheet) = ready { if (it.canChangeFormats) it.copy(sheet = sheet) else it }

    fun closeSheet() = ready { it.copy(sheet = PreferenceSheet.None) }

    /** A choice of a sheet: saved at once, unless it is what the person already has. */
    fun choose(change: PreferencesChange) {
        val current = current() ?: return
        if (!current.canChangeFormats) return
        if (isCurrent(current, change)) return closeSheet()
        ready { it.copy(sheet = PreferenceSheet.None, formatsWork = Work.Sending, error = null) }
        viewModelScope.launch {
            val result = profiles.savePreferences(change)
            ready {
                val idle = it.copy(formatsWork = Work.Idle)
                when (result) {
                    is ApiResult.Success -> idle.answered(result.value, PreferencesMessage.PreferencesSaved)
                    is ApiResult.Invalid -> idle.copy(error = PreferencesError.Refused(PreferenceSection.Formats, refusal(result)))
                    is ApiResult.Failed -> idle.copy(error = PreferencesError.Failed(PreferenceSection.Formats, result.error))
                    ApiResult.NotFound -> idle.also { routesMissing = true }.copy(available = false)
                    ApiResult.SessionEnded, ApiResult.Discarded -> idle
                }
            }
        }
    }

    private fun isCurrent(
        state: PreferencesUiState.Ready,
        change: PreferencesChange,
    ): Boolean {
        val preferences = state.preferences
        return when (change) {
            is PreferencesChange.Locale -> change.code == state.language.code
            is PreferencesChange.Time -> change.format == preferences.timeFormat
            is PreferencesChange.Date -> change.format == preferences.dateFormat
            is PreferencesChange.Number -> change.format == preferences.numberFormat
            is PreferencesChange.Links -> change.readable == preferences.usesReadableAddresses
        }
    }

    private fun PreferencesUiState.Ready.answered(
        answer: UserAnswer,
        message: PreferencesMessage,
    ) = copy(
        preferences = answer.user.preferences ?: preferences,
        timezone = answer.user.timezone,
        message = message,
        now = clock(),
    )

    private fun refusal(result: ApiResult.Invalid): String = result.fields.values.firstOrNull() ?: result.message

    // The list of vaults (US4)

    /** The switch moves at once, and back when the instance refuses. */
    fun setVaultList(shown: Boolean) {
        val current = current() ?: return
        if (!current.canChangeVaultList || shown == current.preferences.showsVaultList) return
        ready {
            it.copy(preferences = it.preferences.copy(showsVaultList = shown), vaultListWork = Work.Sending, error = null)
        }
        viewModelScope.launch {
            val result = profiles.saveVaultList(shown)
            ready {
                val idle = it.copy(vaultListWork = Work.Idle)
                val back = idle.copy(preferences = idle.preferences.copy(showsVaultList = !shown))
                when (result) {
                    is ApiResult.Success -> {
                        idle.answered(result.value, if (shown) PreferencesMessage.VaultListShown else PreferencesMessage.VaultListHidden)
                    }

                    is ApiResult.Invalid -> {
                        back.copy(error = PreferencesError.Refused(PreferenceSection.VaultList, refusal(result)))
                    }

                    is ApiResult.Failed -> {
                        back.copy(error = PreferencesError.Failed(PreferenceSection.VaultList, result.error))
                    }

                    else -> {
                        back
                    }
                }
            }
        }
    }

    // The time zone (US3)

    fun queryChanged(query: String) = ready { it.copy(query = query) }

    fun clearQuery() = queryChanged("")

    fun pickZone(zone: TimeZoneEntry) {
        if (current()?.canSearchZones != true) return
        saveZone(zone.timezone)
    }

    /** "Use my device": the phone's own zone, which the instance may refuse (an alias, an offset). */
    fun useDevice() {
        if (current()?.canUseDevice != true) return
        saveZone(deviceZone())
    }

    private fun saveZone(timezone: String) {
        ready { it.copy(timezoneWork = Work.Sending, error = null) }
        viewModelScope.launch {
            val result = profiles.saveTimezone(timezone)
            ready {
                val idle = it.copy(timezoneWork = Work.Idle)
                when (result) {
                    is ApiResult.Success -> {
                        idle.answered(result.value, PreferencesMessage.TimezoneSaved).copy(query = "")
                    }

                    is ApiResult.Invalid -> {
                        idle.copy(error = PreferencesError.Refused(PreferenceSection.TimeZone, refusal(result)))
                    }

                    is ApiResult.Failed -> {
                        idle.copy(error = PreferencesError.Failed(PreferenceSection.TimeZone, result.error))
                    }

                    else -> {
                        idle
                    }
                }
            }
        }
    }

    // Help and messages

    fun openHelp(help: PreferenceHelp) = ready { it.copy(help = help) }

    fun closeHelp() = ready { it.copy(help = PreferenceHelp.None) }

    fun messageShown() = ready { it.copy(message = null) }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val app = this[APPLICATION_KEY] as MonicaApplication
                    PreferencesViewModel(app.profileRepository)
                }
            }
    }
}
