package com.example.campbnb.adminTests

// implemented with assistance from Claude Sonnet 5.5

/**
 * Intent (UI) tests for US 03.12.01 (an admin reviews the logs of messages from campsite
 * owners to entrants): open the owners list, open one owner, open one of their messages,
 * read the conversation with no way to reply.
 */

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.controller.UserController
import com.example.campbnb.data.MessageRepository
import com.example.campbnb.models.Message
import com.example.campbnb.models.Role
import com.example.campbnb.models.User
import com.example.campbnb.models.UserModel
import com.example.campbnb.ui.admin.AdminMessagesScreen
import com.google.firebase.Timestamp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private class FakeAllMessagesRepository(private val saved: List<Message>) : MessageRepository {
    override fun send(message: Message, onDone: (Result<Unit>) -> Unit) {
        onDone(Result.success(Unit))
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
        onDone(Result.success(Unit))
    }

    override fun readAll(onSuccess: (List<Message>) -> Unit, onError: (Exception) -> Unit) {
        onSuccess(saved)
    }
}

@RunWith(AndroidJUnit4::class)
class AdminMessagesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val bea = User(deviceId = "owner-b", name = "Bea Owner", roles = listOf(Role.OWNER))
    private val al = User(deviceId = "owner-a", name = "Al Owner", roles = listOf(Role.OWNER))
    private val robin = User(deviceId = "user-9", name = "Robin Target", roles = listOf(Role.ENTRANT))

    private fun message(
        id: String, ownerId: String, senderId: String, reservationId: String,
        text: String, seconds: Long
    ): Message {
        var recipientId = ownerId
        if (senderId == ownerId) {
            recipientId = "user-9"
        }
        val made = Message(
            reservationId = reservationId, campsiteId = "camp-1", ownerId = ownerId,
            entrantId = "user-9", participantIds = listOf(ownerId, "user-9"),
            senderId = senderId, recipientId = recipientId, content = text,
            sentAt = Timestamp(seconds, 0)
        )
        made.id = id
        return made
    }

    private val saved = listOf(
        message("m1", "owner-b", "owner-b", "res-1", "Welcome to the lake", 100),
        message("m2", "owner-b", "user-9", "res-1", "Thanks, see you", 200),
        message("m3", "owner-a", "owner-a", "res-2", "Gate code is 1234", 150)
    )

    private fun showScreen(onBack: () -> Unit = {}) {
        val userRepo = ImageFakeUserRepository(listOf(imageTestAdmin, bea, al, robin))
        val userModel = UserModel()
        val userController = UserController(userModel, userRepo)
        userModel.setCurrentUser(imageTestAdmin)
        userController.loadAllUsers()
        composeRule.setContent {
            AdminMessagesScreen(onBack, FakeAllMessagesRepository(saved), userModel)
        }
    }

    @Test
    fun theMessagesView_listsOwnersWhoSentMessages_thenTheirMessages_thenAReadOnlyConversation() {
        showScreen()

        composeRule.onNodeWithText("Messages").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_row_owner-a").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_row_owner-b").performClick()

        composeRule.onNodeWithText("Bea Owner").assertIsDisplayed()
        composeRule.onNodeWithTag("owner_message_m1").performClick()

        composeRule.onNodeWithText("Welcome to the lake").assertIsDisplayed()
        composeRule.onNodeWithText("Thanks, see you").assertIsDisplayed()
        composeRule.onNodeWithTag("message_input").assertDoesNotExist()
        composeRule.onNodeWithTag("send_button").assertDoesNotExist()
    }

    @Test
    fun backSteps_upOneLevel_andLeavesFromTheOwnersList() {
        var left = false
        showScreen(onBack = { left = true })

        composeRule.onNodeWithTag("owner_row_owner-a").performClick()
        composeRule.onNodeWithTag("header_back").performClick()
        composeRule.onNodeWithTag("owner_row_owner-b").assertIsDisplayed()

        composeRule.onNodeWithTag("header_back").performClick()
        assertTrue("back on the owners list leaves the screen", left)
    }
}