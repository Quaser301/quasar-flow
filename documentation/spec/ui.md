# ui — screens, shared window parts, and the pure helpers inside them

Spec file for the `com.example.campbnb.ui.*` packages (`CampBNB/app/src/main/java/com/example/campbnb/ui/`,
12 directories).

Most of `ui/` is Composables — they DRAW and call callbacks; a Composable is never a JVM
unit target. But several files also carry PURE file-level functions and public enums/data
classes, and those ARE unit-reachable. This file splits accordingly: first the testable
pure surface with exact rules, then the screens at wiring-contract depth.

IMPORTANT LAYOUT FACT: Kotlin package names do not always match directories here.
`ui/screens/messagesScreen.kt` declares package `ui.inbox`, `ui/screens/SearchScreen.kt`
declares `ui.search`, `ui/screens/CampsiteDetailsScreen.kt` declares `ui.details`. Resolve
symbols by the package line, never by the directory.

Written against branch `wyatt-us-01.05.02` (tip `5275878` plus working tree), 2026-11-23.

## Testable pure surface (package — exact contracts)

A file-level function is reachable from a test package UNLESS marked `private` (Kotlin
file-only visibility). Where a private helper's rule is given, say so — assert its output
through the public entry point, never the helper itself.

### ui.components — the UI role vocabulary

```kotlin
enum class UserRole(val label: String) { CAMPER("Camper"), OWNER("Owner"), ADMIN("Admin") }
```
Enhanced enum with a `label` property (`"Camper"`/`"Owner"`/`"Admin"` are the label values).
The UI-role type used by HomeScreen/ProfileScreen/`Screen.Home` payloads. Components.kt
also holds the shared widgets (`GradientButton`, `BackArrow`, `TextField`…, drawing only).

`ui.components/RoleMapping.kt` — receiver-style maps, TOTAL, pure:
- `fun Role.toUserRole(): UserRole` — ENTRANT→CAMPER, OWNER→OWNER, ADMIN→ADMIN.
- `fun UserRole.toRole(): Role` — CAMPER→ENTRANT, the other two by name.
- `fun UserRole.toAppView(): AppView` — CAMPER→EntrantView, OWNER→OwnerView, ADMIN→AdminView.
- `fun AppView.toUserRole(): UserRole` — exact inverse.
(`Role` is the stored role enum, models.md.)

`ui.components/ProfileLabel.kt`:
- `fun profileLabelOf(userId: String, users: List<User>): String` — empty `userId` →
  `"(no profile)"`; no saved user with `id == userId` → `"unknown ($userId)"`; the user's
  name TRIMMED and empty → `"(no name)"`; otherwise the TRIMMED name.
- `val unresolvableProfileLabel: (String) -> String = { userId -> profileLabelOf(userId, emptyList()) }` —
  the stable resolver when there are no saved users (empty users list ⇒ every non-empty
  id draws `"unknown (<id>)"`).
- `val anonymousProfileLabel: (String) -> String = { _ -> "unknown" }` — the label an
  unresolvable profile reference takes for a reader who may NOT read the raw database key
  it stands for: the bare word, with no key they could not look up. Which of the two a
  listing draws is the caller's decision, keyed on the live `AppView` setting (app.md):
  only a viewer whose view is the admin's gets the key. A listing that is never the admin's
  (the reservation cards) always takes the anonymous one.
Both PURE, directly unit-reachable (build `User`s per models.md).

`ui.components/CampsiteLabel.kt`:
- `fun campsiteLabelOf(campsite: Campsite?): String` — no record found → `"unknown campsite"`;
  the record's `campName` TRIMMED and empty → `"(no name)"`; otherwise the TRIMMED name.
  NO raw database key is ever drawn: a campsite reference is a name or a placeholder, and
  only the admin's debug view reads keys at all — it reads them from the records, never
  through a name. PURE, directly unit-reachable (build `Campsite`s per models.md).

`ui.components/StatusLabel.kt` — TOTAL enum→words maps, pure, the app's own vocabulary:
- `fun describeLotteryStatus(status: LotteryStatus): String` — UPCOMING→`"Not open yet"`,
  OPEN→`"Open for entries"`, DRAWN→`"Entries drawn"`, BOOKING→`"Booking window open"`,
  CLOSED→`"Closed"`.
- `fun describeReservationStatus(status: ReservationStatus): String` — PENDING→`"Awaiting
  confirmation"`, ACTIVE→`"Confirmed"`, PAST→`"Completed"`, CANCELLED→`"Cancelled"`,
  REJECTED→`"Declined"`.
- `fun describeLotteryEntryStatus(status: LotteryEntryStatus): String` — WAITING_FOR_DRAW→
  `"Waiting for draw"`, WON_AWAITING_RESPONSE→`"Won — response needed"`, ACCEPTED→`"Select
  dates"`, DECLINED→`"Declined"`, NOT_SELECTED→`"Not selected"`. Which states a listing
  SHOWS stays the listing's decision (the bookings cards draw only the first three); the
  words are spelled once here.
The enum spellings are the database's vocabulary and are never drawn for a person reading
their own lottery, reservation or booking. PURE, directly unit-reachable.

`ui.components/DateWords.kt` — the words a date is drawn with, spelled ONCE here; the
stored form stays the ISO text of models.DateUtils, these are display only. The locale is
PINNED (`Locale.US`, the same one models.DateUtils pins), so the words are identical on
every device — this app is a demo and nothing here is asked to read another device's
month names. PURE, directly unit-reachable (pass epoch millis, or the stored text):
- `fun dateWordsOf(epochMillis: Long): String` — `MMM dd, yyyy` in the DEVICE timezone: a
  wall-clock date a person was booked on.
- `fun dateAndTimeWordsOf(epochMillis: Long): String` — `MMM dd, yyyy HH:mm` device
  timezone, for the rows that name a moment rather than a day.
- `fun utcDateWordsOf(epochMillis: Long): String` — `MMM dd, yyyy` on the UTC basis: the
  calendar days the date pickers keep as UTC-midnight millis (formatting those in the
  device timezone would show the day before on devices west of UTC).
- `fun dateWordsOfIsoText(isoText: String): String` — the words for a day a RECORD holds
  as `yyyy-MM-dd` TEXT, so a screen that has a record's own text needs no parse of its
  own: the text goes through models.DateUtils' `utcDayStartMillis` (the records keep
  their days on the UTC basis) and then through `utcDateWordsOf`. A blank day draws
  nothing; a day that is not a date draws its OWN text rather than an invented one. NO
  record is migrated for this — the stored form is unchanged, the words are derived at
  draw time.
Which empty state a row draws for an unset date (`"Not set"`, `""`, `"N/A"`) stays the
screen's decision; only the format is shared.

`ui.components/Glyphs.kt` is drawing-only, but one of its widgets carries an interaction rule
(main's WOW Factor): `RepeatableArrowButton(arrow, description, enabled, onClick)` is the map's
zoom control. A press fires `onClick` straight away and, while the finger is still held, keeps
firing it every 100 ms after an initial 400 ms (a coroutine `launch` that `tryAwaitRelease`
cancels), so one long press walks the zoom several steps. `enabled` gates BOTH halves: the tap
gesture is not installed and the accessibility `onClick` handler answers false when it is off, and
the arrow draws at 38% alpha. The callback is held through `rememberUpdatedState`, so the repeat
always reaches the screen's current state writer.

### ui.shared — role maps (second spelling) and small providers

`ui.shared/RoleMapping.kt` carries the SAME pairs in standalone-function style, and these
differ slightly in shape from the components/ ones:
- `toUserRole(Role)`: OWNER→OWNER, ADMIN→ADMIN, EVERYTHING ELSE→CAMPER.
- `toRole(UserRole)`: OWNER, ADMIN by name; everything else→ENTRANT.
- `viewFor(Role): AppView`: OWNER→OwnerView, ADMIN→AdminView, everything else→EntrantView.
- `roleFor(AppView): UserRole`: OwnerView→OWNER, AdminView→ADMIN, everything else→CAMPER.
These four are exhaustive-total by fallback (the `when`-style maps in ui.components are
exhaustive by case) — treat both spellings as ONE contract; a test may target either, and
they agree on every enum value.

`ui.shared/CameraFrame.kt` (the frame-to-code adapter; US 01.12.01's provider seam was
deleted once nothing read it — the file is the adapter alone):
- `class CameraFrameReader(private val onText: (String) -> Unit) : androidx.camera.core.ImageAnalysis.Analyzer`
  — the ADAPTER over the two interfaces: the device calls it once per frame with an
  `ImageProxy`, it copies that frame's first plane into a flat grey buffer and hands
  it to `qrTextOfFramePixels`; each code's text answers through `onText`. A frame
  holding no readable code answers nothing. The proxy is RELEASED once per frame —
  `image.close()` in a `finally`, so the release runs even when reading throws: an
  `ImageProxy` is an `AutoCloseable` borrowed off Camera X's own frame pool, and a
  reader that never closes it exhausts that pool after a handful of frames, after
  which the scanner stops answering at all.
- `fun cameraFrameAnalysis(onText: (String) -> Unit): androidx.camera.core.ImageAnalysis`
  — the analysis node with that reader attached, built in one step so a screen only
  binds what it gets.
- `private fun frameGreyPixelsOf(plane, frameWidth, frameHeight): ByteArray?` — the
  plane's own `rowStride`/`pixelStride` are honoured, so a padded row does not skew
  the picture; a plane that does not cover the frame answers with no pixels.
JVM-reachable: the adapter's own pixel path is tested through `qrTextOfFramePixels` (models.md),
which needs no device — the adapter itself has no JVM surface, since nothing constructs it off
device. The in-source note records what the platform can and cannot hand back,
re-read off the compiler rather than assumed. What the platform DOES resolve, and what
the adapter is built from: `androidx.camera.core.ImageAnalysis.Builder().build()`, the
`ImageAnalysis.Analyzer` interface (`analyze(ImageProxy)`), `ImageProxy.imagePlanes`
/`width`/`height`, and the planes themselves through `androidx.camera.common.ImagePlane`
(`buffer`, `rowStride`, `pixelStride`) — which is why `androidx.camera:camera-common:1.7.0`
is now a dependency: those plane types are NOT in camera-core. ZXing's reader also
takes a raw buffer: `PlanarYUVLuminanceSource(byte[], width, height, 0, 0, width, height,
false)` fed to `HybridBinarizer` and `MultiFormatReader.decode(BinaryBitmap, hints)` (width
then height) is accepted, so pixels can be read with no image codec at all. The barcode
library this app used to sit on is NOT a dependency any more, and that is not a style
choice: its reader pins every character set it may need to spell a code's text at the
moment its classes are first loaded, and a device's runtime carries fewer of them than the
JDK does, so on a device that read ended in an initializer error before it ever answered a
frame — the scanner never read anything. What still does
NOT resolve: a frame as the BYTES OF AN ENCODED PICTURE — that needs `javax.imageio`
over `java.awt`, which is not on the device runtime. There is therefore no frame-as-picture-bytes
entry point in this app at all: the only picture-bytes reader is models.md's file path, which
runs only where the JDK codec exists, and the device's frames are read through the adapter
instead, which answers a code's TEXT. Also still
absent: `androidx.camera.core.ImageSource`, `ImageAnalysis.processWithProcessor`,
`ImageAnalysis.attachImageProcessor`, and `androidx.camera:camera-image` at ANY version
(404 on Google's and Maven Central's mirrors — the package no longer exists). `setAnalyzer`
takes a NON-NULL `java.util.concurrent.Executor` (Kotlin rejects `null` there), so the
app supplies its own one-method executor that runs the frame's work where it was handed;
note the Kotlin builtin packages `java.concurrent`/`java.thread`/`java.function`/`java.pool`
are NOT nameable in this toolchain — only jar-qualified names are (`java.util.concurrent.Executor`,
`java.lang.Runnable`, `java.nio.ByteBuffer`). `ImageProcessor.Builder` does NOT resolve
(`ImageProcessor` is an interface with only `process(Request)`); the earlier wording had
that pair reversed and is corrected here. (The older camera2/`java.io.ByteBuffer` wording
is the OTHER dead path, kept for history: `CameraManager` is a final class with a
package-private constructor and frame planes keep bytes in a buffer type this runtime
no longer exposes.)

`ui.shared/DeviceId.kt`: `object DeviceId { fun get(context, src: () -> String = { …ANDROID_ID… }): String = src() }` —
returns whatever `src()` returns (the real source is `Settings.Secure.getString(context.contentResolver, ANDROID_ID)`).
Needs a Context to call ⇒ outside JVM units; its `src` default-parameter IS the injection
point ("Can be overriden for testing" per its doc). Screens take `deviceID` as a plain
value (app.md), so nothing below needs `DeviceId` itself.

`ui.shared/ObserveModel.kt`: `@Composable observeModel(model)` — redraws the calling screen
whenever an `ObservableModel` calls `notifyViews()` (models.md owns both types). Wiring only;
the TODO block in this file is a developer note (future rating-section placement), not a contract.

`ui.shared/Shared.kt` — all Composables:
- `AppViewModificationIsValidForCurrentWindowChecker(returnTo, viewSetting: AppViewSetting, returnIfAppViewIs: List<AppView>)`:
  observes the live flow; `LaunchedEffect` keyed on the view value → exactly ONE `returnTo()`
  call per change to a flagged view (not once per frame). The shared "leave this window when
  the view changed to a bad one" mechanism.
- `BarWithBackChevronAndHeaderCentered(returnFunc, headerTitle)`: back chevron (clickable→returnFunc)
  + centered header text + invisible recentering chevron.
- `fun<T> AppDropDownMenu(entries, onSelect, onDismissed, textRenderer, expanded = false,
  centered = false)`: each entry's click = `onSelect(entry)` THEN `onDismissed()`; `centered =
  true` renders the opened items as centered full-width rows (its only caller today is the
  app-view switch, which passes true — feature 3).
- `fun<T> AppSwitchMenu(entries, selected, onSelect: (T, Boolean) -> Unit, textRenderer)`: one
  Switch row per entry; `onSelect(entry, switchedValue)` on toggle; row enabled iff
  `selected.contains(entry)`.
- `enum class SearchMenuItemOption { FILTER, SEARCH_HISTORY, QR_SCANNER }` +
  `searchBurgerMenu(expanded, onSelect, onDismiss = {}, active = { _ -> false })`: THE one
  source of the search-bar hamburger items — labels exact (`"Filter"`, `"Search History"`,
  `"QR Scanner"`), each item's click = `onSelect(option)` THEN `onDismiss()`. Explore's bar
  and the search view's bar both call this, so the two burgers can never list different
  items (fix 11); a caller supplies only what choosing means in its view, and
  `active(option)` appends `" ✓"` to options whose section is already showing.

`ui.shared/SharedImage.kt` (US 02.01.02, US 01.08.02 — the screen side of ImageRepository):
- `fun decodeStoredImage(stored: String): ImageBitmap?` — the Base64 text of image bytes →
  a bitmap; `null` for blank text or text that is not a valid image. Accepts plain Base64
  and `data:image/...;base64,...` spelling. JVM-reachable only through the null arms (the
  decode itself runs on Android picture decoders): blank and not-Base64 both answer null.
- `@Composable fun StoredImage(stored, contentDescription, modifier = Modifier, contentScale =
  ContentScale.Fit)` — draws the picture in [stored], decoding OFF the main thread; draws
  NOTHING while decoding or when the text is blank or not an image, so a caller puts its own
  fallback (initials, say) underneath.
- `@Composable fun rememberImagePicker(maxEdge, onPicked: (String) -> Unit, onFailed: () -> Unit):
  () -> Unit` — prepares the phone's photo picker and returns a function that opens it (call
  it from a button's click). A chosen picture is shrunk and turned into text by
  `ImageRepository` off the main thread, then handed to `onPicked`; a choice that is not an
  image or is too big to store runs `onFailed`; backing out of the picker calls neither.

### ui.screens — home-bar vocabulary (HomeScreen.kt)

```kotlin
data class HomeTab(val label: String, val destination: Screen)
fun tabsFor(role: UserRole): List<HomeTab>
```
`tabsFor` is PURE and unit-reachable — exact display order and labels:
- CAMPER: Explore(`Screen.Explore`), Reservations(`Screen.Bookings`), Inbox(`Screen.Inbox`),
  Profile(`Screen.Profile`).
- OWNER: Explore, My Campsites(`Screen.MyCampsites`), Inbox(`Screen.Inbox`), Profile.
- ADMIN: Explore, Message Logs(`Screen.AdminMessages`), Images(`Screen.AdminImages`),
  Profiles(`Screen.AdminProfileView`), Notification Logs(`Screen.AdminNotificationView`),
  Profile(`Screen.Profile`).
Explore is always FIRST. The labels and the screens they name are main's (PR #173 removed the
camper's Messages and Reservations tabs and the owner's Messages tab, and renamed the admin's
correspondence tab to "Inbox" while pointing it at the MESSAGES screen; the later admin-log
work replaced that admin correspondence tab with the admin's OWN `Message Logs` view and added
a `Notification Logs` tab): the admin's bar therefore carries NO correspondence tab at all —
`Screen.Messages` and `Screen.Inbox` are reached only from inside the correspondence view's own
tabs, never from the bar — and it carries the admin's own `Profile` alongside the admin views,
because an admin acts as an owner. PR #176 renamed the camper's tab to "Reservations" while it
still opens the `Screen.Bookings` screen — the label is what an entrant reads, the screen is
unchanged, and no route moved. `Screen.Reports` no longer exists: the admin `Reports` tab and
its screen were dropped, and no tab names a screen that is not drawn.
Explore is always FIRST. A tab's `destination` is the `Screen` route its content registers
under Home's nested graph (app.md says which nodes live there) — the bar moves on that
nested graph, never the app's, and there is no separate destination enum any more: the
Screen seal itself names every tab. `HomeScreen` itself: tabs are RE-DERIVED from the live
`AppView` (`AdminView→tabsFor(ADMIN)`, `OwnerView→OWNER`, `EntrantView→CAMPER`) through
`remember(viewState, role)` — the live view decides the list and the `role` argument only
keys the remembered value. The nested graph OPENS on the NODE that owns the tab `initialTab`
NAMES — `initialTab` is a SCREEN or null, never an index, and the lookup is graphs.md's
`graphNodeFor` in `GraphUtils.kt` (a `NavHost` may only start on a direct child of its own
graph, so the start names the feature-graph node —
Explore→`NavGraphNodes.ExploreGraph`, MyCampsites→`CampsiteGraph`, Messages/Bookings/Inbox→
`CorrespondenceGraph`, Reservations→`ReservationGraph`; the Misc tab Profile and the admin debug
tabs (including `Message Logs`) start on the screen itself, being bare direct children — graphs.md;
`Screen.Flagged` is declared but registered by no graph, so no tab names it). `goHome` naming a tab (the my-campsites back affordances and the
details-page picker name it) lands the bar there; naming no tab, or naming a screen the live
bar does not show, opens the first tab. The bar's
circles
navigate with `popUpTo(findStartDestination) { saveState }` + `restoreState` +
`launchSingleTop`, so Explore (always first) stays under every other tab and switching
back restores the passed-over tabs' saved state rather than rebuilding it.
Two `RoleBottomBar` overloads (Composable halves, not unit targets): the Home one lights
a circle from the live nav position — `currentDestination.hierarchy` matched against the
tab's own class identifier, which the file-PRIVATE `routePrefixOf` reads off the screen
object itself (nothing about a screen is spelled out); the details-page one has no live
graph under its caller, so the caller names the lit `selectedIndex` and gets the tapped
tab's SCREEN back (`onSelect: (Screen) -> Unit`, called with `tab.destination` — the
details-page picker needs the Screen to name that tab to Home; the lit position stays an
index because it is display only, with no graph to name). `NavCircle` is file-PRIVATE. `PlaceholderTab(title)` is the temporary content
for tabs with no screen yet — today NONE has one, so nothing draws it: the `Reports` tab it
used to stand for was dropped along with its screen, and the helper stays (dead code is kept,
and MiscGraph still imports it). `Flagged` is not drawn at all, and the Profile view is real.

`ui.screens/BookingsScreen.kt`: `enum class BookingTab { CONFIRMED, PENDING, PAST }` (vocabulary;
public) — the PAST tab is main's (PR #173 "Added past tab for entrants"), and its rows are the
viewer's reservations whose dates have already gone, which the correspondence graph computes
alongside the other two lists. The screen takes `confirmedBookings/pendingBookings/pastBookings:
List<BookingCardData>`, `selectedTab`, `onTabSelected: (BookingTab) -> Unit`, and defaulted
`onBookingClick`/`onMessageOwnerClick`/`onAcceptWin`/`onDeclineWin`/`onSelectDates` (all
`(BookingCardData) -> Unit = {}`); a card is drawn with `isPast: Boolean`, and a past card offers
no date selection. `ui.screens/ExploreScreen.kt` declares the public `CampsiteCardData` data class —
fields used at every call site: `id, name, location, maxOccupancy` (+ optional
`rating, ratingCount` supplied only by `toCardData`); constructible in tests, defaults
unasserted (not read off source here). The same screen gained main's WOW Factor map half: it takes
a defaulted `mapPins: List<MapPin> = emptyList()` (models.md GeoUtils) and keeps a `showMap` flag
that the burger grid's map tile (`MapPlaceholder`, test tag `explore_map_open`, drawn as a gradient
card so the tile is still there when the map is not) turns on. While the flag is on the screen draws
`CampsiteMapScreen(pins = mapPins, focusId = null, onClose = { showMap = false }, …)` and NOTHING
else — the cards are not drawn, and leaving the map (its "Back" control or `BackHandler`) clears the
flag and returns to the tab. The map's `onOpenCampsite` resolves the tapped pin back through the
cards this screen already has and hands `onCampsiteClick` that card, so a pin tap opens the same
details route a card tap opens; a pin with no card opens nothing. `ui.screens/ReservationScreen.kt` is the reservations RENDERER (main's US 02.08.02 moved the
rendering back into a screen and left `panels/ReservationPanel.kt` as its loader, so its contract is
that mount in app.md): it takes `campsites: List<Campsite>`, `selectedCampsiteId: String?`,
`selectedFilter: ReservationFilter` (controller.md's vocabulary), `reservations: List<ReservationModel>`,
`viewerIsOwner: Boolean = false`, defaulted `entrantNameOf: (String) -> String = anonymousProfileLabel`
(the name channel: the loader resolves an entrant reference against the saved users, and a screen
with no loader behind it keeps the bare word), defaulted `onRejectReservation: (ReservationModel) -> Unit = {}`,
`onCampsiteSelected: (String) -> Unit`, `onFilterSelected: (ReservationFilter) -> Unit`, `onBack: () -> Unit`,
and defaulted `csvPreferences`/`currentUserId`/`fileDownloadWriter` (which default to the no-service
stand-ins). Its private parts are `CampsiteSelector`, `ReservationFilterTabs`, `ReservationTab`,
`ReservationList`, `ReservationCard`; the reject affordance is drawn only when
`viewerIsOwner AND selectedFilter == ReservationFilter.PENDING` — an owner may reject a stay whose
dates have not started, and nothing else. The card names the person who booked — a `Booked by <name>`
row under the campsite name, drawn only when the card's entrant is NOT the reader (the reader's own
stays are not named: they already know who booked them) — through `entrantNameOf`, so an owner reading
a pending stay knows whose stay it is. NO opaque key is drawn anywhere on the card: the entrant's
database key and the lottery-entry key are never shown, and an entrant reference no saved profile
answers for draws the bare word, never the key. Its status is drawn
through `describeReservationStatus`, and the stored booking timestamp is drawn as a date
through the screen's own `describeBookingDate` (a `SimpleDateFormat` over the epoch millis,
device-local — a booking is a wall-clock event, unlike the picker boundaries above which are
kept on the UTC basis). The stay&apos;s own `From:`/`Until:` rows draw the record&apos;s stored
`yyyy-MM-dd` day through `dateWordsOfIsoText` — the same words as every other date a person
reads, and no record is migrated for it (the stored form is unchanged; the words are derived
at draw time, and an unreadable day draws its own text). The owner settled this format
choice for the demo and pinned the locale. `ui.screens/DeviceSignInScreen.kt`, `QrScannerScreen.kt`,
`SetUpScreens.kt` (StartScreen/SignUpScreen/RoleSelectScreen) — Composables, contract = their call sites in app.md.
`QrScannerScreen` also opens the device camera via androidx.camera when the screen opens and
draws its live preview once the preview surface arrives (US 01.05.02, live scanner). The ask
is NOT the screen's: only the running activity can ask a device, so MainActivity asks for
`android.permission.CAMERA` once at start through plain `android.app.Activity.requestPermissions`
(no `ActivityResultContracts` ask exists in this build's flow) and carries ONLY a refusal as the
app-level fact `Dependencies.cameraRefused` (default false). The screen opens its camera UNLESS
it reads a refusal — a device that shows no dialog and never calls back is not a refusal, so its
camera is opened and the camera's own failure is what the screen reports, LOUD, in its notice.
A refusal leaves the placeholder and the typed path. The screen binds the FIRST camera the device
itself lists (`cameraProvider.availableCameraInfos` → `CameraSelector.of(that camera's identifier)`),
NOT `DEFAULT_BACK_CAMERA`: a lens-facing selector asks for a back-facing lens, and a device whose
camera reports no lens category at all (a chromebook's does — its own error names
`LensCategory:null` while naming `Cams:1`) matches no lens filter, so the bind throws
"No available camera can be found" on a device that has a camera. A device that lists no camera
names that in its notice instead. The SAME session also carries the frame reader: `cameraFrameAnalysis
{ readText -> … }` (ui.md's adapter) is bound beside the preview, so the camera's own frames are
read for a code as they come and the text it finds arrives as the screen's scanned text — the user
holding a code up needs no button press (US 01.12.01). The in-app image-file scan (the `image_path_field`
text field and its `image_scan` button) is GONE: the user called it bulky and the phone's own
camera opens a code's link instead (the registered `campbnb` scheme, app.md). The `camera_scan`
"Scan With Camera" button is GONE TOO, along with the screen's `frameSource: CameraFrameSource
= NoCameraFrame()` parameter and its `CameraFrameSource`/`NoCameraFrame`/`qrTextOfImageBytes`
imports: the user asked for "just scan and go", and on EVERY device that button could only answer
"This device gave no camera frame. Type the code instead." — the seam behind it has no device
provider, while the live reader does strictly more, so the button was weight the user could press
with no possible effect. The screen keeps its live preview, the typed-code field, and the Open
button — reading a code and going to what it names are two acts, and the Open button is that
confirmation (`scannedCode = typedCode` when typed, else the last code the camera read). The
SEAM itself was then deleted at the owner&apos;s call: `CameraFrameSource`/`NoCameraFrame` are
gone from `ui.shared/CameraFrame.kt` (the file is the adapter alone, this section above) and
models.md's `qrTextOfImageBytes` is gone with its body inlined into `qrTextOfImageFile`, so the
file path is self-contained and no public signature a test uses moved. Its own test file went
with it. Its
parameter was defaulted in the MIDDLE of the signature; the only call site (`ExploreGraph`) names
its arguments and never passed it, so removing it moved no positional argument. A code
that names a registered campsite opens it through `onOpenCampsite`; text that is not code text,
or names a campsite that is not registered, says so in the notice — there is no expired arm and
no "that code stopped working" message any more, since a code carries no expiry (models.md). `ui.screens/messagesScreen.kt` (package **ui.inbox**): private
drawing helpers `ConversationList/ConversationRow/ChatThread/MessageBubble` +
`private relativeTime(seconds: Long?): String = seconds?.let { DateUtils.getRelativeTimeSpanString(seconds*1000L, System.currentTimeMillis(), MINUTE_IN_MILLIS).toString() } ?: "Just now"`
— null seconds ⇒ `"Just now"`; file-PRIVATE (and DUPLICATED identically in
`ui.inbox/MessageActivity.kt`) ⇒ NOT directly unit-reachable; no test should name it.

### ui.search (file `ui/screens/SearchScreen.kt`)

`private dateLabelFor(filters: SearchFilters): String` — file-PRIVATE, spec for reading:
`filters.startDate` empty → `"Any dates"`; endDate empty OR equal to startDate → startDate
alone; else `"<start> to <end>"`. `SearchFilters`/`SearchScreen` are public
(params per app.md call site; the filter fields `startDate/endDate` are STRINGS in
`yyyy-MM-dd` — the same wire format as `fromPickerMillis` and models' date fields).
`dateLabelFor` itself cannot be called from a test package.
The Search view's burger is the shared `searchBurgerMenu` (above, ui.shared): choosing an
item toggles that section (with its `✓` decoration for what is showing) or fires
`onQrClick`; `initialShowHistory` — one more parameter per app.md — opens the "Most Recent"
section straight away, which is how the Explore burger's Search History item lands this view.

### ui.settings (file `ui/settings/SettingsScreen.kt`)

```kotlin
enum class SettingsGroupId { APP_VIEW_SWITCH, ADMIN_SETTINGS, ENTRANT_SETTINGS, OWNER_SETTINGS }
fun groupLabel(groupId: SettingsGroupId): String          // PURE — reachable
fun settingsGroupsFor(role: UserRole, currentView: AppView): List<SettingsGroupId>  // PURE — reachable
```
`groupLabel` exact (lower-case in-source): APP_VIEW_SWITCH→`"app view switch"`,
ADMIN_SETTINGS→`"admin settings"`, ENTRANT_SETTINGS→`"entrant settings"`, OWNER_SETTINGS→`"owner settings"`.
`settingsGroupsFor` exact: ADMIN with AdminView → `[APP_VIEW_SWITCH, ADMIN_SETTINGS]`;
ADMIN while viewing OwnerView → `[APP_VIEW_SWITCH, ADMIN_SETTINGS, OWNER_SETTINGS]`;
ADMIN while viewing EntrantView → `[APP_VIEW_SWITCH, ADMIN_SETTINGS, ENTRANT_SETTINGS]`
(the role's own settings mount BELOW admin settings while the admin views as that role);
OWNER → `[OWNER_SETTINGS]`; CAMPER → `[ENTRANT_SETTINGS]`.
There is NO `SettingsScreen` composable any more: the owner asked for the Settings screen
to be removed once every setting was readable from the Profile view, so `Screen.Settings`
is gone from the sealed set, `MiscGraph` no registers no Settings node, and the Profile
view mounts the pieces below directly. The file keeps its name and its PUBLIC vocabulary
(`SettingsGroupId`, `groupLabel`, `settingsGroupsFor`, `SettingsDisplayController`'s
contract) because that ordering model is what the settings a role's menu names are still
specified by — the Profile view draws the groups it names, in that order. Expansion state
lives in a `remember`ed `SettingsDisplayController` (viewModels.md) held by whoever mounts
the surface. The app-view switch group's dropdown renders its items as centered rows — the
shared `AppDropDownMenu` with `centered = true` (feature 3). Its doc warns: controllers
should be kept by the CALLER (defaults are standalone-use only) — app.md shows the shared
instances. The app view switch group's selection does TWO things per chosen view:
`viewSettings.changeViewTo(view)` AND `appSettings.setAppViewChoice(userIdForSettings, view)`
(data.md owns the record and its merge rules: saving one group never erases the others;
`applyLoadedSettings` is the restart half, app.md's `init` runs it).

The pieces the Profile view is built from are PUBLIC so it mounts these rather than a second
copy that could disagree: `SettingsDropdown(display, groupId, content)` (the labelled bar +
menu), `ViewSwitchMenu(display, viewSettings, appSettings, userId)` (the three-view menu),
and `AppPolicyDialog(onDismiss)` (the policy pop-up: titled `App Policy`, body
`stringResource(R.string.app_policy)` from `res/values/strings.xml`, closed by OK or by
dismissing, doing nothing else). The `App Policy` bar is offered to EVERY role (it is not a
`SettingsGroupId` — it is not role-gated) and the Profile view opens the same
`AppPolicyDialog`.

### ui.inbox — correspondence tabs + the live inbox ViewModel

`ui.inbox/CorrespondenceActivity.kt`:
```kotlin
object CorrespondenceTabs { const val NOTIFICATIONS_TAB = "Notifications"; RECEIVED_TAB = "Received"; MESSAGES_TAB = "Messages" }
```
`CorrespondenceScreen(navController, tabLabels, openTab, notificationsTabContent, receivedTabContent = {}, messagesTabContent)`
— layout-only (the CALLER decides which tabs a viewer has; app.md owns that rule). Its
exact internal rules, for reading: the opened tab is `tabLabels.indexOf(openTab).coerceAtLeast(0)`
— an unknown/unavailable tab name opens the FIRST tab rather than failing; content dispatch
is by the SELECTED label, not position: MESSAGES→messages content, RECEIVED→received content,
anything else→notifications content. Header text `Correspondence`; `Back` button calls
`navController.popBackStack()`. Not a unit target (Composable); `CorrespondenceTabs` values
ARE vocabulary an integration reads.

`ui.inbox/NotificationViewModel.kt` — a real JVM-reachable ViewModel (no Context needed):
```kotlin
sealed interface InboxState { data object Loading; data class Ready(items: List<Notification>); data class Error(message: String) }
class NotificationViewModel(controller: NotificationController, userId: String) : ViewModel()
    val state: StateFlow<InboxState>     // starts Loading; init RUNS start() at construction
```
Behavior (all observable through `state` + controller calls — same discipline as
viewModels.md):
- `start()`: stops any previous listener, resets to Loading; blank `userId` →
  `Error("No signed-in user was found.")`, NO listener; else `controller.listen(userId, onUpdate, onError)`
  and the returned stop function is kept (`onCleared()` invokes it).
- `onUpdate(update)` → `Ready(NotificationController.sortNewestFirst(update.all))` — the
  inbox orders EVERYTHING newest-first with the controller's companion rule (controller.md:
  unstamped records sort first).
- `onError(error)` → `Error(error.message ?: "Could not load notifications.")`.
- `open(notification)`: marks read (`controller.markRead(notification.id)`) ONLY when
  `notification.status == UNREAD` — opening a read record does nothing.
- `markAllRead()`: if the state is NOT Ready → returns (nothing happens); else marks
  every UNREAD record's id.
Construction seam: the controller argument is a REAL `NotificationController` stood up over
a fake `NotificationRepository` exactly as controller.md's "Standing controllers up" shows —
then this ViewModel is constructed (init listens), the fake streams records, and the test
asserts `state.value` (`Ready` order, blank-id `Error` copy, `open` on a READ record
makes no `markRead` call). This is the same fake idiom as data.md/controller.md — it
compiles against the real `InboxState`.

`ui.inbox/MessageActivity.kt`: `MessagesScreen(viewModel: MessageViewModel, currentUserId: String)`
draws the chat list/threads straight off `viewModel.state` (`collectAsState`) — Loading ⇒
spinner; its own PRIVATE `relativeTime` (identical rule to messagesScreen's, "Just now"
for null) renders message sent-times; bubbles show `message.content`. `MessageViewModel`
semantics live in viewModels.md. `ui.inbox/NotificationActivity.kt`: `NotificationInboxScreen(viewModel, navController)` —
draws the inbox from `NotificationViewModel.state` above. `ui.inbox/NotificationViewModel.kt`
is the ViewModel class itself (note: it sits in `ui/inbox/` — directory and package AGREE
here; it is only the OTHER files that mismatch).

### ui.admin — the browsed profiles list (pure, exact)

`ui.admin/AdminProfilesScreen.kt` (the "Profiles" admin tab; `observeModel` redraw on user change):
```kotlin
class ProfileRow(val nameLabel: String, val emailLabel: String, val rolesLabel: String) {}  // plain class — construct, don't subclass
private profileSortKeyOf(user: User): String   // name TRIMMED empty → "zz~" + user.email ; else name.lowercase()
private nameLabelOf(user: User): String        // trimmed empty → "(no name)" ; else the TRIMMED name
private emailLabelOf(user: User): String       // email empty (untrimmed check!) → "(no email)" ; else email TRIMMED
private roleLabelOf(user: User): String        // roles empty → "(no role)" ; else each role's enum NAME joined by "/" (e.g. OWNER → "OWNER")
fun profileRowsFor(users: List<User>): List<ProfileRow>      // PUBLIC
fun profileRowText(row: ProfileRow): String = "${row.nameLabel}  -  ${row.emailLabel}  -  ${row.rolesLabel}"  // PUBLIC — two spaces around the dash
```
The four label helpers are file-PRIVATE — assert their rules THROUGH `profileRowsFor` +
`profileRowText`. `profileRowsFor` = `users.sortedBy { profileSortKeyOf } .map { ProfileRow(nameLabelOf, emailLabelOf, roleLabelOf) }`:
one row per user, name-first lowercase order, nameless users LAST (the `"zz~"` marker sorts
after real names; in-source PLACEHOLDER NOTE says the ordering is a chosen behavior, so a
test pinning exact order should phrase the rule, not pretend the request fixed it).
Sort ties between users with equal keys are NOT spec'd (stable-sort detail — do not test it).
`roleLabelOf` uses the enum's generated name (models.md's `Role` has no custom name) ⇒
uppercase tokens `ENTRANT`/`OWNER`/`ADMIN` separated by `/` in the user's stored roles ORDER
(no dedup, no sort). Empty users list ⇒ empty list ("no users means no rows").
`ui.admin/AdminActivity.kt` and `PolicyActivity.kt` were deleted upstream (admin actions go
through `AdminController`, controller.md).

The screen itself is `AdminProfilesScreen(back, userModel, adminController)` — the third
argument carries out the removals an admin confirms (app.md shows the shared instance). Its
drawn surface: each row (`ProfileEntry`, file-private) offers a settings toggle, a delete
action, a remove-owner action (tapping the row's ROLES label), and — when the user has a
picture — the picture itself, a 44dp round `StoredImage` under testTag `profile_image_<userId>`,
tapping it opening the image removal. Confirming a profile delete opens `ConfirmRemovalDialog`
with `reasonRequired = false` (a profile may be deleted without naming a reason); confirming an
OWNER removal opens the same dialog with `reasonRequired = true` and title `Remove this
campsite owner?` (the cascade is `AdminController.removeOwner`, controller.md); tapping the
picture opens `AdminImageRemoval` (below), whose confirm calls
`adminController.removeImage(ImageKind.PROFILE, <userId>, reason)`. Whatever any of these
answers with is drawn back into the list under testTag `profiles_message` while it is non-blank.

`ui.admin/AdminImageRemoval.kt` — `fun AdminImageRemoval(title, stored,
onRemove: (RemovalReason?) -> Unit, onDismiss: () -> Unit)`: the one "remove this picture?"
panel every image removal opens. It shows the picture (`StoredImage`), lists every
`RemovalReason` as a radio row (same testTag shape as `ConfirmRemovalDialog`), and its
confirm calls `onRemove` with the picked reason (a reason is required); closing it —
cancelled or confirmed — calls `onDismiss`.

`ui.admin/AdminImagesScreen.kt` — `fun AdminImagesScreen(back, adminController)` (US 03.06.01,
the admin's browser of every uploaded picture): it reads the users list and the campsites
through the controller and draws `uploadedImagesFor` (models.md) as one row per picture —
campsites first, then profiles — each row showing the picture, its kind's label and its
owner's title, and offering the same `AdminImageRemoval` panel addressed to that picture's
`sourceId`. It is registered bare in `DebugGraph` (graphs.md), not a bottom-bar tab.

### ui.admin — the removal dialogs (shared view)

`ui.admin/ConfirmRemovalDialog.kt` — the one "are you sure?" pop-up every admin removal uses;
each story supplies only its own text:
```kotlin
fun ConfirmRemovalDialog(title, message, confirmLabel, reasonRequired: Boolean,
    onConfirm: (RemovalReason?) -> Unit, onDismiss: () -> Unit)
```
The dialog lists every `RemovalReason` as a radio row (testTag `reason_<ENUM_NAME>`, e.g.
`reason_SPAM_OR_FAUD`… the name is the enum's) under a heading that says `Reason (optional)`
or `Reason (required)`; the red confirm button (testTag `confirm_removal`) is DISABLED until a
reason is picked when `reasonRequired` is true. `onConfirm` gets the picked reason, or null
when none was required; `onDismiss` is also what tapping outside the pop-up calls.

`ui.admin/ProfileRemovedDialog.kt` — `fun ProfileRemovedDialog(onOk: () -> Unit)`: the notice
for the RUNNING user whose profile an admin deleted (title `Your profile was deleted`, body
says their reservations were cancelled and lottery entries removed, and to tap OK to return to
sign-in). Its only button is OK, testTag `profile_removed_ok`; app.md owns the navigation it
starts.

### ui.campsite — rating and lottery text (pure) + owner screens

`ui.campsite/RatingStars.kt`:
- `fun starsFor(average: Double): Int` — `Math.round(average)` (half-away-from-zero) clamped
  to 0..5. PURE, reachable. Note it is `java.math.Math.round` (Java semantics): −0.5 rounds to 0.
- `fun ratingSummary(average: Double, count: Int): String` — count 0 ⇒ `"No ratings yet"`;
  else `String.format(Locale.US, "%.1f", average)` + `" (1 rating)"` for count 1 or
  `" (N ratings)"` otherwise (exact copy, US locale ⇒ dot decimal separator).
  (`RatingDisplay`/`RatingStars` Composables draw gold/grey `★` chars, testTag `star_<1..5>`;
  stars are TEXT characters — in-source TODO, no screen-reader labels.)
`ui.campsite/LotteryJoinSection.kt`:
- `fun lotteryStatusText(lottery: Lottery?, joined: Boolean, position: Int): String` —
  null lottery ⇒ `"No active lottery"`; joined ⇒ `"You are on the waiting list (Position: $position)"`;
  else ⇒ `"Lottery open for entries"`. PURE.
- `fun lotteryButtonText(model: LotteryModel): String` — reads the model's live fields:
  `entrantLottery == null` ⇒ `"No Active Lottery"`; `entrantIsOnWaitlist` ⇒ `"Leave Lottery"`;
  else `"Enter Lottery"`. Reachable over a FRESH `LotteryModel()` (models.md: defaults ⇒
  `"No Active Lottery"`); drive the fields through models' own setters per models.md.
`ui.campsite/CampsiteScreenData.kt`: `toCardData(campsite, model)` / `toCardList(campsites, model)`
→ `ui.screens.CampsiteCardData` (copy id/name/location/maxOccupancy + the MODEL's
`averageRating`/`ratingCount` for that id) and `toDetails(campsite, model)` →
`ui.details.CampsiteDetails` (same + `tags = campsite.tags` and `amenities = campsite.campAmenities`
as stored — the two halves stay SEPARATE, no merge; the app.md Details-screen loader passes
them the same way). PURE over plain `Campsite` values
+ a `CampsiteModel` (fresh model ⇒ rating 0 / count 0 — models.md). Unit-reachable.
`ui.campsite/CampsiteEditActivity.kt` declares `CampsiteRegistrationForm(onBack, onUpload(campsite, …), existingCampsite = default)` —
the registration/edit form (register vs edit selected by the `existingCampsite` parameter).
`ui.campsite/CampsiteMonitorActivity.kt` — an ACTIVITY class (constructor = navigation
callbacks + `fileDownloadWriter` + `appViewSettings` + `deviceID`; method
`CampsiteMonitor(model, controller)` renders). Params authoritative from app.md's call site.
Its drawing body is not a unit target, but two of its rules are truth: a failed QR write and a
failed read of the owner's own list each name themselves in the error colour (the read's words
come from the model's `listReadFailure`, models.md), and the "You have not registered any
campsites yet." words draw ONLY while that channel is BLANK — an owner whose list could not be
pulled is not being told they have nothing.
`CampsiteRatingSection(model, controller, campsiteId, userId)`, `CampsiteOwnerActivity`,
`LotteryJoinSection` (above) — Composables. `CampsiteSearchActivity.kt`/`CampsiteDetailsActivity.kt`
are 3-line placeholder classes.

### ui.lottery — date-picker conversion (pure) + the lottery activities

`ui.lottery/DatePickers.kt`:
- `fun fromPickerMillis(utcMillis: Long): String` — `yyyy-MM-dd` formatted in EXPLICIT UTC
  (models.md's `DateUtils.isoTextUtc` — the one library's UTC basis). PURE — assert on fixed longs (e.g. a known
  UTC-midnight value maps to its date; DST/timezone of the device must NOT leak in).
- `fun todayAsPickerMillis(): Long` — `models.DateUtils.today()` (models.md: today's `yyyy-MM-dd`)
  PARSED back as UTC-midnight millis (models.md's `DateUtils.utcDayStartMillis`). Reachable; pair it with `fromPickerMillis` only
  inside one calendar day (`fromPickerMillis(todayAsPickerMillis())` equals models.md's
  `today()` — but a test straddling midnight may see the next day; prefer the direct
  fixed-long assertions).
- `fun toPickerMillis(date: String): Long` (main's PR #175) — `yyyy-MM-dd` PARSED as UTC-midnight
  millis (`Locale.US`, `TimeZone.getTimeZone("UTC")`), the exact inverse of `fromPickerMillis`;
  it is what opens the picker on the right month.
- `class DateWindow(earliest: String? = null, latest: String? = null, excluded: Set<String> =
  emptySet()) : SelectableDates` (main's PR #175) — a selectable-dates rule for the picker: a
  UTC-midnight stamp is selectable when its day (read back through `fromPickerMillis`, so the
  device basis never enters) is `>= earliest` when given, `<= latest` when given, and in NOT
  `excluded`; `isSelectableYear` is the same window by whole year (`earliest.take(4)`/`latest.take(4)`),
  so a month far outside the window is never offered. A null bound means no limit on that side.
- `DateRangePickerModal(onDateRangeSelected: (Pair<Long?, Long?>) -> Unit, onDismiss)` — Composable
  wrapper of Material3's DatePickerDialog/DateRangePicker; confirm = ("OK") hands
  `Pair(startMillis?, endMillis?)` then calls `onDismiss`; cancel = ("Cancel") → `onDismiss` only.
  Lottery/booking date windows are picked through this (LotteryEdit screens).
`ui.lottery/AvailabilityFields.kt` (main's PR #175) — the two boxes the owner uses to set the
stay window, both built on `DateRangePickerModal` + `DateWindow`, so their only testable surface
is the conversion above. `AvailableDatesField(start, end, earliestSelectable, enabled, errorText,
onChange)` draws the range through `models.DateUtils.pretty` (never the raw ISO text), is
read-only, carries the validation message from models.md's `validationErrors` as `errorText`
under the box, and opens the picker ONLY once `enabled` — the range depends on the booking
period, so until that is set the box says "Set the booking period first". Confirming hands
`onChange` the two dates read back through `fromPickerMillis`. `BlockedDatesField(availableStart,
availableEnd, blocked, onChange, campsiteName = "")` draws the blocked set as
`DateUtils.groupIntoRanges` runs — one row per run, `pretty` on a single day and
`pretty - pretty` on a run, each with an "Unblock" control that hands `onChange` the set minus
that whole run — and offers "Block Dates" only while `maxOf(today, availableStart) <= availableEnd`
("No dates left to block" otherwise); the picker excludes the already-blocked days and the
confirmed range is filtered to inside the window before being ADDED to the set. A blank
`campsiteName` titles the box "Blocked Dates"; a named one titles it "Blocked Dates — <name>",
which is how the per-campsite blocks of `blockedDatesByCampsite` are shown one campsite at a
time. The form around them gates what an edit may change (main's PR #175): Create sets every
period, Edit does NOT (`canEditLotteryPeriods` is false in edit mode, so a lottery already on
file keeps its registration and booking windows read-only), and the available range is editable
on Create and on Edit ONLY while the record on file has no range yet — an older lottery gets its
range set once, after that the only thing the owner can do is block days inside it. The picker
boundaries come from the periods the form already holds: the earliest booking day is
`utcDate(registrationEnd)` ITSELF — the booking period may open ON the day registration ends
(models.md: the draw, not a gap in the dates, is what gates bookings) — and the earliest available
day `maxOf(today, dayAfter(utcDate(bookingEnd)))`; the UTC read of the stored stamp and the
`dayAfter` calendar step are the point, so "the day after" never means a millisecond offset.
Each field then draws its OWN problem under itself instead of the form refusing the record:
"Registration dates can't be in the past." / "Registration end date must be on or after its
start date." / "Booking cannot start before the day registration ends." / "Booking end date must
be on or after its start date." / "Available dates must start after the booking period ends.
Pick them again." (that one also fires when the owner moved the booking period after choosing a
range) and "Available dates can't be in the past." — the last only on Create, matching models.md's
edit-mode relaxation. The two number fields answer the same way: "Number of Winners" draws
"Must be at least 1." or "Must be below 2147483647." under itself when the entry is not a count
models.md accepts, and "Waitlist Capacity" draws "Must be at least the number of winners (<n>),
or blank for unlimited." when the entry is below it; a blank field is not a failure, it is a
field not filled in yet (blank capacity is unlimited per models.md). The form also asks
controller.md's `hasUndrawnLotteryFor` the campsites it holds selected, and while that answers
true the notice "One of these campsites is already in a lottery that has not been drawn. A
campsite can only be in one lottery at a time." is drawn in the form's error colour and the
Save control is disabled — a campsite holds one lottery at a time, and the lottery an edit is
standing on is excluded, so an edit is never blocked by itself. The Save control is enabled only
while the record it would write passes models.md's `isValid(now, isEditMode = true)` in edit mode,
and for a JOINING owner the record it saves against is the one on file, never the one this form
rebuilt.
The four lottery ACTIVITY classes (`LotteryEditActivity`, `LotteryMonitorActivity`,
`LotteryWaitlistActivity`, `LotteryDetailsActivity`): navigation-callback constructors +
render methods called from app.md (recorded there) — `selectedLottery` is carried across
screens by the SHARED `LotterySelectedViewModel` (viewModels.md; app.md builds it once and
passes it into `lotteryGraph`), not by the activities. `LotteryEditActivity`
additionally receives a `UserRepository()` for invitation-candidate checks (US 02.04.08).
Their drawing bodies are not unit targets. Truth kept, though: date-range rows display the
picker's UTC-midnight millis on an explicit UTC basis — a device-local formatter showed the
day before on both endpoints west of UTC (fix 13) — edit renders a creator-only
"Force Close" control delegating to controller.md's `forceCloseLottery` (feature 1), and
for a JOINING owner (the record's `ownerId` is not the viewer) the campsite picker starts
at their OWN campsites the lottery already covers — an unchecked campsite of their own is
one they take OUT, so a picker that started empty read as one that removed every campsite
the lottery covers — and the campsites they do not own are never offered to them; the
invitation picker is NOT drawn for them at all, since an owner who joined by invitation
cannot invite anyone further; the save hands controller.md's `saveCampsitesEditedBy` the
lottery AS IT IS ON FILE, never the record this form rebuilt, so the primary owner and
every parameter survive the edit. For the PRIMARY owner's edit the picker ALSO shows the
campsites that lottery covers which they do not own, already checked: the primary owner
owns the whole booking, so an invited owner's campsite is theirs to take out, and leaving
it unchecked is what does that. Either edit path loads the names through controller.md's
`loadCampsitesCoveredBy`, not only the viewer's own, and the MONITOR's card for a lottery
names EVERY campsite id that lottery covers the same way — a listing that only reads one
owner's own has no name for the campsites the invited owners own and draws the record's
key, which is what the owners saw as UUIDs; since that fix the names of BOTH details and
monitor screens are read through ui.components' `campsiteLabelOf`, so an unread reference
draws `"unknown campsite"` and a nameless record draws `"(no name)"` — no lottery screen
draws a raw key at all, and a lottery's state is drawn in the app's own words through
`describeLotteryStatus`, never as the enum spelling; the edit's invitation picker names
each candidate through `profileLabelOf` and draws NO key under the name (the raw UUID row
under every candidate was the owner's view of a database value), and its force-close hands
`forceCloseLottery` a resolver built the same way, and hands it an `onLotteryUpdated` that
writes the drawn record into the shared `LotterySelectedViewModel` (viewModels.md), so the
details page shows the draw the moment the record is stored — controller.md owns when that
callback runs, which is on either answer about the entrants' statuses;
edit's invited-owner panel is a FIXED-VISIBLE-HEIGHT scrollable sheet, not a dropdown:
six rows visible at 56.dp each (sheet height = `rowHeight × visibleRows`, and the
multiplication is only ever Dp × Int), rows full-width at one row height with a checkbox
that mirrors the selection set, scrolling via `verticalScroll(rememberScrollState())` —
following the app's own `LotteryWaitlistActivity` idiom. An `ExposedDropdownMenu` before
this hid every invitee past the visible items (reported regression 10). The monitor's card
for a lottery offers Details ALWAYS and a `lottery_delete_closed` "Delete" control ONLY while
`Lottery.statusAt(now)` is `CLOSED` — its booking window has passed, so the lottery can no
longer be joined, edited or drawn and is only clutter in this list; the control calls
controller.md's `deleteLottery` and the card answers by going away (the controller takes the
lottery out of the model's list as well as out of the records). A card for a lottery whose
`ownerId` is NOT the viewer — one the viewer JOINED (US 02.08.02, a lottery spanning
several owners' campsites) — also carries a `lottery_add_campsite` "Add Campsite" control
that opens THAT lottery's details: adding one of their own campsites is the one thing a
joined owner may do, and leaving "Create Lottery" as the only route made a second lottery
next to the one they had joined. The control is offered on the SAME rule the primary owner's
campsite editing follows — only while the lottery's campsites can still be changed, i.e. while
`Lottery.statusAt(now)` is BEFORE `BOOKING`; once the booking period has started the card
stops offering it, so a joined owner is not shown a route to a form that will not take the
change. No other card state gets the control. The list screen also
answers a read that FAILED: while the model's `listReadFailure` (models.md — its own channel,
kept apart from `statusMessage` for that reason) is not blank, its words are drawn in the
form's error colour above the list under `lottery_list_read_failure`, so an owner whose
lotteries could not be pulled is told so instead of being shown nothing; the next read that
arrives clears the channel and the words go away. No lottery screen renders the model's
`statusMessage`.

### ui.notification — the log screen

`ui/notification/NotificationLogScreen.kt`: Composable taking `title`,
`notificationSource: NotificationRepository`, `returnFunc` (optional), `profileText`
(optional resolver — app.md passes `profileLabelOf(...)`), `savedUsers` (optional `UserModel`
— app.md passes the real one for the debug view only, and the view model's watch per viewModels.md
makes late-loaded profiles re-resolve profile references — bar senders and receiver lines
alike; the default is a private model that is never
notified), `rawIdsAllowed` (default true — a viewer who may NOT read a raw database key
passes false; only the admin's own debug view leaves it true), `showOpens` (default true —
where a notice opens is the debug view's to name: a viewer listing their OWN correspondence
passes false and every bar ends at the notice's own time, since where a notice they sent
opens on the other end is not something they have a use for; only the admin's own debug
view leaves it true), `deleteNotice` (optional `(String, (removed: Boolean) -> Unit) -> Unit` —
when the caller can remove one saved notice, it hands the action and each bar grows a
`log_delete` control that passes that bar's entry id, resolved through the view model's
`entryIdFor`, and a continuation for the caller to run once the store confirms the removal.
A confirmed removal drops that entry from what is drawn through the view model's
`dropEntry(logId)` — the lines are already in hand, so the entry stops showing WITHOUT the
viewer tapping Refresh and without re-reading the store, which is what put the top of the
list back on screen after every delete. With no action there is no control).
Reads the log through the
data.md `NotificationCommand.Read` contract and draws the group/line output per models.md's
`notificationLogGroupsFor`/`notificationLogLinesFor`. Nothing testable beyond the lower
packages' contracts; the debug-log title strings (`"Notification Debugging"`, `"Sent
Notifications"`) are app.md integration copy.

`ui/inbox/NotificationActivity.kt` (`NotificationInboxScreen`, private `NotificationRow`) and
`ui/notification/tabs/NoticeTabs.kt` (`SentNoticesTab`, `ReceivedNoticesTab`) take the same
optional `deleteNotice`, now `(String, (removed: Boolean) -> Unit) -> Unit` (the received
rows pass the continuation as empty — that listing is followed live, so the store answering
that a notice is gone needs nothing here): a row of one notice carries a
`notification_delete` control. `SentNoticesTab` also takes `unresolvedProfileText: (String)
-> String`, `userController` and `savedUsers`, and passes the log a `profileText` that
resolves a reference against the saved users — naming the profile when one is found —
handing only a reference no saved profile answers for, to `unresolvedProfileText`, so
which label an unresolvable reference draws stays the caller's decision, keyed on the live
view (app.md). The tab loads the saved users through `userController` when it opens and
hands the log `savedUsers` to watch, so a name shows even when the users arrive after the
log read; a listing that never looked them up drew the fallback for every reference — the
reported missing recipient names. The sent tab passes `rawIdsAllowed = false` and
`showOpens = false` — a person reading the notices they caused is neither reading database
keys nor asking where their own notice opens on the other end.

### ui.map — the campsite map (main's WOW Factor)

Device-only: the map library (`org.maplibre.compose`, declared in `build.gradle.kts` beside
`com.google.android.gms` location services) needs a GL surface and tiles, so none of this is a
JVM target. The PURE half of it — every geometry and GeoJSON rule — lives in `models/GeoUtils.kt`
(`models.md`), which IS unit-tested; what is recorded here is the truth of what the device draws.

`ui.map/CampsiteMap.kt` — three composables, all drawing through one `PinMap`:
- `PinMap(cameraCenter, cameraZoom, pins, highlightedId, userLocation, ringCenter, ringKm,
  onPinClick, onMapTap, modifier, linkTo)` — one map state, five GeoJSON layers, each fed from
  `rememberUpdatedState` so a changed pin list appears without the screen rebuilding: a radius
  ring (fill at 0.12 alpha plus its outline, in the user blue), a link line, the campsite pins,
  the ONE highlighted pin (found through `findPin`, so a tap that names an unknown id highlights
  nothing), and the user point. A tap on a pin answers its id to `onPinClick`; a tap on empty
  map goes to `onMapTap` and the map is only "used" when that answers true.
- `CampsiteMapScreen(pins, focusId, onClose, onOpenCampsite)` — the Explore tab's map. `focusId`
  is null when EXPLORING (from the Explore tab) and set when the map was opened for ONE campsite
  (from its details page), and that is the whole difference: exploring centres on the device
  location or `DEFAULT_MAP_CENTER`, offers the radius chips (10/25/50/100/250 km, default 25),
  shows only `pinsWithinRadius` of that centre, counts them ("N campsites within R km"), draws
  the ring and the blue dot, and puts a distance line to the selected pin; a focused map centres
  on that pin at zoom 11.0, draws no ring and no user dot, and shows the pin card without a
  distance. The camera zoom for a radius comes from `zoomForRadius`, so it is always inside the
  library's 3.0..16.0. A pin card names the pin and, when `onOpenCampsite` was handed one, offers
  "View details" — the Explore tab passes it (a pin tap opens that campsite's details, resolved
  back through the cards the tab already has), the details page leaves it null (it is already on a
  details page, so its card offers no second way). `BackHandler` and the "Back" control both call
  `onClose`.
- `LocationPickerScreen(initial, onPicked, onCancel)` — an owner dropping a pin for their own
  campsite (the edit screen opens it only when the stored `geoLocation` does not parse, so a
  listing that already has a place never re-opens it). Tapping the map moves the pin
  (`onMapTap` answers true, so the map consumes the tap); "Use my location" sets it from the
  device; "Confirm" is enabled ONLY once a point exists and hands `onPicked` it, and the edit
  screen writes `formatLatLng(point)` into `geoLocation` — the one spelling `parseLatLng` reads
  back. "Cancel" calls `onCancel` and nothing is written.

`ui.map/DeviceLocation.kt` — the device's place, read at most once per request:
- `hasLocationPermission(context)` — true when EITHER fine or coarse location is granted.
- `fetchDeviceLocation(context, onResult: (LatLng?) -> Unit)` — without a grant it answers
  `null` immediately (no prompt, no read); otherwise it asks the fused-location client for a
  current fix and, if that yields nothing, falls back to `lastLocation`, and to `null`. Every
  failure path answers `null` — the map never fails, it just centres on Edmonton and says so.
- `rememberLocationRequester(onResult): () -> Unit` — a Composable that returns the request
  function: when permission is already granted the returned function reads straight away; when
  it is not, the first call only prompts (fine and coarse together) and later calls read once
  the prompt has answered. The callback is held through `rememberUpdatedState`, so the screen's
  current state writer is the one that hears the result.

The manifest carries the two location permissions and `INTERNET` alongside the app's own
`campbnb`/`CAMPBNB` scheme registration — both halves of that file are main's and ours, and
neither replaced the other.

### ui.screens — the entrant's stays surface (EntrantReservationScreen.kt, US 01.07.01, main's PR #176)

```kotlin
enum class ReservationsTab { ACTIVE, LOTTERY, PAST }

@Composable
fun EntrantReservationScreen(
    activeReservations: List<ReservationModel>,
    pastReservations: List<ReservationModel>,
    lotteryEntries: List<BookingCardData>,
    campsitesById: Map<String, Campsite>,
    selectedTab: ReservationsTab,
    onTabSelected: (ReservationsTab) -> Unit,
    selected: ReservationModel?,
    onSelect: (ReservationModel) -> Unit,
    onCloseDetails: () -> Unit,
    onCancelConfirmed: (ReservationModel) -> Unit,
    cancelling: Boolean,
    onMessageOwner: (String) -> Unit,
    onDownloadReceipt: (ReservationModel) -> Unit = {},
    onAcceptWin: (BookingCardData) -> Unit = {},
    onDeclineWin: (BookingCardData) -> Unit = {},
    onSelectDates: (BookingCardData) -> Unit = {}
)
```

**WIRED** (this merge): the correspondence graph's `Screen.Bookings` composable is the one
caller, and it is now the app's entrant stays surface — the `BookingsScreen` it replaces is
kept but reached from nowhere. The graph hands the lists already filtered and sorted by
models.md's `reservationsForTab`, owns the cancel/accept/decline/date actions, and runs
`onDownloadReceipt` through the CSV-receipt half (`ReservationCsvText`, `ConfirmationCsvDelivery`
— data.md) against the caller's `FileDownloadWriter`. The contract below is what the file does.

- The screen only DRAWS what it is handed; the caller owns loading, cancelling and the lottery
  actions. `selectedTab` picks the section (`onTabSelected` mutates the caller's state); `selected`
  picks list-vs-details, and the system back button closes the details first (`BackHandler`
  enabled only while details are open, running `onCloseDetails`) exactly like the screen's own
  button. `cancelling` disables the "Cancel reservation" button while a cancel is being saved,
  and `onCancelConfirmed` runs only after the pop-up confirms.
- The three sections are Active, Lottery and Past; the lists arrive already filtered and sorted
  by models.md's `reservationsForTab`.
- Names come from `campsitesById`; the file's own `Campsite?.displayName()` answers
  `"Campsite name unavailable"` for no record or a nameless one — a THIRD spelling beside
  ui.components' `campsiteLabelOf` (`"(no name)"`/`"unknown campsite"`), recorded rather than
  reconciled, since this surface draws nothing today.
- Its date words are spelled in the file (`MMM d` and `MMM d, yyyy`), the locale PINNED to
  `Locale.US` like the one date-words family and models.DateUtils — the app is a demo and
  nothing here reads another device's month names. The range form (`"Jul 1 – Jul 3, 2026"`,
  one year elided) has no equivalent in that family, so the format stays here; a date that
  will not parse falls back to its own text rather than an invented one.
- Status chips draw short register words (`Upcoming`/`Active`/`Cancelled`/`Rejected`/`Completed`)
  from models.md's `isActiveReservation` and `pastReasonOf`, deliberately NOT ui.components'
  `describeReservationStatus` row words — chips and rows are different registers.

### ui.theme, ui.booking — no test surface

`ui.theme/` (Color/Type tokens: `FieldGrey`, `ButtonGradient`, `DataColor`, `DataColorImportant`,
`CampBnbTheme`) — visual tokens, no behavior. `ui/booking/*Activity.kt` (3–4 lines) are empty
placeholder classes — future screen namespaces; today the bookings renderer is
`ui.screens/BookingsScreen.kt` (mounted by the correspondence graph's Bookings node, app.md) and
the reservations renderer is `panels/ReservationPanel.kt` (`ReservationsPanel`, app.md). The
`panels/` namespace is NO LONGER only future: main added `panels/BookingPanel.kt` (`BookingsPanel`,
which loads the viewer's waiting-list entries, reservations and campsite names and builds
`BookingCardData` through `onBookingClick`/`onMessageOwnerClick`/`onError`) — it is DEFINED AND
CALLED NOWHERE, so it is dead code that came in with the merge, not a second bookings renderer.
(`ui.profile/` and the `ui.admin/` + `ui/campsite/` placeholder Activities were deleted upstream: the
profile renders through `ui/screens/ProfileScreen.kt` and the admin's screens are real now.)

## Standing ui up in tests

- Unit-test the PURE members ONLY: role maps (both spellings), `profileLabelOf`/
  `unresolvableProfileLabel`/`anonymousProfileLabel`, `tabsFor`, `groupLabel`, `settingsGroupsFor`, `profileRowsFor`
  + `profileRowText`, `starsFor`, `ratingSummary`, `lotteryStatusText`, `lotteryButtonText`,
  `fromPickerMillis`, `toCardData`/`toCardList`/`toDetails`, and the two ViewModel state
  machines (`NotificationViewModel` here, its pattern documented in viewModels.md + controller.md).
- Everything marked private/file-private (`dateLabelFor`, `relativeTime`, the four admin
  label helpers) is NOT nameable from a test — assert through the public entry point that
  draws it, or skip.
- Nothing Composable/Renderer is a unit target; their contracts exist so the test agent can
  PREDICT names and wiring (`HomeDestination`, `BookingTab`, `SettingsGroupId`,
  `CorrespondenceTabs`, `CampsiteCardData`, `ProfileRow`, `InboxState` are all public
  vocabulary in the test's package graph) without instantiating the Composables.
- Fresh model instances (`CampsiteModel()`, `LotteryModel()`) are cheap and legal (models.md)
  — they drive the `…Text`/`…Summary`/`toCardData` helpers' defaults honestly.
- Vocabulary to mirror in names: tab labels (`"Explore"`, `"My Campsites"`, …), settings
  group ids (`"app view switch"`, …), correspondence tabs (`"Notifications"`, `"Received"`,
  `"Messages"`), the profile placeholders (`"(no name)"`, `"(no email)"`, `"(no role)"`,
  `"unknown (…)"`, `"(no profile)"`), rating copy (`"No ratings yet"`, `" (2 ratings)"`),
  lottery button/status copy. `HomeDestination`/`SettingsGroupId` enum members are code
  vocabulary; the label strings are display vocabulary — keep both straight.
- Design observations a test author may legitimately flag (do not test against, note in the test if asserted): the double
  spelling of role maps (shared vs components) is duplication-of-contract; `relativeTime` is
  duplicated across two files; the profile-list sort prefix (`"zz~" + email` in
  `AdminProfilesScreen` — a deterministic sort that puts no-email profiles first) is a
  documented chosen behavior.
- Tagging, for future UI testing: interactive elements carry `Modifier.testTag("<element>")`
  (import `androidx.compose.ui.platform.testTag`) — lowercase snake, ELEMENT-level names
  (`chat_back`, `unread_badge`, `send_button`, `star_<n>`, `conversation_row`). A name
  identifies the affordance, not the screen: two renderers of the SAME affordance (inbox
  list rows in `ui/screens` and `ui/inbox`) deliberately SHARE the name, so a device test
  asking for `conversation_row` finds either. Names are otherwise kept unique across ui.
  The full tag pass is DONE (same-day follow-up to the night batch): every interactive element
  under `ui/` now carries a tag. Two rules complete the convention. A primitive that renders exactly ONE affordance
  carries its tag inside the primitive — `header_back`, `menu_choice`, `search_burger_item`,
  `view_switch_row`, `search_field` (the shared search bar), `home_tab`, `text_field`,
  `link_row`, `role_field`, `role_choice`. A primitive that renders MANY affordances
  (`GradientButton`, `GradientBarButton`, `CircleLabelButton`) stays UNTAGGED inside; the
  call site supplies its tag through the `modifier` parameter
  (`modifier = Modifier.testTag("sign_up_button")`). Beyond the inbox twins, shared names
  are reserved for true same-affordance renderers: `try_again` (both inbox error states),
  `campsite_card` (Explore rows and the search view's results), `register_campsite` and
  `campsite_edit_open`/`campsite_delete_mark`/`campsite_delete_confirm`/
  `campsite_delete_cancel` (campsite monitor and owner activity), the lottery date-dialog
  names (shared `DatePickers` modal). Disabled, non-interactive items (the "No recent
  searches" dropdown entry) carry no tag.
