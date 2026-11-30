package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the settings that live on the Profile screen:
 *  - US 01.11.01: every user can read the app policy.
 *  - US 01.05.02: an entrant chooses whether reservation confirmations arrive as a
 *    notification or as a CSV download, and the choice is only kept once Update is pressed.
 *  - US 01.10.01: an entrant turns notifications off or on.
 *  - Each role sees only its own settings.
 *
 * Preferences are kept in memory, so nothing touches Firebase.
 */

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.data.InMemoryNotificationPreferencesService
import com.example.campbnb.models.NotificationSettings
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.screens.ProfileScreen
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
    private val switchChoices = mutableListOf<Boolean>()

    private fun recordSwitchChoice(choice: Boolean) {
        switchChoices.add(choice)
    }

    private fun showProfile(
        role: UserRole,
        view: AppView = AppView.EntrantView,
        notificationsEnabled: Boolean = true,
        withSwitch: Boolean = true
    ) {
        val viewSettings = AppViewSettingController()
        viewSettings.changeViewTo(view)

        composeRule.setContent {
            ProfileScreen(
                role = role,
                initialName = "Pat Camper",
                initialEmail = "pat@example.com",
                initialPhone = "780-555-0123",
                onSave = { _, _, _ -> },
                onManageCampsites = {},
                onDeleteProfile = {},
                entrantSettings = entrantSettings,
                notificationPreferences = preferences,
                userIdForSettings = "u1",
                viewSettings = viewSettings,
                notificationsEnabled = notificationsEnabled,
                onNotificationsEnabledChange = if (withSwitch) ::recordSwitchChoice else null
            )
        }
    }

    private fun openConfirmationSettings() {
        composeRule.onNodeWithTag("confirmation_settings_bar").performScrollTo().performClick()
    }

    private fun chooseCsvDelivery() {
        composeRule.onNodeWithTag("confirmation_delivery_dropdown").performScrollTo().performClick()
        composeRule.onNodeWithText("CSV download").performClick()
    }

    private fun tapUpdate() {
        composeRule.onNodeWithTag("settings_update").performScrollTo().performClick()
    }

    // ---------- US 01.11.01 ----------

    @Test
    fun test_ACamperCanOpenTheAppPolicy() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithText("App Policy").performScrollTo().performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Close").assertIsDisplayed()
    }

    @Test
    fun test_AnOwnerCanOpenTheAppPolicy() {
        showProfile(UserRole.OWNER)

        composeRule.onNodeWithText("App Policy").performScrollTo().performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
    }

    @Test
    fun test_AnAdminCanOpenTheAppPolicy() {
        showProfile(UserRole.ADMIN, AppView.AdminView)

        composeRule.onNodeWithText("App Policy").performScrollTo().performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertIsDisplayed()
    }

    @Test
    fun test_ClosingThePolicyReturnsToTheProfile() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithText("App Policy").performScrollTo().performClick()
        composeRule.onNodeWithText("Close").performClick()

        composeRule.onNodeWithText("APP POLICY AND GUIDELINES", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("App Policy").assertExists()
    }

    // ---------- each role sees its own settings ----------

    @Test
    fun test_ACamperSeesTheEntrantSettings() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithText("My settings").performScrollTo().assertIsDisplayed()
        // the entrant's settings are one dropdown bar, collapsed at first
        composeRule.onNodeWithText("Confirmation Settings - tap to open").assertExists()
    }

    @Test
    fun test_AnOwnerSeesNoEntrantSettings() {
        // an owner has no settings of their own yet, and must not be shown the entrant's
        showProfile(UserRole.OWNER)

        composeRule.onNodeWithText("My settings").assertDoesNotExist()
        composeRule.onNodeWithText("Confirmation Settings - tap to open").assertDoesNotExist()
        composeRule.onNodeWithText("Manage my campsites").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun test_AnAdminSeesTheViewSwitchInsteadOfOwnSettings() {
        showProfile(UserRole.ADMIN, AppView.AdminView)

        composeRule.onNodeWithText("app view switch - tap to open").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("My settings").assertDoesNotExist()
    }

    // ---------- US 01.05.02 ----------

    @Test
    fun test_ConfirmationsArriveAsANotificationUntilTheEntrantChangesIt() {
        showProfile(UserRole.CAMPER)

        openConfirmationSettings()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown")
            .assertTextContains("Notification", substring = true)
        composeRule.onNodeWithTag("settings_update").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun test_ChoosingCsvShowsItAndSwitchesUpdateOn() {
        showProfile(UserRole.CAMPER)
        openConfirmationSettings()

        chooseCsvDelivery()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown")
            .assertTextContains("CSV download", substring = true)
        composeRule.onNodeWithTag("settings_update").performScrollTo().assertIsEnabled()
    }

    @Test
    fun test_TheChoiceIsNotSavedUntilUpdateIsPressed() {
        showProfile(UserRole.CAMPER)
        openConfirmationSettings()

        chooseCsvDelivery()

        assertFalse(
            "choosing alone saves nothing",
            preferences.notificationSettingsFor("u1").contains(NotificationSettings.CSV)
        )
    }

    @Test
    fun test_PressingUpdateSavesCsvDeliveryAndSwitchesUpdateOff() {
        showProfile(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        tapUpdate()

        assertTrue(preferences.notificationSettingsFor("u1").contains(NotificationSettings.CSV))
        composeRule.onNodeWithTag("settings_update").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("confirmation_delivery_dropdown")
            .assertTextContains("CSV download", substring = true)
    }

    @Test
    fun test_PickingTheSavedChoiceAgainTakesTheChangeBack() {
        showProfile(UserRole.CAMPER)
        openConfirmationSettings()
        chooseCsvDelivery()

        composeRule.onNodeWithTag("confirmation_delivery_dropdown").performClick()
        composeRule.onNodeWithText("Notification").performClick()

        composeRule.onNodeWithTag("settings_update").performScrollTo().assertIsNotEnabled()
    }

    // ---------- US 01.10.01 ----------

    @Test
    fun test_ACamperSeesNotificationsSwitchedOnByDefault() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithText("Receive notifications").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_switch").assertIsOn()
    }

    @Test
    fun test_ACamperWhoOptedOutSeesTheSwitchOff() {
        showProfile(UserRole.CAMPER, notificationsEnabled = false)

        composeRule.onNodeWithTag("notifications_switch").performScrollTo().assertIsOff()
    }

    @Test
    fun test_TurningTheSwitchOffReportsTheOptOut() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithTag("notifications_switch").performScrollTo().performClick()

        assertEquals(listOf(false), switchChoices)
    }

    @Test
    fun test_TurningTheSwitchBackOnReportsTheOptIn() {
        showProfile(UserRole.CAMPER, notificationsEnabled = false)

        composeRule.onNodeWithTag("notifications_switch").performScrollTo().performClick()

        assertEquals(listOf(true), switchChoices)
    }

    @Test
    fun test_AnOwnerHasNoNotificationsSwitch() {
        showProfile(UserRole.OWNER)

        composeRule.onNodeWithTag("notifications_switch").assertDoesNotExist()
    }
}