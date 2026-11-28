package com.example.campbnb.ui.lottery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.ui.components.GradientButton
import com.example.campbnb.ui.components.campsiteLabelOf
import com.example.campbnb.ui.components.describeLotteryStatus
import com.example.campbnb.ui.shared.AppViewModificationIsValidForCurrentWindowChecker
import com.example.campbnb.ui.theme.ScreenGradient
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSetting
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The "Campsite(s)" line: the names the lottery's campsites are known by, in the order
 * the lottery lists them. PURE, so the names can be pinned without a device.
 *
 * @param campsiteIds The campsites the lottery covers, by id.
 * @param nameOfCampsite Resolves an id to the name it is known by; a reference the
 *     caller cannot name is answered with whatever placeholder the caller is allowed to
 *     show. No caller hands the raw key: only the admin's debug view reads keys at all.
 */
fun campsiteNamesLine(campsiteIds: List<String>, nameOfCampsite: (String) -> String): String =
    campsiteIds.map(nameOfCampsite).joinToString(", ").ifEmpty { "None" }

/**
 * 05-11-26: Prompted gemini-3.5 to create the skeleton ui. Requested A display of the selected
 * lottery details with two buttons at the bottom that's cohesive with the UI theme of the
 * home screen.
 * 06-11-26: Prompted gemini 3.6 to fill out kdocs
 *
 * @property returnHome Callback function to navigate back to the home screen.
 * @property navigateBackwards Callback function to navigate backwards in the navigation stack.
 * @property onEditLottery Callback function to navigate to the lottery edit screen for a lottery.
 * @property onViewWaitlist Callback function to navigate to the waitlist screen for a lottery.
 * @property appViewSettings Current view settings used for window verification and access checks.
 */
class LotteryDetailsActivity(
    val returnHome: () -> Unit,
    val navigateBackwards: () -> Unit,
    val onEditLottery: (Lottery?) -> Unit = {},
    val onViewWaitlist: (Lottery?) -> Unit = {},
    val appViewSettings: AppViewSetting
) {
    /**
     * Renders detailed information for a selected lottery.
     *
     * Displays status, campsites, winner count, waitlist capacity, and registration/booking
     * date ranges, along with buttons to view the waitlist or edit the lottery.
     *
     * @param model The lottery state model shown by views.
     * @param selectedLottery The [Lottery] instance whose details are displayed; null if none selected.
     */
    @Composable
    fun LotteryDetails(
        model: LotteryModel,
        selectedLottery: Lottery? = null
    ) {
        AppViewModificationIsValidForCurrentWindowChecker(
            returnHome,
            appViewSettings,
            listOf(
                AppView.EntrantView,
                AppView.AdminView
            )
        )

        // A lottery names its campsites by id, so the names are read once the lottery
        // is known — the same map the lottery monitor keeps.
        var campsitesById by remember { mutableStateOf<Map<String, Campsite>>(emptyMap()) }
        val campsiteRepo = remember { CampsiteRepository() }
        LaunchedEffect(selectedLottery) {
            if (selectedLottery != null) {
                campsiteRepo.getAll(
                    onSuccess = { all -> campsitesById = all.associateBy { it.id } },
                    onFailure = { }
                )
            }
        }

        fun formatDateRange(start: Long, end: Long): String {
            if (start == 0L || end == 0L) return "Not set"
            val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            // The picker's boundaries are UTC-midnight millis (DateRangePickerModal);
            // formatting them in the device timezone would show the day before on
            // devices west of UTC, so the calendar day is kept on the UTC basis.
            formatter.timeZone = TimeZone.getTimeZone("UTC")
            return "${formatter.format(Date(start))} - ${formatter.format(Date(end))}"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenGradient)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Header Row with Back Button & Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(modifier = Modifier.testTag("lottery_details_back"), onClick = navigateBackwards) {
                        Text("Back")
                    }
                    Text(
                        text = "Lottery Details",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Spacer(modifier = Modifier.height(8.dp))

                // White Card Container following app theme
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (selectedLottery == null) {
                            Text(
                                text = "No lottery selected.",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            )
                        } else {
                            Text(
                                text = "Lottery Information",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )

                            InfoRow("Status", describeLotteryStatus(selectedLottery.statusAt(System.currentTimeMillis())))
                            InfoRow(
                                "Campsite(s)",
                                campsiteNamesLine(selectedLottery.campsiteIds) { id ->
                                    campsiteLabelOf(campsitesById[id])
                                }
                            )
                            InfoRow("Number of Winners", "${selectedLottery.numberOfWinners}")
                            InfoRow("Waitlist Capacity", selectedLottery.waitlistCapacity?.toString() ?: "Unlimited")
                            InfoRow("Registration Period", formatDateRange(selectedLottery.registrationStart, selectedLottery.registrationEnd))
                            InfoRow("Booking Period", formatDateRange(selectedLottery.bookingStart, selectedLottery.bookingEnd))

                            Spacer(modifier = Modifier.height(8.dp))

                            // View Waitlist Button
                            GradientButton(
                                text = "View Waitlist",
                                modifier = Modifier.testTag("view_waitlist"),
                                onClick = { onViewWaitlist(selectedLottery) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                GradientButton(
                    text = "Edit Lottery",
                    modifier = Modifier.testTag("lottery_edit_open"),
                    onClick = { onEditLottery(selectedLottery) }
                )
            }
        }
    }

    /**
     * Helper composable row for displaying a labeled key-value pair.
     *
     * @param label The category title or property name.
     * @param value The value associated with the label.
     */
    @Composable
    private fun InfoRow(label: String, value: String) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
