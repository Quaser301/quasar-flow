package com.example.campbnb.notifications

import com.example.campbnb.models.NotificationType
import com.example.campbnb.models.Notification
import com.example.campbnb.ui.screens.ReservationsTab
import com.example.campbnb.Screen
import com.example.campbnb.controller.ReservationFilter
import com.example.campbnb.models.NotificationAudience

/**
 * Resolves what a tapped notification opens, both ways it crosses the app:
 * [screenFor] names the in-app destination as a typed [Screen] route — the
 * compiler-checked vocabulary every in-app tap navigates by — and [routeFor]
 * writes the same decision as the ONE text format the Android Intent extra
 * carries across the OS boundary, which [screenFromIntentText] reads back.
 * The two never disagree: both switch on the same notification fields.
 */
object NotificationRoutes {
    const val EXTRA_ROUTE = "campbnb.route"
    const val EXTRA_NOTIFICATION_ID = "campbnb.notificationId"

    const val NOTIFICATIONS = "notifications"
    const val MESSAGES = "messages"
    const val BOOKING = "booking"
    const val RESERVATIONS = "reservations"
    const val CHAT = "chat"

    fun routeFor(n: Notification): String = when (n.type) {
        NotificationType.WIN -> "bookings/lottery"
        // An invitation opens the lottery the invited owner was asked to join.
        NotificationType.INVITE ->
            if (n.lotteryId.isNotBlank()) "$BOOKING/${n.lotteryId}" else NOTIFICATIONS

        NotificationType.CONFIRMATION ->
            when (n.audience) {
                NotificationAudience.OWNER -> "reservations/pending"
                NotificationAudience.ENTRANT -> "bookings/active"
                NotificationAudience.GENERAL -> NOTIFICATIONS
            }

        NotificationType.LOSE -> "bookings/lottery"

        // A waitlist notice an owner sent carries the entrant's lottery: it opens the
        // Lottery tab. Any other owner notice opens the notices view.
        NotificationType.OWNER_NOTICE ->
            if (n.audience == NotificationAudience.ENTRANT && n.lotteryId.isNotBlank())
                "bookings/lottery"
            else NOTIFICATIONS

        NotificationType.CANCELLATION ->
            when (n.audience) {
                NotificationAudience.OWNER -> "reservations/cancelled"
                NotificationAudience.ENTRANT -> "bookings/past"
                NotificationAudience.GENERAL -> NOTIFICATIONS
            }
        NotificationType.REJECTION -> "bookings/past"

        NotificationType.MESSAGE ->
            if (n.reservationId.isNotBlank()) "$CHAT/${n.reservationId}" else
                MESSAGES
    }

    /**
     * The in-app destination a tap of [n] opens, as a typed [Screen] route: every
     * in-app notice tap navigates by this, so a renamed or removed screen breaks the
     * caller at compile time rather than opening a dead string route at runtime.
     *
     * @param n The tapped notification.
     * @return The screen the notice names; the notices view when it names none.
     */
    fun screenFor(n: Notification): Screen = when (n.type) {
        NotificationType.WIN ->
            Screen.Bookings(initialTab = ReservationsTab.LOTTERY)

        NotificationType.INVITE ->
            if (n.lotteryId.isNotBlank()) Screen.BookingEntry(n.lotteryId) else Screen.Notifications

        NotificationType.CONFIRMATION ->
            when (n.audience) {
                NotificationAudience.OWNER ->
                    Screen.Reservations(initialFilter = ReservationFilter.PENDING)
                NotificationAudience.ENTRANT ->
                    Screen.Bookings(initialTab = ReservationsTab.ACTIVE)
                NotificationAudience.GENERAL -> Screen.Notifications
            }

        NotificationType.LOSE ->
            Screen.Bookings(initialTab = ReservationsTab.LOTTERY)

        NotificationType.OWNER_NOTICE ->
            if (n.audience == NotificationAudience.ENTRANT && n.lotteryId.isNotBlank())
                Screen.Bookings(initialTab = ReservationsTab.LOTTERY)
            else Screen.Notifications

        NotificationType.CANCELLATION ->
            when (n.audience) {
                NotificationAudience.OWNER ->
                    Screen.Reservations(initialFilter = ReservationFilter.CANCELLED)
                NotificationAudience.ENTRANT ->
                    Screen.Bookings(initialTab = ReservationsTab.PAST)
                NotificationAudience.GENERAL -> Screen.Notifications
            }
        NotificationType.REJECTION ->
            Screen.Bookings(initialTab = ReservationsTab.PAST)

        NotificationType.MESSAGE ->
            if (n.reservationId.isNotBlank()) Screen.ChatReservationEntry(n.reservationId) else
                Screen.Messages
    }

    /**
     * Reads one [routeFor] text back as the screen to open: the pending-route
     * bridge hands the Intent's text to the app graph, which navigates the screen
     * it names. Text that names no known route returns null: nothing is opened.
     *
     * @param intentRoute The text carried by the tap Intent's [EXTRA_ROUTE] extra.
     * @return The screen the text names, or null when it names none.
     */
    fun screenFromIntentText(intentRoute: String): Screen? = when {
        intentRoute == RESERVATIONS -> Screen.Reservations()
        intentRoute == "$RESERVATIONS/pending" ->
            Screen.Reservations(initialFilter = ReservationFilter.PENDING)
        intentRoute == "$RESERVATIONS/cancelled" ->
            Screen.Reservations(initialFilter = ReservationFilter.CANCELLED)
        intentRoute == "bookings/lottery" ->
            Screen.Bookings(initialTab = ReservationsTab.LOTTERY)
        intentRoute == "bookings/active" ->
            Screen.Bookings(initialTab = ReservationsTab.ACTIVE)
        intentRoute == "bookings/past" ->
            Screen.Bookings(initialTab = ReservationsTab.PAST)
        intentRoute == NOTIFICATIONS -> Screen.Notifications
        intentRoute == MESSAGES -> Screen.Messages
        intentRoute.startsWith("$BOOKING/") ->
            Screen.BookingEntry(intentRoute.substringAfter("$BOOKING/"))
        intentRoute.startsWith("$CHAT/") ->
            Screen.ChatReservationEntry(intentRoute.substringAfter("$CHAT/"))
        else -> null
    }
}