package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the campsite listing form:
 *  - US 02.01.01: an owner lists a new campsite with its details.
 *  - US 02.01.03: an owner adds and removes tags on a listing.
 *  - Editing an existing listing keeps its identity and owner.
 *  - Going back with typed input asks before throwing it away.
 *
 * The form hands the finished campsite to a callback, so nothing touches Firebase.
 */

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.models.Campsite
import com.example.campbnb.ui.campsite.CampsiteRegistrationForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampsiteFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var saved: Campsite? = null
    private var wentBack = false

    private fun showForm(existing: Campsite? = null) {
        composeRule.setContent {
            CampsiteRegistrationForm(
                existingCampsite = existing,
                onBack = { wentBack = true },
                onUpload = { campsite -> saved = campsite }
            )
        }
    }

    private fun typeInto(tag: String, text: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
    }

    private fun fillRequiredFields() {
        typeInto("name_field", "Pine Hollow")
        typeInto("location_field", "Hinton, AB")
        typeInto("description_field", "A quiet site by the river")
        typeInto("amenities_field", "fire pit, cookhouse")
        typeInto("occupancy_field", "8")
        typeInto("price_field", "65")
        typeInto("cancel_policy_field", "Free up to 48 hours before")
        typeInto("geo_field", "53.41, -117.58")
    }

    private fun addTag(tag: String) {
        typeInto("tag_field", tag)
        composeRule.onNodeWithTag("tag_add").performScrollTo().performClick()
    }

    private fun tapSave() {
        composeRule.onNodeWithTag("save_changes").performScrollTo().performClick()
    }

    private fun anExistingCampsite(): Campsite {
        return Campsite(
            ownerId = "owner-1",
            campName = "Pine Hollow",
            campLoc = "Hinton, AB",
            campDesc = "A quiet site by the river",
            campAmenities = listOf("fire pit", "cookhouse"),
            geoLocation = "53.41, -117.58",
            maxOccupancy = 8,
            tags = listOf("quiet"),
            cancelPolicy = "Free up to 48 hours before",
            campPrice = 65.0
        ).apply { id = "camp-1" }
    }

    // ---------- US 02.01.01 ----------

    @Test
    fun test_TheListingCannotBeSavedUntilTheRequiredDetailsAreFilledIn() {
        showForm()

        composeRule.onNodeWithTag("save_changes").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun test_SavingIsOfferedOnceEveryRequiredDetailIsFilledIn() {
        showForm()
        fillRequiredFields()

        composeRule.onNodeWithTag("save_changes").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText("Upload my listing").assertExists()
    }

    @Test
    fun test_ALeftOutDetailKeepsSavingSwitchedOff() {
        showForm()
        typeInto("name_field", "Pine Hollow")
        typeInto("location_field", "Hinton, AB")
        typeInto("description_field", "A quiet site by the river")
        typeInto("amenities_field", "fire pit")
        typeInto("occupancy_field", "8")
        typeInto("price_field", "65")
        typeInto("geo_field", "53.41, -117.58")
        // the cancel policy was left out

        composeRule.onNodeWithTag("save_changes").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun test_TheSavedListingCarriesEverythingTheOwnerTyped() {
        showForm()
        fillRequiredFields()

        tapSave()

        val campsite = saved
        assertNotNull(campsite)
        assertEquals("Pine Hollow", campsite!!.campName)
        assertEquals("Hinton, AB", campsite.campLoc)
        assertEquals("A quiet site by the river", campsite.campDesc)
        assertEquals(listOf("fire pit", "cookhouse"), campsite.campAmenities)
        assertEquals(8, campsite.maxOccupancy)
        assertEquals(65.0, campsite.campPrice, 0.0001)
        assertEquals("Free up to 48 hours before", campsite.cancelPolicy)
        assertEquals("53.41, -117.58", campsite.geoLocation)
    }

    @Test
    fun test_AFreeCampsiteWithAPriceOfZeroCanBeListed() {
        showForm()
        typeInto("name_field", "Pine Hollow")
        typeInto("location_field", "Hinton, AB")
        typeInto("description_field", "A quiet site by the river")
        typeInto("amenities_field", "fire pit")
        typeInto("occupancy_field", "8")
        typeInto("price_field", "0")
        typeInto("cancel_policy_field", "Free up to 48 hours before")
        typeInto("geo_field", "53.41, -117.58")

        tapSave()

        assertEquals(0.0, saved!!.campPrice, 0.0001)
    }

    // ---------- US 02.01.03 ----------

    @Test
    fun test_AddedTagsAppearOnTheFormAndOnTheSavedListing() {
        showForm()
        fillRequiredFields()

        addTag("lakeside")
        addTag("pet friendly")

        composeRule.onNodeWithText("lakeside").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("pet friendly").performScrollTo().assertIsDisplayed()

        tapSave()

        assertEquals(listOf("lakeside", "pet friendly"), saved!!.tags)
    }

    @Test
    fun test_ABlankTagIsNotAdded() {
        showForm()

        addTag("   ")

        composeRule.onAllNodesWithTag("tag_remove").assertCountEquals(0)
    }

    @Test
    fun test_ARemovedTagIsLeftOffTheSavedListing() {
        showForm()
        fillRequiredFields()
        addTag("lakeside")
        addTag("pet friendly")

        composeRule.onAllNodesWithTag("tag_remove").onFirst().performScrollTo().performClick()
        tapSave()

        assertEquals(listOf("pet friendly"), saved!!.tags)
    }

    // ---------- editing an existing listing ----------

    @Test
    fun test_EditingShowsTheCurrentDetailsAndOffersSaveChanges() {
        showForm(anExistingCampsite())

        composeRule.onNodeWithText("Pine Hollow").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Hinton, AB").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("quiet").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save Changes").assertExists()
    }

    @Test
    fun test_AnEditedListingKeepsItsIdAndItsOwner() {
        showForm(anExistingCampsite())

        // performTextInput types at the cursor, which starts at the front of a filled-in
        // field, so replace the whole text instead of appending to it.
        composeRule.onNodeWithTag("name_field").performScrollTo().performTextReplacement("Pine Hollow Two")
        tapSave()

        val campsite = saved
        assertEquals("camp-1", campsite!!.id)
        assertEquals("owner-1", campsite.ownerId)
        assertEquals("Pine Hollow Two", campsite.campName)
        assertEquals(listOf("quiet"), campsite.tags)
    }

    // ---------- going back ----------

    @Test
    fun test_BackWithNothingTypedLeavesAtOnce() {
        showForm()

        composeRule.onNodeWithTag("edit_back").performClick()

        assertTrue(wentBack)
    }

    @Test
    fun test_BackWithTypedInputAsksBeforeDiscarding() {
        showForm()
        typeInto("name_field", "Pine Hollow")

        composeRule.onNodeWithTag("edit_back").performClick()

        composeRule.onNodeWithText("Discard Changes?").assertIsDisplayed()
        assertFalse("nothing is thrown away before the owner confirms", wentBack)
    }

    @Test
    fun test_ConfirmingTheDiscardLeavesTheForm() {
        showForm()
        typeInto("name_field", "Pine Hollow")

        composeRule.onNodeWithTag("edit_back").performClick()
        composeRule.onNodeWithTag("discard_confirm").performClick()

        assertTrue(wentBack)
        assertNull("nothing was saved", saved)
    }

    @Test
    fun test_CancellingTheDiscardKeepsTheTypedInput() {
        showForm()
        typeInto("name_field", "Pine Hollow")

        composeRule.onNodeWithTag("edit_back").performClick()
        composeRule.onNodeWithTag("discard_cancel").performClick()

        composeRule.onNodeWithText("Discard Changes?").assertDoesNotExist()
        composeRule.onNodeWithText("Pine Hollow").performScrollTo().assertIsDisplayed()
        assertFalse(wentBack)
    }
}