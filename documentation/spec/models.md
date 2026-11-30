# models — the domain vocabulary and the entities it names

Spec file for the `com.example.campbnb.models` package
(`CampBNB/app/src/main/java/com/example/campbnb/models/`).

Every other area speaks of these types; this file is the shared vocabulary. Constructors
here are always called with named arguments in tests (as every test file does).
The storage rules that use these ids are specified in `data.md`; who turns events on these
entities into notices is `controller.md`.

Written against branch `wyatt-us-01.05.02` (tip `03519ac` plus working tree), 2026-11-24.

## Vocabulary — the enums, with their exact members

Order below is the declared order (enum ORDER is significant for `indexOf`/comparisons):

```kotlin
enum class Role { ENTRANT, OWNER, ADMIN }                       // users may hold several roles
enum class NotificationSettings { PUSH, CSV }
enum class NotificationStatus { UNREAD, READ }
enum class MessageStatus { UNREAD, READ }
enum class ReservationStatus { PENDING, ACTIVE, PAST, CANCELLED, REJECTED }
enum class LotteryEntryStatus { WAITING_FOR_DRAW, WON_AWAITING_RESPONSE, ACCEPTED, DECLINED, NOT_SELECTED }
enum class LotteryStatus { UPCOMING, OPEN, DRAWN, BOOKING, CLOSED }
enum class NotificationType { WIN, LOSE, CANCELLATION, REJECTION, OWNER_NOTICE, MESSAGE, INVITE }
enum class LogLineStyle { DROPDOWN, RECIPIENT, NOTICE_TITLE, NOTICE_BODY }
```

Status/type `.name` strings are stored in documents by the data seams (see `data.md`).
`NotificationType` members per doc: WIN/LOSE for draw results; CONFIRMATION/CANCELLATION/REJECTION
for reservation events; MESSAGE for a new conversation message; OWNER_NOTICE is the admin
policy notice channel (see `controller.md`); INVITE for lottery invitations.

## Entities — the stored records, and their id rules

Every entity inherits `Identifiable` (a fresh instance gets a random UUID `id`; a read-back
instance carries the document key — see `database.md`). Where a rule below says "document
id", that is the key the write seams use.

```kotlin
class Campsite(
    ownerId, campName, campLoc, campDesc: String = "",
    campAmenities: List<String> = [], geoLocation, campImg: String = "",
    maxOccupancy: Int = 0, tags: List<String> = [], cancelPolicy: String = "",
    campPrice: Double = 0.0,
    availableStartDate: String = "",        // yyyy-MM-dd, and availableEndDate the same
    availableEndDate: String = "",
    blockedDates: List<String> = []
) : Identifiable()                          // id stays the fresh UUID; nothing derives it
```
- `tags` are the listing's advertised words; admin tag removal edits this list and must
  keep the record's id (see `controller.md` / `ui.md` for the exact admin flow).
- `fun toCampsiteCardData(): CampsiteCardData` — PURE projection to `ui.screens.CampsiteCardData`
  display data: copies `id`, `name = campName`, `location = campLoc`, `maxOccupancy` —
  NOTHING else carried (no rating fields; ui.campsite's `toCardData` is the one that decorates
  with the model's ratings). Reachable over a plain `Campsite` value.

```kotlin
class Rating(campsiteId, userId: String = "", stars: Int = 0) : Identifiable()
// init: id = Rating.makeId(campsiteId, userId)  — the key is "<campsiteId>_<userId>"
```
- One rating per campsite+user: rating again replaces (the key matches — see `data.md`).
- `makeId(campsiteId, userId) = campsiteId + "_" + userId` is the companion's public helper
  (named for the pair it keys, like `WaitingListEntry`'s is named for its own pair).

```kotlin
class WaitingListEntry(lotteryId, userId: String = "", joinedAt: Long = 0,
                      status: LotteryEntryStatus = WAITING_FOR_DRAW) : Identifiable()
// init: id = WaitingListEntry.makeId(lotteryId, userId) — "<lotteryId>_<userId>"
```
- The same id rule is what makes "one entrant, one entry per lottery" and what `removeEntry` deletes.
- `status` is main's addition (US 02.08.02): it tracks an entrant's progress through a lottery —
  `WAITING_FOR_DRAW` until the draw, `WON_AWAITING_RESPONSE` once they have won and not yet
  answered, `ACCEPTED`/`DECLINED` for that answer, `NOT_SELECTED` for an entrant the draw did
  not pick. The bookings screen reads it to split the PENDING half of its cards.

```kotlin
data class User(deviceId, name, email, phone: String = "",
                roles: List<Role> = [], notificationsEnabled: Boolean = true) : Identifiable()
// init: when deviceId non-empty, id = deviceId
fun hasRole(role: Role): Boolean          // roles.contains
```
- Same device ⇒ same profile key. `roles` is the list `hasRole` reads.

```kotlin
data class NotificationPreferenceModel(
    var userId: String = "",
    var allowPushNotifications: Boolean = true,      // defaults: push ON, csv OFF
    var allowCsvReservationDownload: Boolean = false) : Identifiable()
// init: when userId non-empty, id = userId — one settings record per user
```

```kotlin
data class AppSettingsModel(
    var userId, appViewChoice, entrantBookingsOrder, entrantInboxAlerts,
    entrantMessagesFilter, ownerListingVisibility, ownerAvailabilityNotice: String = "",
    var ownerLotteryAccepting: Boolean = true) : Identifiable()
// init: when userId non-empty, id = userId — one app-settings record per user
```
- The app settings kept between app lifetimes (`AppSettingsService` in `data.md` owns the
  storage rules; the seeding consumers are in `viewModels.md`). An EMPTY string means
  "not chosen", and the boolean's default equals the owner controller's default — an
  absent choice changes nothing anywhere. `appViewChoice` names an `AppView` (viewModels.md)
  by its enum name.

```kotlin
class Notification(
    recipientId, senderId: String = "",
    type: NotificationType = OWNER_NOTICE, title, message: String = "",
    lotteryId, reservationId, campsiteName: String = "",
    status: NotificationStatus = UNREAD, pushAllowed: Boolean = false,
    @ServerTimestamp sentAt: Timestamp? = null, readAt: Timestamp? = null) : Identifiable()
```
- `senderId` empty means the SYSTEM created the record (no user caused it) — the basis for
  `sentNotificationsFor` and the log's "the system" wording.
- `@ServerTimestamp`: a null `sentAt` at SAVE time is filled by the server clock; it reads
  back non-null only after a real save round-trip. A model-built record has `sentAt == null`.

```kotlin
data class ReservationModel(
    var lotteryEntryId, campsiteId, entrantId, ownerId: String = "",
    var guests: Int = 1, var dates: List<String> = [],
    var startDate, endDate: String = "",                       // ISO yyyy-MM-dd; dates sort as text
    var status: ReservationStatus = PENDING,                 // main's US 02.08.02: a reservation
                                                            // is NOT active when made; data.md's
                                                            // activateDueReservations moves it once
                                                            // its startDate arrives
    var refundRecorded: Boolean = false,
    var createdAt: Long = <now at construction>,
    var rules: Boolean = false) : Identifiable()               // NO init: id is the caller's to set
```
- `dates` is "fixed once created" by convention; `startDate`/`endDate` are the min/max
  mirrors kept for range queries; the document key is the `lotteryEntryId` — set by
  `ReservationRepository.save` (see `data.md`), never by the class.
- `status`/`refundRecorded` are `var` because close-commands patch the fields through a
  field map (`update`) — see `data.md` for the exact patch.
- The status vocabulary is now FIVE-wide (main's US 02.08.02): `PENDING` (made, its dates have
  not started — what `createReservation` writes), `ACTIVE` (its dates are in progress — what
  `activateDueReservations` moves it to once `startDate <= today`), `PAST` (its dates have gone —
  what `getPast` and the bookings screen's Past tab read), `CANCELLED`, `REJECTED`. The three
  live states are a clock, not a command: nothing "cancels" a finished stay.

```kotlin
class BookedDate(campsiteId, reservationId: String = "") : Identifiable()
// id is set by the caller to "<campsiteId>_<yyyy-MM-dd>" (the repository's bookedKey)
```
- Creating the document claims the date; a second create on the same key is rejected by
  storage rules; cancelling/rejecting deletes it.

## DateUtils — the one date library

```kotlin
object DateUtils {
    fun today(): String                                      // device timezone, "yyyy-MM-dd"
    fun isoTextUtc(epochMillis: Long): String                // "yyyy-MM-dd" on the UTC basis
    fun utcDateFormatter(): java.text.SimpleDateFormat       // fresh UTC-basis formatter, NOT lenient
    fun logTimeText(epochMillis: Long): String               // "yyyy-MM-dd HH:mm", device timezone
    fun utcDayStartMillis(isoDate: String): Long             // first millis of that UTC day
    fun datesBetween(start: String, end: String): List<String>  // INCLUSIVE both ends, in order
    fun utcDate(utcMillis: Long): String   // the calendar day a UTC-midnight stamp stands for
    fun dateOf(millis: Long): String       // the calendar day a stamp falls on, DEVICE basis
    fun dayAfter(date: String): String     // the day after, "yyyy-MM-dd"
    fun groupIntoRanges(dates: Collection<String>): List<Pair<String, String>>
    fun pretty(date: String): String       // display form "MMM d, yyyy"; the text back when unreadable
}
```
- `end` before `start` → empty list. A malformed date string throws
  `java.text.ParseException` (callers decide — `Availability` routes it to its failure).
- `utcDayStartMillis` throws `IllegalArgumentException("Invalid date: $isoDate")` when the
  string will not parse — the word the reservation rules ask their callers with.
- Two bases, deliberately apart: `today()` and `datesBetween` work in the DEVICE timezone;
  the `utc*` members are pinned to UTC — the basis the date pickers keep their boundaries
  on and the reservation rules parse stored dates against. `logTimeText` is on the DEVICE
  basis like `today()`: it is the stamp a notification log line writes beside a saved notice,
  and a reader holding the device reads their own clock there. It exists so that format is
  named ONCE — the log line no longer builds its own `SimpleDateFormat`.
- Every date the app stores/compares is an ISO `yyyy-MM-dd` string; string comparison is
  the intended order relation everywhere.
- The two bases are the whole point of the two members: the date pickers hand UTC-midnight
  milliseconds, so a day read back for a picker goes through `utcDate` — formatting those
  milliseconds on the device basis would name the day BEFORE for anyone west of UTC. `dateOf`
  is the device-basis reading, for stamps the app itself made.
- `groupIntoRanges` sorts the distinct dates as text and joins runs of consecutive days
  (`dayAfter` is the step) into `(first, last)` pairs in order; an empty input is an empty
  list.
- `pretty` is the display form (main's PR #175): `"MMM d, yyyy"`, US locale for the parse and
  the device locale for the output, and a date that will not parse answers as its OWN text —
  it never invents a day.

## The observable-model idiom

```kotlin
interface ViewObserver<M> { fun update(model: M) }
open class ObservableModel<M> {
    fun addView(v: ViewObserver<M>)      // dedup: a view is never added twice
    fun removeView(v: ViewObserver<M>)   // no-op when absent
    protected fun notifyViews()          // calls update(this as M) on every view, in add order
}
```
- Model fields are declared `private set`: readable from OUTSIDE (tests read them directly),
  writable only inside the class. Every public setter that changes observed state calls
  `notifyViews()` — that is the testable "views hear changes" contract.

## UserModel, CampsiteModel, LotteryModel — the four observed states

`class UserModel : ObservableModel<UserModel>` — read: `currentUser: User?`,
`allUsers: List<User>`, `statusMessage: String`. Setters `setCurrentUser(user?)`,
`setAllUsers(list)`, `setStatusMessage(message)` — each notifies.
`fun currentUserId(): String` — the signed-in user's id, `""` when none.

`class CampsiteModel : ObservableModel<CampsiteModel>` — read:
`allCampsites`, `visibleCampsites`, `selectedCampsite: Campsite?`, `ratings`,
`statusMessage`, `ownerId`, `ownedCampsites`, `listReadFailure: String`,
`stayedCampsiteIds: Set<String>`.
`listReadFailure` is kept APART from `statusMessage` on purpose: that one carries what an
ACTION answered (a rating, a review, an update), and such a message set while the owner was
on another screen would otherwise read on the list screen as a list that is missing. A
failed read of the owner's own list names itself here instead.
Setters (all notify): `setCampsites(list)` — sets ALL and VISIBLE to the same list;
`setVisibleCampsites(list)` — browse/search results only; `selectCampsite(campsite?)` —
Details screen; `setRatings(list)`; `setStatusMessage`; `setOwnedCampsites(list)` — ALSO
CLEARS `listReadFailure`, since a list that arrived answers the reason an earlier read gave
for not arriving; `setListReadFailure(reason)` — the reason the owner's list could not be
read; `setStayedCampsites(ids)` — the campsites the signed-in user FINISHED a stay at
(US 01.13.01, 01.13.02), which is what gates rating and review.
Pure readers (no notify):
- `averageRating(campsiteId): Double` — mean of `stars` over ratings whose `campsiteId`
  matches; `0.0` when nobody rated it.
- `ratingCount(campsiteId): Int` — how many rated it.
- `myRating(campsiteId, userId): Int` — the stars THAT user gave, `0` when they have not
  rated it (first match wins; ratings are one-per-pair anyway).
- `hasStayed(campsiteId): Boolean` — membership of `stayedCampsiteIds`. The gate is stated
  here and read by nothing yet: the store read that fills it (`CampsiteController.loadStays`)
  exists, the screens that would consult it do not, so the gate is declared and not yet
  enforced — recorded rather than invented.

`class LotteryModel : ObservableModel<LotteryModel>` — androidx-backed state. Read
(getters): `lotteryList: List<Lottery>`, `statusMessage`, `listReadFailure: String`,
`entrantLottery: Lottery?`, `entrantIsOnWaitlist: Boolean`, `entrantPosition: Int`.
`listReadFailure` is the reason an owner's list could not be read, kept apart from
`statusMessage` for the same reason as `CampsiteModel`'s: `statusMessage` carries what an
action answered, and the owner's list screen must not read that as a missing list.
Setters `setLotteries` — ALSO CLEARS `listReadFailure`, since a list that arrived answers
the reason an earlier read gave for not arriving; `setStatusMessage`, `setListReadFailure(reason)`,
`setEntrantStatus(lottery?, onWaitlist, position)` —
these do NOT notify views (the notifyViews call is commented out in the source; there is
no observable-notification contract for this model).

## Lottery — the entity and its rules (the heart of the lottery feature)

```kotlin
data class Lottery(
    ownerId: String = "", campsiteIds: List<String> = [],
    registrationStart, registrationEnd, bookingStart, bookingEnd: Long = 0,   // epoch millis
    numberOfWinners: Int = 0,
    waitlistCapacity: Int? = null,          // null = UNLIMITED
    drawn: Boolean = false, winnerIds: List<String> = [],
    invitedOwnerIds: List<String> = [],     // selected, not yet accepted
    joinedOwnerIds: List<String> = [],      // accepted sharers; the creator is in NEITHER
    maxBookingDays: Int = 1,                // main's US 02.08.02: how long a winner's stay may be
    availableStartDate: String = "",        // main's PR #175: first date a winner may stay (ISO)
    availableEndDate: String = "",          // last date a winner may stay (ISO)
    blockedDates: List<String> = [],        // LEGACY shared blocks, kept for documents already stored
    blockedDatesByCampsite: Map<String, List<String>> = emptyMap() // per-campsite blocks
) : Identifiable()
```

`statusAt(now: Long): LotteryStatus` — exact boundaries (note the one inclusive edge):
- `now < registrationStart` → UPCOMING
- `now < registrationEnd` → OPEN
- `now < bookingStart` → DRAWN
- `now <= bookingEnd` → BOOKING   (a lottery at EXACTLY bookingEnd is still BOOKING)
- otherwise → CLOSED

`validationErrors(now: Long, isEditMode: Boolean = false): List<String>` (main's PR #175 — the
reasons became displayable, so the lottery form can show each one under the field it comes from
instead of refusing the whole record) and
`isValid(now: Long, isEditMode: Boolean = false): Boolean = validationErrors(now, isEditMode).isEmpty()`.
The messages are exact, in this order; an absent message means the rule passed.

Campsites and the owner:
- `campsiteIds` empty → `"Select at least one campsite."` (main's US 02.08.02: one OR MORE is
  valid — a lottery may cover several campsites).
- any id blank → `"One or more campsite IDs are invalid."`; ids not all distinct →
  `"The same campsite cannot be selected more than once."`.
- `ownerId` blank → `"The lottery must have a valid owner."`.

Winners, stay length, waitlist:
- `numberOfWinners < 1` → `"The number of winners must be at least 1."`;
  `numberOfWinners >= Int.MAX_VALUE` → `"The number of winners must be below the largest whole
  number."` (the cap is bounded at both ends: at least one winner, and a count the records can
  hold).
- `maxBookingDays < 1` → `"The maximum booking duration must be at least 1 day."`
  (`ReservationController.createReservation` reads the same field to bound a winner's stay).
- `waitlistCapacity != null && waitlistCapacity < numberOfWinners` →
  `"Waitlist capacity cannot be smaller than the number of winners."`.

Registration and booking periods:
- `registrationStart == 0L || registrationEnd == 0L` → `"Select both registration start and end dates."`;
  `bookingStart == 0L || bookingEnd == 0L` → `"Select both booking start and end dates."`.
- NOT in edit mode, and `utcDate(registrationEnd) < dateOf(now)` →
  `"Registration cannot end before today."` — the two bases are the point: the stored stamp is
  UTC-midnight, `dateOf(now)` is the device's today, and comparing the DAYS is what makes a
  lottery registered earlier today still editable. In edit mode the rule is skipped: a lottery
  already on file may legitimately have a registration that has passed.
- `bookingStart < registrationEnd` → `"The booking period cannot start before the day
  registration ends."` — opening ON the day registration ends is allowed (the stamps are
  UTC-midnight day starts, so equality is the same day): what keeps a winner from booking
  before there is a winner is the draw itself, which every booking path is gated on, not a
  gap in the dates.
  `bookingEnd < bookingStart` → `"The booking end date cannot be before its start date."`
  (both only when neither stamp is `0L`, which the rule above already reported).

Invitation hygiene (US 02.04.08): a blank name in either list → `"One or more invited owner IDs are invalid."`
/ `"One or more joined owner IDs are invalid."`; a non-blank `ownerId` in either list →
`"The lottery owner cannot invite or join their own lottery."`; any name in BOTH lists →
`"An owner cannot be both invited and already joined."`; a repeat within either list →
`"An owner cannot be invited more than once."` / `"An owner cannot join more than once."`.

Available dates (main's PR #175 — the range a winner may stay in):
- `availableStartDate` or `availableEndDate` blank → `"Select the available date range for the campsites."`
  (so a lottery is NOT valid without a range; the form makes one). Otherwise, on that range:
- `availableEndDate < availableStartDate` → `"The available end date cannot be before its start date."`;
- `bookingEnd != 0L && availableStartDate <= utcDate(bookingEnd)` →
  `"Available dates must start after the booking period ends."` — the same day-comparison basis
  the picker uses, so a range starting the day after the booking period is accepted;
- NOT in edit mode and `availableStartDate < dateOf(now)` →
  `"Available dates cannot start before today."` — skipped in edit mode, so an existing
  lottery whose range has partly passed stays editable.

Blocked dates (only checked once both available bounds are set):
- any blocked date outside `[availableStartDate, availableEndDate]` →
  `"Blocked dates must fall within the available date range."`;
- `blockedDates` not all distinct → `"A date cannot be blocked more than once."`.
`blockedDatesByCampsite` is NOT validated here: the per-campsite blocks are the form's own
view of the same rule, and the legacy shared list stays valid alongside them.

`visibleTo(userId): Boolean = userId == ownerId || userId in joinedOwnerIds` — invited-but-not-accepted
owners and outsiders may NOT see it.

`withInvitationAcceptedBy(userId): Lottery` — if `userId` is not in `invitedOwnerIds`:
returns THIS instance (unchanged). Otherwise a copy with the id PRESERVED and the same
fields, except `invitedOwnerIds` minus that user and `joinedOwnerIds` plus them —
accepting never changes the parameters.

`withCampsiteIds(chosen: List<String>): Lottery` — copy with ONLY `campsiteIds` changed,
id preserved (a joining owner ADDS their own campsites to the lottery through controller.md;
they never take one out and never change a parameter — the primary owner who created the
lottery holds full control of it).

## Availability — which dates a campsite is open (pre-reservation)

```kotlin
class Availability(private val campsites: QueryEngine<Campsite>)
fun getOpenDates(campsiteId: String, onSuccess: (Set<String>) -> Unit, onFailure: (Exception) -> Unit)
fun getOpenDatesForLottery(lottery: Lottery, campsiteId: String,
                           onSuccess: (Set<String>) -> Unit, onFailure: (Exception) -> Unit)
fun getCampsite(campsiteId: String, onSuccess: (Campsite?) -> Unit, onFailure: (Exception) -> Unit)
```
- `getOpenDates` — Campsite absent, or either availability bound empty → `onSuccess(emptySet())`.
  Otherwise: `DateUtils.datesBetween(availableStartDate, availableEndDate)` kept only where
  `date >= today` and `date not in blockedDates`, as a SET. Nothing in the app reads it any
  more (the booking flow went through the lottery-scoped member below), so it stays as the
  campsite's own open dates for any caller that has only a campsite.
- `getOpenDatesForLottery` (main's PR #175) — the dates a WINNER may choose at one of the
  lottery's campsites. `campsiteId` not in `lottery.campsiteIds`, or either availability bound
  empty → `onSuccess(emptySet())`. Otherwise the lottery's OWN range
  `datesBetween(lottery.availableStartDate, lottery.availableEndDate)` kept only where
  `date >= today`, `date > utcDate(lottery.bookingEnd)` (a stay starts after the booking
  period ends), and `date` is in NEITHER the lottery's `blockedDates` NOR the campsite's —
  the dates an owner blocked in the lottery and the dates the campsite blocks are both taken
  out. A malformed stored range routes the parse error to `onFailure` (not a silent empty).
  The window and the blocks are checked HERE, not by the caller: the model has the lottery, so
  a caller cannot forget them, and every caller of a lottery's dates gets the same set.
- Subtracting already-booked dates is NOT here — ReservationController's job (`controller.md`).
- `getCampsite` answers the ONE campsite record behind an id, or `null` when there is none —
  a plain `campsites.getById`, added so a caller that has an id and needs the record does not
  read the whole list to find one.

## Map geometry — the pure helpers behind the campsite map (main's WOW Factor)

`models/GeoUtils.kt` is pure: nothing in it touches Android or the map library, so all of it
is testable on the JVM.

```kotlin
data class LatLng(val latitude: Double, val longitude: Double)
data class MapPin(val id: String, val name: String, val latitude: Double, val longitude: Double)
val DEFAULT_MAP_CENTER = LatLng(53.5461, -113.4938)   // Edmonton: where the map starts unknown
const val EMPTY_GEOJSON = "{\"type\":\"FeatureCollection\",\"features\":[]}"

fun parseLatLng(text: String): LatLng?
fun formatLatLng(point: LatLng): String
fun campsitesToMapPins(campsites: List<Campsite>): List<MapPin>
fun findPin(pins: List<MapPin>, id: String?): MapPin?
fun hasPin(pins: List<MapPin>, id: String): Boolean
fun distanceKm(from: LatLng, to: LatLng): Double          // great-circle, kilometres
fun pinsWithinRadius(pins: List<MapPin>, center: LatLng, radiusKm: Double): List<MapPin>
fun zoomForRadius(latitude: Double, radiusKm: Double): Double   // clamped to 3.0..16.0
fun pinsToGeoJson(pins: List<MapPin>): String
fun pointToGeoJson(point: LatLng?): String
fun circleToGeoJson(center: LatLng, radiusKm: Double): String   // 64-step ring, closed exactly
fun lineToGeoJson(from: LatLng?, to: LatLng?): String
fun featureIdFromJson(json: String): String?
fun formatDistance(km: Double): String                     // "850 m" / "4.3 km" / "128 km"
```
- `Campsite.geoLocation` stays a String holding `"latitude, longitude"`; `parseLatLng` reads
  it and answers `null` for anything that is not two numbers in range (latitude within ±90,
  longitude within ±180) — an older free-text listing simply gets no pin. `formatLatLng`
  writes the same spelling with a dot decimal (`Locale.US`), five places, whatever the device
  language.
- `campsitesToMapPins` keeps ONLY the listings whose `geoLocation` parses, in input order, and
  carries the campsite's own id and name on the pin — the id is how a tap finds the record
  back.
- `findPin`/`hasPin` match on the pin's id; a null id finds nothing.
- `distanceKm` is the great-circle distance over the fixed earth radius 6371.0088 km;
  `pinsWithinRadius` keeps pins at `distance <= radiusKm` (the bound itself is inside), in
  input order.
- `zoomForRadius` answers a zoom level for a phone-width viewport (320 dp) and is CLAMPED to
  3.0..16.0 — the map library rejects anything outside that, so the helper never does.
- The GeoJSON writers build text directly: coordinates are always `[longitude, latitude]`, a
  pin carries its id as the feature's `"id"` property (that is what `featureIdFromJson` reads
  back, and it answers `null` for text with no such property or that will not parse), and a
  null point or a null endpoint answers `EMPTY_GEOJSON` — never a feature with nothing in it.
- `formatDistance` switches at 1 km (metres, rounded), at 10 km (one decimal in km), and
  rounds whole km beyond that.

## Entrant reservation history — the pure halves of an entrant's stays (US 01.07.01, main's PR #176)

```kotlin
enum class ReservationHistoryTab { ACTIVE, PAST }
enum class PastReason { CANCELLED, REJECTED, COMPLETED }

fun isActiveReservation(reservation: ReservationModel, today: String = DateUtils.today()): Boolean
fun reservationsForTab(all: List<ReservationModel>, tab: ReservationHistoryTab,
                       today: String = DateUtils.today()): List<ReservationModel>
fun pastReasonOf(reservation: ReservationModel): PastReason
fun hasCompletedStay(reservation: ReservationModel, today: String = DateUtils.today()): Boolean
```

All PURE and unit-reachable (build `ReservationModel`s per the Entities section); `today`
defaults to `DateUtils.today()` and every test passes it explicitly so nothing here reads a
device clock.

- `isActiveReservation`: live means PENDING or ACTIVE AND `endDate >= today` — a comparison
  over the stored `yyyy-MM-dd` text, so it is the same lexicographic order the date seams use.
  Cancelled, rejected and ended reservations are not live, and only a live one can be cancelled.
- `reservationsForTab`: ACTIVE → the live ones sorted by `startDate` (soonest start first);
  PAST → everything else, sorted by `endDate` DESCENDING (most recently ended first). The
  boundary is the same predicate as above, so a record is in exactly one tab.
- `pastReasonOf`: CANCELLED→`CANCELLED`, REJECTED→`REJECTED`, and PAST, PENDING or ACTIVE all
  →`COMPLETED` — a PENDING/ACTIVE record whose dates have run out counts as completed, which is
  why the reason is derived from the status and not stored.

- `hasCompletedStay`: the entrant FINISHED this stay — the same test the Past tab uses to
  mark a reservation `COMPLETED`, i.e. not live AND `pastReasonOf` says `COMPLETED`. It is what
  gates rating and reviewing the campsite (US 01.13.01, 01.13.02), and it is stated once here so
  the gate and the chip cannot drift apart.

**WIRED** (this merge): the correspondence graph's `Screen.Bookings` composable calls
`reservationsForTab` for both lists it hands the entrant stays surface (ui.md), and
`CampsiteRepository.getStayedCampsiteIds` calls `hasCompletedStay` to decide which campsites an
entrant may rate (data.md). The app's entrant stays are that surface, not the Bookings screen —
the `BookingsScreen` node is kept and reached from nowhere. The app's own
`ReservationsTab { ACTIVE, LOTTERY, PAST }` enum still lives on the ui side (ui.md), not here.

## QR codes — the entity, the codec, and reading scanned text

```kotlin
data class QRCode(campsiteId: String = "")
//  the expiry is DROPPED (US 01.05.02): a code carries its campsite and NOTHING else,
//  so it works at EVERY time and there is no such thing as a dead code any more
fun payload(): String = "CAMPBNB:" + campsiteId          // prefix is a private const "CAMPBNB"
fun fileName(): String = "${downloadSafeName(campsiteId)}.qr.png"
```
- Campsite ids are document ids and never contain colons, which is what makes the text
  always split back.

```kotlin
fun qrCodeOfScannedText(payload: String): QRCode?
```
- Split on ":"; must be exactly 2 parts, first exactly `CAMPBNB`, second NON-BLANK —
  otherwise `null`. There is no expired-but-real code to distinguish from a broken one
  any more: text carrying a segment past the campsite is NOT this app's code text
  (the reading is NARROWED to the one spelling a code writes: codes printed before the
  expiry was dropped carry a third segment and no longer read — settled, not parked).

```kotlin
fun codeTextOfOpenedLink(openedText: String): String?
```
- The text a device hands over when it OPENS a code's link, read back into code text. A
  code's text IS a URI in this app's own scheme — the scheme is the code's prefix, the path is
  the rest of the text — which is why `app/src/main/AndroidManifest.xml` registers that scheme
  (app.md owns the registration) and why a launcher may hand over the opened URI rather than a
  private extra. Rules: text that is already code text answers as ITSELF (a launcher that hands
  over the bare text); otherwise the text up to the first ":" must be this app's prefix
  case-INSENSITIVELY — a URI's scheme carries no case of its own, so the arrived spelling is
  never what decides — and the answer is this app's own prefix plus whatever the URI named
  after the scheme. Anything else (a foreign scheme, a scheme with nothing after it, a bare
  scheme with no path) → `null`, which queues nothing.

```kotlin
val qrPayloadExtraKey = "campbnb.qrPayload"   // Intent extra MainActivity reads for opened links
val qrLinkRoute = "qr-link"                   // graph route prefix a code's link opens under
fun qrRouteOfLinkPayload(payload: String): String?
```
- The link story (US 01.05.02): the phone's own camera hands the app the opened code's TEXT
  through `qrPayloadExtraKey`, exactly as a notification tap hands over `EXTRA_ROUTE` — or, now
  that the manifest registers the code's own scheme, the OPENED URI itself, which
  `codeTextOfOpenedLink` above turns back into code text before it reaches this decision
  (app.md owns which of the two a device chose); MainActivity resolves the typed twin
  `qrScreenOfLinkPayload` below and queues its screen on `pendingScreen`; the TEXT decision is
  what tests pin. `qrRouteOfLinkPayload` rules: text that is not code text → `null` (nothing is
  queued, the app just opens); anything that IS code text → `"$qrLinkRoute/$campsiteId"`, the
  same campsite a scan opens. There is no clock to ask and no dead-code branch to take: a code
  carries no expiry, so a code's link has exactly ONE route.

```kotlin
fun qrScreenOfLinkPayload(payload: String): Screen?
```
- The typed twin of the decision above, for the app's own crossing (the same pairing as
  notifications.md's `routeFor`/`screenFor`): it resolves THROUGH `qrRouteOfLinkPayload`
  and decodes the text — a `"$qrLinkRoute/…"` text → `Screen.QrLinkRoute(campsiteId)` (the
  id after the prefix), anything else → `null`. There is no other branch: the old-code notice
  was deleted with the timeout, so nothing a code says can open anything but its campsite.
  The two forms never disagree; the string rules above are the whole decision.

```kotlin
fun qrImageFileBytes(qrCode: QRCode): ByteArray          // the real PNG bytes of this code's grid
fun qrTextOfImageFile(imageFilePath: String): String?    // first QR's text in the picture at that path
fun qrTextOfFramePixels(framePixels: ByteArray, frameWidth: Int, frameHeight: Int): String?  // first QR's text in a frame's grey pixels
```
- Write path (pure Kotlin, runs anywhere): the code is encoded with ZXing's own QR text
  builder (`com.google.zxing.qrcode.encoder.Encoder.encode(payload, ErrorCorrectionLevel.M)`)
  and its module grid is drawn straight into PNG bytes: an RGB 8-bit PNG, each module a
  `qrImageModulePixels`(=8) pixel square, ringed by `qrImageQuietZoneModules`(=4) light
  modules (the encoder answers the grid ALONE, so the margin is this app's to draw — four
  modules is the width the format's own specification names);
  side = `(grid.width + 2*4) * 8`; scanlines carry filter byte 0; the image
  bytes are zlib STORED blocks (≤65535 bytes each, header `0x78 0x01`, length+complement
  per block, Adler-32 modulus 65521), split into IDAT chunks of ≤65535 data bytes, each
  chunk CRC'd OVER ITS TYPE CHARACTERS PLUS ITS DATA (polynomial 0xEDB88320 reflected) —
  the type is part of that checksum, and a chunk CRC'd over its data alone is rejected by
  every real PNG reader (IEND's own CRC is then the constant `AE 42 60 82`). The file starts with the PNG signature
  `89 50 4E 47 0D 0A 1A 0A`.
- Read path (`qrTextOfImageFile`) uses the JDK image codecs and ONLY RUNS ON THE JVM TEST
  HOST (the Android runtime has no java.awt — this is why the write path avoids image classes).
  There is no separate bytes-taking entry point: the file path reads its own bytes and decodes
  in one step, so nothing in this app hands raw picture bytes to a reader. Both read paths
  join at one private entry that takes the reader's own luminance plane and answers the code's
  text or `null`; finding no code is the reader's own `NotFoundException`, caught there and
  answered as the same `null` an unscannable input gets elsewhere.
- FRAME read path (`qrTextOfFramePixels`) needs NO image codec and RUNS ON THE DEVICE too:
  the flat grey pixels plus the frame's width THEN height become a
  `PlanarYUVLuminanceSource(byte[], width, height, 0, 0, width, height, false)`, which is
  binarized and decoded — the two sizes are not interchangeable, a swapped size does not
  decode. Guard first: `frameWidth <= 0 || frameHeight <= 0 ||
  framePixels.size < frameWidth * frameHeight` → `null`; a plane that carries MORE than the
  frame it is named for is cut to `width*height` first, because the source wants exactly that
  many bytes. Both read paths are asked with the same hints: `POSSIBLE_FORMATS = [QR_CODE]`
  and `TRY_HARDER`, and no code → `null`. Naming the one symbology is not decoration — a
  reader left open to every symbology answers a garbled frame as some other barcode.
  The practical contract a test drives: grey pixels drawn from
  `Encoder.encode(payload, ErrorCorrectionLevel.M).matrix` (dark = `0`, light = `0xFF`, one
  byte per pixel, rows packed, 4 light modules around the grid) read back as `payload`; the
  drawn frame is deliberately NOT square (extra light columns on the right) so a swapped size
  cannot pass by accident.
- The practical contract a test drives is the ROUND TRIP: write `qrImageFileBytes(code)` to a
  real file, then `qrTextOfImageFile(thatPath) == code.payload()`, plus `null` for a file that
  is not a picture, a missing file, and a PNG signature over bytes too short to hold an image.
  The byte-level detail above is the format's derivation, not required assertions.
- Grid note for anyone hand-checking a symbol: the grid's own `get(x, y)` names COLUMN
  then ROW — the opposite of the row-then-column order a reader of the grid would assume;
  a transposed grid does not decode.

## Reservation CSV — text, bytes and file naming

```kotlin
fun reservationCsvText(reservation: ReservationModel, campsite: Campsite?): String
fun reservationCsvBytesOf(reservation: ReservationModel, campsite: Campsite?): ByteArray  // UTF-8 bytes of the text
fun reservationCsvFileName(reservation: ReservationModel): String   // "<downloadSafeName(id)>.csv"; id = lotteryEntryId, or "unspecified" when blank
fun cancellationCsvBytesOf(reservation: ReservationModel, campsite: Campsite?): ByteArray  // the same rows plus a Status row
fun cancellationCsvFileName(reservation: ReservationModel): String  // "<downloadSafeName(id)>-cancelled.csv"
```
- Text is exactly four lines (four CSV lines: a quoted value may carry physical newlines
  inside it, but no line ever starts with indentation), in this order, with NO trailing newline:
  `Start,<escaped startDate>` / `End,<escaped endDate>` /
  `Campsite Name/Location,<escaped location>` / `Owner,<escaped owner>`
- `location`: no campsite given → the raw `campsiteId`; otherwise `"<campName> / <campLoc>"`.
- `owner`: `reservation.ownerId` when non-blank; else `campsite.ownerId` when a campsite
  is given; else empty.
- CSV quoting: a value containing `,` `"` or newline is wrapped in quotes with inner
  `"` doubled; other values pass through as-is. The rows are JOINED, not templated —
  `trimIndent` measures its minimum indent after interpolation, so a value holding a physical
  newline would collapse the minimum to zero and leave the template's own indentation in the
  file.
- A CANCELLATION receipt (US 01.07.02) is the SAME rows plus one more, `Status,Cancelled`,
  appended after a newline — so the file proves the stay was cancelled, and the confirmation
  and the receipt are one text with one extra row, never two spellings of the rows. Its file
  name differs from the confirmation's (`-cancelled` before the extension), so cancelling
  never overwrites the confirmation CSV of the same reservation.

## NotificationIntent — events as data (the report-half's input contract)

```kotlin
sealed interface NotificationIntent {
    data class ReservationConfirmed(val reservation: ReservationModel)
    data class ReservationCancelled(val reservation: ReservationModel)
    data class ReservationRejected(val reservation: ReservationModel)
    data class MessageArrived(val message: Message, val campsiteName: String)
    data class LotteryDrawn(val lotteryId: String, val campsiteName: String,
                            val winnerIds: List<String>, val loserIds: List<String>)
    data class LotteryInvited(val lottery: Lottery)
    data class CampsitePolicyRemoved(val campsite: Campsite, val reason: PolicyReason, val actorUserId: String)
    data class CampsiteAttributeRemoved(val campsite: Campsite, val attribute: String,
                                  val reason: PolicyReason, val actorUserId: String)
}
```
- An intent NEVER names a receiver; deciding who hears is NotificationController's job
  (`controller.md` states every event's audience). The intent's fields name the CAUSE where
  one exists (attributed `senderId`), per the doc rules above each member.

## PolicyReason — the admin policy vocabulary

```kotlin
enum class PolicyReason { DUPLICATE_LISTING, NOT_ALLOWED, OUTDATED_LISTING, INCOMPLETE_LISTING }
fun policyReasonText(reason: PolicyReason): String
fun policyReasonLabel(reason: PolicyReason): String
```
Exact wordings (`policyReasonText` — what a notice says; `policyReasonLabel` — what a menu
shows):
- DUPLICATE_LISTING → text `"it repeated another campsite already on the app"`, label `"Repeated listing"`
- NOT_ALLOWED → text `"it offers something the app does not allow"`, label `"Not allowed on the app"`
- OUTDATED_LISTING → text `"its details no longer hold"`, label `"Out of date"`
- INCOMPLETE_LISTING → text `"it was never complete enough to book"`, label `"Never complete"`
Both are top-level functions (import as `com.example.campbnb.models.policyReasonText` etc.).

## RemovalReason — the vocabulary an admin picks when deleting a whole record

```kotlin
enum class RemovalReason(val label: String) {
    INAPPROPRIATE_CONTENT("Inappropriate content"),
    HARASSMENT("Harassment or abuse"),
    SPAM_OR_FAKE("Spam or fake information"),
    FRAUD("Fraud or scam"),
    OTHER("Other policy violation")
}
```

A separate vocabulary from `PolicyReason`: `PolicyReason` is what the app's own policy acts
on (a listing edited out of someone else's record, `controller.md`'s `removeCampsite`/
`removeTag`); `RemovalReason` is what an admin names when the whole record is deleted
(`deleteProfile`, `deleteCampsite`) and is what a reason picker shows. The `label` is the
only text: the same words appear in the picker and in the affected user's notice
(`controller.md` appends ` Reason: <label>.`). The reason is OPTIONAL for a deletion — with
`null` the notice simply says the record was removed for violating the app policy. The
wording is a placeholder until further implementation.

## Notification log — grouping saved records into log lines

From `NotificationLogModel.kt` (a model area, not a class — data + pure functions):

```kotlin
data class NotificationLogGroup(logId, senderId: String, recipientIds: List<String>,
    sentAtLabel, title, message, routeText, campsiteName, notificationId: String)
data class NotificationLogLine(lineKey, logId, text: String, style: LogLineStyle)
fun notificationLogKeyOf(notification: Notification): String
fun notificationLogGroupsFor(notifications: List<Notification>): List<NotificationLogGroup>
fun notificationLogLinesFor(logs, openLogIds: Set<String>,
    showDbIds: Boolean = true, showOpens: Boolean = true,
    profileLabel: (String) -> String): List<NotificationLogLine>
```
- Group key joins the broadcast-describing fields, NOT the per-receiver ones:
  `"<senderId>_<type.name>_<title>_<message>_<lotteryId>_<reservationId>_<campsiteName>"`.
- `notificationLogGroupsFor`: groups records by that key; entry = first record's fields,
  receivers = distinct `recipientId`s IN FIRST-SEEN ORDER, `sentAtLabel` from the FIRST
  non-null `sentAt` (none → the literal `"no saved timestamp"`, else format
  `"yyyy-MM-dd HH:mm"` US locale), `routeText` via `NotificationRoutes.routeFor` (its package),
  `campsiteName` = the first record's OWN copied place name, and `notificationId` = the
  first-seen record's `id` — the generated Firestore document key, the raw handle an admin
  looks the entry up in the collection by (records of one broadcast differ only per
  receiver, so any of their keys resolves to the same raw field values).
  Entry order = input order (the CALLER sorts newest-first; this function does not sort).
- `summaryLineOf` (collapsed bar text): `"sent by <senderId resolved through the caller's profileLabel; an empty senderId draws \"the system\">  -  <n> recipient(s)  -  <sentAtLabel>  -  opens <entry campsiteName when it is non-blank, ELSE the routeText>  -  DB ID <notificationId>"` — two spaces around the `-` separators. The bar NAMES both ends: the sender is resolved like every other reference, and the place a notice opens is drawn from the record's OWN copied name (generators copy the campsite name, falling back to the literal `"the campsite"`), so no route reference leaks; records that copied no name keep their plain section route, which carries no reference either. The `opens …` and `DB ID …` segments are the admin's debug view's and appear ONLY while `showOpens`/`showDbIds` are true: the `opens` half names where a notice the viewer SENT opens on the other end, which is not something a viewer listing their own correspondence has a use for, and the `DB ID` is the Notification UUID an admin looks the entry up in the database by to read raw field values. A viewer who may see neither gets a bar that ends at the notice's own time. `showDbIds` and `showOpens` sit BEFORE `profileLabel` in the parameter list so a caller that hands the resolver as a trailing lambda keeps working.
- `notificationLogLinesFor`: a CLOSED entry yields only its bar (`"<summary> - tap to open"`,
  style DROPDOWN, key = logId); an OPEN one yields bar (`"... - open"`) then one line per
  receiver (`profileLabel(receiver)`, key `"<logId>#receiver#<receiver>"`, style RECIPIENT),
  then NOTICE_TITLE (`group.title`) and NOTICE_BODY (`group.message`) with keys
  `"<logId>#notice#title"` / `"<logId>#notice#body"`. Unknown openLogIds change nothing;
  an entry with no receivers adds no receiver lines; entry order is preserved.
- All private helpers (`sentAtOf`, `describeSavedAt`, `summaryLineOf`, `logLinesOf`) are
  observable only through the exported functions.

## Pure helpers

`fun sentNotificationsFor(records: List<Notification>, senderId: String): List<Notification>` —
a BLANK senderId matches nothing (empty list); otherwise keeps exactly the records whose
`senderId` equals, IN INPUT ORDER (a newest-first log relies on the caller's order;
system-created records with empty senderId belong to no sender).

## SearchFilters — browse filters and what "set" means

```kotlin
data class SearchFilters(location: String = "", startDate: String = "", endDate: String = "", guests: Int? = null)
fun activeCount(): Int   // counts location (non-blank), startDate (non-empty), guests (non-null) — endDate is NOT counted
```
- Empty text / null number is "no filter" for that field; the default lets every campsite
  through. (The matching itself lives in the screens; see `ui.md` for how these apply.)

## Display data and placeholders

- `data class BookingCardData(id, lotteryId: String, lotteryEntryId = "", campsiteId = "",
  campsiteNames: List<String>, status: String, startDate = "", endDate = "", guests = 0,
  canSelectDates = false, maxBookingDays = 1)` —
  NOT Identifiable, pure display data (bookings screen). `status` is the display half of which
  tab a card belongs to (`"Confirmed"`/`"Pending"`/`"Past"`, main's three-way split); `canSelectDates`
  is what the PAST tab's cards set false, and `maxBookingDays` is the range a card may offer.
- `Location`, `NotificationModel`, `Reservation` (marked `// DELETE`) are empty
  placeholder classes — no behavior; tests do not stand them up. (`Image.kt` was deleted
  upstream: a picture is stored as text inside the record that owns it, and what the
  admin browses is `UploadedImage` below.)

## UploadedImage — what the admin browses and removes (US 03.06.01, US 03.03.01)

`models/UploadedImage.kt` — a VIEW over saved campsites and users; nothing here is
written to the database.

- `enum class ImageKind(val label: String)`: `CAMPSITE("Campsite")` (the picture an
  owner gave a campsite, US 02.01.02) and `PROFILE("Profile")` (the picture an entrant
  gave their profile, US 01.08.02). The label is what the admin's screens show.
- `class UploadedImage(kind: ImageKind, sourceId: String, title: String, image: String)`
  — one uploaded picture. `sourceId` is the id of the campsite or user the picture
  belongs to (the admin's removal is addressed to it); `title` is that owner's display
  name; `image` is the picture as stored Base64 text, never blank. `val key: String`
  is `kind.name + "_" + sourceId` — a key no other picture shares, for lists and test
  tags.
- `fun uploadedImagesFor(campsites: List<Campsite>, users: List<User>): List<UploadedImage>`
  — every uploaded picture: campsites first, then profiles, each group ordered by name
  case-insensitively; records with no picture are left out; a blank display name reads
  as `"(no name)"`.

## Standing models up in tests

- Entities/feature functions are constructible and directly testable — no fakes needed for
  pure logic (statusAt boundaries, isValid rules, quoting, payload round-trips, grouping).
- `private set` fields are READABLE from test code; to change them, call the setters.
- Observable models: a `ViewObserver` can be stood up as an in-file fake implementing
  `update(model)`; add it with `addView`, call a setter, assert it was called and then
  assert the model's new field state. `addView` dedup is itself an assertable contract.
- `createdAt` is now-at-construction: never assert an exact value; assert monotonic
  relations if needed.
