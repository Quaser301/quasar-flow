package com.example.campbnb.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.campbnb.Screen
import com.example.campbnb.graphs.graphNodeFor
import com.example.campbnb.ui.components.UserRole
import com.example.campbnb.ui.theme.ButtonGradient
import com.example.campbnb.ui.theme.FieldGrey
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSetting


/**
* One circle in the bottom bar. The circle shows [icon]; [label] is the hover tooltip
* (long-press on a touch screen) and the accessibility description.
*/
data class HomeTab(val label: String, val destination: Screen, val icon: ImageVector)

/** The bottom bar tabs for each role, in display order. Explore is always first. */
fun tabsFor(role: UserRole): List<HomeTab> = when (role) {
    UserRole.CAMPER -> listOf(
        HomeTab("Explore", Screen.Explore, Icons.Filled.Search),
        HomeTab("Reservations", Screen.Bookings(), Icons.Filled.DateRange),
        HomeTab("Inbox", Screen.Inbox, Icons.Filled.Email),
        HomeTab("Profile", Screen.Profile, Icons.Filled.Person)
    )
    UserRole.OWNER -> listOf(
        HomeTab("Explore", Screen.Explore, Icons.Filled.Search),
        HomeTab("My Campsites", Screen.MyCampsites, Icons.Filled.Home),
        HomeTab("Inbox", Screen.Inbox, Icons.Filled.Email),
        HomeTab("Profile", Screen.Profile, Icons.Filled.Person)
    )
    UserRole.ADMIN -> listOf(
        HomeTab("Explore", Screen.Explore, Icons.Filled.Search),
        HomeTab("Message Logs", Screen.AdminMessages, Icons.Filled.MailOutline),
        HomeTab("Images", Screen.AdminImages, Icons.Filled.Star),
        HomeTab("Profiles", Screen.AdminProfileView, Icons.Filled.AccountBox),
        HomeTab("Notification Logs", Screen.AdminNotificationView, Icons.Filled.Notifications),
        HomeTab("Profile", Screen.Profile, Icons.Filled.Person)
    )
}

/**
 * The app's home: the shared Explore page with the signed-in role's bottom bar.
 *
 * The role only decides which tabs appear. Explore is the first tab and looks the same for
 * every role; the live view setting decides the tabs too, so switching views while signed
 * in moves the bar without re-asking for a role.
 *
 * The bar moves between tabs on its own graph rather than through the app's navigation:
 * Explore stays under every other tab, and the graph's saved state returns to it.
 *
 * @param role Decides which tabs appear in the bottom bar.
 * @param appViewSettings The app's view setting: the live view decides the tabs.
 * @param initialTab Which tab the nested graph opens on, named by the Screen its
 *     content shows. A caller that sends the app back into Home names the tab to land
 *     on (the my-campsites back affordances and the details-page picker name it); null
 *     opens the first tab, and a screen the live bar does not show opens the first tab
 *     too.
 * @param homeNavController The controller for the tab graph below Home. The caller
 *     supplies one so its tab content can hand back controls that move on this graph.
 * @param builder Registers the content of the tabs: the caller owns one node per tab
 *     its bottom bar can name.
 */
@Composable
fun HomeScreen(
    role: UserRole,
    appViewSettings: AppViewSetting,
    initialTab: Screen? = null,
    homeNavController: NavHostController = rememberNavController(),
    builder: NavGraphBuilder.() -> Unit
) {
    val viewState by appViewSettings.setting.collectAsStateWithLifecycle()

    val tabs = remember(viewState, role) {
        when (viewState) {
            AppView.AdminView -> tabsFor(UserRole.ADMIN)
            AppView.OwnerView -> tabsFor(UserRole.OWNER)
            AppView.EntrantView -> tabsFor(UserRole.CAMPER)
        }
    }

    // The tab the nested graph opens on: the named screen's tab when the live bar
    // shows it, otherwise the first tab.
    val openingTab = tabs.firstOrNull { it.destination == initialTab } ?: tabs.first()

    val navBackStackEntry by homeNavController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            RoleBottomBar(
                tabs = tabs,
                currentDestination = currentDestination,
                onSelect = { tab ->
                    homeNavController.navigate(tab.destination) {
                        popUpTo(homeNavController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { padding ->
        NavHost(
            navController = homeNavController,
            startDestination = graphNodeFor(openingTab.destination),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            builder = builder // Zero screen composables referenced inside HomeScreen
        )
    }
}


/** Green gradient bar with rounded top corners and one circle per tab. */
@Composable
fun RoleBottomBar(
    tabs: List<HomeTab>,
    currentDestination: NavDestination?,
    onSelect: (HomeTab) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(ButtonGradient, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            // Which tab is lit is read from the live nav position itself: nav-compose
            // names a screen with its class name plus a slash-separated tail, and
            // routePrefixOf below derives that name from the tab's own screen object,
            // so nothing about a screen is spelled out here.
            // The name a tab answers with is fixed by the tab's own screen object, so it
            // is derived once per tab rather than on every frame the bar draws.
            val routePrefix = remember(tab.destination) {
                routePrefixOf(tab.destination)
            }
            val isSelected = currentDestination?.hierarchy?.any { dest ->
                dest.route == routePrefix || dest.route?.startsWith("$routePrefix/") == true
            } == true

            NavCircle(
                tab,
                selected = isSelected,
                edgeDp = navCircleEdgeDp(tabs.size)
            ) { onSelect(tab) }
        }
    }
}


/**
 * The bar as the details page sees it: a tab picker with no live graph under it, so
 * the caller names the lit position by index instead of a nav position. The tap hands
 * over the tab's Screen, which is what a caller needs to name that tab to Home.
 *
 * @param tabs The role's tabs, in bar order.
 * @param selectedIndex Which circle is lit right now.
 * @param onSelect Runs with the Screen the tapped tab shows.
 */
@Composable
fun RoleBottomBar(
    tabs: List<HomeTab>,
    selectedIndex: Int,
    onSelect: (Screen) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(ButtonGradient, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, tab ->
            NavCircle(
                tab,
                selected = index == selectedIndex,
                edgeDp = navCircleEdgeDp(tabs.size)
            ) { onSelect(tab.destination) }
        }
    }
}


// A bar that names more than six tabs draws its circles smaller: at the default size
// eight of them no longer fit across the page and the last tabs are clipped out.
private fun navCircleEdgeDp(tabCount: Int): Float = if (tabCount > 6) 40f else 52f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavCircle(tab: HomeTab, selected: Boolean, edgeDp: Float = 52f, onClick: () -> Unit) {
    TooltipBox(
        // The default plain-tooltip position sits above the anchor.
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tab.label, fontSize = 12.sp) } },
        state = rememberTooltipState()
    ) {
        Box(
            Modifier
                .size(edgeDp.dp)
                .clip(CircleShape)
                .background(if (selected) Color.White else FieldGrey)
                .testTag("home_tab")
                .semantics { contentDescription = tab.label }
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null, // the Box above already carries the label
                tint = if (selected) Color(0xFF2E5E1E) else Color.Black,
                modifier = Modifier.size((edgeDp * 0.5f).dp)
            )
        }
    }
}

// The route prefix nav-compose gives one of the bottom bar's screens: the JVM class
// name of the screen object, read off the object itself rather than spelled out here.
private fun routePrefixOf(screen: Screen): String = screen.toString().takeWhile { it != '@' }


/** Temporary content for tabs that don't have a screen yet. */
@Composable
fun PlaceholderTab(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            title,
            fontSize = 22.sp
        )
    }
}