package com.example.campbnb.ui.lottery

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.data.UserRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.models.Role
import com.example.campbnb.models.User
import com.example.campbnb.models.ViewObserver
import com.example.campbnb.models.DateUtils
import com.example.campbnb.ui.components.campsiteLabelOf
import com.example.campbnb.ui.components.profileLabelOf
import com.example.campbnb.ui.shared.AppViewModificationIsValidForCurrentWindowChecker
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSetting
import com.google.firebase.auth.FirebaseAuth
import com.example.campbnb.ui.components.RepeatableArrowButton
import com.example.campbnb.ui.components.dateWordsOfIsoText
import com.example.campbnb.ui.components.utcDateWordsOf

/**
 * Activity for editing/adding a lottery.
 * 03-11-26: Prompted Gemini 3.6 Flash for how to create and format
 * an interactable dropdown menu to be used for selecting available campsites.
 * 03-11-26: Prompted Gemini 3.6 Flash for how to integrate date range picker file
 * into this activity for the booking and registration fields.
 * 04-11-26: Used built in gemini flash 3.6 to add a few personal comments and kdoc comments
 * 05-11-26: Prompted gemini 3.6 flash to structure my save button functionality which creates a lottery
 * object based on the input fields and then saves it to firebase.
 * 06-11-26: Prompted gemini 3.6 to modify the campsite dropdown into a checkbox(toggle) dropdown
 * to allow for multiple campsite selection.
 * 06-11-26: Prompted gemini 3.6 to fill out kdocs
 * 20-11-26: Added the invitation picker for US 02.04.08: a name search over the other
 * owners, any number of them checked to receive invitations, and a joining-owner save
 * that keeps other owners' campsites instead of rebuilding the list from my own.
 * 23-11-26: Prompted Qwen 3.8 Flash Next Coder IQ1_M for the creator-only Force Close
 * button, which asks the controller to force-close and draw the selected lottery now.
 *
 * @property returnHome Callback function to navigate back to the home screen.
 * @property navigateBackwards Callback function to navigate backwards in the navigation stack.
 * @property appViewSettings Current view settings used for window verification and access checks.
 */
// Note: injecting temporary comments cause I need to know what I'm doing.
// remove once actual docs are available.
// also: why is this a class???? - W
class LotteryEditActivity(
    val returnHome: () -> Unit,
    val navigateBackwards: () -> Unit,
    val appViewSettings: AppViewSetting

) : ViewObserver<LotteryModel> {

    /**
     * Updates the UI observer when [model] changes. Handled via Compose state recomposition.
     *
     * @param model The updated [LotteryModel] instance.
     */
    override fun update(model: LotteryModel) {
    }

    /**
     * Renders the form for creating or updating a campsite lottery.
     *
     * Allows owners to select multiple campsites, specify winner numbers and waitlist capacity,
     * and pick date ranges for registration and booking windows.
     *
     * @param model The lottery state model shown by views.
     * @param controller The controller managing lottery database actions.
     * @param userRepository The user repository providing the owner candidates that
     * invitations may be checked for (US 02.04.08).
     * @param initialLottery Optional existing [Lottery] instance to edit; null if creating a new lottery.
     * @param ownerId Unique identifier of the campsite owner creating or editing the lottery.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    // Editing Lotteries
    @Composable
    fun LotteryEdit(
        model: LotteryModel,
        controller: LotteryController,
        userRepository: UserRepository,
        initialLottery: Lottery? = null,
        ownerId: String = "",
        deviceID: String,
        onLotteryUpdated: (Lottery) -> Unit = {}
    ) {
        AppViewModificationIsValidForCurrentWindowChecker(
            returnHome,
            appViewSettings,
            listOf(
                AppView.EntrantView,
                // could remove, but afaik admins shouldn't see the lottery unless posing
                // as an Owner.
                AppView.AdminView
            )
        )

        var selectedCampsites by remember { mutableStateOf<Set<Campsite>>(emptySet()) }
        var dropdownExpanded by remember { mutableStateOf(false) }
        val context = LocalContext.current
        var showForceCloseDialog by remember { mutableStateOf(false) }
        var isForceClosing by remember { mutableStateOf(false) }

        var numberOfWinners by remember { mutableStateOf("") }
        var waitlistCapacity by remember { mutableStateOf("") }
        // Maximum consecutive booking days.
        // When the limit is off, winners can use the full available date range.
        var limitBookingDays by remember { mutableStateOf(false) }
        var maxBookingDays by remember { mutableStateOf(1) }

        // Date selection state
        var regStartMillis by remember { mutableStateOf<Long?>(null) }
        var regEndMillis by remember { mutableStateOf<Long?>(null) }
        var showRegDatePicker by remember { mutableStateOf(false) }

        var bookingStartMillis by remember { mutableStateOf<Long?>(null) }
        var bookingEndMillis by remember { mutableStateOf<Long?>(null) }
        var showBookingDatePicker by remember { mutableStateOf(false) }
        // Available dates winners choose from (set on create), and dates the owner has blocked
        var availStart by remember { mutableStateOf("") }
        var availEnd by remember { mutableStateOf("") }
        var blockedDates by remember { mutableStateOf<Set<String>>(emptySet()) }
        var blockedDatesByCampsite by remember {
            mutableStateOf<Map<String, Set<String>>>(emptyMap())
        }

        var blockedDatesCampsiteId by remember {
            mutableStateOf("")
        }

        var ownerCampsitesList by remember { mutableStateOf<List<Campsite>>(emptyList()) }

        // Invitation selection state (US 02.04.08): the other owners the name search
        // offers, and any number of them checked to be invited.
        var invitedOwnerCandidates by remember { mutableStateOf<List<User>>(emptyList()) }
        var checkedInvitees by remember { mutableStateOf<Set<User>>(emptySet()) }
        var ownerNameSearch by remember { mutableStateOf("") }
        var inviteDropdownExpanded by remember { mutableStateOf(false) }

        LaunchedEffect(initialLottery) {
            if (initialLottery != null) {
                numberOfWinners = initialLottery.numberOfWinners.toString()
                waitlistCapacity = initialLottery.waitlistCapacity?.toString() ?: ""
                regStartMillis = initialLottery.registrationStart
                regEndMillis = initialLottery.registrationEnd
                bookingStartMillis = initialLottery.bookingStart
                bookingEndMillis = initialLottery.bookingEnd
                availStart = initialLottery.availableStartDate
                availEnd = initialLottery.availableEndDate
                blockedDates = initialLottery.blockedDates.toSet()
                blockedDatesByCampsite =
                    if (initialLottery.blockedDatesByCampsite.isNotEmpty()) {
                        initialLottery.blockedDatesByCampsite.mapValues { (_, dates) ->
                            dates.toSet()
                        }
                    } else {
                        // Migrate older lotteries: their shared blocked dates
                        // apply to every campsite that was selected.
                        initialLottery.campsiteIds.associateWith {
                            initialLottery.blockedDates.toSet()
                        }
                    }
                val existingAvailableDays =
                    if (
                        initialLottery.availableStartDate.isNotBlank() &&
                        initialLottery.availableEndDate.isNotBlank() &&
                        initialLottery.availableEndDate >= initialLottery.availableStartDate
                    ) {
                        DateUtils.datesBetween(
                            initialLottery.availableStartDate,
                            initialLottery.availableEndDate
                        ).size
                    } else {
                        0
                    }

                maxBookingDays = initialLottery.maxBookingDays.coerceAtLeast(1)

                limitBookingDays =
                    existingAvailableDays > 0 &&
                            initialLottery.maxBookingDays < existingAvailableDays
            }
        }

        val resolvedOwnerId = ownerId.ifBlank {
            FirebaseAuth
                .getInstance()
                .currentUser?.uid ?: deviceID }
        val availableDaysCount =
            if (
                availStart.isNotBlank() &&
                availEnd.isNotBlank() &&
                availEnd >= availStart
            ) {
                DateUtils.datesBetween(availStart, availEnd).size
            } else {
                0
            }

        // Keep the selected limit inside the current available date range.
        val safeMaxBookingDays = maxBookingDays.coerceIn(
            1,
            availableDaysCount.coerceAtLeast(1)
        )

        // If the option is off, use the entire available date range.
        val effectiveMaxBookingDays =
            if (limitBookingDays) safeMaxBookingDays
            else availableDaysCount.coerceAtLeast(1)

        val isEditMode = initialLottery != null
        // A joining owner edits a lottery owned by someone else: their own campsites are
        // theirs to put in OR take out, but nothing else is — so the parameter fields
        // stay read-only below, the invitation picker is not drawn at all, the picker
        // starts at their own campsites the lottery already covers, and the save takes
        // the joining-owner path that keeps the lottery as its primary owner wrote it
        // apart from the campsites the editor controls.
        val isJoiningOwnerEdit = initialLottery != null && initialLottery.ownerId != resolvedOwnerId

        val lotteryToSave = Lottery(
            ownerId = resolvedOwnerId,
            campsiteIds = selectedCampsites.map { it.id },
            // The owners checked in the invitation picker are invited with this lottery;
            // the model refuses self-invites and repeats, so the save stays honest even
            // if the picker was left checked oddly.
            invitedOwnerIds = checkedInvitees.map { it.id },
            numberOfWinners = numberOfWinners.toIntOrNull() ?: 0,
            waitlistCapacity = waitlistCapacity.toIntOrNull(), // null if blank
            registrationStart = regStartMillis ?: 0L,
            // The pickers hand back the START of the last chosen day, so an end date is
            // moved to the last millisecond of that day: registration and booking then
            // stay open through the whole day the owner picked.
            registrationEnd = regEndMillis?.let { endOfUtcDay(it) } ?: 0L,
            // Booking may open on the day registration ends, and the model refuses a
            // booking start before the registration end, so that start waits for it.
            bookingStart = bookingStartMillis?.let { start ->
                regEndMillis?.let { end -> maxOf(start, endOfUtcDay(end)) } ?: start
            } ?: 0L,
            bookingEnd = bookingEndMillis?.let { endOfUtcDay(it) } ?: 0L,
            availableStartDate = availStart,
            availableEndDate = availEnd,
            blockedDates = blockedDates.sorted(),
            blockedDatesByCampsite = blockedDatesByCampsite.mapValues { (_, dates) ->
                dates.sorted()
            },
            drawn = initialLottery?.drawn ?: false,
            winnerIds = initialLottery?.winnerIds.orEmpty(),
            joinedOwnerIds = initialLottery?.joinedOwnerIds.orEmpty(),
            maxBookingDays = effectiveMaxBookingDays
        ).apply {
            if (initialLottery != null && initialLottery.id.isNotBlank()) {
                id = initialLottery.id
            }
        }

        // A joining owner adds to the lottery AS ITS PRIMARY OWNER WROTE IT: the form's own
        // fields (owner, invitations, parameters) belong to the creator's edit path only, so
        // the joining save starts from the record on file and only the campsite is added.
        val lotteryToSaveAgainst = if (isJoiningOwnerEdit) initialLottery ?: lotteryToSave else lotteryToSave

        LaunchedEffect(resolvedOwnerId) {
            if (resolvedOwnerId.isNotBlank()) {
                controller.loadOwnerCampsites(resolvedOwnerId) { fetchedCampsites ->
                    ownerCampsitesList = fetchedCampsites
                    // The picker starts at what the lottery already has checked, on both
                    // edit paths: an editor's unchecked campsite is one they took OUT, so
                    // a picker that started empty would read as one that removed every
                    // campsite the lottery covers.
                    if (initialLottery != null && selectedCampsites.isEmpty()) {
                        selectedCampsites = fetchedCampsites.filter { it.id in initialLottery.campsiteIds }.toSet()
                    }
                }
                // A primary owner owns the whole booking, so a campsite an invited owner
                // added is theirs to take out as well: the picker shows it, already
                // checked, and leaving it unchecked is what removes it. A joining owner
                // has no say about someone else's campsite, so nothing extra is shown
                // to them.
                if (initialLottery != null && !isJoiningOwnerEdit) {
                    controller.loadCampsitesCoveredBy(resolvedOwnerId) { coveredCampsites ->
                        val notTheirOwn = coveredCampsites.filter {
                            it.id in initialLottery.campsiteIds && it.ownerId != resolvedOwnerId
                        }
                        if (notTheirOwn.isNotEmpty()) {
                            ownerCampsitesList = ownerCampsitesList + notTheirOwn
                            selectedCampsites = selectedCampsites + notTheirOwn.toSet()
                        }
                    }
                }
            }
        }

        // Invitations are only for other accounts, so the current viewer is never offered
        // as a candidate; editing keeps the lottery's pending invitations checked.
        // Co-owner candidates (US 02.04.08, extended for the admin-as-owner story): an
        // account holding the owner setting is offered as an owner. Admin accounts are
        // offered too when the creator is themselves an admin acting as an owner, so an
        // admin creator can put other admins on the multi-owner list; an admin that also
        // holds the owner setting is offered on the owner rule either way.
        LaunchedEffect(resolvedOwnerId, initialLottery) {
            if (resolvedOwnerId.isNotBlank()) {
                userRepository.getAll(
                    onSuccess = { users ->
                        val creatorActsAsAdminOwner =
                            users.any { it.id == deviceID && it.hasRole(Role.ADMIN) }
                        invitedOwnerCandidates = users.filter { candidate ->
                            candidate.id != resolvedOwnerId &&
                                    candidate.id != deviceID &&
                                    (
                                            candidate.hasRole(Role.OWNER) ||
                                                    (candidate.hasRole(Role.ADMIN) && creatorActsAsAdminOwner)
                                            )
                        }
                        if (initialLottery != null) {
                            checkedInvitees = users.filter { it.id in initialLottery.invitedOwnerIds }.toSet()
                        }
                    },
                    onFailure = { }
                )
            }
        }

        fun formatDateRange(start: Long?, end: Long?): String {
            if (start == null || end == null) return ""
            // The picker's boundaries are UTC-midnight millis (DateRangePickerModal);
            // formatting them in the device timezone would show the day before on
            // devices west of UTC, so the calendar day is kept on the UTC basis.
            return "${utcDateWordsOf(start)} - ${utcDateWordsOf(end)}"
        }

        val canEditLotteryPeriods = !isEditMode
        val today = DateUtils.today()

// Take local snapshots of the delegated Compose state properties.
        val currentRegStartMillis = regStartMillis
        val currentRegEndMillis = regEndMillis
        val currentBookingStartMillis = bookingStartMillis
        val currentBookingEndMillis = bookingEndMillis

        val bookingEndDate = currentBookingEndMillis
            ?.takeIf { it > 0L }
            ?.let { DateUtils.utcDate(it) }

        val registrationStartDate = currentRegStartMillis
            ?.takeIf { it > 0L }
            ?.let { DateUtils.utcDate(it) }

        val registrationEndDate = currentRegEndMillis
            ?.takeIf { it > 0L }
            ?.let { DateUtils.utcDate(it) }

// Booking may open ON the day registration ends; the draw itself is what gates bookings.
        val earliestBooking = registrationEndDate

        val registrationError = when {
            currentRegStartMillis != null &&
                    currentRegEndMillis != null &&
                    registrationStartDate != null &&
                    registrationStartDate < today ->
                "Registration dates can't be in the past."

            currentRegStartMillis != null &&
                    currentRegEndMillis != null &&
                    currentRegEndMillis < currentRegStartMillis ->
                "Registration end date must be on or after its start date."

            else -> null
        }

        val bookingError = when {
            currentBookingStartMillis != null &&
                    currentBookingEndMillis != null &&
                    currentRegEndMillis != null &&
                    currentBookingStartMillis < currentRegEndMillis ->
                "Booking cannot start before the day registration ends."

            currentBookingStartMillis != null &&
                    currentBookingEndMillis != null &&
                    currentBookingEndMillis < currentBookingStartMillis ->
                "Booking end date must be on or after its start date."

            else -> null
        }
        // Stays start the day after booking ends, and never in the past
        val earliestAvailable = maxOf(today, bookingEndDate?.let { DateUtils.dayAfter(it) } ?: today)
        val availabilityError = when {
            // the owner moved the booking period after picking the range
            availStart.isNotBlank() && bookingEndDate != null && availStart <= bookingEndDate ->
                "Available dates must start after the booking period ends. Pick them again."
            availStart.isNotBlank() && !isEditMode && availStart < today ->
                "Available dates can't be in the past."
            else -> null
        }
        // The numeric fields answer the same way the date fields do: the reason a value
        // fails is drawn under the field it came from, not only in the list by the save
        // button. A blank field is not a failure, it is a field not filled in yet.
        val winnersCount = numberOfWinners.toIntOrNull() ?: 0
        val winnersError = when {
            numberOfWinners.isNotBlank() && winnersCount < 1 ->
                "Must be at least 1."
            numberOfWinners.isNotBlank() && winnersCount >= Int.MAX_VALUE ->
                "Must be below ${Int.MAX_VALUE}."
            else -> null
        }

        val capacityCount = waitlistCapacity.toIntOrNull() ?: 0
        val capacityError = when {
            waitlistCapacity.isNotBlank() && capacityCount < winnersCount ->
                "Must be at least the number of winners ($winnersCount), or blank for unlimited."
            else -> null
        }

        // One lottery at a time per campsite: the same read the join path answers from says
        // whether a campsite picked here already stands in a lottery that has not been drawn.
        var blockedByUndrawnLottery by remember { mutableStateOf(false) }
        LaunchedEffect(selectedCampsites.map { it.id }, initialLottery?.id) {
            controller.hasUndrawnLotteryFor(
                campsiteIds = selectedCampsites.map { it.id },
                excludingId = initialLottery?.id ?: "",
                onResult = { blocked -> blockedByUndrawnLottery = blocked }
            )
        }

        // Create sets the range. Edit shows it read-only and blocks dates instead,
        // unless the lottery predates this feature and has no range yet.
        val canEditRange = !isEditMode || initialLottery?.availableStartDate.isNullOrBlank()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { navigateBackwards() },
                    modifier = Modifier.testTag("lottery_edit_back").padding(end = 8.dp)
                ) {
                    Text(text = "Back")
                }
                Text(
                    text = if (isEditMode) "Edit Lottery" else "Create Lottery",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Multiple Campsites Dropdown Selection (Checkbox Dropdown)
            ExposedDropdownMenuBox(
                expanded = dropdownExpanded,
                onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = if (selectedCampsites.isEmpty()) "" else selectedCampsites.joinToString(", ") { campsiteLabelOf(it) },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Pick Campsites") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded)
                    },
                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                    modifier = Modifier
                        .testTag("campsite_picker_field")
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )

                ExposedDropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    if (ownerCampsitesList.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No campsites available") },
                            modifier = Modifier.testTag("campsite_picker_choice"),
                            onClick = { dropdownExpanded = false }
                        )
                    } else {
                        ownerCampsitesList.forEach { campsite ->
                            val isSelected = campsite in selectedCampsites
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = null
                                        )
                                        Column {
                                            Text(
                                                text = campsite.campName,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium
                                            )
                                            if (campsite.campLoc.isNotBlank()) {
                                                Text(
                                                    text = campsite.campLoc,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("campsite_picker_choice"),
                                onClick = {
                                    selectedCampsites = if (isSelected) {
                                        selectedCampsites - campsite
                                    } else {
                                        selectedCampsites + campsite
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Invite Owners: an optional name search narrows the list of the app's
            // other owners, and any number of them may be checked to receive an
            // invitation to join this lottery (US 02.04.08). Only the primary owner's
            // edit path offers them: an owner who joined by invitation cannot invite
            // anyone further, so the picker is not drawn for them at all.
            if (!isJoiningOwnerEdit) {
                OutlinedTextField(
                    value = ownerNameSearch,
                    onValueChange = { ownerNameSearch = it },
                    label = { Text("Search Owners by Name (optional)") },
                    modifier = Modifier.testTag("owner_search_field").fillMaxWidth()
                )

                val inviteeChoices = invitedOwnerCandidates.filter {
                    ownerNameSearch.isBlank() ||
                            it.name.contains(ownerNameSearch, ignoreCase = true) ||
                            it.id.contains(ownerNameSearch, ignoreCase = true)
                }

                ExposedDropdownMenuBox(
                    expanded = inviteDropdownExpanded,
                    onExpandedChange = { inviteDropdownExpanded = !inviteDropdownExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = if (checkedInvitees.isEmpty()) "" else checkedInvitees.joinToString(", ") { profileLabelOf(it.id, listOf(it)) },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Invite Owners") },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = inviteDropdownExpanded)
                        },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        // the menu anchors on this field; without the anchor the panel
                        // below has no owner and the dropdown never opens (regression 4)
                        modifier = Modifier
                            .testTag("invite_field")
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )

                    // The invited-owner list is a dropdown menu, the same shape the campsite
                    // picker above uses: tapping a row checks that owner, and every candidate
                    // the app holds is offered.
                    ExposedDropdownMenu(
                        expanded = inviteDropdownExpanded,
                        onDismissRequest = { inviteDropdownExpanded = false }
                    ) {
                        if (inviteeChoices.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No other owners to invite") },
                                modifier = Modifier.testTag("invite_choice"),
                                onClick = { inviteDropdownExpanded = false }
                            )
                        } else {
                            inviteeChoices.forEach { candidate ->
                                val isSelected = candidate in checkedInvitees
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = null
                                            )
                                            Column {
                                                Text(
                                                    text = profileLabelOf(candidate.id, listOf(candidate)),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("invite_choice"),
                                    onClick = {
                                        checkedInvitees = if (isSelected) {
                                            checkedInvitees - candidate
                                        } else {
                                            checkedInvitees + candidate
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (blockedByUndrawnLottery) {
                Text(
                    text = "One of these campsites is already in a lottery that has not been drawn. A campsite can only be in one lottery at a time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("lottery_duplicate_notice")
                )
            }

            if (!isJoiningOwnerEdit) {
                OutlinedTextField(
                    value = numberOfWinners,
                    onValueChange = { numberOfWinners = it },
                    label = { Text("Number of Winners") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = winnersError != null,
                    supportingText = {
                        Text(
                            winnersError
                                ?: "How many entrants win this lottery"
                        )
                    },
                    modifier = Modifier.testTag("winners_field").fillMaxWidth()
                )

                OutlinedTextField(
                    value = waitlistCapacity,
                    onValueChange = { waitlistCapacity = it },
                    label = { Text("Waitlist Capacity (leave blank for unlimited)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = capacityError != null,
                    supportingText = {
                        Text(
                            capacityError
                                ?: "Leave blank to let any number of entrants in"
                        )
                    },
                    modifier = Modifier.testTag("waitlist_field").fillMaxWidth()
                )

                // Registration Date Range Picker
                OutlinedTextField(
                    value = if (regStartMillis == null || regEndMillis == null) {
                        ""
                    } else {
                        "${utcDateWordsOf(regStartMillis!!)} - ${utcDateWordsOf(regEndMillis!!)}"
                    },
                    onValueChange = {},
                    readOnly = true,
                    enabled = canEditLotteryPeriods,
                    label = { Text("Registration Period") },
                    isError = registrationError != null,
                    supportingText = {
                        Text(
                            registrationError
                                ?: "The period when users can enter the lottery"
                        )
                    },
                    trailingIcon = {
                        TextButton(
                            modifier = Modifier.testTag("registration_period_open"),
                            enabled = canEditLotteryPeriods,
                            onClick = {
                                if (canEditLotteryPeriods) {
                                    showRegDatePicker = true
                                }
                            }
                        ) {
                            Text("Select")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("registration_period_field")
                        .clickable(
                            enabled = canEditLotteryPeriods,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showRegDatePicker = true
                        }
                )

                // Booking Date Range Picker
                OutlinedTextField(
                    value = if (bookingStartMillis == null || bookingEndMillis == null) {
                        ""
                    } else {
                        "${utcDateWordsOf(bookingStartMillis!!)} - ${utcDateWordsOf(bookingEndMillis!!)}"
                    },
                    onValueChange = {},
                    readOnly = true,
                    enabled = canEditLotteryPeriods,
                    label = { Text("Booking Period") },
                    isError = bookingError != null,
                    supportingText = {
                        Text(
                            bookingError
                                ?: if (earliestBooking != null) {
                                    "The period lottery winners can book their campsite"
                                } else {
                                    "Set the registration period first"
                                }
                        )
                    },
                    trailingIcon = {
                        TextButton(
                            modifier = Modifier.testTag("booking_period_open"),
                            enabled = canEditLotteryPeriods && earliestBooking != null,
                            onClick = {
                                if (canEditLotteryPeriods && earliestBooking != null) {
                                    showBookingDatePicker = true
                                }
                            }
                        ) {
                            Text("Select")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("booking_period_field")
                        .clickable(
                            enabled = canEditLotteryPeriods && earliestBooking != null,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showBookingDatePicker = true
                        }
                )

                if (canEditRange) {
                    AvailableDatesField(
                        start = availStart,
                        end = availEnd,
                        earliestSelectable = earliestAvailable,
                        enabled = bookingEndDate != null,
                        errorText = availabilityError,
                        onChange = { newStart, newEnd ->
                            availStart = newStart
                            availEnd = newEnd
                            blockedDates = emptySet() // blocks belonged to the old range
                        }
                    )
                } else {
                    OutlinedTextField(
                        value = "${dateWordsOfIsoText(availStart)} - ${dateWordsOfIsoText(availEnd)}",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Available Dates") },
                        modifier = Modifier.testTag("available_dates_readonly").fillMaxWidth()
                    )
                }

                // Optional maximum consecutive booking days.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = limitBookingDays,
                            enabled = availableDaysCount > 0,
                            onCheckedChange = { enabled ->
                                limitBookingDays = enabled

                                if (enabled) {
                                    maxBookingDays = 1
                                }
                            },
                            modifier = Modifier.testTag("limit_booking_days_toggle")
                        )

                        Text(
                            text = "Set maximum consecutive booking days",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Text(
                        text = if (availableDaysCount == 0) {
                            "Set available dates first"
                        } else if (limitBookingDays) {
                            "Winners can book up to this many consecutive days"
                        } else {
                            "No limit: winners can book up to $availableDaysCount available days"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp)
                    )

                    if (limitBookingDays && availableDaysCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RepeatableArrowButton(
                                arrow = "↓",
                                description = "Decrease maximum booking days",
                                enabled = safeMaxBookingDays > 1,
                                onClick = {
                                    maxBookingDays = (safeMaxBookingDays - 1).coerceAtLeast(1)
                                }
                            )

                            Text(
                                text = safeMaxBookingDays.toString(),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(horizontal = 32.dp)
                                    .testTag("max_booking_days_value")
                            )

                            RepeatableArrowButton(
                                arrow = "↑",
                                description = "Increase maximum booking days",
                                enabled = safeMaxBookingDays < availableDaysCount,
                                onClick = {
                                    maxBookingDays =
                                        (safeMaxBookingDays + 1).coerceAtMost(availableDaysCount)
                                }
                            )
                        }
                    }
                }

                if (isEditMode && availStart.isNotBlank() && availEnd.isNotBlank()) {
                    selectedCampsites
                        .sortedBy { it.campName }
                        .forEach { campsite ->

                            BlockedDatesField(
                                availableStart = availStart,
                                availableEnd = availEnd,
                                blocked = blockedDatesByCampsite[campsite.id].orEmpty(),
                                campsiteName = campsite.campName,
                                onChange = { newDates ->
                                    blockedDatesByCampsite =
                                        blockedDatesByCampsite.toMutableMap().apply {
                                            put(campsite.id, newDates)
                                        }
                                }
                            )
                        }
                }
            } else {
                Text(
                    text = "You joined this lottery, so only your own campsites can be changed.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            val lotteryValidationErrors =
                lotteryToSave.validationErrors(
                    System.currentTimeMillis(),
                    isEditMode = isEditMode
                )

            if (lotteryValidationErrors.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Please fix the following issues:",
                        color = MaterialTheme.colorScheme.error
                    )

                    lotteryValidationErrors.forEach { error ->
                        Text(
                            text = "• $error",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { navigateBackwards() },
                    modifier = Modifier.testTag("lottery_cancel").weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    // A campsite that already stands in an undrawn lottery takes no second
                    // one; the notice above names which campsite is the clash.
                    enabled = !blockedByUndrawnLottery &&
                            lotteryToSaveAgainst.isValid(
                                System.currentTimeMillis(),
                                isEditMode = isEditMode
                            ),
                    onClick = {
                        if (isJoiningOwnerEdit) {
                            // Joining owners add their own campsite to the lottery as it is
                            // on file: its primary owner and every parameter stay exactly as
                            // they were written, and no second lottery is ever made.
                            controller.saveCampsitesEditedBy(
                                editorId = resolvedOwnerId,
                                lottery = lotteryToSaveAgainst,
                                selectedCampsiteIds = selectedCampsites.map { it.id },
                                onSuccess = {
                                    navigateBackwards()
                                },
                                onFailure = { exception ->
                                }
                            )
                        } else {
                            //Call controller to save to Firestore
                            controller.saveLottery(
                                lottery = lotteryToSave,
                                onSuccess = {
                                    navigateBackwards()
                                },
                                onFailure = { exception ->
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("lottery_save").weight(1f)
                ) {
                    Text(if (isEditMode) "Update" else "Save")
                }
            }

            if (isEditMode && !isJoiningOwnerEdit && initialLottery != null) {
                // feature 1: only the lottery's own admin — the creator — may force it to
                // close and draw now; the booking window moves onto today so the whole
                // lifecycle can be tested
                val closingLottery = initialLottery
                // A lottery is force-closed once: once the draw is stored the button is
                // no longer offered, and the edit form is left so the lottery view shows
                // the closed record rather than the parameters this form still holds.
                var forceClosed by remember { mutableStateOf(false) }
                Button(
                    enabled = !forceClosed && !closingLottery.drawn && !isForceClosing,
                    onClick = {
                        showForceCloseDialog = true
                    },
                    modifier = Modifier.testTag("force_close").fillMaxWidth().padding(top = 12.dp)
                ) {
                    Text("Force Close")
                }
            }
        }
        if (showForceCloseDialog && initialLottery != null) {
            val closingLottery = initialLottery

            AlertDialog(
                onDismissRequest = {
                    showForceCloseDialog = false
                },
                title = {
                    Text("Force Close Lottery")
                },
                text = {
                    Text("Are you sure you want to close and draw this lottery?")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showForceCloseDialog = false
                            isForceClosing = true

                            controller.forceCloseLottery(
                                lottery = closingLottery,
                                nameOfCampsite = { id ->
                                    ownerCampsitesList.firstOrNull { it.id == id }?.campName
                                        ?: id
                                },
                                onLotteryUpdated = { updatedLottery ->
                                    onLotteryUpdated(updatedLottery)
                                },
                                onDone = { success ->
                                    isForceClosing = false

                                    if (success) {
                                        Toast.makeText(
                                            context,
                                            "Lottery closed successfully",
                                            Toast.LENGTH_SHORT
                                        ).show()

                                        navigateBackwards()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            model.statusMessage,
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            )
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showForceCloseDialog = false
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Modals for Date Range Pickers
        // Registration Date Picker
        if (showRegDatePicker) {
            DateRangePickerModal(
                title = "Select registration period",
                selectableDates = DateWindow(
                    earliest = today
                ),
                initialDisplayedMonthMillis = regStartMillis ?: todayAsPickerMillis(),
                onDateRangeSelected = { (start, end) ->
                    regStartMillis = start
                    regEndMillis = end
                },
                onDismiss = { showRegDatePicker = false }
            )
        }

        // Booking Date Picker
        if (showBookingDatePicker && earliestBooking != null) {
            DateRangePickerModal(
                title = "Select booking period",
                selectableDates = DateWindow(
                    earliest = earliestBooking
                ),
                initialDisplayedMonthMillis = bookingStartMillis
                    ?: toPickerMillis(earliestBooking),
                onDateRangeSelected = { (start, end) ->
                    bookingStartMillis = start
                    bookingEndMillis = end
                },
                onDismiss = { showBookingDatePicker = false }
            )
        }
    }
}

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

/** The last millisecond of the UTC day [utcMillis] falls on; applying it twice changes nothing. */
private fun endOfUtcDay(utcMillis: Long): Long =
    utcMillis - utcMillis % DAY_MILLIS + DAY_MILLIS - 1