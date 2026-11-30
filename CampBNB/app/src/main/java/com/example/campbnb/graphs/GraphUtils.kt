package com.example.campbnb.graphs

import kotlinx.serialization.Serializable
import com.example.campbnb.Screen


@Serializable
sealed interface NavGraphNodes {
    @Serializable
    data object CorrespondenceGraph : NavGraphNodes

    @Serializable
    data object ExploreGraph : NavGraphNodes

    @Serializable
    data object ReservationGraph : NavGraphNodes

    @Serializable
    data object CampsiteGraph : NavGraphNodes

    @Serializable
    data object LotteryGraph : NavGraphNodes
}

/**
 * The graph node a screen's content is registered under, so a caller may start on that
 * node instead of the screen. A NavHost may only start on a direct child of its own
 * graph, and a caller that registers whole feature graphs as nodes names those nodes,
 * not the screens inside them; entering such a node loads that graph's own start
 * destination. Screens a graph registers bare — MiscGraph's and the debug views —
 * have no node, and the screen itself is the start.
 *
 * @param screen The screen to open on.
 */
fun graphNodeFor(screen: Screen): Any = when (screen) {
    Screen.Explore -> NavGraphNodes.ExploreGraph
    Screen.MyCampsites -> NavGraphNodes.CampsiteGraph
    Screen.Messages, Screen.Bookings(), Screen.Inbox -> NavGraphNodes.CorrespondenceGraph
    Screen.Reservations() -> NavGraphNodes.ReservationGraph
    else -> screen
}

/**
 * The node to NAVIGATE to instead of a screen that is a graph's own start, so the back
 * stack carries the one frame a back press has to leave rather than a node frame standing
 * under the screen it names: navigating to a screen inside a graph pushes that node too,
 * and a node re-renders its own start, which is the back press that appears to do
 * nothing. Only a graph's start may be replaced this way — entering a node loads that
 * graph's own start, so a screen that is any OTHER screen a graph registers (a
 * CorrespondenceGraph tab, for example) answers as itself, and so does a screen a graph
 * registers bare. One entry per declared node route, each naming that graph's start.
 *
 * @param screen The screen to open.
 */
fun graphStartNodeFor(screen: Screen): Any = when (screen) {
    Screen.Explore -> NavGraphNodes.ExploreGraph
    Screen.MyCampsites -> NavGraphNodes.CampsiteGraph
    Screen.LotteryMonitor -> NavGraphNodes.LotteryGraph
    Screen.Notifications -> NavGraphNodes.CorrespondenceGraph
    Screen.Reservations() -> NavGraphNodes.ReservationGraph
    else -> screen
}