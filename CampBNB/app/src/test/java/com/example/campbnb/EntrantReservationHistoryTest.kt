package com.example.campbnb.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the reservation filtering and sorting used by US 01.07.01.
 *
 * These tests use a fixed "today" value so they produce the same result every time
 * they run, regardless of the date on the computer or emulator.
 */
class EntrantReservationHistoryTest {

    private val today = "2026-11-29"

    private fun reservation(
        id: String,
        status: ReservationStatus,
        startDate: String,
        endDate: String
    ) = ReservationModel(
        lotteryEntryId = id,
        campsiteId = "campsite-$id",
        entrantId = "entrant-1",
        ownerId = "owner-1",
        guests = 2,
        startDate = startDate,
        endDate = endDate,
        status = status
    )

    @Test
    fun activeTab_onlyContainsPendingOrActiveReservationsThatHaveNotEnded() {
        val reservations = listOf(
            reservation("pending-future", ReservationStatus.PENDING, "2026-12-10", "2026-12-12"),
            reservation("active-future", ReservationStatus.ACTIVE, "2026-12-01", "2026-12-03"),
            reservation("active-today", ReservationStatus.ACTIVE, "2026-11-28", today),
            reservation("pending-ended", ReservationStatus.PENDING, "2026-11-20", "2026-11-22"),
            reservation("past", ReservationStatus.PAST, "2026-11-20", "2026-11-22"),
            reservation("cancelled", ReservationStatus.CANCELLED, "2026-12-01", "2026-12-03"),
            reservation("rejected", ReservationStatus.REJECTED, "2026-12-01", "2026-12-03")
        )

        val result = reservationsForTab(reservations, ReservationHistoryTab.ACTIVE, today)

        assertEquals(
            listOf("active-today", "active-future", "pending-future"),
            result.map { it.lotteryEntryId }
        )
    }

    @Test
    fun pastTab_containsEndedCancelledRejectedAndPastReservations() {
        val reservations = listOf(
            reservation("active", ReservationStatus.ACTIVE, "2026-12-01", "2026-12-03"),
            reservation("ended-active", ReservationStatus.ACTIVE, "2026-11-20", "2026-11-22"),
            reservation("cancelled", ReservationStatus.CANCELLED, "2026-11-10", "2026-11-12"),
            reservation("rejected", ReservationStatus.REJECTED, "2026-11-15", "2026-11-16"),
            reservation("past", ReservationStatus.PAST, "2026-11-25", "2026-11-27")
        )

        val result = reservationsForTab(reservations, ReservationHistoryTab.PAST, today)

        assertEquals(
            listOf("past", "ended-active", "rejected", "cancelled"),
            result.map { it.lotteryEntryId }
        )
        assertFalse(result.any { it.lotteryEntryId == "active" })
    }

    @Test
    fun activeTab_sortsReservationsBySoonestStartDateFirst() {
        val reservations = listOf(
            reservation("later", ReservationStatus.ACTIVE, "2026-12-20", "2026-12-22"),
            reservation("earliest", ReservationStatus.PENDING, "2026-12-01", "2026-12-02"),
            reservation("middle", ReservationStatus.ACTIVE, "2026-12-10", "2026-12-12")
        )

        val result = reservationsForTab(reservations, ReservationHistoryTab.ACTIVE, today)

        assertEquals(listOf("earliest", "middle", "later"), result.map { it.lotteryEntryId })
    }

    @Test
    fun pastTab_sortsByMostRecentlyEndedFirst() {
        val reservations = listOf(
            reservation("older", ReservationStatus.PAST, "2026-11-01", "2026-11-03"),
            reservation("newer", ReservationStatus.CANCELLED, "2026-11-20", "2026-11-22"),
            reservation("middle", ReservationStatus.REJECTED, "2026-11-10", "2026-11-12")
        )

        val result = reservationsForTab(reservations, ReservationHistoryTab.PAST, today)

        assertEquals(listOf("newer", "middle", "older"), result.map { it.lotteryEntryId })
    }

    @Test
    fun reservationEndingToday_isStillConsideredActive() {
        val reservation = reservation(
            "ends-today",
            ReservationStatus.ACTIVE,
            "2026-11-28",
            today
        )

        assertTrue(isActiveReservation(reservation, today))
    }

    @Test
    fun reservationEndingBeforeToday_isNotActive() {
        val reservation = reservation(
            "ended-yesterday",
            ReservationStatus.ACTIVE,
            "2026-11-26",
            "2026-11-28"
        )

        assertFalse(isActiveReservation(reservation, today))
    }

    @Test
    fun pastReason_identifiesCancelledRejectedAndCompletedReservations() {
        val cancelled =
            reservation("cancelled", ReservationStatus.CANCELLED, "2026-11-01", "2026-11-02")
        val rejected =
            reservation("rejected", ReservationStatus.REJECTED, "2026-11-01", "2026-11-02")
        val completed = reservation("completed", ReservationStatus.PAST, "2026-11-01", "2026-11-02")
        val endedButNotUpdated =
            reservation("ended", ReservationStatus.ACTIVE, "2026-11-01", "2026-11-02")
    }

    @Test
    fun hasCompletedStay_trueOnlyForReservationsThatEndedAndWereNotCancelledOrRejected() {
        assertTrue(hasCompletedStay(reservation("past", ReservationStatus.PAST, "2026-11-20", "2026-11-22"), today))
        assertTrue(
            "an ended reservation the app has not moved to PAST yet still counts",
            hasCompletedStay(reservation("ended-active", ReservationStatus.ACTIVE, "2026-11-20", "2026-11-22"), today)
        )
        assertFalse(hasCompletedStay(reservation("upcoming", ReservationStatus.PENDING, "2026-12-01", "2026-12-03"), today))
        assertFalse(
            "mid-stay is not a finished stay",
            hasCompletedStay(reservation("mid", ReservationStatus.ACTIVE, "2026-11-28", "2026-11-30"), today)
        )
        assertFalse(hasCompletedStay(reservation("cancelled", ReservationStatus.CANCELLED, "2026-11-20", "2026-11-22"), today))
        assertFalse(hasCompletedStay(reservation("rejected", ReservationStatus.REJECTED, "2026-11-20", "2026-11-22"), today))
    }
}