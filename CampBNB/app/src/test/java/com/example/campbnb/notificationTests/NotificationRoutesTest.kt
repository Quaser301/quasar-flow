
package com.example.campbnb.notificationTests

import com.example.campbnb.models.Notification
import com.example.campbnb.models.NotificationAudience
import com.example.campbnb.models.NotificationType
import com.example.campbnb.notifications.NotificationRoutes
import com.example.campbnb.Screen
import com.example.campbnb.ui.screens.ReservationsTab
import com.example.campbnb.controller.ReservationFilter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRoutesTest {

    @Test
    fun win_opens_lottery_tab() {
        assertEquals(
            "bookings/lottery",
            NotificationRoutes.routeFor(
                Notification(type = NotificationType.WIN, lotteryId = "lot-1")
            )
        )
    }

    @Test
    fun win_without_lottery_id_still_opens_lottery_tab() {
        assertEquals(
            "bookings/lottery",
            NotificationRoutes.routeFor(Notification(type = NotificationType.WIN))
        )
    }

    @Test
    fun lose_opens_lottery_tab() {
        assertEquals(
            "bookings/lottery",
            NotificationRoutes.routeFor(Notification(type = NotificationType.LOSE))
        )
    }

    @Test
    fun invite_opens_its_lottery_or_falls_back_to_inbox() {
        assertEquals(
            "booking/lot-1",
            NotificationRoutes.routeFor(
                Notification(type = NotificationType.INVITE, lotteryId = "lot-1")
            )
        )

        assertEquals(
            "notifications",
            NotificationRoutes.routeFor(Notification(type = NotificationType.INVITE))
        )
    }

    @Test
    fun confirmation_routes_by_audience() {
        assertEquals(
            "reservations/pending",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.OWNER
                )
            )
        )

        assertEquals(
            "bookings/active",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.ENTRANT
                )
            )
        )

        assertEquals(
            "notifications",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.GENERAL
                )
            )
        )
    }

    @Test
    fun cancellation_routes_by_audience() {
        assertEquals(
            "reservations/cancelled",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.OWNER
                )
            )
        )

        assertEquals(
            "bookings/past",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.ENTRANT
                )
            )
        )

        assertEquals(
            "notifications",
            NotificationRoutes.routeFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.GENERAL
                )
            )
        )
    }

    @Test
    fun owner_notice_and_rejection_open_their_current_destinations() {
        assertEquals(
            "notifications",
            NotificationRoutes.routeFor(Notification(type = NotificationType.OWNER_NOTICE))
        )

        assertEquals(
            "bookings/past",
            NotificationRoutes.routeFor(Notification(type = NotificationType.REJECTION))
        )
    }

    @Test
    fun message_opens_its_chat_or_messages_tab() {
        assertEquals(
            "chat/res-9",
            NotificationRoutes.routeFor(
                Notification(type = NotificationType.MESSAGE, reservationId = "res-9")
            )
        )

        assertEquals(
            "messages",
            NotificationRoutes.routeFor(Notification(type = NotificationType.MESSAGE))
        )
    }

    @Test
    fun screen_for_maps_win_and_lose_to_lottery_tab() {
        val expected = Screen.Bookings(initialTab = ReservationsTab.LOTTERY)

        assertEquals(
            expected,
            NotificationRoutes.screenFor(Notification(type = NotificationType.WIN))
        )

        assertEquals(
            expected,
            NotificationRoutes.screenFor(Notification(type = NotificationType.LOSE))
        )
    }

    @Test
    fun screen_for_maps_invite_to_typed_booking_entry() {
        assertEquals(
            Screen.BookingEntry("lot-1"),
            NotificationRoutes.screenFor(
                Notification(type = NotificationType.INVITE, lotteryId = "lot-1")
            )
        )

        assertEquals(
            Screen.Notifications,
            NotificationRoutes.screenFor(Notification(type = NotificationType.INVITE))
        )
    }

    @Test
    fun screen_for_maps_confirmation_by_audience() {
        assertEquals(
            Screen.Reservations(initialFilter = ReservationFilter.PENDING),
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.OWNER
                )
            )
        )

        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.ACTIVE),
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.ENTRANT
                )
            )
        )

        assertEquals(
            Screen.Notifications,
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CONFIRMATION,
                    audience = NotificationAudience.GENERAL
                )
            )
        )
    }

    @Test
    fun screen_for_maps_cancellation_by_audience() {
        assertEquals(
            Screen.Reservations(initialFilter = ReservationFilter.CANCELLED),
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.OWNER
                )
            )
        )

        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.PAST),
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.ENTRANT
                )
            )
        )

        assertEquals(
            Screen.Notifications,
            NotificationRoutes.screenFor(
                Notification(
                    type = NotificationType.CANCELLATION,
                    audience = NotificationAudience.GENERAL
                )
            )
        )
    }

    @Test
    fun screen_for_maps_owner_notice_and_rejection() {
        assertEquals(
            Screen.Notifications,
            NotificationRoutes.screenFor(Notification(type = NotificationType.OWNER_NOTICE))
        )

        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.PAST),
            NotificationRoutes.screenFor(Notification(type = NotificationType.REJECTION))
        )
    }

    @Test
    fun screen_for_maps_message_to_typed_chat_entry() {
        assertEquals(
            Screen.ChatReservationEntry("res-9"),
            NotificationRoutes.screenFor(
                Notification(type = NotificationType.MESSAGE, reservationId = "res-9")
            )
        )

        assertEquals(
            Screen.Messages,
            NotificationRoutes.screenFor(Notification(type = NotificationType.MESSAGE))
        )
    }

    @Test
    fun intent_text_decodes_owner_reservation_filters() {
        assertEquals(
            Screen.Reservations(initialFilter = ReservationFilter.PENDING),
            NotificationRoutes.screenFromIntentText("reservations/pending")
        )

        assertEquals(
            Screen.Reservations(initialFilter = ReservationFilter.CANCELLED),
            NotificationRoutes.screenFromIntentText("reservations/cancelled")
        )

        assertEquals(
            Screen.Reservations(),
            NotificationRoutes.screenFromIntentText("reservations")
        )
    }

    @Test
    fun intent_text_decodes_booking_tabs() {
        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.LOTTERY),
            NotificationRoutes.screenFromIntentText("bookings/lottery")
        )

        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.ACTIVE),
            NotificationRoutes.screenFromIntentText("bookings/active")
        )

        assertEquals(
            Screen.Bookings(initialTab = ReservationsTab.PAST),
            NotificationRoutes.screenFromIntentText("bookings/past")
        )
    }

    @Test
    fun intent_text_decodes_other_destinations() {
        assertEquals(
            Screen.Notifications,
            NotificationRoutes.screenFromIntentText("notifications")
        )

        assertEquals(
            Screen.Messages,
            NotificationRoutes.screenFromIntentText("messages")
        )

        assertEquals(
            Screen.BookingEntry("lot-1"),
            NotificationRoutes.screenFromIntentText("booking/lot-1")
        )

        assertEquals(
            Screen.ChatReservationEntry("res-9"),
            NotificationRoutes.screenFromIntentText("chat/res-9")
        )

        assertNull(NotificationRoutes.screenFromIntentText("unknown"))
    }

    @Test
    fun typed_and_text_routes_agree_for_every_notification_type_and_audience() {
        val notifications = NotificationType.entries.flatMap { type ->
            NotificationAudience.entries.map { audience ->
                Notification(
                    type = type,
                    audience = audience,
                    lotteryId = "lot-1",
                    reservationId = "res-9"
                )
            }
        }

        notifications.forEach { notification ->
            assertEquals(
                "Mismatch for ${notification.type} / ${notification.audience}",
                NotificationRoutes.screenFor(notification),
                NotificationRoutes.screenFromIntentText(
                    NotificationRoutes.routeFor(notification)
                )
            )
        }
    }
}
