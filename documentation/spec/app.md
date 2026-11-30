# app — the whole-app wiring (root package `com.example.campbnb`)

Spec file for the five files at the root of `CampBNB/app/src/main/java/com/example/campbnb/`:
`Dependencies.kt` (contract), `AppContainer.kt` (the only production provider),
`MainActivity.kt` (Android entry), `Screen.kt` (the navigation vocabulary),
`CampBNBApp.kt` (the `NavHost` graph), PLUS the `graphs/` sub-package
(`com.example.campbnb.graphs`): `StartupGraph.kt`, `ExploreGraph.kt`, `CampsiteGraph.kt`,
`LotteryGraph.kt`, `NotificationGraph.kt`, `ReservationGraph.kt`, `MiscGraph.kt`,
`DebuggingGraph.kt` — one or more `NavGraphBuilder` extension functions per feature
area, CALLED by name inside the app `NavHost` AND again inside Home's nested tab graph
(both mounts are specified below), plus `GraphUtils.kt` — the shared `NavGraphNodes`
sub-graph registry — PLUS the shared-window sub-packages the graphs and Home call
directly: `destinations/` (`CorrespondenceDestination`, `InvitationDestination`),
`tabs/` (`MyCampsitesTab`, `MessagesTab`, `ReceivedNoticesTab`, `SentNoticesTab`),
`panels/` (`ReservationsPanel`).

This package is GLUE: it owns no behavior of its own — it creates the shared services
once and connects the packages below it. Nothing here is a JVM unit target (see the last
section); every semantic a screen depends on is specified in the lower-area spec files,
which is where tests belong. This file is written so the test agent can see the
SEAMS and the app's routing vocabulary without reading the code.

Written against branch `wyatt-us-01.05.02` (tip `03519ac` plus working tree), 2026-11-24.

## Dependencies (interface) — the app-level seam

`interface Dependencies` — one member per shared service or session value, all doc-commented:
`deviceID: String`, `userModel: UserModel`, `pendingScreen: Screen?` (null = no screen
waiting), `onPendingRouteHandled: () -> Unit` (clears the pending screen once the graph
opens it), `var currentUserId: String`, `currentUserIsOwner: Boolean`,
`notificationRepository`, `userRepository`, `reservationRepository`, `messageRepository`,
`campsiteRepository`, `campsiteRemovalRepository`, `lotteryRepository`, `notificationController`, `adminController`, `messageController`,
`userController`, `messageNotificationAdapter`, `appViewSettings: AppViewSettingController`,
`entrantSettings: EntrantSettingsController`, `ownerSettings: OwnerSettingsController`,
`notificationPreferencesService`, `appSettingsService`, `fileDownloadWriter: FileDownloadWriter`.
Main's US 02.08.02 added three more to this seam — `availability: Availability`,
`lotteryController: LotteryController`, `reservationController: ReservationController` — because
the bookings and reservations views now read bookings through the controllers rather than
reaching the repositories themselves (see the BOOKINGS and RESERVATIONS mounts below). This
branch added two more to the same seam — `lotteryRepository: LotteryRepository` and
`campsiteRemovalRepository: CampsiteRemovalRepository` — because the
lottery graphs and the invitation panel were each building their own copy of the first
boundary and the admin controller was defaulting its own copy of the second;
the seam's own contract ("receive or read the supplied value instead of creating their own
copy") is what they now follow. The
session values the app itself owns (`cameraRefused`, `homeTab`, `openChatReservationId`,
`openChatHere`) are specified in the passages that use them, not here.

Contract text (verbatim in spirit): "A provider supplies one stable value for each
member. Screens and activities must receive or read the supplied value instead of
creating their own copy… A test provider may replace any member with a controlled fake."
That last sentence is the DESIGN of this seam: an app-level test would implement this
interface with fakes and hand it to `CampBnbApp(deps = …)`. The house does no such
test today (the Composable graph needs a Context); record the seam for reading, and put
real tests in the lower packages. `var` members (`currentUserId`, `deviceID`,
`pendingScreen`) are mutable by the provider; the rest are stable values.

## AppContainer (`object AppContainer : Dependencies`)

One singleton provider; every member is `by lazy` (created once, on first need) or a
`by mutableStateOf` cell. The construction graph (each argument matches the lower spec
file's ctor exactly — these calls are the authoritative seam record):

- `userModel = UserModel()` (models.md); `userController = UserController(userModel, userRepository)`.
- `notificationRepository = FirestoreNotificationRepository()`; `userRepository`,
  `messageRepository = FirestoreMessageRepository()`, `campsiteRepository = CampsiteRepository()`
  — the Firestore-backed factories from `database.md`/`data.md` (contrast the JVM-test
  fakes: these need live engines, which is why the house's unit tests construct fakes instead).
- `reservationRepository = ReservationRepository(Database.Reservations.readEngine(),
  Database.Reservations.writeEngine(), Database.BookedDates.writeEngine())`.
- `availability = Availability(Database.Campsites.readEngine())` — main's US 02.08.02 made the
  open-date half a shared service rather than something a screen builds, because the booking flow
  needs it alongside the lottery.
- `campsiteRemovalRepository = CampsiteRemovalRepository()` — the clean-up boundary ONCE here
  (data.md); it wraps the existing reservation and lottery engines rather than holding its own,
  so an admin's whole-record deletion reaches the same storage the rest of the app reads.
- `lotteryRepository = LotteryRepository()` — the boundary ONCE here; the lottery controller,
  the admin controller, the lottery graphs and the invitation panel all receive it through
  `Dependencies` (the seam's contract; the copies the graphs used to build are gone).
- `lotteryController = LotteryController(LotteryModel(), lotteryRepository,
  Database.Lotteries.readEngine(), notificationController) { System.currentTimeMillis() }` —
  the trailing `{ … }` is the injected `clock` seam (models.md/controller.md), so a test can pin
  time while the app reads the wall clock.
- `reservationController = ReservationController(lotteryController, availability,
  reservationRepository, notificationController)` — one instance for the whole app, handed to the
  reservations mount through `Dependencies`; the bookings and reservations views never build their
  own.
- `notificationController = NotificationController(notificationRepository, userController)` —
  the UserController IS the opt-out check (US 01.10.01: users who turned notifications
  off still get the in-app record but no banner).
- `adminController = AdminController(userController, userRepository, campsiteRepository,
  lotteryRepository, notificationController, campsiteRemovalRepository)` — the removal
  boundary is now the seam's own member (`campsiteRemovalRepository = CampsiteRemovalRepository()`
  built ONCE here, like every other boundary); `AdminController` no longer defaults one, so
  nothing outside the seam can quietly open its own copy.
- `messageController = MessageController(repo = messageRepository, reservationRepository =
  reservationRepository, notifier = messageNotificationAdapter, campsiteNameLookup = …)` —
  the lookup lambda: blank campsite id → `onName("")`; else
  `Database.Campsites.readEngine().getById` → `campName.orEmpty()`, miss → `onName("")`.
- `messageNotificationAdapter = MessageNotificationAdapter(notificationController)`.
- `appViewSettings` is ONE `AppViewSettingController()` (viewModels.md) for the whole
  app; `entrantSettings` one `EntrantSettingsController()`; `ownerSettings` one
  `OwnerSettingsController()` (the Profile view gets the SHARED owner instance now,
  not a per-visit default — there is no Settings screen to hand one to);
  `notificationPreferencesService = FirestoreNotificationPreferencesService(read, write engines)`;
  `appSettingsService = FirestoreAppSettingsService(read, write engines)` (data.md);
  `fileDownloadWriter = PublicDownloadsFileDownloadWriter()` (data.md).
- Demo constants `const val DEMO_ENTRANT = "demo-entrant"` / `DEMO_OWNER = "demo-owner"`;
  `currentUserId` starts `DEMO_ENTRANT` but `init` overwrites (marked temporary in-source).
- `currentUserIsOwner get() = userModel.currentUser?.roles?.contains(Role.OWNER) ?: false` —
  profile-role based, so an owner reaches it however they signed in, not only as a demo user.
  Nothing reads it any more: the correspondence shape moved to the live `AppView` setting
  (tab wiring below), which is a different question from what the signed-in profile holds.
- `pendingScreen: Screen? by mutableStateOf(null)`;
  `onPendingRouteHandled: () -> Unit = { pendingScreen = null }`.

`fun init(context)`: `deviceID = DeviceId.get(context)` (ui/shared), `currentUserId = deviceID`,
then `loadNotificationSettings(deviceID, { enabled -> entrantSettings.applyLoadedNotificationSettings(enabled) }, no-op failure)` and
`loadAppSettings(deviceID, { record -> appViewSettings.applyLoadedSettings(record);
entrantSettings.applyLoadedSettings(record); ownerSettings.applyLoadedSettings(record) },
no-op failure)`: NEITHER load is warm-up any more — the loaded prefs SEEDED into the
entrant controller (the entrant's saved notification toggles are therefore alive when
the Profile view first reads them), and the loaded record is SEEDED into
the three settings controllers before any screen reads them (viewModels.md owns what each
`applyLoadedSettings` does; a record with nothing stored answers defaults and changes
nothing). Neither load is fatal (both error callbacks are no-ops): a test of `init` may
assert only that it does not throw — seeding tests for either load belong at the
controller level, not here.

Unit reach: the `object` itself is constructible in Kotlin/JVM, but every member touched
by a getter goes live-Firestore (`Database.*.readEngine()` etc.); house tests never
stand it up. Its ONE JVM-reachable rule is `currentUserIsOwner` (pure getter over a
`UserModel` — models.md defines what a saved `User` is): `false` when there is no
current user or no OWNER role. The getter reads `userModel.currentUser` — whatever a
`UserController` flow has stored; asserting this getter standalone needs an already-set
`userModel`, which lower-area tests own.

## MainActivity (`class MainActivity : ComponentActivity()`)

Order inside `onCreate` (integration contract, exact):
1. `super.onCreate`, `enableEdgeToEdge()`.
2. `NotificationChannels.createAll(applicationContext)` — channels must exist BEFORE any
   notification is posted (notifications.md).
3. `AppContainer.init(applicationContext)` — the device id and the current user exist
   before any screen renders.
4. `if (savedInstanceState == null)` run `handleNotificationIntent(intent)` then
   `handleQrLinkIntent(intent)` — a cold launch with either intent already set (a banner
   tapped, or the phone's own camera having opened a code's link, before this process
   started) still routes.
4b. `requestPermissions(arrayOf(android.Manifest.permission.CAMERA), cameraAnswerId)` — only
   the running activity can ask a device for its camera, so the ask lives here, once, at
   start (NOT in the scanner screen, and no `ActivityResultContracts` ask is in this flow).
   `onRequestPermissionsResult` carries ONLY a refusal, into `AppContainer.cameraRefused`
   (default false): a device that shows no dialog and never calls back is not a refusal, so
   the scanner still opens its camera and the camera's own failure is what the screen reports.
5. `setContent { CampBnbTheme { LaunchedEffect(AppContainer.deviceID) { watcher.start(deviceID) };
   CampBnbApp(deps = AppContainer) } }` — the banner watcher starts for THIS device id
   (notifications.md's baseline rule then governs what banners appear).

`onNewIntent` = `setIntent` + `handleNotificationIntent(intent)` + `handleQrLinkIntent(intent)`
(same handlers as the cold-launch calls above).
`handleNotificationIntent(intent)`: null → return; missing `NotificationRoutes.EXTRA_ROUTE`
extra → return (a notification without a route opens nothing); `EXTRA_NOTIFICATION_ID`
NOT null-or-blank → `AppContainer.notificationController.markRead(id)` (the in-app record
marks itself read when the tap opens the app); finally decode
`NotificationRoutes.screenFromIntentText(route)` and set it on `pendingScreen` ONLY when
the text names a known screen (unknown text queues nothing): the graph below navigates
that typed screen and calls `onPendingRouteHandled`. So: tap → (mark read) + (queue
screen) → graph opens the screen.
`handleQrLinkIntent(intent)` (US 01.05.02 — the phone's own camera opened a code's link):
null → return; the text is the `models.qrPayloadExtraKey` extra when a launcher set it, and
otherwise the OPENED URI ITSELF (`intent.data`) — the manifest registers the code's own scheme,
so a camera app opens a code's text as a link and hands this app the URI, not a private extra;
nothing at all → return. The text is read back into code text by `models.codeTextOfOpenedLink`
first (models.md owns THAT: text that is already code text answers as itself, a URI whose scheme
is this app's name answers as that scheme's prefix plus the path it names — a URI's scheme
carries no case of its own, so the prefix is this app's, not the arrived spelling; text naming
no link of this app names no code and queues nothing). That code text then resolves
`models.qrScreenOfLinkPayload` — there is no opened moment to pass, a code carries no
expiry (models.md): it resolves THROUGH the tested text
decision `models.qrRouteOfLinkPayload` (models.md owns THAT) and decodes the answer into a
typed screen: ANY code text names `Screen.QrLinkRoute(campsiteId)` — there is no dead/expired
arm any more and the old-code notice was deleted, so a code's link queues only its campsite —
and ONLY a non-null
screen is set on `pendingScreen` (a link that resolves nothing never overwrites an already-queued
notification screen). The graph then holds that screen until sign-in has ended and opens it
once the user is logged in (app.md's pending bridge, which lives inside the live Home frame):
MainActivity runs before any
render, so an opened link's user data populates when the graph opens.
`onDestroy`: `watcher.stop()` before `super.onDestroy()`.
`watcher` is the lazy `NotificationWatcher(AppContainer.notificationController,
SystemNotifier(applicationContext))`.

## App manifest (`app/src/main/AndroidManifest.xml`)

The manifest is the app's own file, not a generated default: it names the permission asks
(`POST_NOTIFICATIONS`, `CAMERA`, `WRITE_EXTERNAL_STORAGE` up to API 28 with raw external
access above it) and the ONE `MainActivity` activity. That activity carries the launcher
`intent-filter` AND the code-link filters: a `VIEW`/`DEFAULT`/`BROWSABLE` filter for
`<data android:scheme="campbnb"/>` and the same filter for the upper-case spelling. A code's
text IS a URI in this app's own scheme — the scheme is the code's prefix, the path is the rest
of the text — so registering it is what lets the phone's own camera open a code's link at all.
Both spellings are registered because a launcher is free to normalise a scheme's case either way
and `models.codeTextOfOpenedLink` reads the text case-free, so the match must not depend on
which way a given launcher chose.

## Screen (`@Serializable sealed interface Screen`) — the navigation vocabulary

One named type per screen the app can display; the seal makes every `is`-check
exhaustible at COMPILE time (developer note: a renamed/removed screen breaks every
window still referring to it — that is what keeps `navigate()` calls safe). Members,
exact: `Home(role: UserRole)`, `CampsiteRegistration`,
`EditCampsite(campsiteId: String)`, `LotteryEdit`, `LotteryMonitor`,
`LotteryDetails`, `LotteryWaitlist`, `Start`, `Login`, `SignUp`,
`Role`, `Search(role, query: String = "", openFilter: Boolean = false,
openHistory: Boolean = false)`,
`QrScanner(role: UserRole)`, `Reservations`, `CampsiteDetail(role, campsiteId)` (declared;
the graph below opens `CampsiteDetailsScreen` instead — see graph section),
`CampsiteMonitor(role: UserRole)`, `CampsiteDetailsScreen(role: UserRole, campsiteId: String)`,
plus the Home bottom-bar tab routes as data objects: `Explore`, `Messages`, `Bookings`,
`Inbox`, `Profile`, `MyCampsites`, `Reports`, `Flagged`, `AdminProfileView`,
`AdminNotificationView`, `AdminImages` (the admin's browser of every uploaded picture, US 03.06.01),
plus the notices/bridge entry routes: `Notifications` (the
notices view itself), `BookingEntry(lotteryID)` (the bridge tapped WIN/INVITE notices name),
`ChatReservationEntry(reservationID)` (the bridge a tapped MESSAGE notice names),
`QrLinkRoute(campsiteID)` (what MainActivity queues when the phone's own camera opens a
code's link — any code, none of them dead any more) — the graph below registers
content and bridge frames for every one of these.
`UserRole` is the UI role (ui/components — ui.md); data-class payloads ARE the route
arguments (`toRoute<T>()` reads them back). A route argument can only hold a
primitive or an enum — the runtime's route serializer resolves one `NavType` per
argument and knows only those (proven against the pinned 2.8.0 jars: anything else
throws `could not find any NavType for argument …`). So the tab Home opens on is NOT
a route argument: `Home` carries only the role, and the tab travels as session state
through `Dependencies.homeTab` (`Screen?`, null names no tab), which `HomeScreen`
reads as its `initialTab` — there is no index vocabulary anywhere.

## CampBnbApp (`@Composable fun CampBnbApp(deps: Dependencies)`) — the `NavHost` graph

`startDestination = StartupGraph` — the SIGN-IN GRAPH NODE, not a screen inside it
(graphs.md: the rule is that a `NavHost` may only start on a DIRECT child of its own
graph; entering a graph node loads that node's own start destination — here
`Screen.Start` — by itself, so naming the screen at the root would crash at
instantiation with "navigation destination … is not a direct child of this NavGraph").
The graph is SPLIT (this branch's restructure, completed this batch): the `graphs/`
sub-package holds one or more `NavGraphBuilder` extension functions per feature area,
and the app calls EVERY one of them —
`startupGraph`, `exploreGraph`, `campsiteGraph`, `LotteryGraph` (capital L),
`CorrespondenceGraph` (from `NotificationGraph.kt`), `ReservationGraph`, `MiscGraph`,
`DebugGraph` (from `DebuggingGraph.kt`) — TWICE where the feature has tab content: once
inside the app `NavHost`, and once again inside the builder block HomeScreen is handed
(below). The two mounts split the graph's job: the APP mount hosts every destination a
jump out of tab content lands on (details pages, search, scanner, settings, reservations,
lotteries, the notice bridges), the HOME mount hosts the bottom-bar tab content itself.
The app `NavHost` registers no window directly any more — its only own frame is
`composable<Screen.Home>` itself. Entry-function NAMES follow their files exactly:
`startupGraph`/`exploreGraph`/`campsiteGraph` lower-case,
`LotteryGraph`/`CorrespondenceGraph`/`ReservationGraph`/`MiscGraph`/`DebugGraph`
capitalised — the caller spelling IS the declared spelling, so a renamed entry breaks
the call site at compile time. `GraphUtils.kt` holds the sealed `@Serializable
NavGraphNodes`: `ExploreGraph`/`CampsiteGraph`/`LotteryGraph`/`CorrespondenceGraph`/
`ReservationGraph` each wrap their nodes in
`navigation<NavGraphNodes.X>(startDestination = …)`; `startupGraph` wraps its own in
`navigation<StartupGraph>` — `StartupGraph` is a top-level `@Serializable object` in
`StartupGraph.kt`, NOT a `NavGraphNodes` member (it is package-visible only so the app root
can name it in `goHomeAfterSignIn`'s pop — app.md; graphs.md names every node route and
start destination); `MiscGraph` and `DebugGraph` register bare top-level composables and
declare no node route at all.

Model/controller instances: the `CampsiteModel`s the graph nodes run over are built at
the app root and passed in — `exploreCampsiteModel` + `exploreCampsiteController` over
`deps.campsiteRepository` into both mounts of `exploreGraph` (its
`campsiteModel`/`campsiteControl` parameters), a `campsiteGraphModel` into both mounts of
`campsiteGraph` — so the two mounts of one graph share ONE pool of loaded state. The
fresh per-window instances stay inside the graph files as before: the QR node builds its
own model + controller, `campsiteGraph`'s registration/edit/details nodes build
`CampsiteController(campsiteModel, campsiteRepo)` off the passed model (its details node
also builds its own `LotteryModel` + `LotteryController` for the lottery gate — models.md
`Lottery.statusAt` semantics), its monitor node builds its own fresh pair, and each
lottery window still builds its OWN controller over its OWN fresh model with the
`nowProvider` literally wall-clock (`{ System.currentTimeMillis() }` — models.md's
`Lottery.statusAt` depends on it). `startupGraph` takes `deps.userController`/
`deps.userModel` as parameters.
The shared `LotterySelectedViewModel` carry is unchanged (viewModels.md —
`selectedLottery` read-only StateFlow + `updateLottery(new)`), built once at the app root
as a `viewModel()` default parameter and passed into the app mount of `LotteryGraph`:
the monitor clears it before opening edit and sets it before opening details or the
waitlist — there is no app-root `var` any more. Home's nested graph never mounts lotteries
or sign-in: no bottom-bar tab names one.

Routing rules that matter to readers and future integration tests (graph edges — one
line each; `nav` is the app controller, `homeNav` the nested one, all calls as stated):
- Start → `Screen.Login` on get-started. Login = `DeviceSignInScreen(deps.deviceID,
  userController = deps.userController, onEntered, onNotFound)`. **onEntered**: privileges
  = `userModel.currentUser?.roles`; role picks by PRECEDENCE `ADMIN` beats `OWNER` beats
  else `ENTRANT`; `deps.appViewSettings.applyViewDefaultIfNoneChosen(viewFor(role))` (the
  role-derived view is only a DEFAULT: a user who saved or switched a view keeps it across
  lifetimes — see viewModels.md's gate; the sign-in default clobbering a saved choice was
  the reported failure of the admin's settings view) then `nav.goHomeAfterSignIn(toUserRole(role))`
  — Home opens with the SIGN-IN GRAPH NODE popped off the stack inclusive, which is what clears
  the start/login frames (popping to `Screen.Start` would not: a pop whose target is absent
  leaves the stack untouched, and the node frame sits BELOW the Start frame, so a back gesture
  from Home would re-enter the node and show Start again).
  **onNotFound** → `Screen.SignUp`.
- SignUp: `SignUpScreen(onSignUp)`; the graph's `onSignUp` creates the profile through
  controller.md's `register(deviceID, name, email, phone)` — NO roles yet — and opens
  `Screen.Role` ONLY inside the continuation that save answers. The role screen records the
  role ON the saved profile, so it has to wait for the save: opening it beside a save that
  has not answered yet finds no signed-in user at all, and that is the sign-up that granted
  no role — not even the free ones. The profile IS the signed-in user the moment the save
  answers, so the picker opens after that. (The old inline `User(... roles = listOf(Role.ADMIN))`
  write and its TODO flag are gone: the profile starts with no roles and the role screen
  grants one, so every role check in the app reads the saved profile, not the app view.)
- Role: `RoleSelectScreen(onRoleSelected)` maps `UserRole→AppView` INLINE (ADMIN→AdminView,
  OWNER→OwnerView, CAMPER→EntrantView — same as ui.md's `toAppView`), then records the named
  role on the profile through controller.md's `chooseRole` (the owner's own sent notices and
  an admin's abilities follow the profile and not only the app view), and the view switch
  and `navToHomePage(role)` run INSIDE that save's continuation — Home's first tab draw
  reads a profile that already carries the role (on a failed save the view still switches,
  as before). Home opens through `goHomeAfterSignIn`, popping the sign-in node inclusive
  (same eviction as above).
- Home (`Screen.Home(role)`): `entry.toRoute<Screen.Home>()` for the role; then
  `HomeScreen(role = role, appViewSettings = deps.appViewSettings.toAppViewSetting(),
  initialTab = deps.homeTab, homeNavController = homeNav)` with `homeNav =
  rememberNavController()` a NESTED graph inside Home: the bottom bar moves between tabs on
  THAT graph (ui.md `tabsFor` circles; a chosen circle navigates `tab.destination` with
  `popUpTo(findStartDestination)` + `launchSingleTop`, ui.md) and the app `nav` never
  enters or leaves a tab, so a tab change is never stacked on the last one, and while tab
  content shows the live APP-level frame IS Home. Home's body loads NOTHING and registers
  NO window of its own: the builder block RE-MOUNTS the six graphs whose screens the bar
  can name — `exploreGraph`, `campsiteGraph`, `CorrespondenceGraph`, `ReservationGraph`,
  `MiscGraph`, `DebugGraph` (not `startupGraph`/`LotteryGraph`: no bottom-bar tab names
  sign-in or lottery screens) — with the same parameters the app mount above passes (the
  root's `toast`, repos, controllers, models), so every tab's content is the same graph
  the app mount registers and the same shared components behind it. The wiring is spelled
  ONCE per graph in a local `NavGraphBuilder` mount helper at the app root (`mountExploreOn`,
  `mountCampsiteOn`, `mountCorrespondenceOn`, `mountReservationOn`, `mountMiscOn`,
  `mountDebugViews`) and asked for the stack its back controls move on — the app `nav` at
  the app host, `homeNav` at the bar; `mountCorrespondenceOn` additionally takes the chat
  pair, which only the bar host passes. Only callback OWNERSHIP
  differs between the two mounts: in this HOME mount the graphs' back controls run on
  `homeNav` (a tab's Back pops the tab's own frame on the bar's graph and lands the bar
  where it was — Explore stays under every other tab), while outward jumps — details
  pages, search, QR, the notice bridges — still run on the app `nav`, keeping this live
  Home frame mounted underneath them. The one exception is `DebugGraph`: its `onNavBack =
  nav.goHome(currentRole())` at BOTH mounts (a bare Home re-entry — the admin tabs' back,
  as before). The nested graph OPENS on the NODE that owns the tab `initialTab` NAMES
  (graphs.md's `graphNodeFor` in `GraphUtils.kt`: a `NavHost` may only start on a direct
  child of its own graph, and the Home builder registers whole feature graphs as nodes —
  entering a node loads its start destination, so the start NAMES the node:
  Explore→`NavGraphNodes.ExploreGraph`, MyCampsites→`NavGraphNodes.CampsiteGraph`,
  Messages/Bookings/Inbox→`NavGraphNodes.CorrespondenceGraph`,
  Reservations→`NavGraphNodes.ReservationGraph`; the admin's Profiles/Notifications
  tabs and the Misc tabs Profile/Reports open on the screen itself, being bare direct
  children (`Flagged` is named in the bar's comment but
  no longer registered, so no tab asks for it)). The `initialTab` seed is a SCREEN, never an
  index: callers that NAME a tab land the bar there — the root passes `campsiteGraph`'s
  `onNavHome` as `nav.goHome(currentRole(), Screen.MyCampsites)` so the campsite
  monitor's back names My Campsites (reported regression 9: a bare Home pop re-entered
  through the start = first tab and landed on Explore; naming the tab is what keeps that
  fixed). `HomeScreen` resolves the named screen against the live bar (`firstOrNull` on
  `tabsFor`'s destinations), and no name or a screen the live bar does not show opens the
  first tab, Explore).
  Which graph node serves which tab:
  - EXPLORE→`exploreGraph`'s start node: `ExploreScreen(recommended = cards, newSites = cards,
    mapPins = campsitesToMapPins(loadedCampsites))` — the node loads `campsiteRepo.getAll` into
    its own card state itself (`campsite.toCampsiteCardData()`; the failure Toast
    `"Could not load campsites: …"` is the graph's `toastGenerator`), and the pins are the
    listings whose `geoLocation` parses (`models.md` GeoUtils), so the map half of the tab only
    ever sees places it can actually put a pin on. The cards and the pins are BOTH built once
    per list of campsites (`remember(loadedCampsites)`), not once per draw — the grid redraws
    every frame and re-converting the whole list was the screen's whole measured cost, and the
    pins are keyed on the same list for the same reason. The empty/loading
    semantics of the screen are ui.md's, and the node's callbacks ARE the graph's parameters, so
    they navigate on the APP graph in either mount:
    NO settings entry at all: the Explore tab's Settings button and its `onSettingsClick`
    were removed once the whole settings surface moved onto the Profile view, so `navToSettings`
    is no longer a parameter of `exploreGraph` or of `MiscGraph` and no navigation names
    `Screen.Settings` — that member is gone from the sealed `Screen` set and the node is gone
    from `MiscGraph` (the owner asked for the screen to be removed once every setting was read
    from the Profile view). The earlier reasoning about a bare push leaving Home mounted under
    Settings no longer applies because nothing pushes Settings.
    campsite click→`CampsiteDetailsScreen(role, id)` PLAIN `nav.navigate`, same reasoning
    (that recurring back bug was reported again for this entry); search→`Search(role, text)`,
    filter→`Search(role, "", true)`, history→`Search(role, "", false, true)` (the Explore
    burger and the search view's burger list the SAME items from the one shared ui.md menu
    source — fix 11; each item opens the search view with its section showing),
    QR circle→`QrScanner(role)`.
  - MY CAMPSITES→`campsiteGraph`'s start node: `MyCampsitesTab(onOpenMyCampsites =
    { nav.navigate(Screen.CampsiteMonitor(currentRole())) }, onOpenLotteries =
    { nav.navigate(Screen.LotteryMonitor) }, onOpenReservations =
    { nav.navigate(Screen.Reservations) })` — those three buttons cross out of Home onto
    the APP graph, so the live monitor is always the APP mount's node (its back is that
    mount's `onNavHome` — the named-My-Campsites goHome above).
  - MESSAGES→`CorrespondenceGraph`'s `Screen.Messages` node (`CorrespondenceDestination`,
    `openTab = CorrespondenceTabs.MESSAGES_TAB`); INBOX→its `Screen.Inbox` node
    (NOTIFICATIONS_TAB) — in-Home back affordances are that mount's `onNavBack` =
    `homeNav.navigateUp()`. The notices view `Screen.Notifications` is the sub-graph's
    START: reachable at the APP level only — a notice whose record names no id falls back
    to it (`screenFor` → `Notifications`, and a MESSAGE with no reservation id →
    `Screen.Messages`); it opens `CorrespondenceDestination(RECEIVED_TAB)` for an owner
    else `NOTIFICATIONS_TAB`.
  - BOOKINGS→`CorrespondenceGraph`'s `Screen.Bookings` node. Unlike every other node, this one
    OWNS its services: it `remember`s a fresh `LotteryRepository()`, `LotteryModel()`,
    `LotteryController(…, notifControl)`, `Availability(Database.Campsites.readEngine())` and
    `ReservationController(…)` of its own, because the bookings flow needs a lottery and a booking
    engine and the app-level seam only carries them for the reservations mount. (The `clock` seam
    is NOT re-supplied here, so this node's controller reads the wall clock.) Everything else it
    reads — `reservationRepo`, `campsiteRepo`, `notifControl` — is the shared instance.
    `BookingsScreen` reads the node's remembered `confirmedBookings`/`pendingBookings`/`pastBookings`
    plus `selectedBookingTab` (`onTabSelected` mutates it), all recomputed under
    `LaunchedEffect(userId, bookingsRefreshKey)`; the key is bumped when a win is accepted, when one
    is declined, and when a reservation is created, so the lists re-derive after any of the screen's
    own controls acts. A blank `userId` Toasts `"Unable to load bookings: user ID is missing."` and
    stops the load.
    The load, in order: `reservationRepo.getForEntrant(entrantId = userId, …)` splits the viewer's
    reservations — `PENDING` and `ACTIVE` → CONFIRMED cards (`status = "Confirmed"`), `PAST` → PAST
    cards (`status = "Past"`); both take `id`/`lotteryEntryId` = the reservation's `lotteryEntryId`,
    its `campsiteId`, `campsiteNames = listOf(name)` for that one campsite — the name read
    through ui.components' `campsiteLabelOf`, so an unread reference draws `"unknown campsite"`
    and a nameless record `"(no name)"`, and its `startDate`/`endDate`/`guests`. Then a nested `campsiteRepo.getAll` and
    `lotteryRepo.getAllLotteries` (kept as `lotteriesForBookings`) and `getEntriesByUser(userId)`
    build the PENDING half: only entries in `WAITING_FOR_DRAW`, `WON_AWAITING_RESPONSE` or
    `ACCEPTED` are considered, and each contributes at most one card — `id`/`lotteryEntryId` = the
    ENTRY's id, `lotteryId` = the entry's, `campsiteId` = the lottery's FIRST campsite id,
    `campsiteNames` = the names of ALL the lottery's campsites (each read through
    ui.components' `campsiteLabelOf`, so no card ever draws a raw key or an empty name),
    `status` = ui.components' `describeLotteryEntryStatus` of the entry — the three states
    listed above are the only ones that get a card at all —, `canSelectDates` true ONLY for
    `ACCEPTED`, `maxBookingDays` = the lottery's.
    An ACCEPTED entry whose reservation ALREADY exists contributes nothing (a nested
    `getByLotteryEntry` answers that; its failure Toasts `"Could not check an existing reservation:
    <msg>"` and drops the card) — an accepted win stays in Pending only until a booking exists.
    The cards are assembled one entry at a time and only assigned once every entry has finished.
    `onMessageOwnerClick` opens `Screen.ChatReservationEntry(reservationID = booking.id)` for a
    non-blank id, else `"Unable to open chat: booking ID is missing."`. `onAcceptWin`/`onDeclineWin`
    call the node's `lotteryController.acceptLotteryWin(lotteryId = booking.lotteryId, userId =
    userId, …)`/`declineLotteryWin(…)`; success Toasts `"Lottery win accepted! You can now select
    your dates."`/`"Lottery win declined."` and bumps the refresh key, failure
    `"Could not accept lottery win: <msg>"`/`"Could not decline lottery win: <msg>"`.
    `onSelectDates` finds the booking's lottery in `lotteriesForBookings` (none →
    `"Could not find the lottery for this booking."`) and otherwise seeds the node's date-picker
    state (`selectedBookingForDates`, `selectedBookingOwnerId` = the LOTTERY's `ownerId`, empty
    date sets, guest count `"1"`, both acceptance flags false) and asks
    `reservationController.getAvailableDates(…)` for the dates, which arrive as `availableBookingDates`
    (empty → `"There are currently no available dates for this campsite."`, read failure →
    `"Could not load available dates: <msg>"`). A lottery may now span SEVERAL owners' campsites
    (main's PR #175), so the same step first resolves the campsite the stay will be made at: the
    node pairs the lottery's `campsiteIds` with the names it already loaded
    (`selectedLotteryCampsiteOptions`) and seeds `selectedBookingCampsiteId` with the FIRST of
    them — none of the lottery's campsites survived the load → Toast
    `"Could not load the campsites for this lottery."` and the picker is not opened at all.
    `getAvailableDates` and `createReservation` both take `selectedBookingCampsiteId`, never the
    card's own `campsiteId`, so the dates offered and the reservation made are for the campsite the
    winner is actually looking at.
    While more than one campsite is on offer, the picker draws a read-only "Choose campsite" field
    naming the one currently selected, with a dropdown of every option: choosing the one already
    selected changes nothing, choosing another moves `selectedBookingCampsiteId`, CLEARS the dates
    (empty available/selected sets, empty period text, no error, picker closed) and re-reads
    `getAvailableDates` for the new campsite — a date set read for one campsite is never offered
    for another. A single-campsite lottery never shows the field: there is nothing to choose.
    `onBookingClick` is a NO-OP at this mount — tapping a card opens nothing, on
    both the branch and main.
    The picker itself is drawn by the NODE, not the screen: while `selectedBookingForDates` is set,
    an `AlertDialog` titled `Select Reservation Dates` offers the period, the guest count, and two
    checkboxes — `I acknowledge the reservation and refund policies.` and `I agree to the campsite
    rules.` — whose state feeds `createReservation`'s `refundRecorded`/`rules`. Confirm is enabled only
    once dates are loaded, none are being created, dates are selected, the guest count is a positive
    integer and both boxes are checked; it then calls `confirmPolicies(booking.lotteryEntryId)`
    IMMEDIATELY before `createReservation(…)` (the policies gate is the controller's own in-memory
    set, so the two calls belong together) and on success Toasts `"Your reservation has been
    created!"`, clears the selection and bumps the refresh key; on failure the controller's own
    message becomes the dialog's error text and the Toast is `"Could not create reservation:
    <msg>"`. The dates come from a `DateRangePickerModal` while `showBookingDatePicker` is set: its
    range is rejected with `"Please select both a start and end date."` when either end is missing,
    `"You can select at most ${maxBookingDays} days."` when it is longer than the card allows, and
    `"Some dates in that range are unavailable. Please choose another range."` when any date in it
    is outside `availableBookingDates`; otherwise the whole inclusive range becomes `selectedBookingDates`
    and the period text reads `"<start> to <end>"`. A range it cannot read is
    `"Could not read the selected dates."`. Cancel closes the dialog and leaves the booking unmade.
    Load failures Toast, exact: `"Could not load bookings: ${error.message}"`,
    `"Could not load campsite details: …"`, `"Could not load lotteries: …"`,
    `"Could not load your lottery entries: …"` — plus `"Unable to load bookings: user ID is missing."`
    for a blank viewer. Toast copy is integration text, NOT unit assertions.
  - RESERVATIONS→`ReservationGraph`'s start node hosts the view itself:
    `ReservationsPanel(userID = deps.deviceID, campsiteRepo, reservationRepo,
    reservationController, notificationPreferences, currentUserId, fileDownloadWriter,
    userController = deps.userController, savedUsers = deps.userModel,
    goBack = onNavBack)` —
    pressing the tab lands in the view itself, no second button asking again; the panel's
    back is that mount's `onNavBack` = `homeNav.navigateUp()` (pops the tab's own frame;
    Explore stays under every other tab — the same net effect as the old
    `goBack = nav.goHome(role)`). The view's grouping rules are the graph's, below.
  - PROFILE/REPORTS/FLAGGED→`MiscGraph`'s nodes; PROFILE is `ProfileScreen`, which now
    carries the whole settings surface (see the Profile node below). There is NO Settings
    node: the member and the mount were removed once every setting was read from the Profile
    view, so `MiscGraph` registers bare `Profile`, `Reports` and `QrLinkRoute` only. `Screen.Flagged` is still a declared route and the mount comment still
    names it, but nothing registers or draws it — the flagged view was never built, so the tab
    is unreachable rather than empty. The `role` the Profile shows is the role the signed-in profile holds
    (`deps.userModel.currentUser`'s roles, ADMIN > OWNER > ENTRANT — the same pick the sign-in
    makes), while its view comes from the shared `AppViewSettingController`. The two are
    different things and the settings surface the Profile draws needs both: a view-derived role
    would hide the app-view switch, which is what locked an admin out of their admin abilities
    for good after they switched views and closed the app.
  - ADMIN_PROFILE_VIEW→`DebugGraph`'s start node: `loadAllUsers()` then
    `AdminProfilesScreen(onNavBack, userModel, adminController)` (the shared controller carries
    out the removals an admin confirms from the list); ADMIN_IMAGES→
    `AdminImagesScreen(back = onNavBack, adminController)` (US 03.06.01: the admin's browser of
    every uploaded picture, reading the users and campsites through the controller and drawing
    `uploadedImagesFor`, each row offering the shared `AdminImageRemoval` panel); ADMIN_NOTIFICATION_VIEW→
    `NotificationLogScreen(title = "Notification Debugging", notificationSource =
    deps.notificationRepository, profileText = { userId -> profileLabelOf(userId,
    userModel.allUsers) }, deleteNotice = …)` (the debug log resolves profile references via ui.md's
    `profileLabelOf`, against the saved users loaded above; it is the ONLY view that keeps the
    raw `DB ID` segment, and its own `deleteNotice` runs the same `NotificationCommand.Delete`
    with no toast channel of its own — the admin reading raw fields removes an entry outright,
    and reports whether the store confirmed it, which is what lets the debug log re-read
    itself so a removed entry stops showing without the admin tapping Refresh). `DebugGraph`'s screens are
    only ever reachable through the bar — its app-mount copy stays registered and
    unreachable.
  (Screens with no entry at the mount that registers them — the APP mount's tab nodes
  (`Screen.Explore`, `Screen.MyCampsites`, Messages/Inbox/Bookings) and the HOME mount's
  bridge nodes (`BookingEntry`, `ChatReservationEntry`,
  `QrLinkRoute`), its `Settings`, and its `DebugGraph` copies — stay
  registered where nothing navigates. These are NOT dead windows as in the earlier
  half-finished restructure: the SAME graph is live at the mount whose callbacks point
  there, and the root passes shared models into both mounts, so the two copies read one
  pool of loaded state.)
- Search (`exploreGraph`'s node; the reachable copy is the APP mount's — every search from
  the Explore tab or the QR half arrives through the app `nav`, and the home mount's copy
  stays registered with no entry): `observeModel(searchModel)` then `loadAndSearch(query)`; the screen opens with
  `initialShowFilter = route.openFilter` and `initialShowHistory = route.openHistory` so the
  Explore burger's items land the view with that section showing (fix 11); results drawn with
  `toCardList(searchModel.visibleCampsites, searchModel)` (ui.md); `onClose`→navigateUp.
- QrScanner screen: `QrScannerScreen(controller = …)` `onOpenCampsite`→that campsite's details;
  the stack keeps this screen under the details page, so back returns here (US 01.12.01).
- CampsiteDetailsScreen (registered by `campsiteGraph`): **shownRole follows the CURRENT app view**
  (`deps.appViewSettings.viewSetting.collectAsStateWithLifecycle()` → `roleFor(…)`) — not
  the role captured in the route. Loads `getAll` then (found) `getAllRatings` filtered to
  the id; average `0.0` when none; details built as `CampsiteDetails(...)` with
  `tags = campsite.tags` and `amenities = campsite.campAmenities` — the two halves of the
  record stay SEPARATE so the page draws them as two chip sections and an admin can take
  either one out; error strings exact:
  `"Campsite could not be found."`, `"Could not load campsite: …"`, `"Could not load
  campsite ratings: …"`. Once `campsiteModel.ratingCount(id) > 0`, re-show with the MODEL's
  average/count (`.copy`), so stars update right after rating. Policy actions act on the
  SAVED record (`policyCampsite`), never the drawn one: `onDeleteSite`→
  `deps.adminController.deleteCampsite(route.campsiteId, reason)` — the whole-record
  deletion that cascades through `deps.campsiteRemovalRepository` (controller.md's rules
  own what it cancels and updates); Toast `"Site Removed"` on success and the message the
  controller answers with on failure. The older `removeCampsite` spelling in these notes was
  the DOCUMENTATION being stale: the cascade delete IS the correct action here, and
  `AdminController` now takes its `CampsiteRemovalRepository` from the seam
  (`deps.campsiteRemovalRepository`, `AppContainer` builds it once) rather than defaulting
  one of its own. `onRemoveAttribute`→
  `removeAttribute(target, attribute, reason, …)` Toast `"Removed the attribute and told
  the site's owner."`/`"Could not remove the attribute."`
  (controller.md owns the record-building rules). An attribute removal RELOADS the page: the
  node's listing read is one step (`reloadListing()`) that the node runs when the page opens
  AND again after a successful `removeAttribute`, so the page re-reads the SAVED record and
  the attribute that was taken out is gone from the drawn chips — the page drew its words
  when it opened, and the removal edited the record, not that copy. The reload re-runs the
  same `getAll` + ratings read, so a failed reload keeps the last good view and its own error
  strings. That same read fills the node's `mapPins` with `campsitesToMapPins(allCampsites)`
  and the node hands the screen those pins, so the details page's map shows every place the
  listing can place a pin on — the page answers whether the campsite it is drawing HAS a pin
  (`models.md` `hasPin`) rather than inventing one. The picture
  (US 03.03.01): the header's picture is clickable ONLY for an admin viewing a campsite that
  HAS one (`role == UserRole.ADMIN && campsite.imageUrl` not blank — otherwise the callback is
  `null` and the picture is inert); tapping it opens the shared `AdminImageRemoval` panel
  (ui.md), whose confirm calls `onRemoveImage(reason)` — the node runs
  `admin.removeImage(ImageKind.CAMPSITE, route.campsiteId, reason)`, toasts the message the
  controller answers with, and on success redraws the page with `imageUrl = ""` (the record
  itself is cleared by the controller; the page only drops its own copy). The picker no
  longer guesses from the drawn list: the graph passes
  `removableAttributes = (policyCampsite?.tags ?: emptyList()) + (policyCampsite?.campAmenities
  ?: emptyList())` (BOTH halves of the SAVED record — choosing a tag takes it out of the
  listing's tags and choosing an amenity takes it out of its amenities), and the screen's
  Delete Attribute menu offers exactly those. The action area is one hamburger per role (feature 2):
  the CAMPER's whole "Lottery" action Column exists ONLY while the campsite has a lottery
  active for the signed-in camper — the graph passes `lotteryButtonEnabled =
  detailsLotteryModel.entrantLottery != null` and the ui half gates the ENTIRE Column on it,
  so with no lottery there is no bar at all rather than a dead hamburger with an empty menu
  inside (reported regression 3). The single item inside is LABELLED by ui.md's
  `lotteryButtonText(model)`, is-leave by `lotteryButtonIsLeave = entrantIsOnWaitlist`;
  `onEnterLottery`→`detailsLotteryController.toggleEntrantMembership(deviceID)`.
  The PolicyReason menu renders the CHOSEN reason in the theme's `AdminInteractionColor`
  once `adminReasonPicked == reason`, and the action runs with that chosen reason — admin
  interaction visible in the admin colour (reported regression 5; precedent: NotificationLogScreen
  renders admin copy in that colour). The details page carries the bottom-bar PICKER:
  `onTabSelected = { tab -> onCampsiteDetailsClicked(route.role, tab) }` — the picker hands
  over the tab's SCREEN (ui.md's `CampsiteDetailsScreen.onTabSelected: (Screen) -> Unit`), the
  graph's callback passed by the app root as `{ role, tab -> nav.goHome(role, tab) }` — Home
  opens on the named tab.
  Entrant content = `CampsiteRatingSection` + `LotteryJoinSection`.
- Lottery edit/monitor/details/waitlist (registered by `lotteryGraph`, entered at LotteryMonitor):
  each composable `remember`s an ACTIVITY CLASS
  (`LotteryEditActivity(...)` etc. — ui.md: constructor = return callbacks + `appViewSettings =
  deps.appViewSettings.toAppViewSetting()`), then calls the activity's method
  (`activity.LotteryEdit(model, controller, userRepository = UserRepository(), initialLottery = selectedLottery.value,
  deviceID, onLotteryUpdated = { lottery.updateLottery(newLottery) })`,
  `LotteryMonitor(model, controller, deviceID)`, `LotteryWaitlist(model, controller, selectedLottery.value)`,
  `LotteryDetails(model, selectedLottery.value)`), where `selectedLottery` is read via
  `lottery.selectedLottery.collectAsStateWithLifecycle()` off the SHARED `LotterySelectedViewModel`
  (viewModels.md) that the app root builds once and passes into `lotteryGraph`. The cross-screen
  carry: Monitor's ctor calls `lottery.updateLottery(null)` before opening edit, and
  `lottery.updateLottery(newLottery)` before opening details — there is no graph-local var any
  more. Details' OWN `onEditLottery` carry was added by main's PR #175: the callback now RECEIVES
  the lottery the details page was holding and the node writes `lottery.updateLottery(selected)`
  before navigating to edit, so an edit started from the details page carries that page's record
  into the form rather than whatever the shared ViewModel last held. Edit mode
  offers the lottery's own admin (its creator, never a joining owner) a Force Close button
  calling `controller.forceCloseLottery(initialLottery, nameOfCampsite resolved from the
  loaded owner campsites, onLotteryUpdated that writes the drawn record into the shared
  `LotterySelectedViewModel` so the details page shows the draw)` — controller.md owns the draw
  (feature 1).
- `Screen.CampsiteMonitor` (same-name collision: `Screen.CampsiteMonitor` the route,
  ui's activity class the renderer; registered by `campsiteGraph` — reached ONLY from the
  My Campsites tab's `onOpenMyCampsites`, a push on the app graph, so the live node is
  always the APP mount's): ctor gets `goHome` = the graph's `onNavHome` (the root passes
  `nav.goHome(currentRole(), Screen.MyCampsites)` — back opens Home NAMING the My Campsites
  tab and the bar lands there; reported regression 9: back used to open the first tab. The
  name is a Screen, so no index is resolved anywhere: `HomeScreen` matches it against the
  live bar's `tabsFor` destinations, a screen that bar does not show opening the first tab)
  and `goBack` = the graph's
  `onNavBack` (the app mount passes `nav.navigateUp()` — pops the Monitor frame and
  re-exposes the live Home, whose nested graph is still on My Campsites) — plus
  `goToRegisterCampsite` = `onOpenCampsiteReg` (plain push →
  `Screen.CampsiteRegistration`)/`goToCampsiteDetails` = `onOpenCampsiteDetails(route.role,
  campsite.id)`/`goToEditCampsite` = `onOpenCampsiteEdit(campsite.id)`/`fileDownloadWriter =
  deps.fileDownloadWriter` (file-download wiring, item 8 — without it the screen offers no
  download at all)/`appViewSettings`/`deviceID`, all now the graph's parameters; renders via
  `activity.CampsiteMonitor(model, controller)` over the node's OWN fresh pair. Its
  `campsite_code_download` button writes `qrImageFileBytes(QRCode(campsiteId = campsite.id))`
  under `code.fileName()` through `fileDownloadWriter`; on success the screen stays silent
  AND raises a real device notification (`notifySavedCode`, a private helper in the file:
  androidx `NotificationManagerCompat`/`NotificationCompat` on `NotificationChannels.GENERAL`,
  guarded by `NotificationPermission.isGranted(LocalContext.current)`, no content intent —
  the saved file is the record, the notice only says it is there).
- `Screen.Reservations` (`ReservationGraph` start; entered by a notice through its bridge,
  by the My Campsites tab's link, and by the camper's tab) hosts the `ReservationsPanel`
  (panels/) DIRECTLY: `ReservationsPanel(userId = deps.deviceID, campsiteRepo, reservationRepo,
  reservationController = deps.reservationController, notificationPreferencesService = deps.notificationPreferencesService, currentUserID = deps.currentUserId,
  fileDownloadWriter, userController = deps.userController, savedUsers = deps.userModel, goBack = onNavBack)`. A user OWNING ANY of the sites (decided
  by the loaded sites: `allCampsites.any { it.ownerId == userId }`, NOT the owner-role
  flag — a plain owner whose profile lacks the flag still auto-populates their sites in the
  top screen, which the role-flag gate had regressed) browses THEIR OWN sites
  (`ownerId == userId`) and sees EVERY reservation at a site, read through the repository query
  matching the filter (`reservationRepo.getPending/getActive/getPast/getCancelled(campsiteId, …)`);
  every other viewer
  browses only sites carrying their own reservations (`getForEntrant` … `any { it.campsiteId == campsite.id }`)
  and gets only `loaded.filter { it.entrantId == userId }`. Filter state is
  `ReservationFilter.PENDING/ACTIVE/PAST/CANCELLED` (controller.md); changing campsite/filter
  re-runs the matching read; an owner's reject re-runs it too. The reject control is offered only
  while the viewer is an owner AND the PENDING filter is selected (the screen's own rule, ui.md), and
  it calls `reservationController.rejectReservation(reservationId = reservation.lotteryEntryId,
  requesterId = currentUserID, …)` — the id a reservation is keyed by IS its lottery-entry id. Toasts `"Could not load your reservations: …"` / `"Could not load campsites: …"` /
  `"Could not load reservations: …"`. The cards name the people who booked, so the panel
  loads the saved users when the view opens (`userController.loadAllUsers()`, the same read
  the owner's sent listing makes) and hands `entrantNameOf = { reference -> profileLabelOf(reference,
  savedUsers.allUsers) }` for a reference a saved profile answers for and ui.md's
  `anonymousProfileLabel` for one it does not — an owner reading a pending stay is not the
  admin's debug view, so the key behind an unresolved reference is never drawn. Hands
  `ReservationScreen(... viewerIsOwner = that same
  owner decision, entrantNameOf = that resolver, csvPreferences = notificationPreferencesService,
  currentUserId = currentUserID, fileDownloadWriter …)` (CSV download ↔ controller.md's `generateReceiptCsv`).
- NO `Settings` node: the member, the mount and the `SettingsScreen` composable were all
  removed once every setting was readable from the Profile view below (the owner asked for the
  screen to be removed). `MiscGraph` therefore takes the settings controllers for the
  `Profile` mount alone, and nothing in the app names `Screen.Settings` any more.
- The `Profile` node (`MiscGraph`, bare): `ProfileScreen(role, initialName/initialEmail/initialPhone
  from `userModel.currentUser`, onSave writes ONLY those three fields through
  `Database.Users.writeEngine().update`, onDeleteProfile deletes the profile and calls
  `navToStart`, onManageCampsites opens My Campsites for an owner, isSaving/isDeleting guard
  repeat taps)` PLUS the settings surface: the signed-in viewer's own settings (`EntrantSettingsItems`
  for a camper, `OwnerSettingsItems` for an owner — the same public entries the settings package
  owns, so the words live in one place), the app view switch for an ADMIN only (the same public
  `SettingsDropdown` + `ViewSwitchMenu`, through a `SettingsDisplayController()` the view holds
  itself, with `viewSettings = appViewSettings` and `appSettings = deps.appSettingsService`),
  and the `App Policy` bar every role gets, opening the shared `AppPolicyDialog`. An admin
  holds no settings of their own, so where their own-settings section would sit is the switch.
  The settings controllers are handed to this mount and to nothing else — there is no
  settings screen of their own any more — which is why the app root builds them here.
  The profile's OWN picture (US 01.08.02): `profileImage = userModel.currentUser`'s stored
  picture text (empty when none — drawn as a round `StoredImage`, and the initials placeholder
  when blank) and `onImageChanged` writes ONLY `profileImg` through the same update path and
  answers the screen with the new text so the picture redraws; the screen's picker reads a
  picture through `ImageRepository` (data.md) and refuses one it cannot get under the size
  limit with a message rather than a silent no.
- `fun NavController.goHome(role, tab = null)` — a LOCAL extension of the app's `nav`, inside
  `CampBnbApp`, because it needs `deps`: it writes `deps.homeTab = tab` and THEN navigates
  `Home(role)` with `popUpTo<Screen.Home> { inclusive = true }; launchSingleTop = true`. The
  tab cannot ride the route (a route argument holds a primitive or an enum, never a Screen —
  see the route-argument note above), so the write and the navigate are one step: the value an
  entry asks for is the value Home reads. The typed pop still cannot name a live PARAMETERIZED
  Home frame (the role keeps Home parameterized, so it empties the stack), and the following
  push re-establishes it: the net effect is a fresh `[Home]` whose NESTED graph restarts at the
  node owning the NAMED tab (`HomeScreen.initialTab`, a Screen): callers that name a tab
  (CampsiteMonitor's back, the details-page picker) land the bar there; naming none opens the
  first tab.
- `fun NavController.goHomeAfterSignIn(role)` — the SIBLING local extension, used ONLY by
  `startupGraph`'s `navToHomePage`: it writes `deps.homeTab = null` and navigates `Home(role)`
  with `popUpTo<StartupGraph> { inclusive = true }; launchSingleTop = true`. Popping to the
  sign-in NODE is the eviction the back gesture needs (see the sign-in bullets above): the node
  is the only frame ever sitting below the first Home while sign-in runs, and it is absent from
  the stack at every other time Home opens, so this pop answers as nothing at all for ordinary
  tab navigation — which is why `goHome` keeps its own `popUpTo<Screen.Home>` and the two stay
  separate. Naming the node needs `com.example.campbnb.graphs.StartupGraph` imported at the app
  root; the node is package-visible, it is only NOT a `NavGraphNodes` member.

**Pending-SCREEN bridge (typed)** — there are NO string route nodes left in the graph: the
app's routing vocabulary is the sealed `Screen` set alone. Route TEXTS exist at one crossing
only — the Android Intent extra: `SystemNotifier` writes `NotificationRoutes.routeFor(n)`
there (notifications.md owns the format), MainActivity reads it back through
`NotificationRoutes.screenFromIntentText` (null when the text names no known route —
nothing queues), and the QR half resolves through `models.qrScreenOfLinkPayload` (models.md
owns that resolver — it delegates to the tested string decision `qrRouteOfLinkPayload` and
decodes it; the two forms never disagree). The bridge into the graph is
`LaunchedEffect(deps.pendingScreen)` INSIDE the `composable<Screen.Home>` node — NOT at the app
root, and there is NO `signedIn` flag any more: the member is an interface property so a null-check
cannot smart-cast it (this batch's compile error), so it captures `deps.pendingScreen` into
a local first; when non-null it runs `nav.navigate(pending)` on the APP graph then
`deps.onPendingRouteHandled()`. Home is only ever here once sign-in has ended (both the
found-device path and the sign-up path end at `navToHomePage`, and only `goHomeAfterSignIn`
opens the first Home), so a bridge that can only run inside a live Home is the same rule as
before: a code's link the device's own camera opened at cold start queues a screen BEFORE this
app has run, and opening it there would show a campsite to a user who is not logged in and has
no data loaded (the reported "scanning does none of that"), so the scan logs the user in first
and only then lands them at the campsite (US 01.05.02); a notice that arrives during sign-in
waits for the same reason. The flag form of that rule does not WORK: `goHomeAfterSignIn` set
`signedIn` in the very navigation that puts Home on screen, so a root bridge re-ran in that same
frame while that navigation was still in flight, and a second navigation started over a live one
drops the queued screen while the bridge still clears it — which is what left a scanned code
never opening its campsite (the device symptom this round fixed). The screens it can queue, and the nodes that answer them:
- `Screen.Notifications` / `Screen.Messages` (`CorrespondenceGraph` sub-graph START and its
  tab node): a notice whose record names no id falls back to one of these
  (`screenFor` → `Notifications`, or → `Messages` for a MESSAGE with no reservation id);
  `Notifications` opens `CorrespondenceDestination(RECEIVED_TAB)` for an owner else
  `NOTIFICATIONS_TAB` (the owner's OWN sent notices live under Received — see tab wiring
  below), `Messages` opens `CorrespondenceDestination(MESSAGES_TAB)`.
- A record whose `screenFor` resolves to `Screen.Reservations` (LOSE, OWNER_NOTICE,
  CONFIRMATION, CANCELLATION, REJECTION): there is NO bridge frame for this case — the
  typed screen the notice names is the reservations view itself, so the tap is ONE
  navigation on the navigation the tap belongs to (under the home bar that is the bar's
  own `navToNotif` = `homeNav.navigate(graphStartNodeFor(screen))` — graphs.md's lookup,
  which for `Screen.Reservations` names the `ReservationGraph` NODE rather than the screen
  inside it, and for anything that is not a graph's own start (a chat or a booking entry, a
  CorrespondenceGraph tab) names the screen itself). Naming the node keeps the SAME destination
  — entering a node loads that graph's own start — and leaves the node as the only frame a
  back press has to leave. Naming the screen instead pushed that node under it as well, and a
  node re-renders its own start, so the back press that should have undone the tap only
  undid the screen and showed the same view again (the reported extra back press). The
  invisible `Screen.NotifReservations` screen and the
  graph's `popNoticeFrame()` parameter are DELETED end to end: a pop asked of one
  navigation and a push asked of the next are two moves, and which one the navigation
  kept decided the landing — the reported landing back at Home. Naming the destination
  this way is what makes the back press that undoes a notice tap a single press landing
  on the tab the notice was tapped from, exactly like moving between any two other tabs.
  The `onNavBack` the graph still takes serves the other composables. WHICH screen that move
  names follows the live view (US 01.07.01, PR #176): an entrant's stays are the Bookings tab,
  an owner's are the reservations view — both `navToReservations` and `goToReservations` are
  `bar.navigate(if (currentRole() == UserRole.CAMPER) Screen.Bookings else Screen.Reservations)`
  under the HOME mount (`bar` is the nested `homeNav`, so the move is one tab hop on the bar)
  and the same choice on the app's own `nav` at the app-level mount. `Screen.Reservations` is
  the `ReservationGraph` start at both mounts; the graph's own `navToReservations()` = PLAIN
  `nav.navigate(Screen.Reservations)` (no popUpTo at all, `launchSingleTop` still unused)
  remains for the WIN/INVITE and chat paths that reach the reservations view from a frame
  that DOES stay on the stack.
- `Screen.BookingEntry(lotteryID)` (`CorrespondenceGraph`; taps from WIN and INVITE records
  that name a lottery id — `screenFor` names it): `InvitationDestination` (destinations/,
  contract below) reads the lottery via `Database.Lotteries.readEngine().getById` and shows
  the panel ONLY while `viewerId in invited.invitedOwnerIds` and NOT `in joinedOwnerIds`;
  `Accept invitation` → `invitationController.acceptInvitation(lottery = invited, userId =
  viewerId, onSuccess = navToLotteryMon)` — the root's callback is PLAIN
  `nav.navigate(Screen.LotteryMonitor)` (the panel builds its own fresh
  `LotteryModel`/`LotteryRepository`/`LotteryController` with the wall-clock `nowProvider`
  to run the accept); `Not now` → `goToReservations` (the root: the role choice above, so an
  entrant lands on the Bookings tab and an owner on the reservations view); already joined /
  resolved / not invited — so EVERY WIN-notice tap — keeps running `navToReservations` (the
  root: the same role choice). Exact panel copy: header `Lottery Invitation`, body
  `You were invited to join this lottery. Accept to see it in your list and add your own
  campsites.`, buttons `Accept invitation` / `Not now` — integration copy, NOT unit
  assertions.
- `Screen.ChatReservationEntry(reservationID)` (`CorrespondenceGraph`, tapping a MESSAGE
  record that names a reservation id): `CorrespondenceDestination(MESSAGES_TAB,
  openReservationId = reservationID)` — the same chat-open the Messages tab gets. UNDER THE
  HOME BAR this frame is never reached at all: a chat is state the tab opens, not a place the
  app navigates to, so the destination's own `openNotice` wrapper intercepts this screen BEFORE
  any navigation and calls the app-level `openChatHere(reservationID)` instead of `onNavToNotif`
  (US 01.05.02, item 2 — pushing a frame that redraws the same tab is what made the first back
  press look like nothing). The composable stays registered and unreachable under the bar, like
  every other node the mount it is registered in never navigates to.
- `Screen.QrLinkRoute(campsiteID)` (`MiscGraph`, queued by MainActivity after resolving a
  LIVE code's opened-link text): invisible typed frame; `LaunchedEffect(campsiteID)` when
  it is NOT blank: role = the signed-in user's OWN privileges with the login precedence
  (`userModel.currentUser?.roles`: ADMIN then OWNER else ENTRANT — the same derivation the
  Login block runs); then the graph's `openCampsiteFromCode(toUserRole(role), campsiteID)`
  = ONE navigation that lands on the details page AND pops THIS frame out of the stack in
  the same move — `nav.navigate(Screen.CampsiteDetailsScreen(...)) { popUpTo(Screen.QrLinkRoute(id)) { inclusive = true } }`.
  The pop and the push are one move, not a pop asked of one navigation and a push asked of
  the next: the two-call dance (`onNavBack()` then a plain push) left the outcome to
  whichever move the navigation kept, and the reported landing was Home — the user never
  reached the campsite the code names, whether or not they were already signed in. Unlike
  the deleted reservations bridge this frame CANNOT be dropped: it carries the code's
  campsite id, and MainActivity cannot know the role at launch, so the id has to be read
  back with `toRoute`. No `launchSingleTop` (that would leave nothing under back). The
  details composable follows the CURRENT app view regardless, so the key's role is only a
  carrier. A live code's link reaches the SAME details screen a scan of that code opens —
  a code names a campsite.
- The old-code notice was DELETED with the timeout (US 01.05.02): `Screen.OldQRCode`,
  `QrOldCodeNoticeScreen`, the `qr-link-old` route and the `MiscGraph` registration are all
  gone, so a code's link has exactly ONE destination — the campsite it names. The one-segment
  collision rule against the two-segment campsite link route no longer applies because there
  is no second route to collide with.

Correspondence/message tab wiring (`CorrespondenceDestination` in destinations/ owns WHERE
each list comes from — the screens themselves only draw what they are handed, ui.md): a
viewer whose VIEW acts as an owner gets THREE tabs (`CorrespondenceTabs.NOTIFICATIONS_TAB`
= `SentNoticesTab(userId, repo, deleteNotice, unresolvedProfileText, userController,
savedUsers)` from tabs/, drawing
`NotificationLogScreen(title = "Sent Notifications", rawIdsAllowed = false, showOpens = false)` over
`SentNotificationsRepository(deps.notificationRepository, userId)` (data.md — a scoped
wrapper). The references that listing holds name people, so it looks them up: the tab
loads the saved users through `userController` when it opens and hands the log the
`savedUsers` model to watch, so a name shows even when the users arrive after the log
read; a reference no saved profile answers for goes to `unresolvedProfileText`, the
caller's fallback for a viewer who may not read a raw key. A listing that never looked
them up drew that fallback for every reference — the reported missing recipient names. RECEIVED = `ReceivedNoticesTab(userId, notificationController, onNavToNotif,
deleteNotice)`; MESSAGES = `MessagesTab(openReservationId, userId, controller)`), every
other viewer gets TWO (NOTIFICATIONS = the received notices). The VIEW decides this, not
the signed-in role — the app root spells `ownerViewActive` ONCE as a value
(`{ currentRole() == UserRole.OWNER || currentRole() == UserRole.ADMIN }`, where `currentRole()`
is the app root's derivation from the live `AppView` setting) and both mounts pass that
same value — so switching views moves the tabs and
an entrant never reaches the sent notices. Under the HOME mount the correspondence graph is
also handed the app-level chat state — `openChatHere: (String?) -> Unit` (writes
`AppContainer.openChatReservationId`; null closes the chat) and `chatOpenFor: () -> String?`
(reads it) — which only that mount passes, so the standalone mount keeps navigating the
bridge frame as before. `ReceivedNoticesTab` = `viewModel(key =
"notification-inbox-$userId", factory = simpleViewModelFactory {
NotificationViewModel(notificationController, userId) })` → `NotificationInboxScreen(navToNotification
= { notification -> onNavToNotif(NotificationRoutes.screenFor(notification)) })` — `viewModel()`
keeps the same inbox (and its Firestore listener) across recompositions (viewModels.md's
`SimpleFactory`), and a notice tap hands the CALLER the TYPED screen that record names
(notifications.md's `screenFor`), so an in-app notice tap runs the same bridges the banner
tap above does. `MessagesTab` = same pattern with `MessageViewModel(controller, userId)` +
`simpleViewModelFactory`; a non-null `openReservationId` calls `messageViewModel.open(id)`;
draws `MessagesScreen(viewModel, currentUserId = userId)`. Under the home bar the tab's open
id is the app-level fact instead — `chatOpenFor() ?: openReservationId` — so the chat a notice
tap opened stays open while the tab is showing, and the graph clears the fact on ENTRY to the
Messages tab (`LaunchedEffect(Unit) { openChatHere(null) }` in the `composable<Screen.Messages>`),
so a chat never carries over into the next visit.

## Shared window components (`destinations/`, `tabs/`, `panels/`) — pick per viewer, delegate to ui

These packages hold what BOTH mounts of the graphs call, so every entry to a screen shares
one wiring; every return/exit affordance is passed IN — the mount or root that opened the
destination owns where back and outward jumps go. Signatures (as declared):

- `destinations/CorrespondenceDest.kt` — `CorrespondenceDestination(openTab, openReservationId =
  null, onNavBack = {}, ownerViewActive, userId, repo, notifController, msgController,
  onNavToNotif: (screen: Screen) -> Unit, deleteNotice: (String, (removed: Boolean) ->
  Unit) -> Unit = { _, _ -> }, unresolvedProfileText: (String) -> String =
  unresolvableProfileLabel, userController: UserController, savedUsers: UserModel,
  openChatHere: ((String?) -> Unit)? = null, chatOpenFor:
  () -> String? = { null })`: ui's `CorrespondenceScreen` with the tabs this viewer has (tab
  wiring above); `openTab` names which one opens (`CorrespondenceTabs`, ui.md); a non-null
  `openReservationId` opens the Messages tab straight into that reservation's chat. The last
  two are the home-bar chat state, and only that mount passes them: `openNotice` is the
  destination's own wrapper over `onNavToNotif`, and when `openChatHere` is present it
  intercepts `Screen.ChatReservationEntry` — a chat tap sets the app-level state
  (`openChatHere(reservationID)`) instead of navigating — while every other tap still calls
  `onNavToNotif`; the Messages tab's open id is then `chatOpenFor() ?: openReservationId`, so
  the chat a tap opened stays open while the tab shows. Every
  branch is handed a `deleteNotice` that answers with whether the store confirmed the removal:
  the graph builds one that runs data.md's `NotificationCommand.Delete` over the entry the
  viewer was shown, toasts `"Could not remove that notice: <reason>"` on failure, then reports
  the outcome, so a log re-reads itself
  once the entry really is gone (see ui.md). `unresolvedProfileText` is what a profile
  reference the sent listing CANNOT look up draws — the app root hands both mounts a resolver
  that shows the raw key only while the admin view is the live one, and the bare `"unknown"`
  otherwise. The references the sent listing does hold are looked up: it is handed
  `userController` and `savedUsers`, and the tab loads the saved users when it opens and
  resolves every reference against them, falling back to `unresolvedProfileText` only for a
  reference no saved profile answers for. The sent half also draws its bars with
  `rawIdsAllowed = false` and `showOpens = false`: a person reading the notices they caused
  is not reading database keys, and where a notice THEY sent opens on the other end is the
  admin's debug view's, not something an owner listing their own sent notices has a use for.
  Only the admin's own debug view leaves either default true.
- `destinations/InvitationDest.kt` — `InvitationDestination(viewerId, notificationController,
  navToLotteryMon, navToReservations, goToReservations, lotteryId = null)`: one lottery's
  invitation panel (bridge section above; the accept runs through a fresh
  `LotteryModel`/`LotteryRepository`/`LotteryController` with wall-clock `nowProvider`).
- `tabs/CampsiteTab.kt` — `MyCampsitesTab(onOpenMyCampsites, onOpenLotteries,
  onOpenReservations)`: the owner's tab screen, naming the three links it offers (copy
  `My Campsites`/`My Lotteries`/`Reservations`).
- `tabs/NoticeTabs.kt` — `ReceivedNoticesTab(userId, notificationController, onNavToNotif:
  (Screen) -> Unit, deleteNotice: (String, (removed: Boolean) -> Unit) -> Unit = { _, _ -> })`
  and `SentNoticesTab(userId, repo, deleteNotice = { _, _ -> }, unresolvedProfileText =
  unresolvableProfileLabel, userController, savedUsers)`: the notice tabs (wiring above).
  The sent tab loads the saved users through `userController` when it opens, hands the log
  `savedUsers` to watch, and passes the log a `profileText` that resolves a reference
  against those users — naming the profile when it is found — and hands only a reference
  no saved profile answers for, to `unresolvedProfileText`. It also passes
  `rawIdsAllowed = false` and `showOpens = false`, so an owner's own bars end at the
  notice's time.
- `tabs/MessagesTab.kt` — `MessagesTab(openReservationId = null, userId, controller)`:
  chat-tab content (wiring above).
- `panels/ReservationPanel.kt` — `ReservationsPanel(userId, campsiteRepo, reservationRepo,
  reservationController, notificationPreferencesService, currentUserID, fileDownloadWriter,
  userController, savedUsers, goBack)`: the reservations view. Since main's US 02.08.02 this panel is a LOADER, not a renderer:
  it keeps the remembered `campsites`/`reservations`/`selectedCampsiteId`/`selectedFilter` state and
  the `reservationRefreshKey`, loads the saved users once the view opens (`userController.loadAllUsers()`),
  loads an owner's list through the repository query matching the
  filter (`reservationRepo.getPending/getActive/getPast/getCancelled(campsiteId, …)`) and an
  entrant's through `reservationRepo.getForEntrant`, then hands all of it — plus the entrant-name
  resolver above — to `ui.screens/ReservationScreen.kt`, which still owns layout, campsite selection, the filter
  tabs, the cards, the CSV export and the back button. The panel supplies `viewerIsOwner` and wires
  `onRejectReservation` to `reservationController.rejectReservation(reservationId = reservation.lotteryEntryId,
  requesterId = currentUserID, …)`, whose success Toasts `"Reservation rejected successfully."` and bumps
  the refresh key so the list re-derives, and whose failure Toasts `"Could not reject reservation: <msg>"`;
  a load failure Toasts `"Could not load reservations: <msg>"`. Toast copy is integration text, NOT
  unit assertions. Its grouping rules are the `Screen.Reservations` rule above, read against the
  panel's parameter names. `reservationController` is main's addition (US 02.08.02) and is used
  for ONE thing only — the owner's reject above. The lists themselves are still read straight
  from `reservationRepo`; `ReservationController.listReservations` is NOT called here.
- `panels/BookingPanel.kt` — `BookingsPanel(currentUserId, loadWaitingListEntries, loadReservations,
  resolveCampsiteName, onBookingClick, onMessageOwnerClick, onError)`: a bookings renderer main
  brought in that is DEFINED AND CALLED NOWHERE — the live bookings view is still
  `ui.screens/BookingsScreen.kt` mounted by the correspondence graph (above). It is dead code, not
  a second renderer; nothing in this app reads it.

## Test reach (this package)

NOTHING in this package is a JVM unit target: MainActivity and every Composable need an
Android Context and the androidx runtime; AppContainer's members demand live Firestore
engines. The exact strings above (Toast copy, invitation panel copy) are integration copy
— do not turn them into unit assertions. What IS testable and where it lives: every
rule a screen exercises (read filters, role precedence, banner baseline, route maps,
list grouping) is fully specified in `data.md`, `database.md`, `models.md`,
`controller.md`, `notifications.md`, `viewModels.md` — tests go there. This file's role
for the test agent: know that `Dependencies` is the app-level seam (a test provider MAY
implement it with fakes — nobody in the house does yet) and that the sealed `Screen` set
ALONE is the app's routing vocabulary (route TEXTS exist only at the Android Intent
boundary — notifications.md and models.md own that format).
