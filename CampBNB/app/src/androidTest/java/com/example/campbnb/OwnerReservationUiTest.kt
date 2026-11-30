package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the owner's reservation list:
 *  - US 02.07.01: an owner sees the pending and active reservations of a campsite.
 *  - US 02.07.02: an owner sees the past reservations of a campsite.
 *  - US 02.07.03: an owner sees the cancelled reservations of a campsite.
 *
 * The screen reports the owner's choices (filter, campsite) through callbacks and the test
 * keeps the chosen values, so nothing touches Firebase. Rejecting a reservation belongs to
 * US 02.08.01 and is not covered here.
 */

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.controller.ReservationFilter
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.ReservationStatus
import com.example.campbnb.ui.screens.ReservationScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OwnerReservationsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    // Who each entrant is to the owner reading the list (the card shows "Booked by <name>").
    private val namesById = mapOf(
        "u1" to "Una Ames",
        "u2" to "Ben Ito",
        "u3" to "Cy Park",
        "u4" to "Dee Roy"
    )

    private val filtersAsked = mutableListOf<ReservationFilter>()
    private val campsitesAsked = mutableListOf<String>()
    private var wentBack = false

    private val pineHollow = Campsite(
        ownerId = "owner-1",
        campName = "Pine Hollow",
        campLoc = "Hinton, AB"
    ).apply { id = "camp-1" }

    private val lakeside = Campsite(
        ownerId = "owner-1",
        campName = "Lakeside",
        campLoc = "Jasper, AB"
    ).apply { id = "camp-2" }

    private fun reservation(
        id: String,
        entrant: String,
        guests: Int,
        status: ReservationStatus
    ) = ReservationModel(
        lotteryEntryId = id,
        campsiteId = "camp-1",
        entrantId = entrant,
        ownerId = "owner-1",
        guests = guests,
        startDate = "2099-06-10",
        endDate = "2099-06-12",
        status = status
    )

    /**
     * Shows the screen. [byFilter] is what the controller would return for each filter,
     * so choosing a tab swaps the list the same way the real screen does.
     */
    private fun showScreen(
        campsites: List<Campsite>,
        byFilter: Map<ReservationFilter, List<ReservationModel>>
    ) {
        composeRule.setContent {
            var filter by remember { mutableStateOf(ReservationFilter.PENDING) }
            var campsiteId by remember { mutableStateOf<String?>(campsites.firstOrNull()?.id) }

            ReservationScreen(
                campsites = campsites,
                selectedCampsiteId = campsiteId,
                selectedFilter = filter,
                reservations = byFilter[filter] ?: emptyList(),
                viewerIsOwner = true,
                entrantNameOf = { entrantId -> namesById[entrantId] ?: "unknown" },
                currentUserId = "owner-1",
                onCampsiteSelected = {
                    campsiteId = it
                    campsitesAsked.add(it)
                },
                onFilterSelected = {
                    filter = it
                    filtersAsked.add(it)
                },
                onBack = { wentBack = true }
            )
        }
    }

    // ---------- US 02.07.01 ----------

    @Test
    fun test_ThePendingTabShowsAPendingReservationWithItsDetails() {
        val pending = reservation("l1_u1", "u1", 4, ReservationStatus.PENDING)
        showScreen(listOf(pineHollow), mapOf(ReservationFilter.PENDING to listOf(pending)))

        // the name shows in the campsite selector and again as the card's title
        composeRule.onAllNodesWithText("Pine Hollow").assertCountEquals(2)
        composeRule.onNodeWithText("Booked by Una Ames").assertIsDisplayed()
        composeRule.onNodeWithText("Guests: 4").assertIsDisplayed()
        composeRule.onNodeWithText("From: Jun 10, 2099").assertIsDisplayed()
        composeRule.onNodeWithText("Until: Jun 12, 2099").assertIsDisplayed()
        composeRule.onNodeWithText("Status: Awaiting confirmation").assertIsDisplayed()
    }

    @Test
    fun test_TheActiveTabShowsOnlyTheActiveReservations() {
        val pending = reservation("l1_u1", "u1", 4, ReservationStatus.PENDING)
        val active = reservation("l2_u2", "u2", 2, ReservationStatus.ACTIVE)
        showScreen(
            listOf(pineHollow),
            mapOf(
                ReservationFilter.PENDING to listOf(pending),
                ReservationFilter.ACTIVE to listOf(active)
            )
        )

        composeRule.onNodeWithTag("reservation_tab_active").performClick()

        composeRule.onNodeWithText("Booked by Ben Ito").assertIsDisplayed()
        composeRule.onNodeWithText("Booked by Una Ames").assertDoesNotExist()
        assertEquals(listOf(ReservationFilter.ACTIVE), filtersAsked)
    }

    @Test
    fun test_SeveralReservationsAreEachListedOnTheirOwnCard() {
        val first = reservation("l1_u1", "u1", 4, ReservationStatus.PENDING)
        val second = reservation("l2_u2", "u2", 2, ReservationStatus.PENDING)
        showScreen(
            listOf(pineHollow),
            mapOf(ReservationFilter.PENDING to listOf(first, second))
        )

        composeRule.onNodeWithText("Booked by Una Ames").assertIsDisplayed()
        composeRule.onNodeWithText("Booked by Ben Ito").assertIsDisplayed()
    }

    @Test
    fun test_AnEmptyPendingListSaysSoInsteadOfShowingABlankScreen() {
        showScreen(listOf(pineHollow), emptyMap())

        composeRule.onNodeWithText("No pending reservations found.").assertIsDisplayed()
    }

    @Test
    fun test_AnEmptyActiveListSaysSo() {
        showScreen(listOf(pineHollow), emptyMap())

        composeRule.onNodeWithTag("reservation_tab_active").performClick()

        composeRule.onNodeWithText("No active reservations found.").assertIsDisplayed()
    }

    // ---------- US 02.07.02 ----------

    @Test
    fun test_ThePastTabShowsFinishedReservations() {
        val finished = reservation("l3_u3", "u3", 3, ReservationStatus.PAST)
        showScreen(listOf(pineHollow), mapOf(ReservationFilter.PAST to listOf(finished)))

        composeRule.onNodeWithTag("reservation_tab_past").performClick()

        composeRule.onNodeWithText("Booked by Cy Park").assertIsDisplayed()
        composeRule.onNodeWithText("Status: Completed").assertIsDisplayed()
    }

    @Test
    fun test_AnEmptyPastListSaysSo() {
        showScreen(listOf(pineHollow), emptyMap())

        composeRule.onNodeWithTag("reservation_tab_past").performClick()

        composeRule.onNodeWithText("No past reservations found.").assertIsDisplayed()
    }

    // ---------- US 02.07.03 ----------

    @Test
    fun test_TheCancelledTabShowsCancelledReservations() {
        val cancelled = reservation("l4_u4", "u4", 5, ReservationStatus.CANCELLED)
        showScreen(
            listOf(pineHollow),
            mapOf(ReservationFilter.CANCELLED to listOf(cancelled))
        )

        composeRule.onNodeWithTag("reservation_tab_cancelled").performClick()

        composeRule.onNodeWithText("Booked by Dee Roy").assertIsDisplayed()
        composeRule.onNodeWithText("Status: Cancelled").assertIsDisplayed()
    }

    @Test
    fun test_AnEmptyCancelledListSaysSo() {
        showScreen(listOf(pineHollow), emptyMap())

        composeRule.onNodeWithTag("reservation_tab_cancelled").performClick()

        composeRule.onNodeWithText("No cancelled reservations found.").assertIsDisplayed()
    }

    @Test
    fun test_CancelledReservationsDoNotShowUpOnThePendingTab() {
        val pending = reservation("l1_u1", "u1", 4, ReservationStatus.PENDING)
        val cancelled = reservation("l4_u4", "u4", 5, ReservationStatus.CANCELLED)
        showScreen(
            listOf(pineHollow),
            mapOf(
                ReservationFilter.PENDING to listOf(pending),
                ReservationFilter.CANCELLED to listOf(cancelled)
            )
        )

        composeRule.onNodeWithText("Booked by Una Ames").assertIsDisplayed()
        composeRule.onNodeWithText("Booked by Dee Roy").assertDoesNotExist()
    }

    // ---------- choosing the campsite ----------

    @Test
    fun test_AnOwnerWithTwoCampsitesCanPickWhichOneToLookAt() {
        showScreen(listOf(pineHollow, lakeside), emptyMap())

        composeRule.onAllNodesWithTag("campsite_choice").assertCountEquals(2)
        composeRule.onNodeWithText("Lakeside").performClick()

        assertEquals(listOf("camp-2"), campsitesAsked)
    }

    @Test
    fun test_TheSelectedCampsiteIsMarkedAsSelected() {
        showScreen(listOf(pineHollow, lakeside), emptyMap())

        composeRule.onNodeWithText("Selected").assertIsDisplayed()
        composeRule.onNodeWithText("Tap to select").assertIsDisplayed()
    }

    @Test
    fun test_AnOwnerWithNoCampsitesSeesNoCampsiteSelected() {
        showScreen(emptyList(), emptyMap())

        composeRule.onNodeWithText("No campsite selected").assertIsDisplayed()
        composeRule.onAllNodesWithTag("campsite_choice").assertCountEquals(0)
    }

    @Test
    fun test_TheBackButtonLeavesTheScreen() {
        showScreen(listOf(pineHollow), emptyMap())

        composeRule.onNodeWithTag("reservation_back").performClick()

        assertTrue(wentBack)
    }
}