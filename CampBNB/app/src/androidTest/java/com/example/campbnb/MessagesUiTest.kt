package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for the Messages tab:
 *  - US 01.14.01: an entrant reads and answers messages from the campsite owner.
 *  - US 02.12.01: an owner reads and answers messages from the entrant of a reservation.
 *
 * The real screen, view model and controller run on top of an in-memory message store,
 * so a sent message really comes back through the live listener, and nothing touches
 * Firebase.
 */

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.controller.MessageController
import com.example.campbnb.data.MessageRepository
import com.example.campbnb.data.ReservationRepository
import com.example.campbnb.database.Database
import com.example.campbnb.models.Message
import com.example.campbnb.models.MessageStatus
import com.example.campbnb.ui.inbox.MessagesScreen
import com.example.campbnb.viewModels.MessageViewModel
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A message store that lives in memory and tells its listeners about every change. */
private class InMemoryMessages : MessageRepository {
    val stored = mutableListOf<Message>()
    var failSends = false
    private val listeners = mutableListOf<(List<Message>) -> Unit>()

    private fun tellListeners() {
        for (listener in listeners.toList()) {
            listener(stored.toList())
        }
    }

    override fun send(message: Message, onDone: (Result<Unit>) -> Unit) {
        if (failSends) {
            onDone(Result.failure(Exception("Network down")))
            return
        }
        stored.add(message)
        tellListeners()
        onDone(Result.success(Unit))
    }

    override fun listenForUser(
        userId: String,
        onUpdate: (List<Message>) -> Unit,
        onError: (Exception) -> Unit
    ): () -> Unit {
        listeners.add(onUpdate)
        onUpdate(stored.toList())
        return { listeners.remove(onUpdate) }
    }

    override fun listenForReservation(
        reservationId: String,
        onUpdate: (List<Message>) -> Unit,
        onError: (Exception) -> Unit
    ): () -> Unit {
        return {}
    }

    override fun markRead(messageIds: List<String>, onDone: (Result<Unit>) -> Unit) {
        for (message in stored) {
            if (message.id in messageIds) {
                message.status = MessageStatus.READ
            }
        }
        tellListeners()
        onDone(Result.success(Unit))
    }

    override fun readAll(onSuccess: (List<Message>) -> Unit, onError: (Exception) -> Unit) {
        onSuccess(stored.toList())
    }
}

@RunWith(AndroidJUnit4::class)
class MessagesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val store = InMemoryMessages()
    private var clock = 1_700_000_000L

    /** A message in the chat of reservation [reservationId] between owner-1 and u1. */
    private fun message(
        reservationId: String,
        from: String,
        text: String,
        status: MessageStatus = MessageStatus.UNREAD
    ): Message {
        val to = if (from == "owner-1") "u1" else "owner-1"
        return Message(
            reservationId = reservationId,
            campsiteId = "camp-1",
            ownerId = "owner-1",
            entrantId = "u1",
            participantIds = listOf("owner-1", "u1"),
            senderId = from,
            recipientId = to,
            content = text,
            // each message is a minute later than the one before, so "latest" is clear
            sentAt = Timestamp(clock.also { clock += 60 }, 0),
            status = status
        )
    }

    private fun showMessages(userId: String) {
        val reservations = ReservationRepository(
            Database.Reservations.readEngine(),
            Database.Reservations.writeEngine(),
            Database.BookedDates.writeEngine()
        )
        val controller = MessageController(store, reservations)
        val viewModel = MessageViewModel(controller, userId)

        composeRule.setContent {
            MessagesScreen(viewModel = viewModel, currentUserId = userId)
        }
    }

    private fun openFirstChat() {
        composeRule.onAllNodesWithTag("conversation_row").onFirst().performClick()
    }

    private fun typeMessage(text: String) {
        composeRule.onNodeWithTag("message_input").performTextInput(text)
    }

    // ---------- the list of chats ----------

    @Test
    fun test_ANewUserIsToldThereAreNoMessages() {
        showMessages("u1")

        composeRule.onNodeWithText("No messages yet.").assertIsDisplayed()
    }

    @Test
    fun test_AChatShowsTheLatestMessageAsItsPreview() {
        store.stored.add(message("res-1", "owner-1", "Welcome to Pine Hollow"))
        store.stored.add(message("res-1", "u1", "Thanks, what time is check in?"))
        showMessages("u1")

        composeRule.onAllNodesWithTag("conversation_row").assertCountEquals(1)
        composeRule.onNodeWithText("Thanks, what time is check in?").assertIsDisplayed()
    }

    @Test
    fun test_EachReservationHasItsOwnChat() {
        store.stored.add(message("res-1", "owner-1", "About your first trip"))
        store.stored.add(message("res-2", "owner-1", "About your second trip"))
        showMessages("u1")

        composeRule.onAllNodesWithTag("conversation_row").assertCountEquals(2)
    }

    @Test
    fun test_AChatBetweenOtherPeopleIsNotListed() {
        val other = message("res-9", "owner-1", "Not for you")
        other.participantIds = listOf("owner-1", "someone-else")
        other.recipientId = "someone-else"
        store.stored.add(other)
        showMessages("u1")

        composeRule.onNodeWithText("No messages yet.").assertIsDisplayed()
    }

    @Test
    fun test_UnreadMessagesShowACountBadge() {
        store.stored.add(message("res-1", "owner-1", "First"))
        store.stored.add(message("res-1", "owner-1", "Second"))
        showMessages("u1")

        // the row is clickable and merges its children, so look at the unmerged tree
        composeRule.onNodeWithTag("unread_badge", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("2", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun test_AChatWithNothingUnreadHasNoBadge() {
        store.stored.add(message("res-1", "owner-1", "Seen already", MessageStatus.READ))
        showMessages("u1")

        composeRule.onAllNodesWithTag("unread_badge", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun test_MyOwnMessagesNeverCountAsUnread() {
        store.stored.add(message("res-1", "u1", "Is the site flat?"))
        showMessages("u1")

        composeRule.onAllNodesWithTag("unread_badge", useUnmergedTree = true).assertCountEquals(0)
    }

    // ---------- reading a chat ----------

    @Test
    fun test_OpeningAChatShowsEveryMessageInIt() {
        store.stored.add(message("res-1", "owner-1", "Welcome to Pine Hollow"))
        store.stored.add(message("res-1", "u1", "Thanks!"))
        showMessages("u1")

        openFirstChat()

        composeRule.onAllNodesWithTag("message_bubble").assertCountEquals(2)
        composeRule.onNodeWithText("Welcome to Pine Hollow").assertIsDisplayed()
        composeRule.onNodeWithText("Thanks!").assertIsDisplayed()
    }

    @Test
    fun test_OpeningAChatMarksItsMessagesAsRead() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        showMessages("u1")

        openFirstChat()
        composeRule.onNodeWithTag("chat_back").performClick()

        composeRule.onAllNodesWithTag("unread_badge", useUnmergedTree = true).assertCountEquals(0)
        assertEquals(MessageStatus.READ, store.stored[0].status)
    }

    @Test
    fun test_TheBackButtonReturnsToTheListOfChats() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        showMessages("u1")

        openFirstChat()
        composeRule.onNodeWithTag("chat_back").performClick()

        composeRule.onAllNodesWithTag("conversation_row").assertCountEquals(1)
    }

    // ---------- US 01.14.01: the entrant answers ----------

    @Test
    fun test_SendIsOffOnAnEmptyMessage() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        showMessages("u1")

        openFirstChat()

        composeRule.onNodeWithText("Type a message").assertIsDisplayed()
        composeRule.onNodeWithTag("send_button").assertIsNotEnabled()
    }

    @Test
    fun test_SendIsOffOnAMessageOfOnlySpaces() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        showMessages("u1")

        openFirstChat()
        typeMessage("    ")

        composeRule.onNodeWithTag("send_button").assertIsNotEnabled()
    }

    @Test
    fun test_AnEntrantSendsAMessageAndSeesItInTheChat() {
        store.stored.add(message("res-1", "owner-1", "Welcome to Pine Hollow"))
        showMessages("u1")

        openFirstChat()
        typeMessage("What time is check in?")
        composeRule.onNodeWithTag("send_button").assertIsEnabled()
        composeRule.onNodeWithTag("send_button").performClick()

        composeRule.onNodeWithText("What time is check in?").assertIsDisplayed()
        composeRule.onAllNodesWithTag("message_bubble").assertCountEquals(2)
        assertEquals("u1", store.stored.last().senderId)
        assertEquals("owner-1", store.stored.last().recipientId)
        assertEquals("res-1", store.stored.last().reservationId)
    }

    @Test
    fun test_TheInputIsClearedOnceTheMessageIsSent() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        showMessages("u1")

        openFirstChat()
        typeMessage("Thanks")
        composeRule.onNodeWithTag("send_button").performClick()

        composeRule.onNodeWithTag("send_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Type a message").assertIsDisplayed()
    }

    // ---------- US 02.12.01: the owner answers ----------

    @Test
    fun test_AnOwnerSeesTheEntrantsMessageAndAnswersIt() {
        store.stored.add(message("res-1", "u1", "Is the site flat?"))
        showMessages("owner-1")

        composeRule.onNodeWithTag("unread_badge", useUnmergedTree = true).assertExists()
        openFirstChat()
        composeRule.onNodeWithText("Is the site flat?").assertIsDisplayed()

        typeMessage("Yes, very flat")
        composeRule.onNodeWithTag("send_button").performClick()

        composeRule.onNodeWithText("Yes, very flat").assertIsDisplayed()
        assertEquals("owner-1", store.stored.last().senderId)
        assertEquals("u1", store.stored.last().recipientId)
    }

    // ---------- when sending fails ----------

    @Test
    fun test_AFailedSendShowsTheReasonAndKeepsTheTypedMessage() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        store.failSends = true
        showMessages("u1")

        openFirstChat()
        typeMessage("Thanks")
        composeRule.onNodeWithTag("send_button").performClick()

        composeRule.onNodeWithTag("send_error").assertIsDisplayed()
        composeRule.onNodeWithText("Network down").assertIsDisplayed()
        composeRule.onNodeWithText("Thanks").assertIsDisplayed()
        assertEquals(1, store.stored.size)
    }

    @Test
    fun test_TheErrorClearsWhenTheEntrantEditsTheMessage() {
        store.stored.add(message("res-1", "owner-1", "Welcome"))
        store.failSends = true
        showMessages("u1")

        openFirstChat()
        typeMessage("Thanks")
        composeRule.onNodeWithTag("send_button").performClick()
        typeMessage("!")

        composeRule.onAllNodesWithTag("send_error").assertCountEquals(0)
    }

    @Test
    fun test_ASignedOutUserGetsAnErrorWithATryAgainButton() {
        showMessages("")

        composeRule.onNodeWithText("No signed-in user was found.").assertIsDisplayed()
        composeRule.onNodeWithTag("try_again").assertIsDisplayed()
        assertTrue(store.stored.isEmpty())
    }
}