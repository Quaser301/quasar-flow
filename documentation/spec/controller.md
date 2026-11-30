# controller — the single control point per feature

Spec file for the `com.example.campbnb.controller` package
(`CampBNB/app/src/main/java/com/example/campbnb/controller/`).

Every screen talks to exactly one controller; every controller decides and orchestrates,
reaching data only through the seams of `data.md` and reporting events only through
`NotificationController`. The records it builds are the `Notification`/`NotificationIntent`
types of `models.md`.

Written against branch `wyatt-us-01.05.02` (tip `c985351` plus working tree), 2026-11-22.

## Shared shape — controllers are not seams

- Every controller here is a plain `class`: NOT subclassable and NOT replaceable by a fake.
  A test constructs the REAL controller over fakes of its seam-typed constructor
  parameters (`MessageRepository`, `NotificationRepository`, `CampsiteRepository`,
  `LotteryRepository`, `UserRepository` — see "Standing them up").
- Async work answers through `onSuccess`/`onFailure`/`onDone`/`onComplete` continuations
  exactly as `data.md`'s shared contract says; guard clauses answer `onFailure` and
  `return` before any store is touched.
- Status strings in the rules below are EXACT: the model's `statusMessage` is the user-
  visible channel, and tests assert these strings. Error strings built from a lookup
  append `" " + error.message` to the stated prefix — assert the prefix, not the whole.
- Several constructor parameters carry defaults that turn a feature off; tests may
  override them with named arguments instead.

## Adapters and fun interfaces (small files first)

```kotlin
// NotificationController.kt
fun interface OptOutChecker {
    fun filterAllowed(userIds: List<String>, onResult: (List<String>) -> Unit)
    companion object { val AllowAll = OptOutChecker { ids, done -> done(ids) } }
}
// MessageNotificationAdapter.kt
fun interface NewMessageNotifier {
    fun messageSent(message: Message, campsiteName: String)
}
```

`UserController` IMPLEMENTS `OptOutChecker` (so it can serve as NotificationController's
opt-out checker); a test fake is built directly: `OptOutChecker { ids, done ->
done(ids.filter { ... }) }`. Fun interfaces are constructed from a lambda, not subclassed.

`MessageNotificationAdapter(private val notifications: NotificationController) :
NewMessageNotifier` — `messageSent(message, campsiteName)` forwards
`notifications.notify(NotificationIntent.MessageArrived(message, campsiteName))` and
nothing else.

```kotlin
// Conversation.kt — data in the controller package, not a controller
data class Conversation(reservationId: String, otherUserId = "", campsiteId = "",
    ownerId = "", entrantId = "", lastText = "", lastSentAtSeconds: Long? = null,
    unreadCount: Int = 0)
val hasBothParticipants: Boolean   // ownerId AND entrantId both non-blank

object Conversations {
    fun group(userId: String, all: List<Message>): List<Conversation>
    fun thread(userId: String, reservationId: String, all: List<Message>): List<Message>
}
```

- Internal sort key: `sentAt.seconds * 1000 + nanoseconds / 1_000_000`; a message with NO
  stamp gets `Long.MAX_VALUE` (so it sorts FIRST among newest).
- `group`: keep messages where `userId in participantIds`; one `Conversation` per
  `reservationId`: `otherUserId` = the newest message's other side (if newest sender is
  the user, its recipient, else its sender); `lastText`/`lastSentAtSeconds` from the
  newest message; `unreadCount` = messages whose `recipientId == userId` and `status
  == UNREAD`. Chats ordered NEWEST FIRST by the newest message's key.
- `thread`: that chat's messages for that user, oldest first by the same key.

## NotificationController — events become records

```kotlin
class NotificationController(private val repo: NotificationRepository,
    private val optOutChecker: OptOutChecker = OptOutChecker.AllowAll)
fun notify(intent: NotificationIntent, onDone: (Result<Int>) -> Unit = {})
fun sendNotice(recipientId, title, message,
    actorId: String = "", onDone: (Result<Unit>) -> Unit = {})
fun listen(userId, onUpdate: (NotificationUpdate) -> Unit, onError: (Exception) -> Unit): (() -> Unit)
fun readAll(onSuccess: (List<Notification>) -> Unit, onFailure: (Exception) -> Unit)
fun markRead(notificationId: String, onDone: (Result<Unit>) -> Unit = {})
companion: fun sortNewestFirst(list): List<Notification>  // sentAt.seconds desc, null → Long.MAX_VALUE (unstamped first)
```

`notify` steps, in order:
1. A `LotteryDrawn` with blank `lotteryId` → `Result.failure(IllegalArgumentException("lotteryId is required"))`, nothing stored.
2. Compute the audience (`recipientsOf` below); after dropping blanks and folding
   duplicates it is empty → `Result.success(0)`.
3. Ask `optOutChecker.filterAllowed(recipients)`; then build ONE record for EVERY
   recipient — the allowed list only sets the record's `pushAllowed` flag, it never
   suppresses a record. An opt-out (and a failing check, which allows nobody) still
   stores the records; it only forbids pushing.
4. `repo.run(NotificationCommand.Save(records, …))` and
   `onDone(the save result mapped to records.size)` — success carries how many records
   were HANDED to the store.

Audience — exact per intent (`recipientsOf`, then blank-drop + distinct):

| intent | told |
| --- | --- |
| ReservationConfirmed | BOTH `reservation.ownerId` and `reservation.entrantId` (same person twice → told once) |
| ReservationCancelled | only the `ownerId` (the cause was the entrant) |
| ReservationRejected | only the `entrantId` (the cause was the owner) |
| MessageArrived | only `message.recipientId` |
| LotteryDrawn | `winnerIds` + `loserIds` minus any name also in winners (an entrant in both lists is told only they won) |
| LotteryInvited | `lottery.invitedOwnerIds` minus `lottery.ownerId` (the selecting owner is the cause, never told) |
| CampsitePolicyRemoved / CampsiteAttributeRemoved | only `campsite.ownerId` (the admin actor is the cause) |

Record wording — exact per family (`recordFor`; a family not listed for a type throws
`IllegalArgumentException`):

- Reservation records (`type` ∈ CONFIRMATION/CANCELLATION/REJECTION):
  - CONFIRMATION: title `Reservation confirmed for the campsite`, body `Your reservation has been confirmed.`
  - CANCELLATION: title `Reservation cancelled for the campsite`, body `The reservation has been cancelled.`
  - REJECTION: title `Reservation rejected for the campsite`, body `The reservation request has been rejected.`
  - `senderId` (the cause): the `ownerId` for REJECTION, the `entrantId` otherwise.
  - `reservationId = reservation.lotteryEntryId`; the campsite is NOT named (a
    ReservationModel carries only its id — the wording says "the campsite"); id stays the
    fresh UUID.
- MessageArrived → `type = MESSAGE`: title `New message about <place>` where `<place>` is
  the campsite name or, when blank, `the campsite`; body: first 100 chars of `message.content`
  as preview — blank preview → `You received a new message. Open CampBNB to read it.`,
  otherwise `You received a new message: <preview>`; `senderId = message.senderId`;
  carries `reservationId = message.reservationId` and `campsiteName = <place>`.
- LotteryDrawn per recipient: `type = WIN` iff the recipient is in `winnerIds` else `LOSE`;
  - WIN title `You won the lottery for <place>!`, body `Congratulations! You were selected in the draw for <place>. Action needed: open the app and choose your dates before the booking window closes.`
  - LOSE title `Lottery result for <place>`, body `Unfortunately you were not selected in the draw this time.Thank you for entering` (NOTE: no space between the two parts — that is the literal string).
  - UNATTRIBUTED (`senderId` stays empty — a draw has no single cause), `lotteryId` set,
    `campsiteName = <place>`, and the record's ID is forced deterministic:
    `"<lotteryId>_<userId>_<WIN|LOSE>"` — drawing the same lottery twice over one entrant
    stores one record, not a copy.
- LotteryInvited → `type = INVITE`, recipient = one invited owner: `<places>` is
  `the campsite` for 0 campsites, `one campsite` for 1, else `<count> campsites`;
  title `You were invited to a lottery for <places>`; body verbatim
  `You have been invited to join a campsite lottery. Open CampBNB to see the lottery and its campsites. If you accept, you can add your own campsites to it.`;
  `senderId = lottery.ownerId`, `lotteryId = lottery.id`; ID forced
  `"<lottery.id>_<recipientId>_INVITE"`.
- Policy notices (`type = OWNER_NOTICE` — deliberately NOT a new type; the channel reuses
  the owner-notice category): `<place>` = `campsite.campName` or `the campsite` when blank.
  - Whole listing (removedAttribute blank): title `Your campsite was removed`;
    body `Your campsite <place> was removed from the app because <policyReasonText(reason)>.`
  - One attribute (a tag or an amenity): title `An attribute was removed from your campsite`;
    body `The attribute <removedAttribute> was removed from your campsite <place> because <policyReasonText(reason)>.`
  - `senderId = actorUserId` (the admin), `campsiteName = <place>`.

`sendNotice` is the one entry point for an event that has NO `NotificationIntent` of its own
— an admin deleting a whole record names a title and a body directly rather than adding a
type to the event vocabulary. Blank `recipientId` → `Result.failure(IllegalArgumentException("recipientId is required"))`,
nothing stored. Otherwise `filterAllowed` over the single recipient, then ONE record
`type = OWNER_NOTICE`, `pushAllowed` from the allowed list, saved through `Save`. `onDone`
defaults to ignoring the result, so a notice that failed to store never fails the action that
caused it. `actorId` names the person who caused the notice and becomes the record's `senderId`
— an admin who removed someone else's listing caused it, so the notice sits in that admin's
sent half and in the owner's received half, never in the owner's own sent half. A blank
`actorId` leaves `senderId` blank: the app itself caused it and no person is named.

`listen`: runs `Watch` and returns the stop function the repository hands to
`onListening` — the repository MUST invoke `onListening` synchronously inside `run`
(the provider does); if it never does, `listen` returns a no-op `{}`. A fake store that
will be `listen`ed to must call `onListening`.

`readAll` passes `Read` straight through (one read, never followed — the debug log's own
rule); `markRead` passes `MarkRead` through.

## AdminController — admin removals, and policy actions over someone else's listing

```kotlin
class AdminController(private val userController: UserController,
    private val userRepo: UserRepository,
    private val campsiteRepo: CampsiteRepository,
    private val lotteryRepo: LotteryRepository,
    private val notifier: NotificationController,
    private val removalRepo: CampsiteRemovalRepository)
fun removeCampsite(campsite, reason: PolicyReason, actorUserId, onDone: (Boolean) -> Unit = {})
fun removeAttribute(campsite, attribute: String, reason: PolicyReason, actorUserId, onDone: (Boolean) -> Unit = {})
fun deleteProfile(userId, reason: RemovalReason?, onDone: (Boolean, String) -> Unit)
fun deleteCampsite(campsiteId, reason: RemovalReason?, onDone: (Boolean, String) -> Unit)
fun removeImage(kind: ImageKind, sourceId: String, reason: RemovalReason?, onDone: (Boolean, String) -> Unit)
fun removeOwner(userId, reason: RemovalReason?, onDone: (Boolean, String) -> Unit)
```

One class carries both kinds of admin action. The policy actions (`removeCampsite`,
`removeAttribute`) name an app-policy `PolicyReason` and tell the listing's own creator; they do
NOT ask `isAdmin()` — the graph that offers them has already established the role. The
removals (`deleteProfile`, `deleteCampsite`) are the whole-record deletions: each one DOES
ask `userController.isAdmin()` first, names an optional `RemovalReason` (see `models.md`),
and answers through `onDone` with a message the screen can show. The clean-up half those
removals reach (`removalRepo`) is the app seam's own `CampsiteRemovalRepository` — the
constructor takes no default, so nothing outside the seam can open a copy of its own.

- `removeCampsite`: deletes at `campsite.id`. Store failure → `onDone(false)` and NO
  notice (an action that did not happen is never announced). Success → tell the
  `CampsitePolicyRemoved` event, THEN `onDone(true)`; a notice failure does not undo the
  action (`notify`'s own `onDone` is omitted here).
- `removeAttribute`: `attribute` in NEITHER `campsite.tags` NOR `campsite.campAmenities` →
  `onDone(false)`, nothing written (a blank attribute on a listing that carries neither is the
  same refusal). Otherwise a rebuilt `Campsite` equal in every field except the ONE half the
  chosen word lives in — `tags` minus that word when it was a tag, `campAmenities` minus it
  when it was an amenity (filtering both halves is the same effect: a word only ever drops
  from the list that held it), with `kept.id = campsite.id` explicitly
  carried — same record, one attribute fewer; an edit must not open a second listing. Save
  failure → false. Success → the `CampsiteAttributeRemoved` event carries the ORIGINAL campsite
  (the notice describes what happened to it), then true.
- `deleteProfile`: refused (nothing written, message names why) when `!isAdmin()`
  (`Only an admin can delete profiles`), `userId` blank (`No profile selected`), `userId` is
  the signed-in user (`You cannot delete your own profile here`), the profile is gone
  (`That profile no longer exists`), or it holds `Role.ADMIN` (`Admin profiles cannot be
  deleted`). The profile is read fresh with `findByDeviceId`, not from the list on screen.
  Otherwise its data is removed FIRST (ratings by user, then waiting-list entries, then its
  active reservations cancelled) and only then the profile itself (`userRepo.delete`); a data
  failure keeps the profile so the admin can retry (`Could not remove this profile's data, so
  it was not deleted`). Success → notice to the removed user (`Your profile was removed`,
  body from `removalText`: `An admin removed your profile for violating the app policy.` plus
  ` Reason: <label>.` when a reason was given), then `loadAllUsers()` so the admin's list
  refreshes, then `onDone(true, "Profile deleted")`.
- `deleteCampsite`: refused when `!isAdmin()` (`Only an admin can delete campsites`), `campsiteId`
  blank (`No campsite selected`), or the campsite is gone (`That campsite no longer exists`) —
  read fresh with `getById`, which is also where the owner comes from for the notice. The
  deletion runs in steps and stops at the FIRST failure, leaving the campsite in place: ratings
  of the campsite → active reservations cancelled (each entrant gets a queued
  `Your reservation was cancelled` notice) → every lottery that includes the campsite
  (a lottery for this campsite alone is deleted with its waiting list, and each entry holder is
  queued a `Your lottery entry was removed` notice; a multi-campsite lottery only loses this
  id) → the campsite itself. Only then are the queued notices sent, so a deletion that failed
  tells nobody. Owner's notice: `Your campsite was removed`, body `An admin removed your
  campsite "<name>" for violating the app policy.` plus the reason as above. Then
  `onDone(true, "Campsite deleted")`.
- `removeImage` (US 03.03.01): refused (`onDone(false, …)`, nothing written) when `!isAdmin()`
  (`Only an admin can remove images`), `sourceId` blank (`No image selected`), the owning
  record is gone (`That campsite no longer exists` / `That profile no longer exists`), or its
  picture is already blank (`That image was already removed`). The owner is read FRESH —
  a campsite through `getById` (which is also where the uploader comes from), a profile
  through `findByDeviceId`. Otherwise only the picture field is cleared (`saveCampsiteImage`
  / `saveProfileImage` with `""` — nothing else on the record is touched), and on success the
  UPLOADER is notified: `Your campsite image was removed` / `Your profile picture was removed`,
  body from `imageRemovalText`: `An admin removed the image of your campsite "<name>"` /
  `An admin removed your profile picture` + ` for violating the app policy.` plus
  ` Reason: <label>.` when a reason was given. A profile removal then `loadAllUsers()` so the
  admin's list refreshes. Success → `onDone(true, "Image removed")`; a store failure →
  `Could not remove the image`.
- `removeOwner` (US 03.03.01, the owner cascade): refused (`onDone(false, …)`, nothing
  written) when `!isAdmin()` (`Only an admin can remove campsite owners`), `userId` blank
  (`No profile selected`), `userId` is the signed-in user (`You cannot delete your own
  profile here`), NO reason was given (`Pick the app policy that was violated first` — a
  reason is REQUIRED here, unlike `deleteProfile`), the profile is gone (`That profile no
  longer exists`), it holds `Role.ADMIN` (`Admin profiles cannot be deleted`), or it is not
  an owner (`That profile is not a campsite owner`) — read fresh with `findByDeviceId`.
  Otherwise the owner's WHOLE footprint is removed, in this order: first every lottery the
  owner owns (each with its waiting list; every entry holder AND every already-drawn winner,
  each once, is queued a `Your lottery entry was removed` notice — body `The lottery for
  <names> was cancelled because the campsite owner was removed. Your entry or selection in
  it no longer applies.`; `<names>` joins the lottery's known campsite names, or `a campsite`
  when none are known here), then each of the owner's campsites through the same stepped
  deletion `deleteCampsite` runs (ratings → reservations → lotteries → the campsite), then
  the profile's own entrant data (ratings by user → waiting-list entries → active
  reservations cancelled), then the profile itself. Any step failing stops the whole thing
  (`Could not remove this owner's campsites and lotteries, so the profile was not deleted`
  / `Could not remove this profile's data, so it was not deleted`) and the profile stays.
  Success → ONE notice to the removed owner (`Your profile was removed`, body from
  `removalText`: the profile text PLUS ` Your campsites and lotteries were removed too.`
  plus the reason when given — the owner is told once, so their campsites' own notices are
  suppressed, `notifyOwner = false`), then `loadAllUsers()`, then `onDone(true,
  "Profile deleted")`.

## CampsiteController — browse, details, ratings, registering, QR codes

```kotlin
class CampsiteController(private val model: CampsiteModel, private val repo: CampsiteRepository)
```
Reads/filters operate on `model.allCampsites` — the controller never re-reads the store
except where stated. All model writes go through the setters specified in `viewModels.md`
(and `models.md` for `CampsiteModel`'s state).

- `loadAll()` / `loadRatings()`: whole store into the model; a store failure sets
  `Could not load campsites: <msg>` / `Could not load ratings: <msg>`.
- `loadStays(userId)`: blank `userId` → NOTHING happens (no read, no message). Otherwise
  `repo.getStayedCampsiteIds(userId)` → `model.setStayedCampsites(ids)`; a store failure sets
  `Could not check your stays: <msg>`. This is the stay gate's read (US 01.13.01, 01.13.02) —
  the rule of which stays count lives once in models.md's `hasCompletedStay`, and the gate
  itself (`CampsiteModel.hasStayed`) is read by nothing yet (models.md says so).
- `search(query, filters: SearchFilters)`: keep a campsite only if ALL of:
  - text: blank `query` (after trim) matches everything; otherwise it is
    `contains(ignoreCase)` in `campName` OR `campLoc` OR ANY tag.
  - location filter: blank matches; else `campLoc.contains(trimmed, ignoreCase)`.
  - guests: `null` matches; else `maxOccupancy >= guests`.
  - dates: empty `startDate` matches everything; empty `endDate` counts as `startDate`
    (a single date); a campsite with either availability bound empty matches NO date
    range; the whole requested range must sit inside `availableStartDate..availableEndDate`
    (TEXT comparison, correct for ISO), and no `blockedDates` entry may fall inside the
    range. Then `setVisibleCampsites(results)`.
- Legacy overload `search(query, guests)` delegates with `SearchFilters(guests = guests)`.
- `loadAndSearch(query, filters = SearchFilters())`: `getAll` → setCampsites → search, then `loadRatings`.
- `selectCampsite(campsiteId)`: the LAST match in `allCampsites` by id (or null →
  deselect). `loadAndSelect(campsiteId)`: getAll + setCampsites + select + `loadRatings`.
- `saveRating(campsiteId, userId, stars)`: blank userId → `Please sign in before rating`;
  `stars < 1 || stars > 5` → `Rating must be between 1 and 5 stars` (guard first, no store
  call either way). Else `Rating(campsiteId, userId, stars)` through `saveRating`; success
  ALSO replaces the same user's old rating inside the model list (drop entries with the
  same rating id, add the new one — the model must not show two) and says
  `Thanks for rating!`; failure says `Could not save your rating`.
- `registerCampsite(campsite, ownerId, onComplete: (Boolean))`: blank owner →
  `Please log in to register a campsite` + false. A NEW Campsite is built copying name/loc/
  desc/amenities/geo/img/maxOccupancy/tags/cancelPolicy/price from the argument but with
  `ownerId` from the argument and WITHOUT the availability fields (the argument's
  `availableStartDate/EndDate/blockedDates` are NOT carried — defaults apply) and with a
  fresh id. Success → `Campsite registered successfully` + true; failure → `Failed to register campsite` + false.
- `updateCampsite(campsite, ownerId, onComplete: (Boolean))`: blank `ownerId` or blank
  `campsite.id` → `Invalid owner or campsite` + false. Then `getAll`: no document with that
  id, or its `ownerId != ownerId` → `You cannot update this campsite` + false; asking with
  a DIFFERENT `campsite.ownerId` than the stored one → `Campsite owner cannot be changed` +
  false. Otherwise an update copy: every field from the argument (including availability)
  but `ownerId` and `id` from the EXISTING record. Store-read failure →
  `Could not verify campsite owner` + false; save result → `Campsite updated successfully`
  true / `Failed to update campsite` false.
- `loadOwnerCampsites(ownerId)`: `getByOwner` → `setOwnedCampsites`; failure goes to the
  model's `listReadFailure` (NOT `statusMessage` — see models.md) with the prefix
  `Could not load your campsites: `.
- `makeQrCode(campsiteId, onPayload: (String) -> Unit = {})`: blank id →
  `Please pick a campsite to make a code for`; the store must contain that id (only
  registered campsites get codes): missing → `That campsite is not registered yet`; present →
  `QR code made for that campsite` and `onPayload(QRCode(campsiteId).payload())`
  (text from `models.md`'s QRCode contract); failure prefix `Could not make the QR code: `.
- `scanQr(payload, onOpened: (Campsite), onUnreadable: (String))` — there is no clock and
  no expired arm: a code carries no expiry, so it works at every time (models.md).
  - undecodable text → `That text is not CampBNB code text` + `onUnreadable(payload)`;
  - otherwise `getAll`: no campsite named by `code.campsiteId` → `No campsite matches that
    code` + `onUnreadable(payload)`; found → model setCampsites + select it and `onOpened(named.first())`.
  Exactly one of the two callbacks runs — except when the store read fails, where only
  the status message says `Could not open that campsite: <msg>`.

## LotteryController — entries, waitlists, invitations

```kotlin
class LotteryController(private val model: LotteryModel, private val repo: LotteryRepository,
    private val lotteries: QueryEngine<Lottery>, private val notifications: NotificationController,
    private val clock: () -> Long = System::currentTimeMillis)   // clock is an injected time seam
```

- `checkIfWon(lotteryId, entrantId, campsiteId, onSuccess: (Boolean), onFailure)`:
  true ONLY when the document exists AND `drawn` AND `campsiteId in campsiteIds` AND
  `entrantId in winnerIds`; absent/undrawn answers FALSE, not an error.
- `isBookingOpen(lotteryId, onSuccess: (Boolean), onFailure)`: true only when it exists,
  `drawn`, and `bookingStart <= clock() <= bookingEnd` (BOTH ends inclusive). This `drawn` gate
  is what keeps a winner from booking before there is a winner — the dates no longer do it, since
  a lottery may open its booking period ON the day registration ends (`models.md`).
- `hasUndrawnLotteryFor(campsiteIds, excludingId = "", onResult: (Boolean) -> Unit = {})` (the
  duplicate-lottery guard the create form asks): `getAllLotteries` → true when any document that
  is NOT `drawn`, is not `excludingId`, and covers one of `campsiteIds`; empty `campsiteIds` →
  false WITHOUT reading. A campsite holds one lottery at a time, so a second undrawn one over it
  would leave `loadEntrantStatus` below choosing between two pools the entrant cannot tell apart;
  a DRAWN lottery has finished its entries and leaves the campsite free. `excludingId` is the
  lottery an edit is standing on, so an edit is never blocked by itself. A read that FAILS answers
  false — the form must not refuse a lottery on records it never got.
- `loadEntrantStatus(campsiteId, userId)`: `getAllLotteries` → FIRST lottery in the list
  covering the campsite with registration open (the list's order is Firestore's, UNSPECIFIED —
  with the guard above two such lotteries can no longer be made, but ones already on file stay
  indistinguishable); none → `setEntrantStatus(null, false, 0)`;
  found → `loadWaitlist`. Failure message `Could not load lotteries: <msg>`.
  Registration open = NOT `drawn` AND `statusAt(clock()) == OPEN` (`models.md`'s boundaries).
- `join(lottery, userId)`, all reported through `model.statusMessage`: blank userId →
  `Please sign in before joining a lottery`; registration not open → `Registration is
  closed`; already on the list (`entry.userId == userId` over `getEntries`) → `You are
  already on the waiting list`; full (`waitlistCapacity != null && size >= capacity`;
  null capacity is UNLIMITED) → `The waiting list is full`; else `addEntry(WaitingListEntry(lottery.id, userId, now))` —
  success `You joined the waiting list` and refreshes entrant state via `loadWaitlist`;
  failure `Could not join the waiting list`; the entries read failing → `Could not join: <msg>`.
- `leave(lottery, userId)`: blank → `Please sign in before leaving a lottery`; `removeEntry`;
  success → `You left the waiting list` + refresh; failure → `Could not leave the waiting list`.
- `loadWaitlist` after any membership change: `setEntrantStatus(lottery, onList, entries.size)`
  — the model shows the live count.
- `loadOwnerLotteries(ownerId)`: every lottery filtered by `Lottery.visibleTo(ownerId)` into
  the model (created BY or joined BY — the boundary filters, since one query cannot say it).
  A failed read leaves the list untouched and names itself in the model's `listReadFailure`
  (NOT `statusMessage`) with the prefix `Could not load lotteries: `, which is what the
  owner's list screen draws; `loadEntrantStatus`'s failure above still reports through
  `statusMessage`, since the entrant's join card draws that one.
- `deleteLottery(lottery, onDone: (Boolean) -> Unit = {})` (US 02.04.08): an owner's lotteries
  view otherwise keeps collecting lotteries whose booking window has already passed, and such a
  lottery can no longer be joined, edited or drawn, so it is only clutter. NOT CLOSED at
  `clock()` → status message `This lottery is not finished yet` + `onDone(false)` and NOTHING is
  asked of the records (an open lottery still holds its entrants' places, and one whose booking
  window is still ahead still has reservations to make — deleting either would silently drop work
  the user is doing). CLOSED → `LotteryRepository.deleteLottery(lottery.id)`; on success the
  lottery is taken out of the model's list as well as out of the records — which is what answers
  the card the owner pressed on with the card simply gone, the only visible feedback (no lottery
  screen renders a status message) — and `onDone(true)`; on failure the status message is
  `Could not delete the lottery: <msg>` and the list is untouched.
- `saveLottery(lottery, onSuccess: (), onFailure)`: save; ONLY on success report
  `NotificationIntent.LotteryInvited(lottery)` then `onSuccess()` — a failed save reports
  nothing. Re-saving an updated lottery re-reports invitations; the records' deterministic
  ids keep one record per invited owner.
- `acceptInvitation(lottery, userId, onSuccess: () -> Unit = {}, onFailure: (Exception) -> Unit = {})`
  — callbacks default to no-ops, so model-state-only tests work. Refusals BOTH set the status
  message AND fail the callback (exactly one path runs, including refusals, so a caller's
  next step waits for the store): blank userId → `Please sign in before accepting an
  invitation` + `IllegalArgumentException(same)`; `userId` not in `invitedOwnerIds` →
  `This lottery does not invite you` + `IllegalArgumentException(same)`. Otherwise save
  `lottery.withInvitationAcceptedBy(userId)` (`models.md`: moves invited→joining, parameters
  untouched, id preserved); success → `You joined this lottery` + `onSuccess()`; failure →
  `Could not join the lottery: <msg>` + `onFailure(error)`.
- `saveCampsitesEditedBy(editorId, lottery, selectedCampsiteIds, onSuccess, onFailure)`:
  loads the editor's OWN campsites (read failure → `onFailure`); any selected id that is
  neither the editor's own nor already on the lottery →
  `IllegalArgumentException("Only your own campsites can be chosen for a lottery")` — an
  editor may ADD their own campsites and may KEEP one the lottery already covers, but
  naming a campsite that is neither is adding someone else's, which is not the editor's to
  do. What the editor may take OUT: their own campsites always, and for the lottery's
  PRIMARY owner (`editorId == lottery.ownerId`) every campsite the lottery covers — the
  primary owner owns the whole booking, so they may take an invited owner's campsite out
  as well (US 02.08.02, and the invited owner's half of it is what the owners reported as
  "I cannot remove my own campsite"). The new list = the lottery's campsites the editor has
  NO say about, plus the selection, deduplicated — so an unchecked campsite of the editor's
  own is taken out and every other owner's stays. Empty result →
  `IllegalArgumentException("A lottery must cover at least one campsite")` (the primary
  owner may remove any campsite as long as one remains); otherwise save
  `lottery.withCampsiteIds(that list)` (only the campsite field changes — `models.md`).
- `forceCloseLottery(lottery, nameOfCampsite: (String) -> String = { _ -> "the campsite" },
  onLotteryUpdated: (Lottery) -> Unit = {}, onDone: (Boolean) -> Unit = {})`:
  force-close and draw NOW (feature 1). Read the entrant list for the id (read failure →
  status message + `onDone(false)`, nothing drawn); the draw = up to `numberOfWinners` of
  the DISTINCT entrant userIds in arbitrary order; closed =
  `lottery.copy(drawn = true, winnerIds = the draw, registrationStart = min(existing, now),
  registrationEnd = now, bookingStart = maxOf(existing, now + 1), bookingEnd = the LATER of the existing
  end and today's UTC-midnight + 86_399_999)`
  with `now = clock()` (the windows a picker wrote are UTC-midnight based, so "today" is
  taken on that basis too — ui.md; the id is preserved explicitly). main's PR #175 changed the
  booking half of that rewrite: the period the owner chose is KEPT, and only a window that has
  not opened yet is left as chosen — one that already opened, or opens now, is pushed to
  `now + 1`, the millisecond after the draw. A period that has already passed is held open for
  the rest of today, the shortest window a draw can still be booked in. Save closed (failure → status
  message + `onDone(false)`, nothing else runs). A save that worked hands the closed record to
  `onLotteryUpdated` IMMEDIATELY — before any entrant status is rewritten and on EITHER answer
  about those statuses, since the record itself is on file either way; that is what lets the
  screen the owner pressed from show the draw the moment it lands. THEN, before anything is reported, every entrant's
  waiting-list entry is rewritten one at a time (`updateDrawnEntryStatuses`, main's US 02.08.02): a
  winner's entry becomes `LotteryEntryStatus.WON_AWAITING_RESPONSE`, every other entry
  `NOT_SELECTED`, each keeping its own `lotteryId`/`userId`/`joinedAt` and so its deterministic id.
  If any update fails, the status message is `"Lottery was drawn, but some entrant statuses could
  not be updated: " + <msg>` (`"Unknown error"` when the failure names none) and `onDone(false)` —
  the lottery IS drawn and saved, only the entrants' half of it did not land. Only when every entry
  is updated does it notify one `LotteryDrawn(closed.id,
  `closed.campsiteIds.map(nameOfCampsite).joinToString(", ")` — the default names no place
  in the notices' own words rather than echoing a key: the entrants hear the draw, and only
  the admin's debug view reads keys —, winnerIds,
  loserIds = entrants minus winners)`, set the status message
  `"The lottery was closed and drawn"`, and answer `onDone(true)`. The rewritten window is
  exactly what makes `closed.statusAt(closed.bookingStart) == BOOKING` at models.md's boundaries —
  the booking period is open from the millisecond after the draw, so a draw never closes the very
  window it just opened (the earlier `min(existing, now)` pulled a window the owner had chosen in
  the future back to now, which threw away the period the owner picked).
- `toggleEntrantMembership(userId)`: reads `model.entrantLottery`; no open lottery → does
  NOTHING; on the list → `leave`, else `join`.
- `loadOwnerCampsites(ownerId, onResult: (List<Campsite>) -> Unit)` and
  `loadWaitlistEntries(lotteryId, onResult: (List<WaitingListEntry>) -> Unit)`: boundary
  helpers that SWALLOW read failures — a failure delivers the EMPTY list, not an error.
- `loadCampsitesCoveredBy(ownerId, onResult: (List<Campsite>) -> Unit)`: the campsites the
  lotteries that owner may actually SEE cover, however they are OWNED. A lottery names the
  campsites its invited owners own as well as the primary owner's, so a listing that reads
  only one owner's own has no name for the rest and draws the record's key — the UUIDs the
  owners reported. The ids come from the same lotteries `loadOwnerLotteries` reads, filtered
  the same way by `Lottery.visibleTo`, because the names a viewer may see are the names of
  the lotteries that viewer may see; the campsites come from data.md's `getAllCampsites`
  filtered to those ids (the collection is read whole and filtered here, the same shape
  `loadOwnerLotteries` uses, since the ids were collected from a read rather than named by
  the caller). A read that answers with nothing calls `onResult` with the EMPTY list.
- The entrant's OWN side of a draw (main's US 02.08.02, what the bookings flow now hangs off):
  - `getLottery(lotteryId, onSuccess: (Lottery?), onFailure)` — the ONE record behind an id, or
    `null`; a plain `getById`, added so `ReservationController` can read a lottery's booking window
    and `maxBookingDays` without listing every lottery.
  - `loadEntrantEntries(userId, onSuccess, onFailure)` — every waiting-list entry belonging to that
    entrant (`getEntriesByUser`); blank userId → `onFailure(IllegalArgumentException("A valid user ID is required"))`.
  - `checkEntrantAccepted(lotteryId, userId, onSuccess: (Boolean), onFailure)` — true only when the
    entrant has an entry for THAT lottery whose id is `WaitingListEntry.makeId(lotteryId, userId)`
    AND whose `status == ACCEPTED`. The entry id and the lottery id are different keys; both are checked.
  - `acceptLotteryWin(lotteryId, userId, onSuccess: (), onFailure)` — blank either id →
    `IllegalArgumentException("Invalid lottery or user ID")`; the booking window not open →
    `IllegalStateException("The booking window is not open")`; otherwise rewrite the entry to
    `ACCEPTED`. It creates NO reservation — the entrant still selects dates.
  - `declineLotteryWin(lotteryId, userId, onSuccess: (), onFailure)` — the same rewrite to
    `DECLINED`, with NO booking-window check (declining is allowed whenever the window is not).
  - both go through `updateEntrantWinStatus` (private): no such entry →
    `IllegalStateException("Your lottery entry could not be found")`; an entry that is not
    `WON_AWAITING_RESPONSE` → `IllegalStateException("This lottery entry is no longer awaiting a response")`
    — so a win can be answered exactly once; the rewrite keeps `lotteryId`/`userId`/`joinedAt` and
    so the deterministic id; a failed write routes `Exception("Could not update your lottery entry")`
    to `onFailure` when the store names no cause.

## ReservationController — the booking flow

```kotlin
class ReservationController(private val lotteryController: LotteryController,
    private val availability: Availability, private val reservations: ReservationRepository,
    private val notifications: NotificationController)
```

Holds `policiesConfirmed: mutableSetOf<String>` in memory — session state, reset on restart.

Private helpers (main's US 02.08.02 rewrite, which made the date rules checkable): `dateStartMillis(date)`
is models.md's `DateUtils.utcDayStartMillis(date)` — the first millisecond of that UTC day, or
`IllegalArgumentException("Invalid date: $date")` when it will not parse; `isInsideBookingWindow(date, start, end)`
compares those milliseconds against the lottery's own window; `areConsecutive(dates)` parses
and formats through `DateUtils.utcDateFormatter()` (the same UTC-basis formatter, fresh per call) and is
true only when the sorted dates step one day at a
time. The controller owns no date format of its own.

- `checkEligibility(lotteryId, lotteryEntryId, entrantId, campsiteId, onEligible: (), onFailure)`
  (private, reached only via `getAvailableDates`), in order: the entrant has not accepted their own
  win (`lotteryController.checkEntrantAccepted`) OR `lotteryEntryId` is not
  `WaitingListEntry.makeId(lotteryId, entrantId)` →
  `onFailure(IllegalStateException("You must accept your lottery win before selecting dates"))`;
  not a winner for this campsite (`checkIfWon`) →
  `onFailure(IllegalStateException("You did not win this lottery for this campsite"))`; booking not
  open (`isBookingOpen`) → `onFailure(IllegalStateException("Booking period is not open"))`;
  otherwise `onEligible()`. Every lookup error goes straight to `onFailure`.
- `getAvailableDates(lotteryId, lotteryEntryId, entrantId, campsiteId, onSuccess: (Set<String>),
  onFailure)` — NOTE `lotteryId` and `lotteryEntryId` are DIFFERENT things (the lottery, and that
  entrant's entry in it): the entry id is what policies and reservations are keyed by, the lottery
  id is what the window and the win are read from. `getLottery` null →
  `onFailure(NoSuchElementException("Lottery not found"))`; `bookingStart <= 0L` or
  `bookingEnd < bookingStart` → `onFailure(IllegalStateException("This lottery has an invalid booking
  window"))`; then `checkEligibility` → `openDates` (read through `models.md`'s
  `getOpenDatesForLottery`, which already keeps them inside the lottery's booking window and
  out of both the lottery's and the campsite's blocked dates) MINUS `bookedDates`
  (`data.md` getBookedDates). The window is no longer filtered here: main's PR #175 moved that
  rule into the model, so `isInsideBookingWindow` stays defined in this class and is no longer
  called on this path.
- `confirmPolicies(lotteryEntryId)`: records acceptance; no callbacks, no store.
- `createReservation(lotteryId, lotteryEntryId, entrantId, ownerId, campsiteId, dates: Set<String>,
  onSuccess: (ReservationModel), onFailure: (Exception), guests: Int, refundRecorded: Boolean,
  createdAt: Long = System.currentTimeMillis(), rules: Boolean)` — NOTE the parameter order:
  callbacks sit BEFORE the trailing data parameters; call with named arguments. In order, each
  failure goes to `onFailure` and NOTHING else runs:
  1. `lotteryEntryId` not in `policiesConfirmed` → `IllegalStateException("Policies must be confirmed before reserving")`.
  2. `!rules` → `IllegalStateException("You must accept the campsite rules and policies")`.
  3. `dates.isEmpty()` → `IllegalArgumentException("Select at least one date")`.
  4. `getLottery(lotteryId)`: null → `NoSuchElementException("Lottery not found")`;
     `maxBookingDays < 1` → `IllegalStateException("This lottery has an invalid maximum booking length")`.
  5. `availability.getCampsite(campsiteId)`: null → `NoSuchElementException("Campsite not found")`;
     `campsite.ownerId != ownerId` → `SecurityException("The selected owner does not own this campsite")`.
  6. more sorted dates than `lottery.maxBookingDays` →
     `IllegalArgumentException("You can select at most ${lottery.maxBookingDays} consecutive days")`;
     not consecutive (`areConsecutive`) → `IllegalArgumentException("Your reservation dates must be consecutive")`.
  7. `getAvailableDates`: the available set missing ANY requested date →
     `IllegalStateException("One or more selected dates are no longer available")`.
  8. build the model: `dates` = the set SORTED (ISO text order), `startDate` first, `endDate` last,
     status **PENDING** — main's change: a reservation is NOT active when it is made; `data.md`'s
     `activateDueReservations` moves it to ACTIVE once its `startDate` arrives. Then `reservations.save`
     (whose own rules are `data.md`'s: duplicate entry, per-date claim conflicts, rollback). Save
     success → report `ReservationConfirmed(reservation)` THEN `onSuccess(reservation)`; failure → `onFailure`.
- `cancelReservation(reservationId, requesterId, onSuccess: (), onFailure)`: the record is read with
  `getByLotteryEntry` (the id IS the lottery-entry id); absent →
  `NoSuchElementException("No reservation $reservationId")`; `entrantId != requesterId` →
  `SecurityException("Only the entrant can cancel this reservation")`; else `markCancelled`
  → on success report `ReservationCancelled` + `onSuccess()`. `rejectReservation` mirrors it
  against `ownerId` with `SecurityException("Only the campsite owner can reject this reservation")`,
  `markRejected`, `ReservationRejected` — main keeps it as the LEGACY owner rejection ("the current
  owner workflow is read-only for pending reservations"), so it stays callable and tested.
- `listReservations(entrantId, onSuccess, onFailure)` = `getForEntrant`; the owner overload
  `listReservations(campsiteId, filter: ReservationFilter, onSuccess, onFailure)` dispatches
  `enum class ReservationFilter { PENDING, ACTIVE, PAST, CANCELLED }` (public vocabulary in this
  file): PENDING→`getPending`, ACTIVE→`getActive`, PAST→`getPast`, CANCELLED→`getCancelled`
  (orders as `data.md` states).
- `generateReceiptCsv(reservation): String` — a second CSV shape, its OWN contract (do not
  confuse with `models.md`'s reservationCsvText): header line
  `reservationId,campsiteId,entrantId,ownerId,startDate,endDate,nights,status,refundRecorded,generatedOn`
  then ONE row, values joined by commas, EVERY value quoted with inner `"` doubled
  (unlike the model CSV's conditional quoting). `nights` = `dates.size`; `status` = enum
  `.name`; `generatedOn` = device date `yyyy-MM-dd` (US locale). Single `\n` between lines,
  no trailing newline.

`unit-test reach here`: members that touch no store (`confirmPolicies`,
`generateReceiptCsv`) are directly testable — but constructing the controller still
requires standing up `ReservationRepository`/`Availability`, which need real engines; see
"Standing them up".

## UserController — device identity, profile, roles (implements OptOutChecker)

```kotlin
class UserController(private val model: UserModel, private val repo: UserRepository) : OptOutChecker
```

- `identify(deviceId, onFound: (User), onNotFound: (), onError: (String))`: blank deviceId →
  `onError("Could not read this device's id")` (a STRING channel); a found user becomes
  `model.currentUser` before `onFound`; absent → `onNotFound()`; store failure →
  `onError("Could not reach the server: <msg>")`.
- `register(deviceId, name, email, phone = "", onDone: (Boolean))`: `validateProfile` first —
  blank trimmed name → `Please enter a name`; invalid email (below) →
  `Please enter a valid email address`; either sets that status message and `onDone(false)`.
  Else `User(deviceId, trimmed name/email/phone)` — no roles yet.
- `chooseRole(role, onDone: (Boolean))`: no signed-in user → `Please start again` + false;
  ALREADY holding the role → true with no write; `Role.ADMIN` not held →
  `This device is not registered as an admin` + false — chooseRole can NEVER grant ADMIN,
  only re-confirm it; otherwise the role is appended and saved (`Role added` /
  `Could not save your role`).
- `updateProfile(name, email, phone, onDone)` / `setNotificationsEnabled(enabled, onDone)`:
  same guard (`Please start again` when no user), same validation for updateProfile; the
  edits TRIM name/email/phone and save. Success strings: `Profile saved`,
  `Notification setting saved` (failures: `Could not save your profile`,
  `Could not save the setting`).
- `deleteProfile(onDone)`: no user → false, NO status message; delete at `user.id`:
  success → model's currentUser becomes null, `Profile deleted`, true; failure →
  `Could not delete your profile`, false.
- `loadAllUsers()`: whole store into the model; failure `Could not load users: <msg>`.
- `isAdmin(): Boolean` — the signed-in user holds `Role.ADMIN`, false when nobody is signed
  in. Admin features ask here instead of checking roles themselves.
- `currentUserId(): String` — the signed-in user's id, or `""` when nobody is.
- `watchForRemoval(userId, onDeletedBySelf = {}, onRemoved): (() -> Unit)` — watches this
  device's profile through the store's `listenForRemoval` and splits the two ways a profile
  disappears: the user's OWN deletion (`deleteProfile` sets a flag first, which is cleared
  and answers `onDeletedBySelf`) versus an admin's (`onRemoved`). Returns the stop function;
  the app root calls it when the root goes away.
- `filterAllowed(userIds, onResult)` (the OptOutChecker member): the store's `getOptedOut`
  users are blocked; anything NOT opted out is allowed; a read failure allows NOBODY —
  a failure can never push to someone who opted out. Note the pairs of `AllowAll` and the
  empty list are the two ends a test will probe.
- `validateProfile(name, email): String?` is public (see above) and `companion isValidEmail`:
  trimmed; first `@` at index ≥ 1; a `.` searched AFTER the `@` must satisfy
  `at+1 < dot < len−1` — so `a@b.c` passes, `a@.com` and `a@b.` fail.
- every successful save (`saveUser`, private) sets the saved user as `model.currentUser`
  and one of: `Profile created`, `Role added`, `Profile saved`, `Notification setting saved`.

## MessageController — chats and their notifications

```kotlin
class MessageController(private val repo: MessageRepository,
    private val reservationRepository: ReservationRepository,
    private val notifier: NewMessageNotifier? = null,                 // null = notifications off (tests)
    private val campsiteNameLookup: (String, onName: (String) -> Unit) -> Unit =
        { _, onName -> onName("") })                                // default hands a blank name
```

- `sendMessage(reservationId, senderId, content, onDone: (Result<Message)))`: content is
  TRIMMED first; `validate` failure → `Result.failure(IllegalArgumentException(<message>))`
  with exact texts: blank reservation → `Reservation ID is required`; blank sender →
  `Sender ID is required`; empty trimmed text → `Message cannot be empty`; over
  `MAX_LENGTH = 1000` → `Message is too long (max 1000 characters)`. Then look the
  reservation UP by its document key (= lottery entry id): absent →
  `Result.failure(NoSuchElementException("Reservation not found"))`; the recipient is the
  OTHER party (owner→entrant / entrant→owner), a sender who is neither →
  `IllegalArgumentException("Sender is not part of this reservation")` (the SAME words `reply`
  answers for the same thing); the other party blank in the record →
  `IllegalArgumentException("The other person in this chat is unknown")`, since the sender IS
  one of the two but there is nobody to address. The built
  `Message` carries `reservationId = reservation.lotteryEntryId`, both ids, `participantIds
  = [ownerId, entrantId]` in THAT order, the trimmed content, `status = UNREAD`.
- `reply(conversation: Conversation, ...)` is the same without the lookup (the chat already
  knows both people — see `Conversation.hasBothParticipants`).
- Saving: `repo.send`; `onDone` answers the store result mapped to the message; the
  NOTIFIER runs ONLY after a successful save, and its own failure never changes the message
  result. Name lookup → `notifier.messageSent(message, name)` (an adapter instance
  reports `MessageArrived`, and `MessageArrived` tells only `message.recipientId` —
  `controller.md#notificationcontroller`).
- `listenForUser` / `listenForConversation` return the repository's stop function
  (conversation = the reservation-scoped listener); `markMessagesRead` delegates.
- Companion sorts on `sentAt.seconds` with NULL → `0L`: `sortOldestFirst` ASC,
  `sortNewestFirst` DESC (unstamped sort LAST newest-first — NOTE this differs from
  `NotificationController.sortNewestFirst`, which sorts unstamped FIRST; they are different
  members with different null rules).

## Standing controllers up in tests

The reference file is `AdminPolicyTest.kt` — the verified idiom, in `class AdminPolicyTest`
in test package `com.example.campbnb`:

```kotlin
@import org.junit.Assert / Before / Test

class FakeListingStore : CampsiteRepository() { …override members… }   // open class: inherit with ()
class NoticeStore : NotificationRepository { …override run… }          // interface: no ()

private lateinit var adminController: AdminController
@Before fun setup() {
    // The policy actions act only through the listing store and the notice store; the
    // user and lottery services belong to the deletions half and are left empty.
    adminController = AdminController(
        UserController(UserModel(), UserRepository()), UserRepository(), listings,
        LotteryRepository(), NotificationController(notices))
}

@Test fun removedListing_isToldToItsCreatorWithTheReason() {
    var done = false
    adminController.removeCampsite(campsite, reason, "admin9") { ok -> done = ok }
    Assert.assertTrue(done)                                    // expected value FIRST, actual second
    Assert.assertEquals("owner1", notice.recipientId)
}
```

Rules:
- A plain-class controller/model/collaborator is always the REAL one, constructed over faked
  seams. `NotificationController(NoticeStore())` is how a test drives record-building without
  Firestore.
- Repository fakes record their arguments in plain mutable fields and assert through them
  (`deletedIds`, `savedListings`, `saved`).
- Callback continuation values flow back into local `var done` style flags and are asserted.
- Time-dependent members (`LotteryController` via its constructor `clock`) take an injected
  fixed moment — never read real time in a test. `scanQr` is no longer time-dependent: a code
  carries no expiry, so it takes no clock.
- Observed state (models) is asserted directly off the constructed model, and a
  `ViewObserver` in-file fake can witness the notify contract (`models.md`).
- Members that cannot avoid a real engine (`ReservationRepository`, `Availability`) stay
  outside the unit surface; assert their rules at the seam level (`data.md`/`models.md`)
  and controller-level only through what avoids them.
