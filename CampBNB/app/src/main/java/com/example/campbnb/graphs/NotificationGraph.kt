package com.example.campbnb.graphs


import android.os.Build
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import androidx.navigation.toRoute
import com.example.campbnb.Screen
import com.example.campbnb.controller.MessageController
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.controller.UserController
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.data.NotificationCommand
import com.example.campbnb.data.ReservationRepository
import com.example.campbnb.data.UserRepository
import com.example.campbnb.destinations.CorrespondenceDestination
import com.example.campbnb.destinations.InvitationDestination
import com.example.campbnb.models.BookingCardData
import com.example.campbnb.models.UserModel
import com.example.campbnb.ui.inbox.CorrespondenceTabs
import com.example.campbnb.ui.components.campsiteLabelOf
import com.example.campbnb.ui.components.describeLotteryEntryStatus
import com.example.campbnb.ui.components.unresolvableProfileLabel
import com.example.campbnb.ui.screens.BookingTab
import com.example.campbnb.ui.screens.BookingsScreen
import com.example.campbnb.ui.screens.EntrantReservationScreen
import com.example.campbnb.ui.screens.ReservationsTab
import com.example.campbnb.ui.screens.CampsiteCardData
import com.example.campbnb.data.LotteryRepository
import com.example.campbnb.database.Database
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryEntryStatus
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.example.campbnb.models.WaitingListEntry
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.controller.ReservationController
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.models.Availability
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.SelectableDates
import androidx.compose.ui.text.input.KeyboardType
import com.example.campbnb.ui.lottery.DateRangePickerModal
import com.example.campbnb.ui.lottery.fromPickerMillis
import java.time.LocalDate
import androidx.compose.material3.Text
import com.example.campbnb.data.FileDownloadWriter
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.ReservationHistoryTab
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.cancellationCsvBytesOf
import com.example.campbnb.models.cancellationCsvFileName
import com.example.campbnb.models.reservationsForTab




@RequiresApi(Build.VERSION_CODES.O)
fun NavGraphBuilder.CorrespondenceGraph(
    // Whether the view the app is currently in acts as an owner: asked again each time a
    // screen draws, because the live view setting changes while the app is running and
    // decides the tabs a viewer reaches. The signed-in role does not: an entrant never
    // reaches the sent notices, and an owner who is being viewed as an entrant does not
    // either.
    ownerViewActive: () -> Boolean,
    userId: String,


    userRepo: UserRepository,
    notifRepo: NotificationRepository,
    reservationRepo: ReservationRepository,
    campsiteRepo: CampsiteRepository,
    lotteryRepo: LotteryRepository,
    // Writes the entrant's cancellation receipt (CSV) to Downloads (US 01.07.02).
    fileDownloadWriter: FileDownloadWriter,


    userControl: UserController,
    notifControl: NotificationController,
    msgControl: MessageController,


    userModel: UserModel,


    onNavBack: () -> Unit,
    navToNotif: (screen: Screen) -> Unit,
    navToReservations: () -> Unit,
    navToLotteryMon: () -> Unit,
    goToReservations: () -> Unit,


    toastGen: (String, Int) -> Unit,

    // How a profile reference the sent listing cannot look up is drawn. Only a viewer
    // whose view may read raw database keys gets the key, and that is the caller's to
    // say, since only it knows the view the app is in.
    unresolvedProfileText: (String) -> String = unresolvableProfileLabel,
    // Only the home-bar mount passes these. Under the bar a chat is not a place the app
    // navigates to: a pushed bridge frame draws the messages tab again, so the back press
    // that clears it reads as a press that did nothing — the reported extra press. The bar
    // instead opens the chat as state in the tab the notice was tapped from, and closes it
    // again when the bar enters the tab.
    openChatHere: ((String?) -> Unit)? = null,
    chatOpenFor: () -> String? = { null },
) {
    // Removing one of their own notices: the record is gone rather than marked, so neither
    // the inbox nor a log lists it again. A viewer who cannot reach the store is told.
    // The removal answers with whether the store confirmed it, which is what lets a log
    // re-read itself once the entry really is gone.
    val removeNotice: (String, (removed: Boolean) -> Unit) -> Unit = { id, onRemoved ->
        notifRepo.run(
            NotificationCommand.Delete(
                notificationId = id,
                onDone = { result ->
                    if (result.isFailure) {
                        val reason = result.exceptionOrNull()?.message ?: "the notice could not be removed"
                        toastGen(
                            "Could not remove that notice: $reason",
                            Toast.LENGTH_SHORT
                        )
                        onRemoved(false)
                    } else {
                        onRemoved(true)
                    }
                }
            )
        )
    }

    navigation<NavGraphNodes.CorrespondenceGraph>(startDestination = Screen.Notifications) {
        composable<Screen.Notifications> {
            // Notification and message destinations. Tapping a notification opens the notices a
            // viewer received: an owner's own list is the sent one, so their received notices
            // live under the Received tab, while every other viewer has a single notices tab.
            CorrespondenceDestination(
                openTab = if (ownerViewActive()) CorrespondenceTabs.RECEIVED_TAB else CorrespondenceTabs.NOTIFICATIONS_TAB,
                onNavBack = onNavBack,
                ownerViewActive = ownerViewActive,
                userId = userId,
                repo = notifRepo,
                notifController = notifControl,
                msgController = msgControl,
                onNavToNotif = navToNotif,
                deleteNotice = removeNotice,
                unresolvedProfileText = unresolvedProfileText,
                userController = userControl,
                savedUsers = userModel,
                openChatHere = openChatHere,
                chatOpenFor = chatOpenFor
            )
        }

        composable<Screen.Bookings> { backStackEntry ->
            val route = backStackEntry.toRoute<Screen.Bookings>()

            var selectedBookingTab by remember(userId, route.initialTab) {
                mutableStateOf(route.initialTab)
            }


            val lotteryModel = remember { LotteryModel() }


            val lotteryController = remember {
                LotteryController(
                    lotteryModel,
                    lotteryRepo,
                    Database.Lotteries.readEngine(),
                    notifControl
                )
            }


            val availability = remember {
                Availability(Database.Campsites.readEngine())
            }


            var bookingsRefreshKey by remember(userId) {
                mutableIntStateOf(0)
            }


            val reservationController = remember {
                ReservationController(
                    lotteryController,
                    availability,
                    reservationRepo,
                    notifControl
                )
            }


            var showBookingDatePicker by remember(userId) {
                mutableStateOf(false)
            }


            var selectedDateRangeText by remember(userId) {
                mutableStateOf("")
            }


            var selectedBookingForDates by remember(userId) {
                mutableStateOf<BookingCardData?>(null)
            }


            var selectedLotteryCampsiteOptions by remember(userId) {
                mutableStateOf<List<Pair<String, String>>>(emptyList())
            }


            var bookingCampsiteOptions by remember(userId) {
                mutableStateOf<List<Pair<String, String>>>(emptyList())
            }


            var selectedBookingCampsiteId by remember(userId) {
                mutableStateOf("")
            }


            var availableBookingDates by remember(userId) {
                mutableStateOf<Set<String>>(emptySet())
            }


            var selectedBookingDates by remember(userId) {
                mutableStateOf<Set<String>>(emptySet())
            }


            var selectedBookingOwnerId by remember(userId) {
                mutableStateOf("")
            }


            var bookingGuestCount by remember(userId) {
                mutableStateOf("1")
            }


            var bookingPoliciesAccepted by remember(userId) {
                mutableStateOf(false)
            }


            var bookingRulesAccepted by remember(userId) {
                mutableStateOf(false)
            }


            var dateSelectionError by remember(userId) {
                mutableStateOf<String?>(null)
            }


            var isLoadingAvailableDates by remember(userId) {
                mutableStateOf(false)
            }


            // Every reservation of the entrant, any status. The Active and Past tabs are
            // filtered from it (US 01.07.01).
            var entrantReservations by remember(userId) {
                mutableStateOf<List<ReservationModel>>(emptyList())
            }


            var campsitesById by remember(userId) {
                mutableStateOf<Map<String, Campsite>>(emptyMap())
            }


            var openReservationId by remember(userId) {
                mutableStateOf<String?>(null)
            }


            var cancellingReservation by remember(userId) {
                mutableStateOf(false)
            }


            var lotteriesForBookings by remember(userId) {
                mutableStateOf<List<Lottery>>(emptyList())
            }


            var isCreatingReservation by remember(userId) {
                mutableStateOf(false)
            }


            var pendingBookings by remember(userId) {
                mutableStateOf<List<BookingCardData>>(emptyList())
            }


            var showCampsiteDropdown by remember(userId) {
                mutableStateOf(false)
            }


            LaunchedEffect(userId, bookingsRefreshKey) {
                if (userId.isBlank()) {
                    toastGen("Unable to load bookings: user ID is missing.", Toast.LENGTH_LONG)
                    return@LaunchedEffect
                }


                // Load the entrant's reservations first.
                reservationRepo.getForEntrant(
                    entrantId = userId,
                    onSuccess = { reservations ->
                        entrantReservations = reservations


                        campsiteRepo.getAll(
                            onSuccess = { allCampsites ->
                                campsitesById = allCampsites.associateBy { it.id }


                                bookingCampsiteOptions = allCampsites.map { campsite ->
                                    campsite.id to campsite.campName
                                }

                                // Load lottery information so each waiting-list entry
                                // can be displayed with its campsite name.
                                lotteryRepo.getAllLotteries(
                                    onSuccess = { allLotteries ->
                                        lotteriesForBookings = allLotteries
                                        lotteryRepo.getEntriesByUser(
                                            userId = userId,
                                            onSuccess = { entries ->


                                                val relevantEntries = entries.filter {
                                                    it.status == LotteryEntryStatus.WAITING_FOR_DRAW ||
                                                            it.status == LotteryEntryStatus.WON_AWAITING_RESPONSE ||
                                                            it.status == LotteryEntryStatus.ACCEPTED
                                                }


                                                val pendingCards =
                                                    mutableListOf<BookingCardData>()


                                                var completedEntries = 0


                                                fun finishEntry(card: BookingCardData?) {
                                                    if (card != null) {
                                                        pendingCards.add(card)
                                                    }


                                                    completedEntries++


                                                    if (completedEntries == relevantEntries.size) {
                                                        pendingBookings = pendingCards.toList()
                                                    }
                                                }


                                                if (relevantEntries.isEmpty()) {
                                                    pendingBookings = emptyList()
                                                    return@getEntriesByUser
                                                }


                                                relevantEntries.forEach { entry ->


                                                    val lottery = allLotteries.firstOrNull {
                                                        it.id == entry.lotteryId
                                                    }


                                                    if (lottery == null) {
                                                        finishEntry(null)
                                                        return@forEach
                                                    }


                                                    val campsiteNames = lottery.campsiteIds
                                                        .map { campsiteId ->
                                                            campsiteLabelOf(
                                                                allCampsites.firstOrNull {
                                                                    it.id == campsiteId
                                                                }
                                                            )
                                                        }

                                                    // Which states get a card at all stays this
                                                    // listing's decision; the words are the app's
                                                    // own, spelled once.
                                                    val cardStatus = when (entry.status) {
                                                        LotteryEntryStatus.WAITING_FOR_DRAW,
                                                        LotteryEntryStatus.WON_AWAITING_RESPONSE,
                                                        LotteryEntryStatus.ACCEPTED ->
                                                            describeLotteryEntryStatus(entry.status)


                                                        else -> null
                                                    }


                                                    if (cardStatus == null) {
                                                        finishEntry(null)
                                                        return@forEach
                                                    }


                                                    val card = BookingCardData(
                                                        id = entry.id,
                                                        lotteryId = entry.lotteryId,
                                                        lotteryEntryId = entry.id,
                                                        campsiteId = lottery.campsiteIds.firstOrNull()
                                                            .orEmpty(),
                                                        campsiteNames = campsiteNames,
                                                        status = cardStatus,
                                                        canSelectDates =
                                                            entry.status == LotteryEntryStatus.ACCEPTED,
                                                        maxBookingDays = lottery.maxBookingDays
                                                    )


                                                    if (entry.status == LotteryEntryStatus.ACCEPTED) {
                                                        // An accepted win should remain in Pending
                                                        // only until a reservation has been created.
                                                        reservationRepo.getByLotteryEntry(
                                                            lotteryEntryId = entry.id,
                                                            onSuccess = { reservation ->
                                                                if (reservation == null) {
                                                                    finishEntry(card)
                                                                } else {
                                                                    finishEntry(null)
                                                                }
                                                            },
                                                            onFailure = { error ->
                                                                toastGen(
                                                                    "Could not check an existing reservation: ${error.message}",
                                                                    Toast.LENGTH_LONG
                                                                )
                                                                finishEntry(null)
                                                            }
                                                        )
                                                    } else {
                                                        finishEntry(card)
                                                    }
                                                }
                                            },
                                            onFailure = { error ->
                                                toastGen(
                                                    "Could not load your lottery entries: ${error.message}",
                                                    Toast.LENGTH_LONG
                                                )
                                            }
                                        )
                                    },
                                    onFailure = { error ->
                                        toastGen(
                                            "Could not load lotteries: ${error.message}",
                                            Toast.LENGTH_LONG
                                        )
                                    }
                                )
                            },
                            onFailure = { error ->
                                toastGen(
                                    "Could not load campsite details: ${error.message}",
                                    Toast.LENGTH_LONG
                                )
                            }
                        )
                    },
                    onFailure = { error ->
                        toastGen(
                            "Could not load bookings: ${error.message}",
                            Toast.LENGTH_LONG
                        )
                    }
                )
            }


            EntrantReservationScreen(
                activeReservations =
                    reservationsForTab(entrantReservations, ReservationHistoryTab.ACTIVE),
                pastReservations =
                    reservationsForTab(entrantReservations, ReservationHistoryTab.PAST),
                lotteryEntries = pendingBookings,
                campsitesById = campsitesById,
                selectedTab = selectedBookingTab,
                onTabSelected = { selectedBookingTab = it },


                selected = entrantReservations.firstOrNull {
                    it.lotteryEntryId == openReservationId
                },
                onSelect = { openReservationId = it.lotteryEntryId },
                onCloseDetails = { openReservationId = null },


                cancelling = cancellingReservation,
                onCancelConfirmed = { reservation ->
                    cancellingReservation = true
                    reservationController.cancelReservation(
                        reservationId = reservation.lotteryEntryId,
                        requesterId = userId,
                        onSuccess = {
                            cancellingReservation = false
                            toastGen("Reservation cancelled.", Toast.LENGTH_SHORT)
                            // Back to the Active tab; the reload moves the cancelled
                            // reservation to Past, where it carries the Cancelled chip.
                            openReservationId = null
                            selectedBookingTab = ReservationsTab.ACTIVE
                            bookingsRefreshKey++
                        },
                        onFailure = { error ->
                            cancellingReservation = false
                            toastGen(
                                "Could not cancel the reservation: ${error.message}",
                                Toast.LENGTH_LONG
                            )
                        }
                    )
                },


                onMessageOwner = { entryId ->
                    if (entryId.isNotBlank()) {
                        navToNotif(Screen.ChatReservationEntry(reservationID = entryId))
                    } else {
                        toastGen(
                            "Unable to open chat: booking ID is missing.",
                            Toast.LENGTH_SHORT
                        )
                    }
                },


                onDownloadReceipt = { reservation ->
                    val fileName = cancellationCsvFileName(reservation)
                    fileDownloadWriter.downloadFile(
                        fileName,
                        cancellationCsvBytesOf(
                            reservation,
                            campsitesById[reservation.campsiteId]
                        )
                    ) { result ->
                        toastGen(
                            if (result.isSuccess) "Saved $fileName to your Downloads folder"
                            else "Could not save the receipt. Please try again.",
                            Toast.LENGTH_LONG
                        )
                    }
                },


                onAcceptWin = { booking ->
                    lotteryController.acceptLotteryWin(
                        lotteryId = booking.lotteryId,
                        userId = userId,
                        onSuccess = {
                            toastGen(
                                "Lottery win accepted! You can now select your dates.",
                                Toast.LENGTH_LONG
                            )
                            bookingsRefreshKey++
                        },
                        onFailure = { error ->
                            toastGen(
                                "Could not accept lottery win: ${error.message}",
                                Toast.LENGTH_LONG
                            )
                        }
                    )
                },


                onDeclineWin = { booking ->
                    lotteryController.declineLotteryWin(
                        lotteryId = booking.lotteryId,
                        userId = userId,
                        onSuccess = {
                            toastGen("Lottery win declined.", Toast.LENGTH_SHORT)
                            bookingsRefreshKey++
                        },
                        onFailure = { error ->
                            toastGen(
                                "Could not decline lottery win: ${error.message}",
                                Toast.LENGTH_LONG
                            )
                        }
                    )
                },


                onSelectDates = { booking ->


                    val lottery = lotteriesForBookings.firstOrNull {
                        it.id == booking.lotteryId
                    }


                    if (lottery == null) {
                        toastGen(
                            "Could not find the lottery for this booking.",
                            Toast.LENGTH_LONG
                        )
                    } else {
                        val lotteryCampsites = bookingCampsiteOptions.filter { (campsiteId, _) ->
                            campsiteId in lottery.campsiteIds
                        }


                        if (lotteryCampsites.isEmpty()) {
                            toastGen(
                                "Could not load the campsites for this lottery.",
                                Toast.LENGTH_LONG
                            )
                            return@EntrantReservationScreen
                        }


                        selectedLotteryCampsiteOptions = lotteryCampsites
                        selectedBookingCampsiteId = lotteryCampsites.first().first


                        selectedBookingForDates = booking
                        selectedBookingOwnerId = lottery.ownerId


                        availableBookingDates = emptySet()
                        selectedBookingDates = emptySet()
                        selectedDateRangeText = ""
                        bookingGuestCount = "1"
                        bookingPoliciesAccepted = false
                        bookingRulesAccepted = false
                        dateSelectionError = null


                        isLoadingAvailableDates = true


                        reservationController.getAvailableDates(
                            lotteryId = booking.lotteryId,
                            lotteryEntryId = booking.lotteryEntryId,
                            entrantId = userId,
                            campsiteId = selectedBookingCampsiteId,


                            onSuccess = { dates ->
                                isLoadingAvailableDates = false
                                availableBookingDates = dates


                                if (dates.isEmpty()) {
                                    dateSelectionError =
                                        "There are currently no available dates for this campsite."
                                }
                            },


                            onFailure = { error ->
                                isLoadingAvailableDates = false
                                dateSelectionError =
                                    "Could not load available dates: ${error.message}"
                            }
                        )
                    }
                },
            )


            val booking = selectedBookingForDates


            if (booking != null) {


                AlertDialog(
                    onDismissRequest = {
                        if (!isCreatingReservation) {
                            selectedBookingForDates = null
                        }
                    },
                    title = {
                        Text("Select Reservation Dates")
                    },
                    text = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (selectedLotteryCampsiteOptions.size > 1) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = selectedLotteryCampsiteOptions
                                            .firstOrNull { it.first == selectedBookingCampsiteId }
                                            ?.second.orEmpty(),
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Choose campsite") },
                                        modifier = Modifier.fillMaxWidth(),
                                        trailingIcon = {
                                            TextButton(
                                                onClick = {
                                                    showCampsiteDropdown = true
                                                }
                                            ) {
                                                Text("Choose")
                                            }
                                        }
                                    )


                                    DropdownMenu(
                                        expanded = showCampsiteDropdown,
                                        onDismissRequest = {
                                            showCampsiteDropdown = false
                                        }
                                    ) {
                                        selectedLotteryCampsiteOptions.forEach { (campsiteId, campsiteName) ->
                                            DropdownMenuItem(
                                                text = { Text(campsiteName) },
                                                onClick = {
                                                    showCampsiteDropdown = false


                                                    if (campsiteId != selectedBookingCampsiteId) {
                                                        selectedBookingCampsiteId = campsiteId
                                                        availableBookingDates = emptySet()
                                                        selectedBookingDates = emptySet()
                                                        selectedDateRangeText = ""
                                                        dateSelectionError = null
                                                        showBookingDatePicker = false


                                                        isLoadingAvailableDates = true


                                                        reservationController.getAvailableDates(
                                                            lotteryId = booking.lotteryId,
                                                            lotteryEntryId = booking.lotteryEntryId,
                                                            entrantId = userId,
                                                            campsiteId = campsiteId,
                                                            onSuccess = { dates ->
                                                                isLoadingAvailableDates = false
                                                                availableBookingDates = dates


                                                                if (dates.isEmpty()) {
                                                                    dateSelectionError =
                                                                        "There are currently no available dates for this campsite."
                                                                }
                                                            },
                                                            onFailure = { error ->
                                                                isLoadingAvailableDates = false
                                                                dateSelectionError =
                                                                    "Could not load available dates: ${error.message}"
                                                            }
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }


                            Text(
                                "Choose up to ${booking.maxBookingDays} consecutive days."
                            )


                            if (isLoadingAvailableDates) {
                                Text("Loading available dates...")
                            } else {
                                Text(
                                    "Available dates: ${availableBookingDates.size}"
                                )


                                OutlinedTextField(
                                    value = selectedDateRangeText,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = {
                                        Text("Reservation period")
                                    },
                                    placeholder = {
                                        Text("Select your dates")
                                    },
                                    trailingIcon = {
                                        TextButton(
                                            enabled = availableBookingDates.isNotEmpty(),
                                            onClick = {
                                                showBookingDatePicker = true
                                            }
                                        ) {
                                            Text("Choose")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }


                            OutlinedTextField(
                                value = bookingGuestCount,
                                onValueChange = { value ->
                                    if (value.all { it.isDigit() }) {
                                        bookingGuestCount = value
                                        dateSelectionError = null
                                    }
                                },
                                label = {
                                    Text("Number of guests")
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                ),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )


                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = bookingPoliciesAccepted,
                                    onCheckedChange = {
                                        bookingPoliciesAccepted = it
                                    }
                                )


                                Text("I acknowledge the reservation and refund policies.")
                            }


                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = bookingRulesAccepted,
                                    onCheckedChange = {
                                        bookingRulesAccepted = it
                                    }
                                )


                                Text("I agree to the campsite rules.")
                            }


                            if (dateSelectionError != null) {
                                Text(
                                    text = dateSelectionError!!,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !isLoadingAvailableDates &&
                                    !isCreatingReservation &&
                                    selectedBookingDates.isNotEmpty() &&
                                    bookingGuestCount.toIntOrNull() != null &&
                                    bookingGuestCount.toIntOrNull()!! > 0 &&
                                    bookingPoliciesAccepted &&
                                    bookingRulesAccepted,
                            onClick = {
                                val guests = bookingGuestCount.toIntOrNull()


                                if (guests == null || guests < 1) {
                                    dateSelectionError = "Enter a valid guest count."
                                    return@TextButton
                                }


                                if (selectedBookingOwnerId.isBlank()) {
                                    dateSelectionError = "Campsite owner information is missing."
                                    return@TextButton
                                }


                                if (selectedBookingDates.size > booking.maxBookingDays) {
                                    dateSelectionError =
                                        "You can select at most ${booking.maxBookingDays} days."
                                    return@TextButton
                                }


                                reservationController.confirmPolicies(
                                    booking.lotteryEntryId
                                )


                                isCreatingReservation = true


                                reservationController.createReservation(
                                    lotteryId = booking.lotteryId,
                                    lotteryEntryId = booking.lotteryEntryId,
                                    entrantId = userId,
                                    ownerId = selectedBookingOwnerId,
                                    campsiteId = selectedBookingCampsiteId,
                                    dates = selectedBookingDates,
                                    onSuccess = {
                                        isCreatingReservation = false


                                        toastGen(
                                            "Your reservation has been created!",
                                            Toast.LENGTH_LONG
                                        )


                                        selectedBookingForDates = null
                                        showBookingDatePicker = false
                                        bookingsRefreshKey++
                                    },
                                    onFailure = { error ->
                                        isCreatingReservation = false


                                        dateSelectionError = error.message
                                            ?: "Could not create your reservation."


                                        toastGen(
                                            "Could not create reservation: ${error.message}",
                                            Toast.LENGTH_LONG
                                        )
                                    },
                                    guests = guests,
                                    refundRecorded = bookingPoliciesAccepted,
                                    rules = bookingRulesAccepted
                                )
                            }
                        ) {
                            Text(
                                if (isCreatingReservation) {
                                    "Creating..."
                                } else {
                                    "Confirm Reservation"
                                }
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !isCreatingReservation,
                            onClick = {
                                selectedBookingForDates = null
                                showBookingDatePicker = false
                            }
                        ) {
                            Text("Cancel")
                        }
                    }
                )
            }


            if (showBookingDatePicker) {
                DateRangePickerModal(
                    selectableDates = object : SelectableDates {


                        override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                            return fromPickerMillis(utcTimeMillis) in availableBookingDates
                        }


                        override fun isSelectableYear(year: Int): Boolean {
                            return availableBookingDates.any {
                                it.startsWith("$year-")
                            }
                        }
                    },
                    onDateRangeSelected = { (startMillis, endMillis) ->


                        if (startMillis == null || endMillis == null) {
                            dateSelectionError = "Please select both a start and end date."
                        } else {
                            try {
                                val startDate = LocalDate.parse(
                                    fromPickerMillis(startMillis)
                                )


                                val endDate = LocalDate.parse(
                                    fromPickerMillis(endMillis)
                                )


                                val numberOfDays =
                                    java.time.temporal.ChronoUnit.DAYS
                                        .between(startDate, endDate) + 1


                                if (booking != null) {
                                    if (numberOfDays > booking.maxBookingDays) {
                                        dateSelectionError =
                                            "You can select at most ${booking.maxBookingDays} days."
                                    } else {
                                        val requestedDates = mutableSetOf<String>()
                                        var currentDate = startDate


                                        while (!currentDate.isAfter(endDate)) {
                                            requestedDates.add(currentDate.toString())
                                            currentDate = currentDate.plusDays(1)
                                        }


                                        val unavailableDates =
                                            requestedDates - availableBookingDates


                                        if (unavailableDates.isNotEmpty()) {
                                            dateSelectionError =
                                                "Some dates in that range are unavailable. Please choose another range."
                                        } else {
                                            selectedBookingDates = requestedDates
                                            selectedDateRangeText =
                                                "$startDate to $endDate"
                                            dateSelectionError = null
                                        }
                                    }
                                }
                            } catch (error: Exception) {
                                dateSelectionError =
                                    "Could not read the selected dates."
                            }
                        }
                    },
                    onDismiss = {
                        showBookingDatePicker = false
                    }
                )
            }
        }


        composable<Screen.Messages> {
            // Entering the tab closes whatever chat the last tap left open, so a fresh
            // visit shows the list and not a chat left over from before. This runs once
            // per time the frame opens, not on every draw, so a chat a tap opens while
            // the frame is up stays open.
            if (openChatHere != null) {
                LaunchedEffect(Unit) {
                    openChatHere(null)
                }
            }
            CorrespondenceDestination(
                openTab = CorrespondenceTabs.MESSAGES_TAB,
                onNavBack = onNavBack,
                ownerViewActive = ownerViewActive,
                userId = userId,
                repo = notifRepo,
                notifController = notifControl,
                msgController = msgControl,
                onNavToNotif = navToNotif,
                deleteNotice = removeNotice,
                unresolvedProfileText = unresolvedProfileText,
                userController = userControl,
                savedUsers = userModel,
                openChatHere = openChatHere,
                chatOpenFor = chatOpenFor
            )
        }


        composable<Screen.Inbox> {
            CorrespondenceDestination(
                openTab = CorrespondenceTabs.NOTIFICATIONS_TAB,
                onNavBack = onNavBack,
                ownerViewActive = ownerViewActive,
                userId = userId,
                repo = notifRepo,
                notifController = notifControl,
                msgController = msgControl,
                onNavToNotif = navToNotif,
                deleteNotice = removeNotice,
                unresolvedProfileText = unresolvedProfileText,
                userController = userControl,
                savedUsers = userModel,
                openChatHere = openChatHere,
                chatOpenFor = chatOpenFor
            )
        }



        // Taps from WIN and INVITE notifications share the booking route. The
        // destination below opens the invitation panel only while the invitation is
        // still pending for the current viewer, and otherwise keeps navigating to the
        // reservations screen (there is still no separate booking screen).
        composable<Screen.BookingEntry> { entry ->
            val lotteryID = entry.toRoute<Screen.BookingEntry>().lotteryID
            InvitationDestination(
                viewerId = userId,
                notificationController = notifControl,
                lotteryRepository = lotteryRepo,
                navToLotteryMon = navToLotteryMon,
                navToReservations = navToReservations,
                goToReservations = goToReservations,
                lotteryId = lotteryID
            )
        }


        // Tapping a MESSAGE notification opens that reservation's chat.
        composable<Screen.ChatReservationEntry> { entry ->
            val reservationID = entry.toRoute<Screen.ChatReservationEntry>().reservationID
            CorrespondenceDestination(
                openTab = CorrespondenceTabs.MESSAGES_TAB,
                onNavBack = onNavBack,
                ownerViewActive = ownerViewActive,
                userId = userId,
                repo = notifRepo,
                notifController = notifControl,
                msgController = msgControl,
                onNavToNotif = navToNotif,
                openReservationId = reservationID,
                deleteNotice = removeNotice,
                unresolvedProfileText = unresolvedProfileText,
                userController = userControl,
                savedUsers = userModel
            )
        }
    }
}
