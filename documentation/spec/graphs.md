# graphs — the feature sub-graphs the app graph mounts

Spec file for the `com.example.campbnb.graphs` package
(`CampBNB/app/src/main/java/com/example/campbnb/graphs/`, 9 files).

Written against branch `wyatt-us-01.05.02` (tip `8bc8b2d` plus working tree), 2026-11-25.

NOT JVM-reachable: every entry here is a `NavGraphBuilder` extension function that needs
the Compose/nav runtime. This file is WIRING-CONTRACT depth — what each graph is, what
it registers, and the name traps a reader (or a test agent pointed at the app graph)
would otherwise trip on. The app-level call sites and every callback's routing rule live
in `app.md` (the graph section); the bottom-bar tab vocabulary lives in `ui.md` (`tabsFor`).

## The start rule (why the roots start where they do)

The nav runtime (`androidx.navigation` 2.8.0, linked) resolves a graph's start
destination among the DIRECT children of that graph only; a start destination nested
inside a sub-graph is not found and the app crashes at instantiation with
`"navigation destination … is not a direct child of this NavGraph"`. Entering a
`navigation<…>` NODE, however, loads that node's own start destination automatically.
So:

- The app `NavHost` starts on `StartupGraph` — the sign-in GRAPH NODE (`app.md`), not
  on `Screen.Start` inside it.
- Home's nested `NavHost` starts on the node that owns the opening tab's screen
  (`graphNodeFor`, this file's `GraphUtils.kt` — the UI file no longer keeps that map),
  not on the tab's screen — except for the
  Misc tabs, whose screens ARE direct children (MiscGraph registers bare).

## GraphUtils.kt — the shared node registry

```kotlin
@Serializable
sealed interface NavGraphNodes {
    @Serializable data object CorrespondenceGraph : NavGraphNodes
    @Serializable data object ExploreGraph        : NavGraphNodes
    @Serializable data object ReservationGraph    : NavGraphNodes
    @Serializable data object CampsiteGraph       : NavGraphNodes
    @Serializable data object LotteryGraph        : NavGraphNodes
}
```

Five members. `StartupGraph`, `MiscGraph` and `DebugGraph` are NOT members (see below).

The same file owns the TWO screen→node lookups, both `Any`-typed because a node route and a
screen are different destinations and a caller passes whichever one it navigates to.
`graphNodeFor(screen): Any` — the graph node a screen's content is registered under, for
STARTING on (Explore→`ExploreGraph`, MyCampsites→`CampsiteGraph`, Messages/Bookings/Inbox→
`CorrespondenceGraph`, Reservations→`ReservationGraph`, anything else — MiscGraph's bare
screens and the admin's debug views alike — → the screen itself); `HomeScreen` calls it to pick
its nested start. `graphStartNodeFor(screen): Any` — the node to NAVIGATE to instead of a screen
that is a graph's OWN start, one entry per declared node route each naming that graph's
start (`Explore`→`ExploreGraph`, `MyCampsites`→`CampsiteGraph`, `LotteryMonitor`→`LotteryGraph`,
`Notifications`→`CorrespondenceGraph`, `Reservations`→`ReservationGraph`, anything else → the
screen itself): navigating to a screen a graph registers pushes that node under it too, and a
node re-renders its own start, so only a start may be swapped for its node without changing what
opens — a screen that is any OTHER screen a graph registers (a CorrespondenceGraph tab, for
example) answers as itself, and so does a screen a graph registers bare. The app root calls it
from the notice-tap `navToNotif` (app.md). They live here rather than in a UI file because
which node a mount registers each graph under is graph knowledge. (`DebugGraph` is NOT a
`NavGraphNodes` member, so the admin's views map to themselves in both — a dropped upstream
mapping line would not compile.)

## Every graph: file → entry → node route → start → registered screens

| File | Entry (`NavGraphBuilder.X(…)`) | Node route | `startDestination` | Registers (`composable<Screen.…>`) |
|---|---|---|---|---|
| `StartupGraph.kt` | `startupGraph` (lower-case) | `StartupGraph` — a top-level `@Serializable object StartupGraph`, NOT a `NavGraphNodes` member | `Screen.Start` | `Start`, `Login`, `SignUp`, `Role` |
| `ExploreGraph.kt` | `exploreGraph` (lower-case) | `NavGraphNodes.ExploreGraph` | `Screen.Explore` | `Explore`, `Search`, `QrScanner` |
| `CampsiteGraph.kt` | `campsiteGraph` (lower-case) | `NavGraphNodes.CampsiteGraph` | `Screen.MyCampsites` | `MyCampsites`, `CampsiteRegistration`, `EditCampsite`, `CampsiteDetailsScreen`, `CampsiteMonitor` |
| `LotteryGraph.kt` | `LotteryGraph` (capital) | `NavGraphNodes.LotteryGraph` | `Screen.LotteryMonitor` | `LotteryMonitor`, `LotteryEdit`, `LotteryDetails`, `LotteryWaitlist` |
| `NotificationGraph.kt` | `CorrespondenceGraph` (capital) | `NavGraphNodes.CorrespondenceGraph` | `Screen.Notifications` | `Notifications`, `Bookings`, `Messages`, `Inbox`, `BookingEntry`, `ChatReservationEntry` |
| `ReservationGraph.kt` | `ReservationGraph` (capital) | `NavGraphNodes.ReservationGraph` | `Screen.Reservations` | `Reservations` |
| `MiscGraph.kt` | `MiscGraph` (capital) | NONE — no `navigation<…>` wrapper | n/a | bare `Profile`, `QrLinkRoute` at the mount site (`Screen.Flagged` is declared but registered by NO graph; `Screen.Reports` no longer exists at all — the admin's `Reports` tab and its screen were dropped; the old-code notice was deleted with the timeout) |
| `DebuggingGraph.kt` | `DebugGraph` (capital) | NONE — no `navigation<…>` wrapper | n/a | bare `AdminProfileView`, `AdminNotificationView`, `AdminImages`, `AdminMessages` at the mount site |

Name traps (file name ≠ member name, in two files):

- `NotificationGraph.kt` defines `CorrespondenceGraph` — there is no graph member named
  `NotificationGraph` (the `notifications` PACKAGE of `notifications.md` is unrelated).
- `DebuggingGraph.kt` defines `DebugGraph` — there is no member named `DebuggingGraph`.
- `StartupGraph.kt`'s node route is the top-level `object StartupGraph`; the
  `NavGraphNodes` interface has no `StartupGraph` member. It is package-visible only because
  the app root names it in `goHomeAfterSignIn`'s pop (app.md); it is still not a member.
- `MiscGraph.kt` declares no node route at all — the graph has no wrapper node; its
  screens register bare at every mount. `DebuggingGraph.kt` is the same shape: its views
  are bare `composable<Screen.…>`s, so the admin's debug tabs start on the screen itself
  and `graphNodeFor` never names a node for them.

## Mounts

Each entry is called at most twice (`app.md`): once inside the app `NavHost` (the APP
mount) and once inside the builder block `HomeScreen` is handed (the HOME mount) —
`startupGraph` and `LotteryGraph` at the app mount ONLY (no bottom-bar tab names a
sign-in or lottery screen). Both mounts of one graph receive the SAME shared models/
controllers built at the app root, so they share one pool of loaded state. Only
callback OWNERSHIP differs: in the HOME mount a graph's back controls run on `homeNav`
(the bar's graph), outward jumps still run on the app `nav`. `DebugGraph`'s `onNavBack`
is `nav.goHome(currentRole())` at BOTH mounts.

The callback PARAMETERS each entry takes (names, arities, what each may call) are
specified at the call sites in `app.md`; the screens they open are specified in the
area files of their own packages (`ui.md` etc.). Nothing here is unit-reachable on the
JVM; the graph configuration is verified by clean compile plus the registration sweep
described in `quasar-flow/scratch/harness/` records.
