package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the Settings screen:
 *  - US 01.11.01: every user can read the app policy from Settings.
 *  - US 01.05.02: an entrant chooses whether reservation confirmations arrive as a
 *    notification or as a CSV download, and the choice is only kept once Update is pressed.
 *  - Each role sees only its own groups of settings.
 *  - Leaving with an unsaved choice asks before discarding it.
 *
 * Preferences are kept in memory, so nothing touches Firebase.
 */

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.data.InMemoryNotificationPreferencesService
import com.example.campbnb.models.NotificationSettings
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.settings.SettingsScreen
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSettingController
import com.example.campbnb.viewModels.EntrantSettingsController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val preferences = InMemoryNotificationPreferencesService()
    private val entrantSettings = EntrantSettingsController()
    private var wentBack = false

    private fun showSettings(role: UserRole, view: AppView = AppView.EntrantView) {
        val viewSettings = AppViewSettingController()
        viewSettings.changeViewTo(view)

        composeRule.setContent {
            // the screen is taller than a small test phone, so it scrolls here
            Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SettingsScreen(
                    back = { wentBack = true },
                    role = role,
                    viewSettings = viewSettings,
                    entrantSettings = entrantSettings,
                    notificationPreferences = preferences,
                    userIdForSettings = "u1"
                )
            }
        }
    }

    private fun openEntrantGroup() {
        composeRule.onNodeWithText("entrant settings - tap to open").performClick()
    }

    private fun openConfirmationSettings() {
        openEntrantGroup()
        composeRule.onNodeWithTag("confirmation_settings_bar").performClick()
    }

    private fun chooseCsvDelivery() {
        composeRule.onNodeWithTag("confirmation_delivery_dropdown").performClick()
        composeRule.onNodeWithText("CSV download").performClick()
    }

    // ---------- US 01.11.01 ----------

    @Test
    fun test_ACamperCanOpenTheAppPolicy() {
        showSettings(UserRole.CAMPER)

        composeRule.onNodeWithText("App Policy").performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Close").assertIsDisplayed()
    }

    @Test
    fun test_AnOwnerCanOpenTheAppPolicy() {
        showSettings(UserRole.OWNER)

        composeRule.onNodeWithText("App Policy").performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
    }

    @Test
    fun test_AnAdminCanOpenTheAppPolicy() {
        showSettings(UserRole.ADMIN, AppView.AdminView)

        composeRule.onNodeWithText("App Policy").performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
    }

    @Test
    fun test_ClosingThePolicyReturnsToSettings() {
        showSettings(UserRole.CAMPER)

        composeRule.onNodeWithText("App Policy").performClick()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("App Policy").assertIsDisplayed()
    }

    // ---------- each role sees its own settings ----------

    @Test
    fun test_ACamperSeesOnlyTheEntrantSettings() {
        showSettings(UserRole.CAMPER)

        composeRule.onAllNodesWithTag("settings_group_bar").assertCountEquals(1)
        composeRule.onNodeWithText("entrant settings - tap to open").assertIsDisplayed()
    }

    @Test
    fun test_AnOwnerSeesOnlyTheOwnerSettings() {
        showSettings(UserRole.OWNER)

        composeRule.onAllNodesWithTag("settings_group_bar").assertCountEquals(1)
        composeRule.onNodeWithText("owner settings - tap to open").assertIsDisplayed()
    }

    @Test
    fun test_AnAdminSeesTheViewSwitchAndTheAdminSettings() {
        showSettings(UserRole.ADMIN, AppView.AdminView)

        composeRule.onAllNodesWithTag("settings_group_bar").assertCountEquals(2)
        composeRule.onNodeWithText("app view switch - tap to open").assertIsDisplayed()
        composeRule.onNodeWithText("admin settings - tap to open").assertIsDisplayed()
    }

    @Test
    fun test_AnAdminViewingAsAnOwnerAlsoSeesTheOwnerSettings() {
        showSettings(UserRole.ADMIN, AppView.OwnerView)

        composeRule.onAllNodesWithTag("settings_group_bar").assertCountEquals(3)
        composeRule.onNodeWithText("owner settings - tap to open").assertIsDisplayed()
    }

    // ---------- US 01.05.02 ----------

    @Test
    fun test_ConfirmationsArriveAsANotificationUntilTheEntrantChangesIt() {
        showSettings(UserRole.CAMPER)

        openConfirmationSettings()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown").assertTextContains("Notification", substring = true)
        composeRule.onNodeWithTag("settings_update").assertIsNotEnabled()
    }

    @Test
    fun test_ChoosingCsvShowsItAndSwitchesUpdateOn() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()

        chooseCsvDelivery()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown").assertTextContains("CSV download", substring = true)
        composeRule.onNodeWithTag("settings_update").assertIsEnabled()
    }

    @Test
    fun test_TheChoiceIsNotSavedUntilUpdateIsPressed() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()

        chooseCsvDelivery()

        assertFalse(
            "choosing alone saves nothing",
            preferences.notificationSettingsFor("u1").contains(NotificationSettings.CSV)
        )
    }

    @Test
    fun test_PressingUpdateSavesCsvDeliveryAndSwitchesUpdateOff() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("settings_update").performClick()

        assertTrue(preferences.notificationSettingsFor("u1").contains(NotificationSettings.CSV))
        composeRule.onNodeWithTag("settings_update").assertIsNotEnabled()
        composeRule.onNodeWithTag("confirmation_delivery_dropdown").assertTextContains("CSV download", substring = true)
    }

    @Test
    fun test_PickingTheSavedChoiceAgainTakesTheChangeBack() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown").performClick()
        composeRule.onNodeWithText("Notification").performClick()

        composeRule.onNodeWithTag("settings_update").assertIsNotEnabled()
    }

    // ---------- leaving with an unsaved choice ----------

    @Test
    fun test_LeavingWithNoChangeGoesBackAtOnce() {
        showSettings(UserRole.CAMPER)

        composeRule.onNodeWithTag("header_back").performClick()

        assertTrue(wentBack)
    }

    @Test
    fun test_LeavingWithAnUnsavedChoiceAsksFirst() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("header_back").performClick()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertFalse("nothing is dropped before the entrant decides", wentBack)
    }

    @Test
    fun test_CancellingTheDiscardKeepsTheChoiceWaitingForUpdate() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("header_back").performClick()
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_update").assertIsEnabled()
        assertFalse(wentBack)
    }

    @Test
    fun test_DiscardingLeavesWithoutSavingTheChoice() {
        showSettings(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("header_back").performClick()
        composeRule.onNodeWithText("Discard").performClick()

        assertTrue(wentBack)
        assertFalse(preferences.notificationSettingsFor("u1").contains(NotificationSettings.CSV))
        assertEquals(null, entrantSettings.pendingDelivery.value)
    }
}