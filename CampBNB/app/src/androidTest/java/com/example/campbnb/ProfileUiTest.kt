package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the profile screen:
 *  - US 01.07.03: an entrant updates their name, email and phone number, and the screen only
 *    hands over details that pass validation.
 *  - US 01.08.01: an entrant deletes their profile, and only after typing the confirmation
 *    phrase. Cancelling at any point deletes nothing.
 *
 * Each test drives the real screen the way a user would. Saving and deleting are callbacks
 * the screen reports to, so nothing touches Firebase.
 */

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.screens.ProfileScreen
import com.example.campbnb.viewModels.AppViewSettingController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val saves = mutableListOf<Triple<String, String, String>>()
    private var deleteCount = 0
    private var campsiteLinkCount = 0

    private fun showProfile(role: UserRole = UserRole.CAMPER) {
        // built here, not inside setContent: a view model is not made in a composable
        val viewSettings = AppViewSettingController()
        composeRule.setContent {
            ProfileScreen(
                role = role,
                initialName = "Pat Camper",
                initialEmail = "pat@example.com",
                initialPhone = "780-555-0123",
                onSave = { name, email, phone -> saves.add(Triple(name, email, phone)) },
                viewSettings = viewSettings,
                onManageCampsites = { campsiteLinkCount = campsiteLinkCount + 1 },
                onDeleteProfile = { deleteCount = deleteCount + 1 }
            )
        }
    }

    /** The profile's text field with this label. */
    private fun field(label: String) =
        composeRule.onNode(hasSetTextAction() and hasText(label))

    private fun replaceText(label: String, text: String) {
        field(label).performScrollTo()
        field(label).performTextClearance()
        field(label).performTextInput(text)
    }

    private fun tapSave() {
        composeRule.onNodeWithText("Save changes").performScrollTo().performClick()
    }

    private fun openDeleteDialog() {
        composeRule.onNodeWithText("Delete my profile").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete your profile?").assertIsDisplayed()
    }

    private fun confirmationField() =
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))

    // ---------- US 01.07.03 ----------

    @Test
    fun test_AnEntrantUpdatesTheirNameEmailAndPhone() {
        showProfile()

        replaceText("Full name", "Alex Rivers")
        replaceText("Email", "alex@example.com")
        replaceText("Phone number", "587 555 0199")
        tapSave()

        assertEquals(1, saves.size)
        assertEquals(Triple("Alex Rivers", "alex@example.com", "587 555 0199"), saves[0])
    }

    @Test
    fun test_ProfileStartsWithTheCurrentDetailsAndSavingKeepsThem() {
        showProfile()

        tapSave()

        assertEquals(Triple("Pat Camper", "pat@example.com", "780-555-0123"), saves[0])
    }

    @Test
    fun test_ABlankNameIsRefusedAndNothingIsSaved() {
        showProfile()

        field("Full name").performScrollTo()
        field("Full name").performTextClearance()
        tapSave()

        composeRule.onNodeWithText("Enter your name").assertExists()
        assertTrue("nothing was handed over to save", saves.isEmpty())
    }

    @Test
    fun test_AnInvalidEmailIsRefusedAndNothingIsSaved() {
        showProfile()

        replaceText("Email", "not-an-email")
        tapSave()

        composeRule.onNodeWithText("Enter a valid email").assertExists()
        assertTrue("nothing was handed over to save", saves.isEmpty())
    }

    @Test
    fun test_ATooShortPhoneNumberIsRefusedAndNothingIsSaved() {
        showProfile()

        replaceText("Phone number", "12345")
        tapSave()

        composeRule.onNodeWithText("Phone number is too short").assertExists()
        assertTrue("nothing was handed over to save", saves.isEmpty())
    }

    @Test
    fun test_LettersCannotBeTypedIntoThePhoneNumber() {
        showProfile()

        replaceText("Phone number", "abc")
        tapSave()

        composeRule.onNodeWithText("Enter your phone number").assertExists()
        assertTrue("the letters were never accepted, so no phone was saved", saves.isEmpty())
    }

    @Test
    fun test_TheErrorGoesAwayOnceTheEntrantFixesTheField() {
        showProfile()
        replaceText("Email", "not-an-email")
        tapSave()
        composeRule.onNodeWithText("Enter a valid email").assertExists()

        replaceText("Email", "fixed@example.com")
        tapSave()

        composeRule.onNodeWithText("Enter a valid email").assertDoesNotExist()
        assertEquals("fixed@example.com", saves[0].second)
    }

    // ---------- US 01.08.01 ----------

    @Test
    fun test_DeletingNeedsTheTypedPhraseBeforeTheConfirmButtonWorks() {
        showProfile()
        openDeleteDialog()

        composeRule.onNodeWithText("Delete").assertIsNotEnabled()

        confirmationField().performTextInput("delete")
        composeRule.onNodeWithText("Delete").assertIsNotEnabled()

        confirmationField().performTextClearance()
        confirmationField().performTextInput("DELETE")
        composeRule.onNodeWithText("Delete").assertIsEnabled()
    }

    @Test
    fun test_ConfirmingWithThePhraseDeletesTheProfile() {
        showProfile()
        openDeleteDialog()

        confirmationField().performTextInput("DELETE")
        composeRule.onNodeWithText("Delete").performClick()

        assertEquals(1, deleteCount)
    }

    @Test
    fun test_CancellingTheDialogDeletesNothing() {
        showProfile()
        openDeleteDialog()

        confirmationField().performTextInput("DELETE")
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Delete your profile?").assertDoesNotExist()
        assertEquals("the profile was kept", 0, deleteCount)
    }

    @Test
    fun test_TappingDeleteMyProfileAloneDoesNotDelete() {
        showProfile()

        openDeleteDialog()

        assertEquals(0, deleteCount)
    }

    // ---------- role rows ----------

    @Test
    fun test_OnlyAnOwnerSeesTheLinkToTheirCampsites() {
        showProfile(UserRole.CAMPER)

        composeRule.onNodeWithText("Manage my campsites").assertDoesNotExist()
    }

    @Test
    fun test_AnOwnerCanOpenTheirCampsitesFromTheProfile() {
        showProfile(UserRole.OWNER)

        composeRule.onNodeWithText("Manage my campsites").performScrollTo().performClick()

        assertEquals(1, campsiteLinkCount)
    }
}