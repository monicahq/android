package com.monicahq.android.vault

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.monicahq.android.WithFontScale
import com.monicahq.android.WithLocale
import com.monicahq.android.auth.AuthError
import com.monicahq.android.contact.Avatar
import com.monicahq.android.ui.theme.MonicaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class VaultsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val clicked = mutableListOf<String>()
    private var newVaultClicks = 0
    private var refreshes = 0
    private var tries = 0
    private var accountClicks = 0

    private val vaults =
        listOf(
            Vault("v1", "Personal", null, VaultColour.Blue, isDefault = true, contactCount = 25),
            Vault("v2", "Family", null, VaultColour.Green, isDefault = false, contactCount = 1),
            Vault("v3", "Work", null, VaultColour.Amber, isDefault = false, contactCount = 0),
        )

    private val everyColour =
        VaultColour.entries.mapIndexed { i, colour -> Vault("c$i", colour.name, null, colour, isDefault = i == 0, contactCount = i) }

    private fun setScreen(
        uiState: VaultsUiState = VaultsUiState(VaultsContent.Loaded(vaults)),
        initials: String? = "JD",
        darkTheme: Boolean = false,
        locale: Locale? = null,
        fontScale: Float? = null,
        now: Long = NOW,
    ) {
        composeRule.setContent {
            WithLocale(locale) {
                WithFontScale(fontScale) {
                    MonicaTheme(darkTheme = darkTheme) {
                        VaultsScreen(
                            uiState = uiState,
                            accountInitials = initials,
                            onAccountClick = { accountClicks++ },
                            onVaultClick = { clicked += it },
                            onNewVault = { newVaultClicks++ },
                            onRefresh = { refreshes++ },
                            onTryAgain = { tries++ },
                            onRefreshErrorShown = {},
                            now = { now },
                        )
                    }
                }
            }
        }
    }

    private fun heading(text: String) = hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun loadingSaysSo() {
        setScreen(VaultsUiState())

        composeRule.onNodeWithContentDescription("Loading your vaults").assertExists()
        composeRule.onNode(heading("All your vaults")).assertIsDisplayed()
    }

    @Test
    fun showsEveryVaultWithItsContactsAndOneDefault() {
        setScreen()

        composeRule.onNode(heading("All your vaults")).assertIsDisplayed()
        composeRule.onNodeWithText("Personal", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("25 contacts", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 contact", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("No contacts", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Default", substring = true).assertCountEquals(1)
    }

    @Test
    fun aCardIsOneControlReadWithItsNameContactsAndDefault() {
        setScreen()

        val card = composeRule.onNode(hasText("Personal") and hasText("25 contacts") and hasText("Default"))
        card.assertHasClickAction()
        card.performClick()

        assertEquals(listOf("v1"), clicked)
    }

    @Test
    fun theNewVaultButtonOpensTheForm() {
        setScreen()

        composeRule.onNodeWithText("New vault").performClick()

        assertEquals(1, newVaultClicks)
    }

    @Test
    fun theListOffersRefreshWithoutTheGesture() {
        setScreen()

        val list = composeRule.onNode(hasScrollAction())
        val action =
            list
                .fetchSemanticsNode()
                .config[SemanticsActions.CustomActions]
                .single { it.label == "Refresh" }
        composeRule.runOnIdle { action.action() }

        assertEquals(1, refreshes)
    }

    @Test
    fun everyCardOffersRefreshToo() {
        setScreen()

        val card = composeRule.onNode(hasText("Family") and hasClickAction())
        val action = card.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Refresh" }
        composeRule.runOnIdle { action.action() }

        assertEquals(1, refreshes)
    }

    @Test
    fun theDefaultBadgeSaysDefaultVault() {
        setScreen()

        composeRule.onNode(hasContentDescription("Default vault"), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aFailedLoadSaysWhyAndCanBeTriedAgain() {
        setScreen(VaultsUiState(VaultsContent.Failed(AuthError.Unreachable)))

        composeRule.onNodeWithText("Can't reach", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()

        assertEquals(1, tries)
    }

    @Test
    fun aFailedRefreshIsToldAndTheListStays() {
        setScreen(VaultsUiState(VaultsContent.Loaded(vaults), refreshError = AuthError.Unreachable))

        composeRule.onNodeWithText("Your vaults could not be updated.").assertIsDisplayed()
        composeRule.onNodeWithText("Personal", substring = true).assertExists()
    }

    @Test
    fun theAccountButtonIsNamedAndShowsTheInitials() {
        setScreen()

        composeRule.onNodeWithContentDescription("Your account").assertHasClickAction().performClick()
        composeRule.onNodeWithText("JD", useUnmergedTree = true).assertIsDisplayed()

        assertEquals(1, accountClicks)
    }

    @Test
    fun aNameWithoutLettersShowsAPersonIconOnTheSameButton() {
        setScreen(initials = null)

        composeRule.onNodeWithContentDescription("Your account").assertHasClickAction()
        composeRule.onNodeWithText("JD", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theEmptyStateExplainsAndOffersTheFirstVault() {
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList())))

        composeRule.onNode(heading("All your vaults")).assertIsDisplayed()
        composeRule.onNode(heading("No vault yet")).assertIsDisplayed()
        composeRule.onNodeWithText("A vault holds the people", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("New vault").assertCountEquals(1)
        composeRule.onNodeWithText("New vault").performClick()

        assertEquals(1, newVaultClicks)
    }

    @Test
    fun theEmptyStateStaysReadableAtTheLargestFont() {
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList())), fontScale = 2f)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("New vault"))
        composeRule.onNodeWithText("New vault").assertIsDisplayed()
    }

    @Test
    fun theScreenHasATitleForScreenReaders() {
        setScreen()

        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "All your vaults")).assertExists()
    }

    @Test
    fun showsInFrench() {
        setScreen(locale = Locale.FRENCH)

        composeRule.onNode(heading("Tous vos coffres")).assertIsDisplayed()
        composeRule.onNodeWithText("25 contacts", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Par défaut", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Nouveau coffre").assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Votre compte")).assertExists()
    }

    @Test
    fun passesAccessibilityChecksWithEveryColourInLightTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(everyColour)))

        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun passesAccessibilityChecksWithEveryColourInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(everyColour)), darkTheme = true)

        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theEmptyStatePassesAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList())), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theEmptyStatePassesAccessibilityChecksInLightTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList())))
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theFailedStatePassesAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Failed(AuthError.ServerError)), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun loadingPassesAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun aListFromTheCopySaysItIsNotUpToDate() {
        setScreen(VaultsUiState(VaultsContent.Loaded(vaults), staleSince = System.currentTimeMillis() - 3 * 3_600_000L))

        composeRule.onNodeWithText("Not up to date", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Personal", substring = true).assertIsDisplayed()
    }

    @Test
    fun anEmptyListFromTheCopySaysItIsNotUpToDate() {
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList()), staleSince = System.currentTimeMillis() - 3 * 3_600_000L))

        composeRule.onNodeWithText("Not up to date", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("No vault yet").assertIsDisplayed()
    }

    @Test
    fun theEmptyStateFromTheCopyPassesAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(emptyList()), staleSince = System.currentTimeMillis() - 60_000L), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun anUpToDateListSaysNothingMore() {
        setScreen()

        composeRule.onNodeWithText("Not up to date", substring = true).assertDoesNotExist()
    }

    @Test
    fun theNewAnswerReplacesTheCopyWithoutAnyProgressIndicator() {
        var uiState by mutableStateOf(VaultsUiState(VaultsContent.Loaded(vaults)))
        composeRule.setContent {
            MonicaTheme {
                VaultsScreen(uiState, "JD", {}, {}, {}, {}, {}, {})
            }
        }

        uiState = VaultsUiState(VaultsContent.Loaded(vaults.map { if (it.id == "v2") it.copy(name = "Famille") else it }))

        composeRule.onNodeWithText("Famille", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Personal", substring = true).assertIsDisplayed()
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertDoesNotExist()
    }

    @Test
    fun theNotUpToDateLinePassesAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(everyColour), staleSince = System.currentTimeMillis() - 60_000L), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theNotUpToDateLinePassesAccessibilityChecksInLightTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(VaultsUiState(VaultsContent.Loaded(everyColour), staleSince = System.currentTimeMillis() - 60_000L))
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theNotUpToDateLineStaysReadableAtTheLargestFont() {
        setScreen(VaultsUiState(VaultsContent.Loaded(vaults), staleSince = System.currentTimeMillis() - 60_000L), fontScale = 2f)

        composeRule.onNodeWithText("Not up to date", substring = true).assertIsDisplayed()
    }

    // Card details (specs/005-vaults-list-details)

    private fun detailed(
        name: String = "Personal",
        contactCount: Int = 6,
        lastVisitedAt: Long? = NOW - 2 * HOUR,
        faces: List<Face> =
            listOf(Face("c1", "Pam Beesly"), Face("c2", "Dwight Schrute"), Face("c3", "Jim Halpert"), Face("c4", "Angela Martin")),
        upcomingReminderCount: Int? = 2,
        isDefault: Boolean = true,
    ) = Vault(
        id = name.lowercase(),
        name = name,
        description = null,
        colour = VaultColour.Blue,
        isDefault = isDefault,
        contactCount = contactCount,
        lastVisitedAt = lastVisitedAt,
        faces = faces,
        upcomingReminderCount = upcomingReminderCount,
    )

    private fun loaded(
        vararg vaults: Vault,
        avatars: Map<String, Avatar> = emptyMap(),
        staleSince: Long? = null,
    ) = VaultsUiState(VaultsContent.Loaded(vaults.toList()), avatars = avatars, staleSince = staleSince)

    /** What each card's faces row shows, in order of the cards. */
    private fun shownFaces(): List<List<String>> =
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(ShownFaces), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.config[ShownFaces] }

    private fun png(): ByteArray =
        ByteArrayOutputStream()
            .also { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
            .toByteArray()

    @Test
    fun aCardSaysWhenItWasOpened() {
        setScreen(loaded(detailed()))

        composeRule.onNodeWithText("Opened 2 hours ago", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("6 contacts", substring = true).assertDoesNotExist()
    }

    @Test
    fun aVaultNeverOpenedSaysSo() {
        setScreen(loaded(detailed(lastVisitedAt = null)))

        composeRule.onNodeWithText("Not opened yet", substring = true).assertIsDisplayed()
    }

    @Test
    fun aVisitAheadOfThePhoneClockIsNow() {
        setScreen(loaded(detailed(lastVisitedAt = NOW + 5 * 60_000L)))

        composeRule.onNodeWithText("Opened now", substring = true).assertIsDisplayed()
    }

    @Test
    fun theFooterCountsTheDatesThisMonth() {
        setScreen(loaded(detailed(upcomingReminderCount = 2)))

        composeRule.onNode(hasContentDescription("2 dates this month"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun noDateThisMonthIsZero() {
        setScreen(loaded(detailed(upcomingReminderCount = 0)))

        composeRule.onNode(hasContentDescription("0 dates this month"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aMissingCountLeavesTheFooterOut() {
        setScreen(loaded(detailed(upcomingReminderCount = null)))

        composeRule.onNode(hasContentDescription("dates this month", substring = true), useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Opened 2 hours ago", substring = true).assertIsDisplayed()
    }

    @Test
    fun anOlderInstanceKeepsTodaysCard() {
        setScreen()

        composeRule.onNodeWithText("25 contacts", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Opened", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Not opened yet", substring = true).assertDoesNotExist()
        composeRule.onNode(hasContentDescription("dates this month", substring = true), useUnmergedTree = true).assertDoesNotExist()
        assertEquals(emptyList<List<String>>(), shownFaces())
    }

    @Test
    fun aDetailedCardIsOneControlReadWithEveryDetail() {
        setScreen(loaded(detailed()))

        val card =
            composeRule.onNode(
                hasClickAction() and hasText("Personal") and hasText("Opened 2 hours ago") and
                    hasContentDescription("Default vault") and hasContentDescription("6 contacts") and
                    hasContentDescription("2 dates this month"),
            )
        card.assertIsDisplayed()
        card.performClick()

        assertEquals(listOf("personal"), clicked)
    }

    @Test
    fun aCardShowsFourFacesAndHowManyMore() {
        setScreen(loaded(detailed()))

        assertEquals(listOf(listOf("PB", "DS", "JH", "AM", "and 2 more")), shownFaces())
    }

    @Test
    fun aSmallVaultShowsItsFacesOnly() {
        setScreen(
            loaded(detailed(contactCount = 3, faces = listOf(Face("c1", "Pam Beesly"), Face("c2", "Dwight Schrute"), Face("c3", "Jim")))),
        )

        assertEquals(listOf(listOf("PB", "DS", "J")), shownFaces())
    }

    @Test
    fun anEmptyVaultSaysNobodyIsInIt() {
        setScreen(loaded(detailed(contactCount = 0, faces = emptyList())))

        assertEquals(listOf(listOf("Nobody in it yet")), shownFaces())
        composeRule.onNode(hasContentDescription("No contacts"), useUnmergedTree = true).assertExists()
    }

    @Test
    fun aPhotoShowsInPlaceOfTheInitials() {
        val faces =
            listOf(
                Face("c1", "Pam Beesly", avatarUrl = "https://m.test/a/c1"),
                Face("c2", "Dwight Schrute", avatarUrl = "https://m.test/a/c2"),
            )
        setScreen(loaded(detailed(contactCount = 2, faces = faces), avatars = mapOf("https://m.test/a/c1" to Avatar(png()))))

        assertEquals(listOf(listOf("photo", "DS")), shownFaces())
    }

    @Test
    fun aPhotoThatCannotBeReadShowsTheInitials() {
        val faces = listOf(Face("c1", "Pam Beesly", avatarUrl = "https://m.test/a/c1"))
        setScreen(loaded(detailed(contactCount = 1, faces = faces), avatars = mapOf("https://m.test/a/c1" to Avatar(byteArrayOf(1, 2, 3)))))

        assertEquals(listOf(listOf("PB")), shownFaces())
    }

    @Test
    fun aNameWithoutLettersShowsAPersonShape() {
        setScreen(loaded(detailed(contactCount = 1, faces = listOf(Face("c1", "123")))))

        assertEquals(listOf(listOf("person")), shownFaces())
    }

    @Test
    fun theDetailsShowInFrench() {
        setScreen(
            loaded(
                detailed(),
                detailed(
                    name = "Travail",
                    contactCount = 0,
                    faces = emptyList(),
                    lastVisitedAt = null,
                    upcomingReminderCount = 0,
                    isDefault = false,
                ),
            ),
            locale = Locale.FRENCH,
        )

        composeRule.onNodeWithText("Ouvert il y a 2 heures", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Pas encore ouvert", substring = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("2 dates ce mois-ci"), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("0 date ce mois-ci"), useUnmergedTree = true).assertExists()
        assertEquals(listOf(listOf("PB", "DS", "JH", "AM", "et 2 de plus"), listOf("Personne dedans pour l’instant")), shownFaces())
    }

    @Test
    fun aCopyShowsInitialsAndTheOpenedLineCountedFromNow() {
        val faces = listOf(Face("c1", "Pam Beesly"), Face("c2", "Dwight Schrute"))
        setScreen(loaded(detailed(contactCount = 2, faces = faces, lastVisitedAt = NOW - 5 * DAY), staleSince = NOW - 3 * DAY))

        composeRule.onNodeWithText("Not up to date", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Opened 5 days ago", substring = true).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("2 dates this month"), useUnmergedTree = true).assertIsDisplayed()
        assertEquals(listOf(listOf("PB", "DS")), shownFaces())
    }

    @Test
    fun aDetailedCardIsReadInTheOrderItIsShown() {
        setScreen(loaded(detailed()))

        // The merged card keeps its parts in the order of the card; the cleared faces and footer
        // bring only their descriptions, and the badge's description replaces its text for TalkBack.
        val card = composeRule.onNode(hasClickAction() and hasText("Personal")).fetchSemanticsNode().config

        assertEquals(listOf("Personal", "Opened 2 hours ago", "Default"), card[SemanticsProperties.Text].map { it.text })
        assertEquals(listOf("Default vault", "6 contacts", "2 dates this month"), card[SemanticsProperties.ContentDescription])
    }

    private val detailedVaults
        get() =
            arrayOf(
                detailed(),
                detailed(
                    name = "Family",
                    contactCount = 2,
                    faces = listOf(Face("c5", "Marie Curie", "https://m.test/a/c5"), Face("c6", "?")),
                    isDefault = false,
                ),
                detailed(
                    name = "Work",
                    contactCount = 0,
                    faces = emptyList(),
                    lastVisitedAt = null,
                    upcomingReminderCount = 0,
                    isDefault = false,
                ),
            )

    @Test
    fun theDetailsPassAccessibilityChecksInLightTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults, avatars = mapOf("https://m.test/a/c5" to Avatar(png()))))
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theDetailsPassAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults, avatars = mapOf("https://m.test/a/c5" to Avatar(png()))), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theDetailsFromTheCopyPassAccessibilityChecksInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults, staleSince = NOW - HOUR), darkTheme = true)
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theDetailsFromTheCopyPassAccessibilityChecksInLightTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults, staleSince = NOW - HOUR))
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    private fun assertDetailsReadableAtTheLargestFont() {
        val list = composeRule.onNode(hasScrollAction())
        composeRule.onNode(hasContentDescription("6 contacts"), useUnmergedTree = true).assertIsDisplayed()
        list.performScrollToNode(hasContentDescription("2 dates this month"))
        composeRule.onAllNodes(hasContentDescription("2 dates this month"), useUnmergedTree = true)[0].assertIsDisplayed()
        list.performScrollToNode(hasText("Work"))
        composeRule.onNodeWithText("Not opened yet", substring = true).assertIsDisplayed()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun theDetailsStayReadableAtTheLargestFont() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults), fontScale = 2f)

        assertDetailsReadableAtTheLargestFont()
    }

    @Test
    fun theDetailsStayReadableAtTheLargestFontInDarkTheme() {
        composeRule.enableAccessibilityChecks()
        setScreen(loaded(*detailedVaults), fontScale = 2f, darkTheme = true)

        assertDetailsReadableAtTheLargestFont()
    }

    private companion object {
        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR
        const val NOW = 1_764_500_000_000L
    }
}
