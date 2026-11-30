package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the entrant's Reservations tab:
 *  - US 01.06.01: an entrant sees their active reservations.
 *  - US 01.06.02: an entrant sees their past reservations, finished, cancelled and rejected.
 *  - US 01.07.01: an entrant cancels a reservation, but only after confirming the pop-up.
 *  - US 01.07.02: a cancelled reservation offers its cancellation receipt (CSV) to download.
 *  - US 01.14.01: an entrant can open a message to the campsite owner from a reservation.
 *
 * Each test drives the real screen the way an entrant would. The screen reports what the
 * entrant chose through callbacks, so nothing touches Firebase.
 */

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.ReservationStatus
import com.example.campbnb.ui.screens.EntrantReservationScreen
import com.example.campbnb.ui.screens.ReservationsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EntrantReservationsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val cancelled = mutableListOf<ReservationModel>()
    private val messaged = mutableListOf<String>()
    private val receipts = mutableListOf<ReservationModel>()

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

    /** An upcoming reservation (dates far ahead, so it stays upcoming whenever the test runs). */
    private fun upcoming() = ReservationModel(
        lotteryEntryId = "lottery-1_u1",
        campsiteId = "camp-1",
        entrantId = "u1",
        ownerId = "owner-1",
        guests = 4,
        startDate = "2099-06-10",
        endDate = "2099-06-12",
        status = ReservationStatus.PENDING
    )

    private fun cancelledReservation() = ReservationModel(
        lotteryEntryId = "lottery-2_u1",
        campsiteId = "camp-2",
        entrantId = "u1",
        ownerId = "owner-1",
        guests = 2,
        startDate = "2099-07-01",
        endDate = "2099-07-03",
        status = ReservationStatus.CANCELLED
    )

    private fun finishedReservation() = ReservationModel(
        lotteryEntryId = "lottery-3_u1",
        campsiteId = "camp-1",
        entrantId = "u1",
        ownerId = "owner-1",
        guests = 3,
        startDate = "2020-05-01",
        endDate = "2020-05-03",
        status = ReservationStatus.PAST
    )

    private fun showScreen(
        active: List<ReservationModel>,
        past: List<ReservationModel>
    ) {
        composeRule.setContent {
            var tab by remember { mutableStateOf(ReservationsTab.ACTIVE) }
            var selected by remember { mutableStateOf<ReservationModel?>(null) }

            EntrantReservationScreen(
                activeReservations = active,
                pastReservations = past,
                lotteryEntries = emptyList(),
                campsitesById = mapOf("camp-1" to pineHollow, "camp-2" to lakeside),
                selectedTab = tab,
                onTabSelected = { tab = it },
                selected = selected,
                onSelect = { selected = it },
                onCloseDetails = { selected = null },
                onCancelConfirmed = { cancelled.add(it) },
                cancelling = false,
                onMessageOwner = { messaged.add(it) },
                onDownloadReceipt = { receipts.add(it) }
            )
        }
    }

    private fun openPastTab() {
        composeRule.onNodeWithText("Past").performClick()
    }

    // ---------- US 01.06.01 ----------

    @Test
    fun test_TheActiveTabListsAnUpcomingReservationWithItsDetails() {
        showScreen(listOf(upcoming()), emptyList())

        composeRule.onAllNodesWithTag("entrant_reservation_card").assertCountEquals(1)
        composeRule.onNodeWithText("Pine Hollow").assertIsDisplayed()
        composeRule.onNodeWithText("Hinton, AB").assertIsDisplayed()
        composeRule.onNodeWithText("4 guests").assertIsDisplayed()
        composeRule.onNodeWithText("Upcoming").assertIsDisplayed()
    }

    @Test
    fun test_AnEntrantWithNoActiveReservationsIsToldSo() {
        showScreen(emptyList(), emptyList())

        composeRule.onNodeWithText("No active reservations").assertIsDisplayed()
        composeRule.onAllNodesWithTag("entrant_reservation_card").assertCountEquals(0)
    }

    @Test
    fun test_PastReservationsDoNotAppearOnTheActiveTab() {
        showScreen(listOf(upcoming()), listOf(finishedReservation()))

        composeRule.onAllNodesWithTag("entrant_reservation_card").assertCountEquals(1)
        composeRule.onNodeWithText("Completed").assertDoesNotExist()
    }

    // ---------- US 01.06.02 ----------

    @Test
    fun test_ThePastTabListsFinishedAndCancelledReservations() {
        showScreen(
            listOf(upcoming()),
            listOf(cancelledReservation(), finishedReservation())
        )

        openPastTab()

        composeRule.onAllNodesWithTag("entrant_reservation_card").assertCountEquals(2)
        composeRule.onNodeWithText("Cancelled").assertIsDisplayed()
        composeRule.onNodeWithText("Completed").assertIsDisplayed()
        composeRule.onNodeWithText("Upcoming").assertDoesNotExist()
    }

    @Test
    fun test_AnEntrantWithNoPastReservationsIsToldSo() {
        showScreen(listOf(upcoming()), emptyList())

        openPastTab()

        composeRule.onNodeWithText("No past reservations").assertIsDisplayed()
    }

    @Test
    fun test_ARejectedReservationIsMarkedRejectedInThePastList() {
        val rejected = cancelledReservation().copy(status = ReservationStatus.REJECTED)
        showScreen(emptyList(), listOf(rejected))

        openPastTab()

        composeRule.onNodeWithText("Rejected").assertIsDisplayed()
    }

    // ---------- US 01.07.01 ----------

    @Test
    fun test_AnEntrantCancelsAReservationAfterConfirming() {
        val reservation = upcoming()
        showScreen(listOf(reservation), emptyList())

        composeRule.onNodeWithTag("entrant_reservation_card").performClick()
        composeRule.onNodeWithTag("cancel_reservation_button").performScrollTo().performClick()

        composeRule.onNodeWithText("Cancel this reservation?").assertIsDisplayed()
        assertTrue("nothing is cancelled before the entrant confirms", cancelled.isEmpty())

        composeRule.onNodeWithTag("cancel_confirm").performClick()

        assertEquals(1, cancelled.size)
        assertEquals("lottery-1_u1", cancelled[0].lotteryEntryId)
    }

    @Test
    fun test_KeepingTheReservationCancelsNothing() {
        showScreen(listOf(upcoming()), emptyList())

        composeRule.onNodeWithTag("entrant_reservation_card").performClick()
        composeRule.onNodeWithTag("cancel_reservation_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("cancel_decline").performClick()

        composeRule.onNodeWithText("Cancel this reservation?").assertDoesNotExist()
        assertTrue("the reservation was kept", cancelled.isEmpty())
    }

    @Test
    fun test_AReservationThatIsAlreadyOverCannotBeCancelled() {
        showScreen(emptyList(), listOf(finishedReservation()))

        openPastTab()
        composeRule.onNodeWithTag("entrant_reservation_card").performClick()

        composeRule.onNodeWithTag("cancel_reservation_button").assertDoesNotExist()
    }

    @Test
    fun test_TheBackButtonReturnsToTheList() {
        showScreen(listOf(upcoming()), emptyList())

        composeRule.onNodeWithTag("entrant_reservation_card").performClick()
        composeRule.onNodeWithTag("reservation_details_back").performClick()

        composeRule.onAllNodesWithTag("entrant_reservation_card").assertCountEquals(1)
    }

    // ---------- US 01.07.02 ----------

    @Test
    fun test_ACancelledReservationOffersTheCancellationReceipt() {
        val reservation = cancelledReservation()
        showScreen(emptyList(), listOf(reservation))

        openPastTab()
        composeRule.onNodeWithTag("entrant_reservation_card").performClick()
        composeRule.onNodeWithTag("download_receipt_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("download_receipt_button").performClick()

        assertEquals(1, receipts.size)
        assertEquals("lottery-2_u1", receipts[0].lotteryEntryId)
    }

    @Test
    fun test_AnActiveReservationHasNoCancellationReceipt() {
        showScreen(listOf(upcoming()), emptyList())

        composeRule.onNodeWithTag("entrant_reservation_card").performClick()

        composeRule.onNodeWithTag("download_receipt_button").assertDoesNotExist()
    }

    @Test
    fun test_AFinishedStayHasNoCancellationReceipt() {
        showScreen(emptyList(), listOf(finishedReservation()))

        openPastTab()
        composeRule.onNodeWithTag("entrant_reservation_card").performClick()

        composeRule.onNodeWithTag("download_receipt_button").assertDoesNotExist()
    }

    // ---------- US 01.14.01 ----------

    @Test
    fun test_AnEntrantCanMessageTheOwnerOfAnActiveReservation() {
        showScreen(listOf(upcoming()), emptyList())

        composeRule.onNodeWithTag("entrant_reservation_card").performClick()
        composeRule.onNodeWithText("Message owner").performScrollTo().performClick()

        assertEquals(listOf("lottery-1_u1"), messaged)
    }

    @Test
    fun test_ACancelledReservationOffersNoMessageButton() {
        showScreen(emptyList(), listOf(cancelledReservation()))

        openPastTab()
        composeRule.onNodeWithTag("entrant_reservation_card").performClick()

        composeRule.onNodeWithText("Message owner").assertDoesNotExist()
    }
}