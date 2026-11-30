package com.example.campbnb.messageTests

// AI-assisted (US 02.12.01, the chat half): written by Qwen 3.8 Flash Next Coder IQ1_M.
//
// What these cases cover: replying in a chat whose two people are already known (the text
// trimmed, each refusal naming its own problem, the message built for the OTHER party), the
// notice that follows a save (only after one that worked, and never changing the save's own
// answer), marking messages read, and the two sorts with a message the server has not
// stamped yet. The first message of a chat is not driven here: it looks the reservation up,
// and that repository cannot be faked (controller.md#standing-controllers-up-in-tests).

import com.example.campbnb.controller.Conversation
import com.example.campbnb.controller.MessageController
import com.example.campbnb.controller.NewMessageNotifier
import com.example.campbnb.data.MessageRepository
import com.example.campbnb.data.ReservationRepository
import com.example.campbnb.database.QueryEngine
import com.example.campbnb.database.WriteEngine
import com.example.campbnb.models.BookedDate
import com.example.campbnb.models.Message
import com.example.campbnb.models.MessageStatus
import com.example.campbnb.models.ReservationModel
import com.google.firebase.Timestamp
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A message store that keeps what it was handed and never reaches Firestore. */
class ChatStore : MessageRepository {
    val saved = mutableListOf<Message>()
    val readIds = mutableListOf<String>()
    var saveFails = false

    override fun send(message: Message, onDone: (Result<Unit>) -> Unit) {
        if (saveFails) {
            onDone(Result.failure(Exception("offline")))
        } else {
            saved.add(message)
            onDone(Result.success(Unit))
        }
    }

    override fun listenForUser(
        userId: String,
        onUpdate: (List<Message>) -> Unit,
        onError: (Exception) -> Unit
    ): () -> Unit {
        onUpdate(emptyList())
        return {}
    }

    override fun listenForReservation(
        reservationId: String,
        onUpdate: (List<Message>) -> Unit,
        onError: (Exception) -> Unit
    ): () -> Unit {
        onUpdate(emptyList())
        return {}
    }

    override fun markRead(messageIds: List<String>, onDone: (Result<Unit>) -> Unit) {
        readIds.addAll(messageIds)
        onDone(Result.success(Unit))
    }

    // The admin's one-shot read of every message. The chat cases never ask for it; a
    // store that keeps what it was handed answers with exactly that.
    override fun readAll(onSuccess: (List<Message>) -> Unit, onError: (Exception) -> Unit) {
        onSuccess(saved.toList())
    }
}

/** Hears the notice that follows a saved message, so the test can assert it happened. */
class RecordingNotifier : NewMessageNotifier {
    var calls = 0
    var lastName = ""
    var lastRecipient = ""

    override fun messageSent(message: Message, campsiteName: String) {
        calls = calls + 1
        lastName = campsiteName
        lastRecipient = message.recipientId
    }
}

class MessageChatTest {

    private fun chat() = Conversation(
        reservationId = "entry-1",
        otherUserId = "entrant-1",
        campsiteId = "camp-1",
        ownerId = "owner-1",
        entrantId = "entrant-1"
    )

    /**
     * A reservation repository the chat half never reaches: `reply` already knows both people,
     * so the lookup seam is only there to keep the constructor satisfied (controller.md says
     * that repository stays outside the unit surface, and the app's own Database object cannot
     * be built in a JVM test).
     */
    private fun unusedReservationRepository(): ReservationRepository {
        val db = mockk<com.google.firebase.firestore.FirebaseFirestore>(relaxed = true)
        return ReservationRepository(
            QueryEngine(db, "reservations", ReservationModel::class.java),
            WriteEngine<ReservationModel>(db, "reservations"),
            WriteEngine<BookedDate>(db, "bookedDates")
        )
    }

    private fun controller(store: ChatStore): MessageController =
        MessageController(store, unusedReservationRepository())

    @Test
    fun reply_trimsTheTextBeforeItIsSaved() {
        val store = ChatStore()
        controller(store).reply(chat(), "owner-1", "  all clear \n") { result ->
            result.onSuccess { assertEquals("all clear", it.content) }
        }
        assertEquals(1, store.saved.size)
        assertEquals("all clear", store.saved[0].content)
    }

    @Test
    fun eachRefusalNamesItsOwnProblem() {
        val store = ChatStore()
        val messages = mutableListOf<String>()

        controller(store).reply(chat(), "", "hello") { result ->
            result.fold(onSuccess = { }, onFailure = { error -> messages.add(error.message ?: "") })
        }
        controller(store).reply(chat(), "owner-1", "   ") { result ->
            result.fold(onSuccess = { }, onFailure = { error -> messages.add(error.message ?: "") })
        }
        controller(store).reply(chat(), "owner-1", "x".repeat(1001)) { result ->
            result.fold(onSuccess = { }, onFailure = { error -> messages.add(error.message ?: "") })
        }
        controller(store).reply(chat(), "stranger-1", "hello") { result ->
            result.fold(onSuccess = { }, onFailure = { error -> messages.add(error.message ?: "") })
        }

        assertEquals(
            listOf(
                "Sender ID is required",
                "Message cannot be empty",
                "Message is too long (max 1000 characters)",
                "Sender is not part of this reservation"
            ),
            messages
        )
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun reply_isAddressedToTheOtherPersonAndCarriesBothNames() {
        val store = ChatStore()
        controller(store).reply(chat(), "owner-1", "hello") { result ->
            result.onSuccess {
                assertEquals("entrant-1", it.recipientId)
                assertEquals("owner-1", it.senderId)
                assertEquals(listOf("owner-1", "entrant-1"), it.participantIds)
                assertEquals("entry-1", it.reservationId)
                assertEquals("camp-1", it.campsiteId)
                assertEquals(MessageStatus.UNREAD, it.status)
            }
        }
        assertEquals(1, store.saved.size)
    }

    @Test
    fun reply_fromTheEntrant_goesToTheOwner() {
        val store = ChatStore()
        controller(store).reply(chat(), "entrant-1", "hello") { result ->
            result.onSuccess { assertEquals("owner-1", it.recipientId) }
        }
        assertEquals(1, store.saved.size)
    }

    @Test
    fun aFailedSaveIsAnsweredAndNothingIsNotified() {
        val store = ChatStore()
        store.saveFails = true
        val notice = RecordingNotifier()
        val withNotice = MessageController(
            store,
            unusedReservationRepository(),
            notice
        )
        var failed = false
        withNotice.reply(chat(), "owner-1", "hello") { result ->
            failed = result.isFailure
        }
        assertTrue(failed)
        assertEquals(0, notice.calls)
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun aSavedMessageIsNotifiedWithTheNameTheLookupGives() {
        val store = ChatStore()
        val notice = RecordingNotifier()
        val withNotice = MessageController(
            store,
            unusedReservationRepository(),
            notice,
            { campsiteId, onName -> onName(if (campsiteId == "camp-1") "Pine Ridge" else "") }
        )
        withNotice.reply(chat(), "owner-1", "hello") { result -> }
        assertEquals(1, notice.calls)
        assertEquals("Pine Ridge", notice.lastName)
        assertEquals("entrant-1", notice.lastRecipient)
    }

    @Test
    fun markMessagesRead_handsTheIdsToTheStore() {
        val store = ChatStore()
        controller(store).markMessagesRead(listOf("m-1", "m-2"))
        assertEquals(listOf("m-1", "m-2"), store.readIds)
    }

    @Test
    fun anUnstampedMessageSortsAsTheOldest() {
        val older = Message(reservationId = "entry-1", content = "older")
            .also { it.sentAt = Timestamp(100L, 0) }
        val newer = Message(reservationId = "entry-1", content = "newer")
            .also { it.sentAt = Timestamp(200L, 0) }
        val unstamped = Message(reservationId = "entry-1", content = "not yet stamped")

        assertEquals(
            listOf("not yet stamped", "older", "newer"),
            controller(ChatStore()).sortOldestFirst(listOf(newer, unstamped, older)).map { it.content }
        )
        assertEquals(
            listOf("newer", "older", "not yet stamped"),
            controller(ChatStore()).sortNewestFirst(listOf(newer, unstamped, older)).map { it.content }
        )
    }
}
