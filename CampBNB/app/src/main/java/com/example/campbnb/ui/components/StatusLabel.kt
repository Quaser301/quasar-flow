package com.example.campbnb.ui.components

// AI-assisted (night sweep: shared status labels so owner-facing listings draw app words): written by Qwen 3.8 Flash Next Coder IQ1_M.

import com.example.campbnb.models.LotteryEntryStatus
import com.example.campbnb.models.LotteryStatus
import com.example.campbnb.models.ReservationStatus

/**
 * What a lottery's state is called in a listing an owner reads.
 *
 * The enum names are the database's vocabulary; a person reading their own lottery is
 * told the state in the app's own words. TOTAL: every state has words.
 *
 * @param status The lottery's state, from [Lottery.statusAt].
 * @return The words that state is shown as.
 */
fun describeLotteryStatus(status: LotteryStatus): String = when (status) {
    LotteryStatus.UPCOMING -> "Not open yet"
    LotteryStatus.OPEN -> "Open for entries"
    LotteryStatus.DRAWN -> "Entries drawn"
    LotteryStatus.BOOKING -> "Booking window open"
    LotteryStatus.CLOSED -> "Closed"
}

/**
 * What a reservation's state is called in a listing an owner or an entrant reads.
 *
 * The enum names are the database's vocabulary; the person holding the reservation is
 * told what is waiting for whom. TOTAL: every state has words.
 *
 * @param status The reservation's state, from [ReservationModel.status].
 * @return The words that state is shown as.
 */
fun describeReservationStatus(status: ReservationStatus): String = when (status) {
    ReservationStatus.PENDING -> "Awaiting confirmation"
    ReservationStatus.ACTIVE -> "Confirmed"
    ReservationStatus.PAST -> "Completed"
    ReservationStatus.CANCELLED -> "Cancelled"
    ReservationStatus.REJECTED -> "Declined"
}

/**
 * What an entrant's progress through a lottery is called in a listing they read.
 *
 * Which states a listing SHOWS at all stays the listing's decision; the words are the
 * app's, and one spelling of each. TOTAL: every state has words.
 *
 * @param status The entrant's state, from [WaitingListEntry.status].
 * @return The words that state is shown as.
 */
fun describeLotteryEntryStatus(status: LotteryEntryStatus): String = when (status) {
    LotteryEntryStatus.WAITING_FOR_DRAW -> "Waiting for draw"
    LotteryEntryStatus.WON_AWAITING_RESPONSE -> "Won — response needed"
    LotteryEntryStatus.ACCEPTED -> "Select dates"
    LotteryEntryStatus.DECLINED -> "Declined"
    LotteryEntryStatus.NOT_SELECTED -> "Not selected"
}
