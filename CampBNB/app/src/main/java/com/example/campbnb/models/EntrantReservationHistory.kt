package com.example.campbnb.models

/** The two sub-views of an entrant's reservation history (US 01.07.01). */
enum class ReservationHistoryTab { ACTIVE, PAST }

/** Why a reservation sits in the past tab, so the list can mark it. */
enum class PastReason { CANCELLED, REJECTED, COMPLETED }

/**
 * Whether a reservation is still live: pending or active, and not yet ended.
 * Cancelled, rejected and past reservations are not live. Only a live reservation
 * can be cancelled.
 *
 * @param reservation The reservation to check.
 * @param today Today as yyyy-MM-dd. Defaults to the device's current date.
 */
fun isActiveReservation(
    reservation: ReservationModel,
    today: String = DateUtils.today()
): Boolean =
    (reservation.status == ReservationStatus.PENDING ||
            reservation.status == ReservationStatus.ACTIVE) &&
            reservation.endDate >= today
/**
 * The reservations one tab of the history shows.
 *
 * Active: live reservations, soonest start first. Past: everything else (cancelled,
 * rejected or ended), most recently ended first.
 *
 * @param all Every reservation of the entrant, any status.
 * @param tab Which tab to build.
 * @param today Today as yyyy-MM-dd. Defaults to the device's current date.
 */
fun reservationsForTab(
    all: List<ReservationModel>,
    tab: ReservationHistoryTab,
    today: String = DateUtils.today()
): List<ReservationModel> = when (tab) {
    ReservationHistoryTab.ACTIVE ->
        all.filter { isActiveReservation(it, today) }.sortedBy { it.startDate }
    ReservationHistoryTab.PAST ->
        all.filterNot { isActiveReservation(it, today) }.sortedByDescending { it.endDate }
}

/**
 * Why a past reservation is no longer active. Cancelled and rejected are told apart from
 * a reservation that simply ran out its dates (status PAST, or a PENDING/ACTIVE one the
 * app has not moved to PAST yet), which counts as completed.
 */
fun pastReasonOf(reservation: ReservationModel): PastReason = when (reservation.status) {
    ReservationStatus.CANCELLED -> PastReason.CANCELLED
    ReservationStatus.REJECTED -> PastReason.REJECTED
    ReservationStatus.PAST,
    ReservationStatus.PENDING,
    ReservationStatus.ACTIVE -> PastReason.COMPLETED
}

/**
 * Whether the entrant has finished a stay on this reservation, which is what lets them rate and
 * review the campsite (US 01.13.01, 01.13.02). It is the same test the history's Past tab uses to
 * mark a reservation "Completed": the dates have ended and it was not cancelled or rejected.
 *
 * @param reservation The reservation to check.
 * @param today Today as yyyy-MM-dd. Defaults to the device's current date.
 */
fun hasCompletedStay(
    reservation: ReservationModel,
    today: String = DateUtils.today()
): Boolean {
    if (isActiveReservation(reservation, today)) {
        return false
    }
    return pastReasonOf(reservation) == PastReason.COMPLETED
}