package com.example.campbnb.graphs

import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.example.campbnb.Screen
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.data.LotteryRepository
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.data.UserRepository
import com.example.campbnb.database.Database
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.ui.lottery.LotteryDetailsActivity
import com.example.campbnb.ui.lottery.LotteryEditActivity
import com.example.campbnb.ui.lottery.LotteryMonitorActivity
import com.example.campbnb.ui.lottery.LotteryWaitlistActivity
import com.example.campbnb.viewModels.AppViewSetting
import com.example.campbnb.viewModels.LotterySelectedViewModel
import kotlinx.serialization.Serializable
import androidx.navigation.toRoute
import com.example.campbnb.ui.lottery.WaitlistNotificationActivity



fun NavGraphBuilder.LotteryGraph(
    deviceID: String,
    appViewSettings: AppViewSetting,
    lottery: LotterySelectedViewModel,

    notification: NotificationController,
    userRepository: UserRepository,
    lotteryRepository: LotteryRepository,
    campsiteRepository: CampsiteRepository,

    onNavBack: () -> Unit,
    onNavToEditLottery: () -> Unit,
    onNavToLotteryDetails: () -> Unit,
    onNavToWaitlist: () -> Unit,
    onNavToCampsiteWaitlist: (campsiteId: String) -> Unit,
    onNavToWaitlistNotify: (campsiteId: String) -> Unit,
    onGoHome: () -> Unit,
) {
    navigation<NavGraphNodes.LotteryGraph>(startDestination = Screen.LotteryMonitor) {
        composable<Screen.LotteryEdit> {
            val selectedLottery = lottery.selectedLottery.collectAsStateWithLifecycle()
            val activity = remember {
                LotteryEditActivity(
                    onNavBack,
                    // using NavigateUp prevents the user from clicking on the back screen
                    // quickly and navigating too far up
                    onNavBack,
                    appViewSettings
                )
            }
            val model = remember { LotteryModel() }
            val repo = lotteryRepository
            // The user repository gives the edit screen the owner candidates that
            // invitations may be checked for (US 02.04.08).
            val userRepo = userRepository
            val controller = remember {
                LotteryController(
                    model,
                    repo,
                    Database.Lotteries.readEngine(),
                    notification
                ) { System.currentTimeMillis() }
            }
            activity.LotteryEdit(
                model = model,
                controller = controller,
                userRepository = userRepo,
                initialLottery = selectedLottery.value,
                deviceID = deviceID,
                onLotteryUpdated = { newLottery ->
                    lottery.updateLottery(newLottery)
                }
            )
        }

        composable<Screen.LotteryMonitor> {
            val activity = remember {
                LotteryMonitorActivity(
                    onGoHome,
                    onNavBack,
                    {
                        lottery.updateLottery(null)
                        onNavToEditLottery()
                    },
                    { newLottery ->
                        lottery.updateLottery(newLottery)
                        onNavToLotteryDetails()
                    },
                    appViewSettings
                )
            }
            val model = remember { LotteryModel() }
            val repo = lotteryRepository
            val controller = remember {
                LotteryController(
                    model,
                    repo,
                    Database.Lotteries.readEngine(),
                    notification
                ) {
                    System.currentTimeMillis()
                }
            }
            activity.LotteryMonitor(
                model = model,
                controller = controller,
                deviceID = deviceID
            )
        }

        composable<Screen.LotteryDetails> {
            val selectedLottery = lottery.selectedLottery.collectAsStateWithLifecycle()
            val activity = remember {
                LotteryDetailsActivity(
                    returnHome = onGoHome,
                    navigateBackwards = onNavBack,
                    onEditLottery = { selected ->
                        lottery.updateLottery(selected)
                        onNavToEditLottery()
                    },
                    onViewWaitlist = { _ -> onNavToWaitlist() },
                    appViewSettings = appViewSettings,
                    campsiteRepository = campsiteRepository
                )
            }
            val model = remember { LotteryModel() }
            activity.LotteryDetails(
                model = model,
                selectedLottery = selectedLottery.value
            )
        }

        composable<Screen.LotteryWaitlist> {
            val selectedLottery = lottery.selectedLottery.collectAsStateWithLifecycle()
            val activity = remember {
                LotteryWaitlistActivity(
                    onGoHome,
                    onNavBack,
                    appViewSettings = appViewSettings
                )
            }
            val model = remember { LotteryModel() }
            val repo = lotteryRepository
            val controller = remember {
                LotteryController(
                    model,
                    repo,
                    Database.Lotteries.readEngine(),
                    notification
                ) { System.currentTimeMillis() }
            }
            // the saved profiles name the entrants this screen lists
            activity.LotteryWaitlist(
                model = model,
                controller = controller,
                selectedLottery = selectedLottery.value,
                userRepository = userRepository
            )
        }

        // The owner's "Waitlists" screens: the campsites that have a waitlist, one
        // campsite's waitlist, and the page that writes and sends the notice to it.
        composable<Screen.Waitlists> {
            val waitlistActivity = remember {
                WaitlistNotificationActivity(
                    returnHome = onGoHome,
                    navigateBackwards = onNavBack,
                    onOpenWaitlist = onNavToCampsiteWaitlist,
                    onWriteNotification = onNavToWaitlistNotify,
                    onNotificationSent = onNavBack,
                    appViewSettings = appViewSettings
                )
            }
            val waitlistController = remember {
                LotteryController(
                    LotteryModel(),
                    lotteryRepository,
                    Database.Lotteries.readEngine(),
                    notification
                ) { System.currentTimeMillis() }
            }
            waitlistActivity.Waitlists(
                controller = waitlistController,
                deviceID = deviceID
            )
        }

        composable<Screen.WaitlistDetails> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.WaitlistDetails>()
            val waitlistActivity = remember {
                WaitlistNotificationActivity(
                    returnHome = onGoHome,
                    navigateBackwards = onNavBack,
                    onOpenWaitlist = onNavToCampsiteWaitlist,
                    onWriteNotification = onNavToWaitlistNotify,
                    onNotificationSent = onNavBack,
                    appViewSettings = appViewSettings
                )
            }
            val waitlistController = remember {
                LotteryController(
                    LotteryModel(),
                    lotteryRepository,
                    Database.Lotteries.readEngine(),
                    notification
                ) { System.currentTimeMillis() }
            }
            waitlistActivity.WaitlistDetails(
                controller = waitlistController,
                userRepository = userRepository,
                campsiteId = route.campsiteId,
                deviceID = deviceID
            )
        }

        composable<Screen.WaitlistNotify> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.WaitlistNotify>()
            val waitlistActivity = remember {
                WaitlistNotificationActivity(
                    returnHome = onGoHome,
                    navigateBackwards = onNavBack,
                    onOpenWaitlist = onNavToCampsiteWaitlist,
                    onWriteNotification = onNavToWaitlistNotify,
                    // after a send, back to the campsite's waitlist
                    onNotificationSent = onNavBack,
                    appViewSettings = appViewSettings
                )
            }
            val waitlistController = remember {
                LotteryController(
                    LotteryModel(),
                    lotteryRepository,
                    Database.Lotteries.readEngine(),
                    notification
                ) { System.currentTimeMillis() }
            }
            waitlistActivity.WaitlistNotify(
                controller = waitlistController,
                campsiteId = route.campsiteId,
                deviceID = deviceID
            )
        }
    }
}
