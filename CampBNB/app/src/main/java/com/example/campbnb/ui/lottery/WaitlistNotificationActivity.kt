package com.example.campbnb.ui.lottery

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.data.UserRepository
import com.example.campbnb.models.CampsiteWaitlist
import com.example.campbnb.models.User
import com.example.campbnb.ui.components.campsiteLabelOf
import com.example.campbnb.ui.components.dateAndTimeWordsOf
import com.example.campbnb.ui.components.profileLabelOf
import com.example.campbnb.ui.shared.AppViewModificationIsValidForCurrentWindowChecker
import com.example.campbnb.ui.theme.ScreenGradient
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSetting
import com.google.firebase.auth.FirebaseAuth

/** Longest subject and message an owner may write for a waitlist notice. */
private const val MAX_TITLE_LENGTH = 80
private const val MAX_MESSAGE_LENGTH = 500

/**
 * The owner's "Waitlists" screens: the campsites that have a waitlist, one campsite's
 * waitlist with its "Send Waitlist Notification" button, and the page where the owner writes
 * the notice and confirms sending it.
 *
 * Every screen loads what it draws through [LotteryController], so a notice always goes to
 * the waitlist as it is when the owner presses send.
 *
 * @property returnHome Navigates to the home screen when the current view may not open this screen.
 * @property navigateBackwards Navigates one screen back.
 * @property onOpenWaitlist Opens the waitlist of the campsite whose id it is given.
 * @property onWriteNotification Opens the notice page for the campsite whose id it is given.
 * @property onNotificationSent Called after a notice was sent, to leave the notice page.
 * @property appViewSettings Current view settings used for window verification and access checks.
 */
class WaitlistNotificationActivity(
    val returnHome: () -> Unit,
    val navigateBackwards: () -> Unit,
    val onOpenWaitlist: (String) -> Unit,
    val onWriteNotification: (String) -> Unit,
    val onNotificationSent: () -> Unit,
    val appViewSettings: AppViewSetting
) {

    /**
     * Lists every campsite that has at least one entrant waiting.
     *
     * @param controller The controller that reads the waitlists.
     * @param deviceID Fallback owner id when no signed-in account is present, as in the lottery list.
     */
    @Composable
    fun Waitlists(
        controller: LotteryController,
        deviceID: String
    ) {
        GuardOwnerOnly()
        val ownerId = ownerIdOf(deviceID)
        val (waitlists, loaded) = rememberWaitlists(controller, ownerId)

        WaitlistFrame(title = "Waitlists", backTag = "waitlists_back") {
            when {
                !loaded -> Text("Loading waitlists…", color = Color.Gray)
                waitlists.isEmpty() -> Text(
                    text = "None of your campsites has a waitlist yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray,
                    modifier = Modifier.testTag("waitlists_empty")
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(waitlists, key = { it.campsite.id }) { waitlist ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("waitlist_campsite_row")
                                .clickable { onOpenWaitlist(waitlist.campsite.id) },
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = campsiteLabelOf(waitlist.campsite),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = entrantCountWords(waitlist.entrantIds.size),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.Gray
                                    )
                                }
                                Text("›", fontSize = 28.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * One campsite's waitlist: who joined and when, with the "Send Waitlist Notification" button.
     *
     * @param controller The controller that reads the waitlists.
     * @param userRepository The saved profiles, which give an entrant reference the name to show.
     * @param campsiteId The campsite whose waitlist is shown.
     * @param deviceID Fallback owner id when no signed-in account is present.
     */
    @Composable
    fun WaitlistDetails(
        controller: LotteryController,
        userRepository: UserRepository,
        campsiteId: String,
        deviceID: String
    ) {
        GuardOwnerOnly()
        val ownerId = ownerIdOf(deviceID)
        val (waitlists, loaded) = rememberWaitlists(controller, ownerId)
        val waitlist = waitlists.firstOrNull { it.campsite.id == campsiteId }

        var knownUsers by remember { mutableStateOf<List<User>>(emptyList()) }
        LaunchedEffect(campsiteId) {
            userRepository.getAll(
                onSuccess = { users -> knownUsers = users },
                onFailure = { }
            )
        }

        WaitlistFrame(
            title = waitlist?.let { campsiteLabelOf(it.campsite) } ?: "Waitlist",
            backTag = "waitlist_details_back"
        ) {
            when {
                !loaded -> Text("Loading waitlist…", color = Color.Gray)
                waitlist == null -> Text(
                    text = "This campsite has no waitlist.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )
                else -> {
                    val entrants = waitlist.entries
                        .filter { it.userId.isNotBlank() }
                        .groupBy { it.userId }
                        .map { (userId, theirs) -> userId to theirs.minOf { it.joinedAt } }
                        .sortedBy { it.second }

                    Text(
                        text = "On the waitlist (${entrants.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entrants, key = { it.first }) { (userId, joinedAt) ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = profileLabelOf(userId, knownUsers),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Joined: " +
                                                if (joinedAt == 0L) "N/A" else dateAndTimeWordsOf(joinedAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { onWriteNotification(waitlist.campsite.id) },
                        enabled = entrants.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("send_waitlist_notification"),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Send Waitlist Notification",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    /**
     * The page where the owner writes the notice and, after a confirmation pop-up, sends it.
     *
     * The notice has a subject and a message, both required. Sending cannot be undone, so
     * the send button only opens a pop-up; nothing is stored until the owner confirms there.
     *
     * @param controller The controller that reads the waitlists and sends the notice.
     * @param campsiteId The campsite whose waitlist is told.
     * @param deviceID Fallback owner id when no signed-in account is present.
     */
    @Composable
    fun WaitlistNotify(
        controller: LotteryController,
        campsiteId: String,
        deviceID: String
    ) {
        GuardOwnerOnly()
        val ownerId = ownerIdOf(deviceID)
        val context = LocalContext.current
        val (waitlists, loaded) = rememberWaitlists(controller, ownerId)
        val waitlist: CampsiteWaitlist? = waitlists.firstOrNull { it.campsite.id == campsiteId }

        var title by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var showConfirmation by remember { mutableStateOf(false) }
        var sending by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf("") }

        val readyToSend = title.isNotBlank() && message.isNotBlank() && waitlist != null && !sending

        WaitlistFrame(title = "Send Notification", backTag = "waitlist_notify_back") {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!loaded) {
                    Text("Loading waitlist…", color = Color.Gray)
                    return@Column
                }
                if (waitlist == null) {
                    Text(
                        text = "This campsite has no waitlist.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                    return@Column
                }

                val count = waitlist.entrantIds.size
                Text(
                    text = "To: everyone on the waitlist for ${campsiteLabelOf(waitlist.campsite)} " +
                            "(${entrantCountWords(count)})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(MAX_TITLE_LENGTH) },
                    label = { Text("Subject") },
                    supportingText = { Text("${title.length}/$MAX_TITLE_LENGTH") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("waitlist_notification_title")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(MAX_MESSAGE_LENGTH) },
                    label = { Text("Message") },
                    supportingText = { Text("${message.length}/$MAX_MESSAGE_LENGTH") },
                    minLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("waitlist_notification_message")
                )

                Text(
                    text = "Entrants always find this in their in-app inbox. Entrants who " +
                            "turned off push notifications will not also get a push.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )

                if (errorText.isNotBlank()) {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("waitlist_notification_error")
                    )
                }

                Button(
                    onClick = { showConfirmation = true },
                    enabled = readyToSend,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("waitlist_notification_send"),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (sending) "Sending…" else "Send",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (showConfirmation && waitlist != null) {
            val count = waitlist.entrantIds.size
            AlertDialog(
                onDismissRequest = { showConfirmation = false },
                title = { Text("Send notification?") },
                text = {
                    Text(
                        "This will notify ${entrantCountWords(count)} on the waitlist for " +
                                "${campsiteLabelOf(waitlist.campsite)}. Once sent, it cannot " +
                                "be undone."
                    )
                },
                confirmButton = {
                    TextButton(
                        modifier = Modifier.testTag("waitlist_notification_confirm"),
                        onClick = {
                            showConfirmation = false
                            sending = true
                            errorText = ""
                            controller.sendWaitlistNotification(
                                ownerId = ownerId,
                                waitlist = waitlist,
                                title = title,
                                message = message
                            ) { result ->
                                sending = false
                                result.onSuccess { sent ->
                                    Toast.makeText(
                                        context,
                                        "Notification sent to ${entrantCountWords(sent)}.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onNotificationSent()
                                }.onFailure { error ->
                                    errorText = "Could not send the notification: ${error.message}"
                                }
                            }
                        }
                    ) {
                        Text("Send")
                    }
                },
                dismissButton = {
                    TextButton(
                        modifier = Modifier.testTag("waitlist_notification_cancel"),
                        onClick = { showConfirmation = false }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    }

    // --- shared pieces -------------------------------------------------------------------

    /** Sends the viewer home when their current view may not use the owner screens. */
    @Composable
    private fun GuardOwnerOnly() {
        AppViewModificationIsValidForCurrentWindowChecker(
            returnHome,
            appViewSettings,
            listOf(
                AppView.EntrantView,
                AppView.AdminView
            )
        )
    }

    /** Same owner id the lottery list uses, so the lotteries it shows are the ones read here. */
    private fun ownerIdOf(deviceID: String): String =
        FirebaseAuth.getInstance().currentUser?.uid ?: deviceID

    /** Loads the campsites' waitlists once per owner; the flag says the read has answered. */
    @Composable
    private fun rememberWaitlists(
        controller: LotteryController,
        ownerId: String
    ): Pair<List<CampsiteWaitlist>, Boolean> {
        var waitlists by remember { mutableStateOf<List<CampsiteWaitlist>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        LaunchedEffect(ownerId) {
            if (ownerId.isNotBlank()) {
                controller.loadCampsiteWaitlists(ownerId) { result ->
                    waitlists = result
                    loaded = true
                }
            }
        }
        return waitlists to loaded
    }

    /** The green screen with a Back button, a title and a white content panel. */
    @Composable
    private fun WaitlistFrame(
        title: String,
        backTag: String,
        content: @Composable ColumnScope.() -> Unit
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ScreenGradient)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(modifier = Modifier.testTag(backTag), onClick = navigateBackwards) {
                        Text("Back")
                    }
                    Text(
                        text = title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(48.dp))
                }

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(32.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }

    private fun entrantCountWords(count: Int): String =
        if (count == 1) "1 entrant" else "$count entrants"
}