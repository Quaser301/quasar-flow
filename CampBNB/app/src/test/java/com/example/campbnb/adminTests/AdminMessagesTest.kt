package com.example.campbnb.adminTests

import com.example.campbnb.controller.Conversations
import com.example.campbnb.models.Message
import com.example.campbnb.models.User
import com.example.campbnb.ui.admin.messagesFromOwner
import com.example.campbnb.ui.admin.ownerRowsFor
import com.google.firebase.Timestamp
import org.junit.Assert
import org.junit.Test

/**
 * The admin message log is tested through its pure entry points: ownerRowsFor,
 * messagesFromOwner and the existing Conversations.thread the read-only view reuses.
 */
class AdminMessagesTest {

    private fun message(
        id: String,
        ownerId: String,
        senderId: String,
        reservationId: String,
        text: String,
        seconds: Long,
        entrantId: String = "user-9"
    ): Message {
        var recipientId = ownerId
        if (senderId == ownerId) {
            recipientId = entrantId
        }
        val made = Message(
            reservationId = reservationId,
            campsiteId = "camp-1",
            ownerId = ownerId,
            entrantId = entrantId,
            participantIds = listOf(ownerId, entrantId),
            senderId = senderId,
            recipientId = recipientId,
            content = text,
            sentAt = Timestamp(seconds, 0)
        )
        made.id = id
        return made
    }

    @Test
    fun test_NoMessagesMeansNoOwners() {
        Assert.assertTrue(ownerRowsFor(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun test_OwnersAreAlphabeticalIgnoringCaseAndUnknownOwnersLast() {
        val users = listOf(
            User(deviceId = "owner-b", name = "bea"),
            User(deviceId = "owner-a", name = "Al")
        )
        val messages = listOf(
            message("m1", "owner-z", "owner-z", "r3", "hi", 30),
            message("m2", "owner-b", "owner-b", "r1", "hi", 10),
            message("m3", "owner-a", "owner-a", "r2", "hi", 20)
        )

        val rows = ownerRowsFor(messages, users)

        Assert.assertEquals(3, rows.size)
        Assert.assertEquals("Al", rows[0].nameLabel)
        Assert.assertEquals("bea", rows[1].nameLabel)
        Assert.assertEquals("owner-z", rows[2].ownerId)
    }

    @Test
    fun test_AnOwnerWhoOnlyReceivedMessagesIsNotListedAndCountsAreOwnSendsOnly() {
        val users = listOf(User(deviceId = "owner-a", name = "Al"))
        val messages = listOf(
            message("m1", "owner-a", "owner-a", "r1", "hello", 10),
            message("m2", "owner-a", "user-9", "r1", "thanks", 20),
            message("m3", "owner-a", "owner-a", "r1", "see you", 30),
            message("m4", "owner-q", "user-9", "r5", "question", 40)
        )

        val rows = ownerRowsFor(messages, users)

        Assert.assertEquals(1, rows.size)
        Assert.assertEquals(2, rows[0].messageCount)
    }

    @Test
    fun test_AnOwnersMessagesAreTheirOwnSendsNewestFirst() {
        val messages = listOf(
            message("m1", "owner-a", "owner-a", "r1", "first", 10),
            message("m2", "owner-a", "user-9", "r1", "reply", 20),
            message("m3", "owner-a", "owner-a", "r2", "second", 30),
            message("m4", "owner-b", "owner-b", "r3", "other owner", 40)
        )

        val sent = messagesFromOwner("owner-a", messages)

        Assert.assertEquals(listOf("m3", "m1"), sent.map { it.id })
    }

    @Test
    fun test_TheConversationShowsBothSidesOldestFirstForOneReservation() {
        val messages = listOf(
            message("m2", "owner-a", "user-9", "r1", "thanks", 20),
            message("m1", "owner-a", "owner-a", "r1", "hello", 10),
            message("m3", "owner-a", "owner-a", "r2", "other chat", 30)
        )

        val thread = Conversations.thread("owner-a", "r1", messages)

        Assert.assertEquals(listOf("m1", "m2"), thread.map { it.id })
    }
}