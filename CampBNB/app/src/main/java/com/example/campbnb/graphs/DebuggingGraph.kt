package com.example.campbnb.graphs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.campbnb.Screen
import com.example.campbnb.controller.AdminController
import com.example.campbnb.controller.UserController
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.data.NotificationCommand
import com.example.campbnb.models.UserModel
import com.example.campbnb.ui.admin.AdminProfilesScreen
import com.example.campbnb.ui.components.profileLabelOf
import com.example.campbnb.ui.notification.NotificationLogScreen
import com.example.campbnb.ui.admin.AdminImagesScreen
import com.example.campbnb.data.FirestoreMessageRepository
import com.example.campbnb.data.MessageRepository
import com.example.campbnb.ui.admin.AdminMessagesScreen

// Claude Sonnet 5.5 was prompted for implementation specifics

/**
 * Draws [content] for an admin only. Anyone else who reaches one of the admin screens is
 * sent straight back, so these screens never load or show other users' data to them.
 */
@Composable
private fun AdminOnly(
    userController: UserController,
    onNavBack: () -> Unit,
    content: @Composable () -> Unit
) {
    if (userController.isAdmin()) {
        content()
    } else {
        LaunchedEffect(Unit) { onNavBack() }
    }
}

fun NavGraphBuilder.DebugGraph(
    onNavBack: () -> Unit,

    notificationRepository: NotificationRepository,

    userController: UserController,

    userModel: UserModel,

    adminController: AdminController,

    messageRepository: MessageRepository = FirestoreMessageRepository()
) {
    // Both debug views are registered bare, not under a graph node: a caller that opens
    // one of them from the bottom bar names the screen it wants, and entering a node
    // always loads that graph's own start destination — which here was the profile view,
    // so the notification debugger could never be opened at all. Registered bare, the
    // screen itself is the start, the way the settings and profile tabs already are.
    // The admin's debug tool can remove any entry it lists: the record is gone, so it
    // stops appearing in every listing. A failed removal leaves the entry and the admin
    // taps again, so nothing here reports it. The removal answers with whether the store
    // confirmed it, which is what lets the log re-read itself and drop the entry without
    // the admin tapping Refresh.
    val removeNotice: (String, (removed: Boolean) -> Unit) -> Unit = { id, onRemoved ->
        notificationRepository.run(
            NotificationCommand.Delete(
                notificationId = id,
                onDone = { result ->
                    onRemoved(result.isSuccess)
                }
            )
        )
    }

    composable<Screen.AdminProfileView> {
        AdminOnly(userController, onNavBack) {
            LaunchedEffect(Unit) {
                userController.loadAllUsers()
            }
            AdminProfilesScreen(
                onNavBack,
                userModel,
                adminController
            )
        }
    }

    composable<Screen.AdminNotificationView> {
        AdminOnly(userController, onNavBack) {
            LaunchedEffect(Unit) {
                userController.loadAllUsers()
            }
            NotificationLogScreen(
                title = "Notification Debugging",
                notificationSource = notificationRepository,
                returnFunc = onNavBack,
                // The debug log holds profile references, so it names the users they stand
                // for: the saved users are looked up once above and every reference resolves
                // against them. The log watches the model, so the names show even though the
                // view opens before the users arrive.
                profileText = { userId ->
                    profileLabelOf(userId, userModel.allUsers)
                },
                savedUsers = userModel,
                deleteNotice = removeNotice
            )
        }
    }

    // The admin's Images tab: every uploaded picture, tap one to remove it
    // (US 03.06.01, US 03.03.01).
    composable<Screen.AdminImages> {
        AdminOnly(userController, onNavBack) {
            AdminImagesScreen(
                back = onNavBack,
                adminController = adminController
            )
        }
    }

    // The admin's Messages tab: every owner's sent messages, read-only (US 03.12.01).
    composable<Screen.AdminMessages> {
        AdminOnly(userController, onNavBack) {
            LaunchedEffect(Unit) {
                userController.loadAllUsers()
            }
            AdminMessagesScreen(
                back = onNavBack,
                messageRepository = messageRepository,
                userModel = userModel
            )
        }
    }
}