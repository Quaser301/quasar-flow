package com.example.campbnb.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.campbnb.models.BookingCardData
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.PastReason
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.ReservationStatus
import com.example.campbnb.models.isActiveReservation
import com.example.campbnb.models.pastReasonOf
import com.example.campbnb.ui.shared.StoredImage
import com.example.campbnb.ui.theme.ButtonEnd
import com.example.campbnb.ui.theme.ButtonStart
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Ink = Color(0xFF1C1C1C)
private val Muted = Color(0xFF6B6B6B)
private val Line = Color(0xFFE6E6E6)
private val Danger = Color(0xFFB3261E)

/** The three sections of the entrant's Reservations tab (US 01.07.01). */
@Serializable
@Keep
enum class ReservationsTab { LOTTERY, ACTIVE, PAST }

/**
 * The entrant's Reservations tab (US 01.07.01), one screen for everything they have booked.
 *
 * Shows either the list (Active, Lottery or Past) or, once a reservation is selected, that
 * reservation's details with the "Cancel reservation" button. The screen only draws what it
 * is handed; the caller owns loading, cancelling and the lottery actions.
 *
 * @param activeReservations Live reservations, already filtered and sorted.
 * @param pastReservations Canceled, rejected and ended reservations, already filtered and sorted.
 * @param lotteryEntries Waiting-list, won and select-dates cards.
 * @param campsitesById The campsites the reservations are at, for names, locations and photos.
 * @param selectedTab The section shown.
 * @param onTabSelected Called when the entrant picks a section.
 * @param selected The reservation whose details are open, or null for the list.
 * @param onSelect Called when the entrant taps a reservation.
 * @param onCloseDetails Called to go from the details back to the list.
 * @param onCancelConfirmed Called only after the entrant confirms in the pop-up.
 * @param cancelling True while a cancel is being saved, which disables the button.
 * @param onMessageOwner Called with the id of the entry or reservation to chat about.
 * @param onAcceptWin Called when the entrant accepts a lottery win.
 * @param onDeclineWin Called when the entrant declines a lottery win.
 * @param onSelectDates Called when the entrant wants to pick dates for an accepted win.
 * @param onDownloadReceipt Called when the entrant asks to download the cancellation receipt
 *        (CSV) of a cancelled reservation (US 01.07.02).
 */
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
) {
    // The system back button closes the details first, like the screen's own button.
    BackHandler(enabled = selected != null) { onCloseDetails() }

    if (selected == null) {
        ReservationsList(
            active = activeReservations,
            past = pastReservations,
            lottery = lotteryEntries,
            campsitesById = campsitesById,
            selectedTab = selectedTab,
            onTabSelected = onTabSelected,
            onSelect = onSelect,
            onMessageOwner = onMessageOwner,
            onAcceptWin = onAcceptWin,
            onDeclineWin = onDeclineWin,
            onSelectDates = onSelectDates
        )
    } else {
        ReservationDetails(
            reservation = selected,
            campsite = campsitesById[selected.campsiteId],
            cancelling = cancelling,
            onClose = onCloseDetails,
            onMessageOwner = onMessageOwner,
            onDownloadReceipt = onDownloadReceipt,
            onCancelConfirmed = onCancelConfirmed
        )
    }
}

@Composable
private fun ReservationsList(
    active: List<ReservationModel>,
    past: List<ReservationModel>,
    lottery: List<BookingCardData>,
    campsitesById: Map<String, Campsite>,
    selectedTab: ReservationsTab,
    onTabSelected: (ReservationsTab) -> Unit,
    onSelect: (ReservationModel) -> Unit,
    onMessageOwner: (String) -> Unit,
    onAcceptWin: (BookingCardData) -> Unit,
    onDeclineWin: (BookingCardData) -> Unit,
    onSelectDates: (BookingCardData) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color.White, contentColor = Ink) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(top = 28.dp)) {
            Text("Reservations", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            SegmentedTabs(selectedTab, onTabSelected)
            Spacer(Modifier.height(16.dp))

            when (selectedTab) {
                // First slot: everything not yet confirmed. Waiting for the draw, won and
                // waiting for your answer, and accepted but dates not chosen yet.
                ReservationsTab.LOTTERY ->
                    if (lottery.isEmpty()) {
                        EmptyState(
                            "No lottery entries",
                            "Lotteries you join, and wins waiting for your answer, appear here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
                        ) {
                            items(lottery, key = { it.id }) { entry ->
                                LotteryCard(
                                    entry = entry,
                                    onAccept = { onAcceptWin(entry) },
                                    onDecline = { onDeclineWin(entry) },
                                    onSelectDates = { onSelectDates(entry) },
                                    onMessage = { onMessageOwner(entry.id) }
                                )
                            }
                        }
                    }

                // Only confirmed reservations: a reservation exists once the dates are booked.
                ReservationsTab.ACTIVE ->
                    if (active.isEmpty()) {
                        EmptyState(
                            "No active reservations",
                            "Campsites you book will show up here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
                        ) {
                            items(active, key = { it.lotteryEntryId }) { reservation ->
                                ReservationCard(
                                    reservation,
                                    campsitesById[reservation.campsiteId]
                                ) { onSelect(reservation) }
                            }
                        }
                    }

                ReservationsTab.PAST ->
                    if (past.isEmpty()) {
                        EmptyState(
                            "No past reservations",
                            "Finished and cancelled reservations are kept here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp)
                        ) {
                            items(past, key = { it.lotteryEntryId }) { reservation ->
                                ReservationCard(
                                    reservation,
                                    campsitesById[reservation.campsiteId]
                                ) { onSelect(reservation) }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun SegmentedTabs(selected: ReservationsTab, onSelected: (ReservationsTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50.dp))
            .background(Color(0xFFF0F0F0))
            .padding(4.dp)
    ) {
        listOf(
            ReservationsTab.LOTTERY to "Lottery",
            ReservationsTab.ACTIVE to "Active",
            ReservationsTab.PAST to "Past"
        ).forEach { (tab, label) ->
            val on = tab == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50.dp))
                    .background(if (on) ButtonEnd else Color.Transparent)
                    .clickable { onSelected(tab) }
                    .padding(vertical = 10.dp)
                    .testTag("reservation_tab"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) Color.White else Color(0xFF444444)
                )
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, fontSize = 14.sp, color = Muted, textAlign = TextAlign.Center)
    }
}

/** An Airbnb-style row: photo on the left, the essentials on the right. */
@Composable
private fun ReservationCard(
    reservation: ReservationModel,
    campsite: Campsite?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entrant_reservation_card")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CampPhoto(
                campsite = campsite,
                modifier = Modifier.size(92.dp).clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    campsite.displayName(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (campsite != null && campsite.campLoc.isNotBlank()) {
                    Text(campsite.campLoc, fontSize = 13.sp, color = Muted, maxLines = 1)
                }
                Text(prettyRange(reservation.startDate, reservation.endDate), fontSize = 13.sp)
                Text(guestsText(reservation.guests), fontSize = 13.sp, color = Muted)
                Spacer(Modifier.height(2.dp))
                StatusChip(chipFor(reservation))
            }
        }
    }
}

@Composable
private fun LotteryCard(
    entry: BookingCardData,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onSelectDates: () -> Unit,
    onMessage: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("booking_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, Line)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                entry.campsiteNames.joinToString(", ").ifBlank { "Campsite name unavailable" },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            StatusChip(
                when (entry.status) {
                    "Won — response needed" -> Chip(entry.status, Color(0xFFFFF1D6), Color(0xFF8A5A00))
                    "Select dates" -> Chip(entry.status, Color(0xFFE3F2DC), ButtonEnd)
                    else -> Chip(entry.status, Color(0xFFEDEDED), Color(0xFF555555))
                }
            )

            when (entry.status) {
                "Won — response needed" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAccept,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonEnd)
                    ) { Text("Accept") }
                    OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) {
                        Text("Decline")
                    }
                }

                "Select dates" -> Button(
                    onClick = onSelectDates,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonEnd)
                ) { Text("Select dates") }
            }

            TextButton(onClick = onMessage) { Text("Message owner", color = ButtonEnd) }
        }
    }
}

@Composable
private fun ReservationDetails(
    reservation: ReservationModel,
    campsite: Campsite?,
    cancelling: Boolean,
    onClose: () -> Unit,
    onMessageOwner: (String) -> Unit,
    onDownloadReceipt: (ReservationModel) -> Unit,
    onCancelConfirmed: (ReservationModel) -> Unit
) {
    // Reset when a different reservation opens, so a pop-up never carries over.
    var showConfirm by remember(reservation.lotteryEntryId) { mutableStateOf(false) }
    val live = isActiveReservation(reservation)

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White, contentColor = Ink) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            ) {
                CampPhoto(campsite = campsite, modifier = Modifier.fillMaxSize())
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .size(40.dp)
                        .testTag("reservation_details_back")
                        .clickable(onClick = onClose),
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 4.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("‹", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(campsite.displayName(), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                if (campsite != null && campsite.campLoc.isNotBlank()) {
                    Text(campsite.campLoc, fontSize = 15.sp, color = Muted)
                }
                StatusChip(chipFor(reservation))

                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

                DetailRow("Dates", prettyRange(reservation.startDate, reservation.endDate))
                DetailRow("Guests", guestsText(reservation.guests))
                DetailRow("Reservation ID", reservation.lotteryEntryId)

                if (live) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                    OutlinedButton(
                        onClick = { onMessageOwner(reservation.lotteryEntryId) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Message owner") }
                    Button(
                        onClick = { showConfirm = true },
                        enabled = !cancelling,
                        modifier = Modifier.fillMaxWidth().testTag("cancel_reservation_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Danger)
                    ) { Text("Cancel reservation") }
                }

                // A cancelled reservation keeps its receipt: the entrant can download the
                // cancellation CSV again whatever delivery they chose (US 01.07.02).
                if (pastReasonOf(reservation) == PastReason.CANCELLED) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                    OutlinedButton(
                        onClick = { onDownloadReceipt(reservation) },
                        modifier = Modifier.fillMaxWidth().testTag("download_receipt_button")
                    ) { Text("Download cancellation receipt") }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Cancel this reservation?") },
            text = {
                Text(
                    "This decision is irreversible. Your dates will be released and " +
                            "you cannot get this reservation back."
                )
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.testTag("cancel_confirm"),
                    onClick = {
                        showConfirm = false
                        onCancelConfirmed(reservation)
                    }
                ) { Text("Yes, cancel it", color = Danger) }
            },
            dismissButton = {
                // Declining only closes the pop-up: the entrant stays on the details.
                TextButton(
                    modifier = Modifier.testTag("cancel_decline"),
                    onClick = { showConfirm = false }
                ) { Text("Keep reservation") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 14.sp, color = Muted)
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).padding(start = 16.dp)
        )
    }
}

/** The campsite's picture over a green gradient with its first letter, so no photo still looks intentional. */
@Composable
private fun CampPhoto(campsite: Campsite?, modifier: Modifier) {
    Box(
        modifier = modifier.background(Brush.linearGradient(listOf(ButtonStart, ButtonEnd))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = campsite?.campName.orEmpty().take(1).uppercase(),
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.6f)
        )
        StoredImage(
            stored = campsite?.campImg.orEmpty(),
            contentDescription = campsite?.campName,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

private data class Chip(val label: String, val background: Color, val text: Color)

/** The status chip: Upcoming/Active while live; Cancelled, Rejected or Completed once past. */
private fun chipFor(reservation: ReservationModel): Chip =
    if (isActiveReservation(reservation)) {
        Chip(
            if (reservation.status == ReservationStatus.ACTIVE) "Active" else "Upcoming",
            Color(0xFFE3F2DC),
            ButtonEnd
        )
    } else when (pastReasonOf(reservation)) {
        PastReason.CANCELLED -> Chip("Cancelled", Color(0xFFFBE4E2), Danger)
        PastReason.REJECTED -> Chip("Rejected", Color(0xFFFBE4E2), Danger)
        PastReason.COMPLETED -> Chip("Completed", Color(0xFFEDEDED), Color(0xFF555555))
    }

@Composable
private fun StatusChip(chip: Chip) {
    Surface(
        modifier = Modifier.testTag("reservation_marker"),
        shape = RoundedCornerShape(50.dp),
        color = chip.background
    ) {
        Text(
            text = chip.label,
            color = chip.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private fun Campsite?.displayName(): String =
    this?.campName?.ifBlank { null } ?: "Campsite name unavailable"

private fun guestsText(guests: Int): String = if (guests == 1) "1 guest" else "$guests guests"

// The locale is PINNED, like the one date-words family and models.DateUtils: the app is
// a demo and nothing here is asked to read another device's month names.
private val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val longDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

/** "Jul 1 – Jul 3, 2026" from two yyyy-MM-dd dates; falls back to the raw text. */
@RequiresApi(Build.VERSION_CODES.O)
private fun prettyRange(start: String, end: String): String = try {
    val s = LocalDate.parse(start)
    val e = LocalDate.parse(end)
    if (s.year == e.year) "${s.format(shortDate)} – ${e.format(longDate)}"
    else "${s.format(longDate)} – ${e.format(longDate)}"
} catch (e: Exception) {
    "$start – $end"
}