package com.example.campbnb

import android.annotation.SuppressLint
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.campbnb.Screen
import com.example.campbnb.graphs.StartupGraph
import com.example.campbnb.graphs.startupGraph
import com.example.campbnb.graphs.exploreGraph
import com.example.campbnb.graphs.campsiteGraph
import com.example.campbnb.graphs.LotteryGraph
import com.example.campbnb.graphs.CorrespondenceGraph
import com.example.campbnb.graphs.ReservationGraph
import com.example.campbnb.graphs.MiscGraph
import com.example.campbnb.graphs.DebugGraph
import com.example.campbnb.graphs.graphStartNodeFor
import com.example.campbnb.controller.CampsiteController
import com.example.campbnb.models.CampsiteModel
import com.example.campbnb.models.Role
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.components.anonymousProfileLabel
import com.example.campbnb.ui.components.unresolvableProfileLabel
import com.example.campbnb.ui.screens.HomeScreen
import com.example.campbnb.ui.shared.roleFor
import com.example.campbnb.viewModels.LotterySelectedViewModel
import com.example.campbnb.ui.admin.ProfileRemovedDialog
import com.example.campbnb.ui.campsite.CampsiteReviewsScreen

@Composable
fun CampBnbApp(
    deps: Dependencies,
    lottery: LotterySelectedViewModel = viewModel()
) {

    // needed for nav obviously
    val nav = rememberNavController()
    // needed for Toasts
    val context = LocalContext.current

    // The role the app view says the user is in right now. Graph callbacks that run
    // outside one screen's route need it, the same derivation HomeScreen uses.
    fun currentRole(): UserRole = roleFor(deps.appViewSettings.viewSetting.value)

    // How a profile reference a listing cannot look up is drawn. The database key is
    // shown only while the admin view is the live one: a person listing their own
    // correspondence is not shown keys they could not look up. Read per call, because
    // the view changes while the app is running.
    val unresolvedProfileText: (String) -> String = { userId ->
        if (currentRole() == UserRole.ADMIN) {
            unresolvableProfileLabel(userId)
        } else {
            anonymousProfileLabel(userId)
        }
    }

    // Whether the live view acts as an owner, not whether the signed-in user may:
    // switching views moves the tabs, so an entrant never reaches the sent notices.
    // Read on each call, because the view changes while the app is running. Spelled
    // once here: both CorrespondenceGraph mounts ask the same question.
    val ownerViewActive: () -> Boolean = {
        currentRole() == UserRole.OWNER || currentRole() == UserRole.ADMIN
    }

    // True once an admin has deleted this user's profile and the pop-up has not been
    // answered (US 03.02.01).
    var showRemovedNotice by remember { mutableStateOf(false) }

    // Everything this device kept for a profile that no longer exists: the saved settings
    // records, and the copies the running app holds (the chosen view, the role settings).
    // Without it the next profile created on this device inherits the old one's view, so an
    // entrant who deletes their profile and signs up again as an owner stays in the entrant
    // view and gets the entrant's inbox tabs.
    fun forgetDeletedProfile() {
        deps.appViewSettings.resetToDefault()
        deps.entrantSettings.resetToDefaults()
        deps.ownerSettings.resetToDefaults()
        deps.appSettingsService.clearAppSettings(deps.deviceID) { }
        deps.notificationPreferencesService.clearNotificationSettings(deps.deviceID) { }
    }

    // A running user whose profile an admin deletes is told about it and kicked back to
    // the start screen; watching costs nothing when nothing removes the profile.
    DisposableEffect(deps.deviceID) {
        val stopWatching = deps.userController.watchForRemoval(
            deps.deviceID,
            onDeletedBySelf = {
                forgetDeletedProfile()
                deps.userModel.setCurrentUser(null)
                nav.navigate(Screen.Start) {
                    popUpTo(Screen.Start) {
                        inclusive = true
                    }
                }
            },
            onRemoved = {
                forgetDeletedProfile()
                showRemovedNotice = true
            }
        )
        onDispose { stopWatching() }
    }

    // One toast channel shared by the graph builders, the same the app-level screens
    // use. The graphs own no side effect of their own.
    val toast = { message: String, duration: Int ->
        Toast.makeText(
            context,
            message,
            duration
        ).show()
    }

    /**
     * Goes to the home page on the given tab, clearing any screens opened on top of it.
     *
     * The tab cannot ride the route: a route argument holds a primitive or an enum, and
     * a tab is a Screen. It is handed over as session state instead, written in the same
     * step as the navigation, so the value an entry asks for is the value Home reads.
     *
     * @param role The signed-in role, which decides the bottom bar.
     * @param tab The screen the named tab shows, or null for the bar's first tab.
     */
    fun NavController.goHome(role: UserRole, tab: Screen? = null) {
        deps.homeTab = tab
        navigate(Screen.Home(role = role)) {
            popUpTo<Screen.Home> { inclusive = true }
            launchSingleTop = true
        }
    }

    /**
     * Opens Home at the end of sign-in, evicting the sign-in screens from the back
     * stack: the back gesture (the side scroll on the phone) must not walk a signed-in
     * user back through the role picker, the sign-up form and the login screen.
     *
     * Popping to the sign-in graph node is the eviction because that node is the only
     * entry ever sitting below the first Home, and it is absent from the stack at every
     * other time Home opens — so this pop answers as nothing at all for ordinary tab
     * navigation. Popping to Home would not help here: a pop whose target is not on the
     * stack leaves the stack untouched, and Home is not on it while sign-in runs.
     */
    fun NavController.goHomeAfterSignIn(role: UserRole) {
        deps.homeTab = null
        navigate(Screen.Home(role = role)) {
            popUpTo<StartupGraph> { inclusive = true }
            launchSingleTop = true
        }
    }

    // The explore graph owns its own campsite model and controller: the search
    // screen draws what its controller loads, and the shared storage boundary
    // behind them is the app's.
    val exploreCampsiteModel = remember { CampsiteModel() }
    val exploreCampsiteController = remember {
        CampsiteController(exploreCampsiteModel, deps.campsiteRepository)
    }

    // The campsite graph carries its own model for the registration and edit
    // screens; the app root keeps its own for the campsite monitor below.
    val campsiteGraphModel = remember { CampsiteModel() }

    // The bottom bar hosts six of these graphs again on its own navigation so a back
    // press stays inside the bar. The wiring each graph needs is therefore spelled ONCE
    // here per graph and asked for the stack its back controls move on — the app's nav
    // for the app host, Home's homeNav for the bar (Template: one mount per graph,
    // parameterized by the stack). Only that stack differs between the two hosts;
    // outward jumps — a campsite's details page, search, the notice bridges, the
    // lottery monitor — always run on the app's nav, which keeps this live Home frame
    // mounted underneath them.
    fun NavGraphBuilder.mountExploreOn(bar: NavController) = exploreGraph(
        navToCampsite = { card ->
            nav.navigate(
                Screen.CampsiteDetailsScreen(currentRole(), card.id)
            )
        },
        navToSearch = { text ->
            nav.navigate(Screen.Search(currentRole(), text))
        },
        navToCampDetails = { role, campsiteId ->
            nav.navigate(Screen.CampsiteDetailsScreen(role, campsiteId))
        },

        onNavBack = {
            bar.navigateUp()
        },
        onSearchFilterClicked = {
            nav.navigate(Screen.Search(currentRole(), "", true))
        },
        onOpenHistory = {
            nav.navigate(Screen.Search(currentRole(), "", false, true))
        },
        onOpenQr = {
            nav.navigate(Screen.QrScanner(currentRole()))
        },

        campsiteRepo = deps.campsiteRepository,
        campsiteModel = exploreCampsiteModel,
        campsiteControl = exploreCampsiteController,

        toastGenerator = toast,
        cameraRefused = deps.cameraRefused
    )

    fun NavGraphBuilder.mountCampsiteOn(bar: NavController) = campsiteGraph(
        deviceID = deps.deviceID,
        appViewSettings = deps.appViewSettings.toAppViewSetting(),
        notification = deps.notificationController,
        admin = deps.adminController,
        currentUserId = deps.currentUserId,
        currentUserName = { deps.userModel.currentUser?.name ?: "" },
        fileDownloadWriter = deps.fileDownloadWriter,

        onNavBack = {
            bar.navigateUp()
        },
        // Back from the campsite monitor goes home NAMING the My Campsites tab:
        // a bare Home pop re-enters Home through its start, which is the first
        // tab, and landed the owner on Explore (reported regression 9). Naming
        // the tab sends Home's nested graph the right one.
        onNavHome = {
            nav.goHome(currentRole(), Screen.MyCampsites)
        },
        onOpenMyCampsites = {
            nav.navigate(Screen.CampsiteMonitor(currentRole()))
        },
        onOpenLotteries = {
            nav.navigate(Screen.LotteryMonitor)
        },
        onOpenReservations = {
            nav.navigate(Screen.Reservations())
        },
        onOpenWaitlists = {
            nav.navigate(Screen.Waitlists)
        },
        onOpenCampsiteReg = {
            nav.navigate(Screen.CampsiteRegistration)
        },
        onOpenCampsiteDetails = { role, id ->
            nav.navigate(Screen.CampsiteDetailsScreen(role, id))
        },
        onOpenCampsiteEdit = { id ->
            nav.navigate(Screen.EditCampsite(id))
        },
        // A details screen's tab picker goes home naming the tab.
        onCampsiteDetailsClicked = { role, tab ->
            nav.goHome(role, tab)
        },

        campsiteRepo = deps.campsiteRepository,
        lotteryRepository = deps.lotteryRepository,
        campsiteModel = campsiteGraphModel,

        toastGenerator = toast,
    )

    @SuppressLint("NewApi")
    fun NavGraphBuilder.mountCorrespondenceOn(
        bar: NavController,
        // Only the bar host passes these: under the bar a chat is state in the tab
        // the notice was tapped from, not a frame on the bar's stack (a pushed
        // bridge frame made leaving a chat cost an extra back press).
        openChatHere: ((String?) -> Unit)? = null,
        chatOpenFor: () -> String? = { null },
    ) = CorrespondenceGraph(
        ownerViewActive = ownerViewActive,
        userId = deps.deviceID,

        userRepo = deps.userRepository,
        notifRepo = deps.notificationRepository,
        reservationRepo = deps.reservationRepository,
        campsiteRepo = deps.campsiteRepository,
        lotteryRepo = deps.lotteryRepository,
        // Writes the entrant's cancellation receipt (CSV) to Downloads (US 01.07.02).
        fileDownloadWriter = deps.fileDownloadWriter,

        userControl = deps.userController,
        notifControl = deps.notificationController,
        msgControl = deps.messageController,

        userModel = deps.userModel,

        onNavBack = {
            bar.navigateUp()
        },
        // Tapping a notice hands over the typed Screen route that notice resolves
        // to, and these invisible frames open the view the notice points at and
        // pop themselves out of the stack. A notice that names a whole view names
        // that view's GRAPH NODE rather than the screen inside it: navigating to the
        // screen pushes the node under it as well, and a node re-renders its own
        // start, so the back press that should undo the tap only undoes the screen
        // and shows the same view again (the reported extra back press). The node
        // loads the same start screen and is the only frame a back press has to
        // leave, so one press returns the viewer to where the notice was tapped.
        // A screen that is not a graph's own start (a chat or a booking entry, a
        // CorrespondenceGraph tab) still names itself.
        navToNotif = { screen ->
            bar.navigate(graphStartNodeFor(screen))
        },
        // A notice that names the reservations view names the bar's own tab for
        // it: the tap is one move on the bar's navigation, exactly like moving
        // between any two other tabs, so the back press that undoes it is one
        // press and lands on the tab the notice was tapped from. Which tab that
        // is follows the view the app is in: an entrant's stays are the Bookings
        // tab, an owner's are the reservations view (US 01.07.01).
        navToReservations = {
            bar.navigate(
                if (currentRole() == UserRole.CAMPER) Screen.Bookings() else Screen.Reservations()
            )
        },
        // The lottery monitor is not a bottom bar tab, so the bar's graph does
        // not register it; that one jump still goes on the app's navigation.
        navToLotteryMon = {
            nav.navigate(Screen.LotteryMonitor)
        },
        goToReservations = {
            bar.navigate(
                if (currentRole() == UserRole.CAMPER) Screen.Bookings() else Screen.Reservations()
            )
        },

        openChatHere = openChatHere,
        chatOpenFor = chatOpenFor,

        toastGen = toast,

        unresolvedProfileText = unresolvedProfileText,
    )

    fun NavGraphBuilder.mountReservationOn(bar: NavController) = ReservationGraph(
        userID = deps.deviceID,
        currentUserId = deps.currentUserId,

        campsiteRepo = deps.campsiteRepository,
        reservationRepo = deps.reservationRepository,
        reservationController = deps.reservationController,
        notificationPreferences = deps.notificationPreferencesService,
        fileDownloadWriter = deps.fileDownloadWriter,

        // The cards name the people who booked, so the saved users come along.
        userController = deps.userController,
        userModel = deps.userModel,

        onNavBack = {
            bar.navigateUp()
        },
    )

    fun NavGraphBuilder.mountMiscOn(bar: NavController) = MiscGraph(
        openCampsiteFromCode = { role, id ->
            // The code's own typed frame is taken out of the stack by the SAME
            // navigation that lands on the campsite: the frame carries the code's
            // id, so it stays (a tap names the code it opened), and a pop asked
            // of a separate navigation is a move the following push may not
            // keep — which is what left the user back at Home.
            nav.navigate(Screen.CampsiteDetailsScreen(role, id)) {
                popUpTo(Screen.QrLinkRoute(id)) { inclusive = true }
            }
        },
        navToMyCampsites = {
            nav.navigate(Screen.MyCampsites)
        },
        navToStart = {
            nav.navigate(Screen.Start)
        },

        userModel = deps.userModel,
        userRepository = deps.userRepository,
        adminController = deps.adminController,

        appViewSettings = deps.appViewSettings,
        entrantSettings = deps.entrantSettings,
        ownerSettings = deps.ownerSettings,
        notificationPreferences = deps.notificationPreferencesService,
        appSettings = deps.appSettingsService,
        userIdForSettings = deps.currentUserId,
    )

    // The debug views move no control of their own on either host: both hosts send
    // a back press home through the app's nav, so the mount takes no stack.
    fun NavGraphBuilder.mountDebugViews() = DebugGraph(
        onNavBack = {
            nav.goHome(currentRole())
        },

        notificationRepository = deps.notificationRepository,

        userController = deps.userController,

        userModel = deps.userModel,

        adminController = deps.adminController,
    )

    // The app graph opens ON the sign-in graph, not on a screen inside it: a
    // NavHost's start destination must be a direct child of its own graph, and
    // entering a graph node loads that graph's start destination (Screen.Start)
    // by itself. Naming the screen instead would crash at instantiation.
    NavHost(navController = nav, startDestination = StartupGraph) {

        // Sign-in flow: Start, Login, SignUp, Role. The graph applies the view the
        // signed-in user's privileges give and then asks Home to open.
        startupGraph(
            deviceID = deps.deviceID,
            userController = deps.userController,
            userModel = deps.userModel,

            navToSignUp = {
                // This device has no profile, so nothing saved for it can still apply. This
                // catches a profile deleted while the app was closed, which the watcher
                // above never sees.
                forgetDeletedProfile()
                nav.navigate(Screen.SignUp)
            },
            navToHomePage = { role ->
                nav.goHomeAfterSignIn(role)
            },
            navToRoleSelector = {
                nav.navigate(Screen.Role)
            },

            // A freshly signed-up user has no chosen view, so the derived one
            // applies; a returning user's saved view stays theirs.
            changeAppViewTo = { view ->
                deps.appViewSettings.applyViewDefaultIfNoneChosen(view)
            },
            onGetStartedPressed = {
                nav.navigate(Screen.Login)
            },
        )

        // Explore and Search. The same graph is mounted again inside Home's tab
        // graph below (further down); this hosts it for the app, for entries that
        // do not come through the bottom bar.
        mountExploreOn(nav)

        // The campsite half: the owner's My Campsites links, campsite registration
        // and editing, and one campsite's details page.
        mountCampsiteOn(nav)

        // The lottery half: the owner's lottery list, editing, one lottery's
        // details, and an entrant's waitlist.
        LotteryGraph(
            deviceID = deps.deviceID,
            appViewSettings = deps.appViewSettings.toAppViewSetting(),
            lottery = lottery,

            notification = deps.notificationController,
            userRepository = deps.userRepository,
            lotteryRepository = deps.lotteryRepository,
            campsiteRepository = deps.campsiteRepository,

            onNavBack = {
                nav.navigateUp()
            },
            onNavToEditLottery = {
                nav.navigate(Screen.LotteryEdit)
            },
            onNavToLotteryDetails = {
                nav.navigate(Screen.LotteryDetails)
            },
            onNavToWaitlist = {
                nav.navigate(Screen.LotteryWaitlist)
            },
            onNavToCampsiteWaitlist = { campsiteId ->
                nav.navigate(Screen.WaitlistDetails(campsiteId))
            },
            onNavToWaitlistNotify = { campsiteId ->
                nav.navigate(Screen.WaitlistNotify(campsiteId))
            },
            onGoHome = {
                nav.goHome(currentRole())
            },
        )

        // Notification and message destinations, including the bridges a tapped
        // notice names: tapping a notice hands over the typed Screen route that
        // notice resolves to, and these invisible frames open the view the notice
        // points at and pop themselves out of the stack.
        mountCorrespondenceOn(nav)

        // The reservations view: opened by a notification tap, the owner's My
        // Campsites link and the camper's bottom tab.
        mountReservationOn(nav)

        // The profile view (which carries the whole settings surface), the reports
        // screen, and the code-link route: the link of a code opened by the phone's
        // own camera arrives here with the code's id, and one navigation both takes
        // that frame off the stack and lands on the campsite it names.
        mountMiscOn(nav)

        // The admin's debugging views.
        mountDebugViews()

        // Home (Explore plus the role's bottom bar)
        composable<Screen.Home> { entry ->
            val route = entry.toRoute<Screen.Home>()
            val role = route.role

            // The bottom bar moves between the tabs on this nested graph: the
            // app's own nav never enters or leaves a tab, so a tab change is
            // never stacked on top of the last one and the bar keeps its state.
            val homeNav = rememberNavController()

            HomeScreen(
                role = role,
                appViewSettings = deps.appViewSettings.toAppViewSetting(),
                initialTab = deps.homeTab,
                homeNavController = homeNav
            ) {
                // One node per bottom bar tab: every tab the bar can name is a
                // graph this same file registers for the app, so its live
                // content and the shared components behind it are the ones any
                // other entry to that screen would get. Back controls move on
                // the bar's own graph (homeNav), so pressing one lands the bar
                // back where it was; outward jumps — a campsite's details page,
                // search, the notice bridges — still use the app's nav, which
                // keeps this live Home frame mounted underneath them.
                mountExploreOn(homeNav)

                // The owner's My Campsites tab: the tab's own screen names the
                // links it offers, which open on the app's graph above.
                mountCampsiteOn(homeNav)

                // Messages, Inbox and Bookings tabs: the same destinations, with
                // a tap of a notice still running the app's own bridges above.
                mountCorrespondenceOn(
                    homeNav,
                    openChatHere = deps.openChatHere,
                    chatOpenFor = { deps.openChatReservationId },
                )

                // The camper's Reservations tab hosts the view itself.
                mountReservationOn(homeNav)

                // The Profile and Reports windows, plus the code-link route, as the
                // same graph mounted on the bar's navigation.
                mountMiscOn(homeNav)

                // The admin's Profiles and Notifications debugging tabs.
                mountDebugViews()
            }

            // The pending bridge (a notification tap, or a code's link the device's own
            // camera opened) lives HERE, inside the live Home frame, rather than at the app
            // root watching a flag for sign-in having ended. A code's link the camera opened
            // at cold start queues a screen before any of this app has run, and opening it
            // there would show a campsite to a user who is not logged in and has no data
            // loaded — and Home is only ever here once sign-in has ended, so a bridge that
            // can only run here is that same rule: the scan logs the user in first and only
            // then lands them at the campsite (US 01.05.02). It is not the same rule written
            // at the root: setting a flag in the very navigation that puts Home on screen
            // re-runs a root bridge in that same frame, and a second navigation started over
            // the one still in flight drops the queued screen while the bridge still clears
            // it — which is what left a scanned code never opening its campsite.
            LaunchedEffect(deps.pendingScreen) {
                val pending = deps.pendingScreen
                if (pending != null) {
                    nav.navigate(pending)
                    deps.onPendingRouteHandled()
                }
            }
        }
    }

    // The user stays where they are until they tap OK; only then do they go to the
    // start screen (US 03.02.01: an admin deleted their profile while it was running).
    if (showRemovedNotice) {
        ProfileRemovedDialog(
            onOk = {
                showRemovedNotice = false
                deps.userModel.setCurrentUser(null)
                nav.navigate(Screen.Start) {
                    popUpTo(Screen.Start) {
                        inclusive = true
                    }
                }
            }
        )
    }

}