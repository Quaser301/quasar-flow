package com.example.campbnb.ui.admin

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.campbnb.controller.Conversations
import com.example.campbnb.data.MessageRepository
import com.example.campbnb.models.Message
import com.example.campbnb.models.User
import com.example.campbnb.models.UserModel
import com.example.campbnb.ui.components.profileLabelOf
import com.example.campbnb.ui.shared.BarWithBackChevronAndHeaderCentered
import com.example.campbnb.ui.shared.observeModel

// Implemented with help from Claude Sonnet 5.5

/**
 * One owner in the Messages subview: who they are and how many messages they sent.
 * A view over the saved messages; nothing here is written to the database.
 *
 * @property ownerId The id of the campsite owner.
 * @property nameLabel The owner's display name (or a placeholder when unknown).
 * @property messageCount How many messages this owner has sent to entrants.
 */
class OwnerMessageRow(
    val ownerId: String,
    val nameLabel: String,
    val messageCount: Int
) {}

/**
 * The order an owner takes in the list: the display name lowercased, so capitalization never
 * changes the order; owners with no name, or no saved profile, sort last.
 *
 * @param label The owner's display label.
 * @return The sort key.
 */
private fun ownerSortKeyOf(label: String): String {
    if (label.startsWith("(") || label.startsWith("unknown (")) {
        return "zz~" + label
    }
    return label.lowercase()
}

/**
 * The owners the admin can open: every owner who sent at least one message, sorted
 * alphabetically by display name (US 03.12.01).
 *
 * @param messages Every saved message.
 * @param users The saved users, used to turn owner ids into names.
 * @return One row per owner; no owner messages means no rows.
 */
fun ownerRowsFor(messages: List<Message>, users: List<User>): List<OwnerMessageRow> {
    val counts = mutableMapOf<String, Int>()
    for (message in messages) {
        if (message.ownerId.isNotBlank() && message.senderId == message.ownerId) {
            counts[message.ownerId] = (counts[message.ownerId] ?: 0) + 1
        }
    }

    val rows = mutableListOf<OwnerMessageRow>()
    for ((ownerId, count) in counts) {
        rows.add(OwnerMessageRow(ownerId, profileLabelOf(ownerId, users), count))
    }
    return rows.sortedBy { row -> ownerSortKeyOf(row.nameLabel) }
}

/**
 * The messages one owner sent to entrants, newest first. A message the server has not
 * stamped yet counts as newest, the same as the chat screens.
 *
 * @param ownerId The owner whose sent messages are listed.
 * @param messages Every saved message.
 * @return The owner's sent messages; none means an empty list.
 */
fun messagesFromOwner(ownerId: String, messages: List<Message>): List<Message> {
    val sent = mutableListOf<Message>()
    for (message in messages) {
        if (message.ownerId == ownerId && message.senderId == ownerId) {
            sent.add(message)
        }
    }
    return sent.sortedByDescending { message -> message.sentAt?.seconds ?: Long.MAX_VALUE }
}

/**
 * The Messages subview (US 03.12.01), three levels in one screen:
 * the owners (alphabetical), one owner's sent messages, then the read-only conversation
 * of the tapped message. There is no way to send or edit anything here.
 *
 * The back arrow (and the system back) steps up one level and leaves the screen only from
 * the owners list. The messages are read once when the screen opens.
 *
 * @param back Called when back is pressed on the owners list.
 * @param messageRepository Where every message is read from.
 * @param userModel The saved users, used to name owners and entrants. The caller loads them.
 */
@Composable
fun AdminMessagesScreen(
    back: () -> Unit,
    messageRepository: MessageRepository,
    userModel: UserModel
) {
    observeModel(userModel)
    val users = userModel.allUsers

    var messages by remember { mutableStateOf<List<Message>>(emptyList()) }
    var loadError by remember { mutableStateOf("") }
    var openOwnerId by rememberSaveable { mutableStateOf("") }
    var openReservationId by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        messageRepository.readAll(
            onSuccess = { found -> messages = found },
            onError = { error -> loadError = error.message ?: "Could not load messages." }
        )
    }

    fun stepBack() {
        if (openReservationId.isNotEmpty()) {
            openReservationId = ""
        } else if (openOwnerId.isNotEmpty()) {
            openOwnerId = ""
        } else {
            back()
        }
    }

    BackHandler(enabled = openOwnerId.isNotEmpty()) {
        stepBack()
    }

    var title = "Messages"
    if (openReservationId.isNotEmpty()) {
        title = "Conversation"
    } else if (openOwnerId.isNotEmpty()) {
        title = profileLabelOf(openOwnerId, users)
    }

    Column(Modifier.fillMaxSize()) {
        BarWithBackChevronAndHeaderCentered({ stepBack() }, title)

        if (loadError.isNotEmpty()) {
            Text(
                text = loadError,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("admin_messages_error")
            )
        }

        if (openReservationId.isNotEmpty()) {
            ReadOnlyConversation(
                ownerId = openOwnerId,
                thread = Conversations.thread(openOwnerId, openReservationId, messages),
                users = users
            )
        } else if (openOwnerId.isNotEmpty()) {
            OwnerMessageList(
                sent = messagesFromOwner(openOwnerId, messages),
                users = users,
                onOpen = { message -> openReservationId = message.reservationId }
            )
        } else {
            OwnerList(
                rows = ownerRowsFor(messages, users),
                onOpen = { row -> openOwnerId = row.ownerId }
            )
        }
    }
}

@Composable
private fun OwnerList(rows: List<OwnerMessageRow>, onOpen: (OwnerMessageRow) -> Unit) {
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No owner messages yet.", modifier = Modifier.testTag("owners_empty"))
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(items = rows, key = { row -> row.ownerId }) { row ->
            var countText = row.messageCount.toString() + " messages"
            if (row.messageCount == 1) {
                countText = "1 message"
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("owner_row_" + row.ownerId)
                    .clickable { onOpen(row) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = row.nameLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun OwnerMessageList(
    sent: List<Message>,
    users: List<User>,
    onOpen: (Message) -> Unit
) {
    if (sent.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("This owner has not sent any messages.")
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(items = sent, key = { message -> message.id }) { message ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("owner_message_" + message.id)
                    .clickable { onOpen(message) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "To " + profileLabelOf(message.recipientId, users),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = relativeTime(message.sentAt?.seconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun ReadOnlyConversation(ownerId: String, thread: List<Message>, users: List<User>) {
    var entrantLabel = ""
    val first = thread.firstOrNull()
    if (first != null) {
        entrantLabel = profileLabelOf(first.entrantId, users)
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            text = "Owner: " + profileLabelOf(ownerId, users) + "  -  Entrant: " + entrantLabel,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("read_only_thread"),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items = thread, key = { message -> message.id }) { message ->
                ReadOnlyBubble(message, fromOwner = message.senderId == ownerId)
            }
        }
    }
}

// Same look as the chat bubble. The chat's own bubble is private to its file (and that
// package declares it twice), so this small copy avoids changing it.
@Composable
private fun ReadOnlyBubble(message: Message, fromOwner: Boolean) {
    var arrangement = Arrangement.Start
    var color = MaterialTheme.colorScheme.surfaceVariant
    if (fromOwner) {
        arrangement = Arrangement.End
        color = MaterialTheme.colorScheme.primaryContainer
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = arrangement) {
        Surface(
            color = color,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(max = 280.dp)
                .testTag("message_bubble")
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(text = message.content, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = relativeTime(message.sentAt?.seconds),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun relativeTime(seconds: Long?): String {
    if (seconds == null) {
        return "Just now"
    }
    return DateUtils.getRelativeTimeSpanString(
        seconds * 1000L,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS
    ).toString()
}