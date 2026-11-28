package com.example.campbnb.tabs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.controller.UserController
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.data.SentNotificationsRepository
import com.example.campbnb.models.UserModel
import com.example.campbnb.notifications.NotificationRoutes
import com.example.campbnb.Screen
import com.example.campbnb.ui.inbox.NotificationInboxScreen
import com.example.campbnb.ui.inbox.NotificationViewModel
import com.example.campbnb.ui.components.profileLabelOf
import com.example.campbnb.ui.components.unresolvableProfileLabel
import com.example.campbnb.ui.notification.NotificationLogScreen
import com.example.campbnb.viewModels.simpleViewModelFactory


/**
 * The notices the current viewer received. viewModel() keeps the same inbox (and its
 * Firestore listener) across recompositions. Tapping a notice runs the app's own bridge:
 * the typed screen that notice names, so an owner's tap opens the same destination any
 * other entry to that notice would.
 */
@Composable
fun ReceivedNoticesTab(
    userId: String,
    notificationController: NotificationController,
    onNavToNotif: (screen: Screen) -> Unit,
    deleteNotice: (String, (removed: Boolean) -> Unit) -> Unit = { _, _ -> },
) {
    val inboxViewModel: NotificationViewModel = viewModel(
        key = "notification-inbox-$userId",
        factory = simpleViewModelFactory {
            NotificationViewModel(notificationController, userId)
        }
    )
    NotificationInboxScreen(viewModel = inboxViewModel, navToNotification = { notification ->
        onNavToNotif(NotificationRoutes.screenFor(notification))
    }, deleteNotice = deleteNotice)
}

/**
 * The "Sent Notifications" of the current viewer: the notices they caused, read through a
 * repository scoped to their own id, drawn by the notification log. A viewer listing their
 * own correspondence is not shown the raw database keys an admin looks entries up by, nor
 * where a notice they sent opens on the other end — both are the admin's debug view's.
 *
 * The references the listing holds name people, so they are looked up: the saved users are
 * loaded when the listing opens and the log watches the model, so a name shows even when
 * the users arrive after the log read. A reference that matches no saved profile keeps the
 * caller's fallback, since only the caller knows whether this viewer may read a raw key.
 */
@Composable
fun SentNoticesTab(
    userId: String,
    repo: NotificationRepository,
    deleteNotice: (String, (removed: Boolean) -> Unit) -> Unit = { _, _ -> },
    unresolvedProfileText: (String) -> String = unresolvableProfileLabel,
    // The saved users the references in the listing are looked up against, and the way
    // they are loaded. Only this listing needs them: the names it draws are the point.
    userController: UserController,
    savedUsers: UserModel,
) {
    LaunchedEffect(userController) {
        userController.loadAllUsers()
    }
    NotificationLogScreen(
        title = "Sent Notifications",
        notificationSource = SentNotificationsRepository(repo, userId),
        rawIdsAllowed = false,
        showOpens = false,
        // Names for the references the listing holds, looked up against the saved users
        // each time they are drawn; a reference no saved profile answers for goes to the
        // caller's fallback.
        profileText = { reference ->
            if (savedUsers.allUsers.any { it.id == reference }) {
                profileLabelOf(reference, savedUsers.allUsers)
            } else {
                unresolvedProfileText(reference)
            }
        },
        savedUsers = savedUsers,
        deleteNotice = deleteNotice
    )
}