package com.example.campbnb

import com.example.campbnb.controller.ReservationFilter
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.screens.ReservationsTab
import kotlinx.serialization.Serializable
import com.example.campbnb.ui.shared.AppViewModificationIsValidForCurrentWindowChecker
import com.example.campbnb.viewModels.AppView

// Developer Note: the interface is sealed and its members are named data objects so the
// compiler, not the runtime, knows the complete set of screens: every `is`-check on a
// Screen can be verified exhaustive, no screen can be constructed outside this list, and
// a renamed or removed screen breaks every window that still refers to it at compile
// time. That is what keeps a navigate() call between screens safe.

/**
 * Enumerates every screen the app can display, as one named type per screen.
 *
 * Windows and shared window components refer to screens by type instead of by string,
 * so any navigation between screens is checked against this sealed set at compile time.
 *
 * @see AppViewModificationIsValidForCurrentWindowChecker The shared component that
 * watches the current [AppView] within a screen and returns to a safe screen.
 */
@Serializable
sealed interface Screen {
    // the app's entry point. Only the role is carried here: a route argument can
    // hold a primitive or an enum, and the tab the bar opens on is a Screen, so it
    // travels through the app's session state instead (Dependencies.homeTab).
    @Serializable
    data class Home(val role: UserRole): Screen

    // the screen where a Campsite Owner registers a new campsite.
    @Serializable
    data object CampsiteRegistration : Screen

    @Serializable
    data class EditCampsite(val campsiteId: String): Screen

    // the screen where a Campsite Owner edits their lottery settings.
    // the screen where a Campsite Owner edits/creates their lotteries.
    @Serializable
    data object LotteryEdit: Screen

    // the screen where a Campsite Owner views their lotteries.
    @Serializable
    data object LotteryMonitor: Screen

    @Serializable
    data object LotteryDetails: Screen

    @Serializable
    data object LotteryWaitlist: Screen

    @Serializable
    data object Start: Screen

    @Serializable
    data object Login: Screen

    @Serializable
    data object SignUp: Screen

    @Serializable
    data object Role: Screen

    @Serializable
    data class Settings(val role: UserRole): Screen

    @Serializable
    data class Search(
        val role: UserRole,
        val query: String = "",
        val openFilter: Boolean = false,
        val openHistory: Boolean = false
    ) : Screen

    // the screen that scans a campsite QR code and opens its campsite (US 01.12.01).
    @Serializable
    data class QrScanner(val role: UserRole) : Screen

    // the screen where a Campsite Owner views reservations.
    @Serializable
    data class Reservations(
        val initialFilter: ReservationFilter = ReservationFilter.ACTIVE
    ) : Screen

    @Serializable
    data class CampsiteDetails(val role: UserRole, val campsiteId: String) : Screen

    // the screen where a Campsite Owner views their campsites.
    @Serializable
    data class CampsiteMonitor(val role: UserRole) : Screen

    // one campsite's details page.
    @Serializable
    data class CampsiteDetailsScreen(val role: UserRole, val campsiteId: String): Screen

    @Serializable
    data object Messages : Screen

    @Serializable
    data object Explore : Screen

    @Serializable
    data class Bookings(
        val initialTab: ReservationsTab = ReservationsTab.ACTIVE
    ) : Screen

    @Serializable
    data object Inbox : Screen

    @Serializable
    data object Profile : Screen

    @Serializable
    data object MyCampsites : Screen

    // the admin's log of every message owners sent to entrants (US 03.12.01).
    @Serializable
    data object AdminMessages : Screen

    @Serializable
    data object Flagged : Screen

    @Serializable
    data object AdminProfileView : Screen

    // the admin's browser of every uploaded picture (US 03.06.01).
    @Serializable
    data object AdminImages : Screen

    @Serializable
    data object AdminNotificationView : Screen

    // notification stuff
    @Serializable
    data object Notifications : Screen

    @Serializable
    // The typed destination a tapped RESERVATION-type notice opens — the typed twin of
    // the NotificationRoutes.RESERVATIONS route text (notifications.md pairs the two).
    data object NotifReservations : Screen

    @Serializable
    data class BookingEntry(val lotteryID: String) : Screen

    @Serializable
    data class ChatReservationEntry(val reservationID:String) : Screen

    @Serializable
    data class QrLinkRoute(val campsiteID:String) : Screen

    @Serializable
    data object OldQRCode : Screen
}