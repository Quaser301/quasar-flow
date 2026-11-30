package com.example.campbnb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.data.LotteryRepository
import com.example.campbnb.data.NotificationCommand
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.database.Database
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.models.WaitingListEntry
import com.example.campbnb.ui.campsite.LotteryJoinSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** In-memory repository for the UI test; never touches the server. */
class FakeLotteryForUi(private val lotteries: List<Lottery>) : LotteryRepository() {
    private val entries = mutableListOf<WaitingListEntry>()

    override fun getAllLotteries(onSuccess: (List<Lottery>) -> Unit, onFailure: (Exception) -> Unit) {
        onSuccess(lotteries)
    }

    override fun getEntries(
        lotteryId: String,
        onSuccess: (List<WaitingListEntry>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        onSuccess(entries.filter { entry -> entry.lotteryId == lotteryId })
    }

    override fun addEntry(entry: WaitingListEntry, onComplete: (Result<Exception?>) -> Unit) {
        entries.add(entry)
        onComplete(Result.success(null))
    }

    override fun removeEntry(lotteryId: String, userId: String, onComplete: (Result<Exception?>) -> Unit) {
        entries.removeAll { entry -> entry.lotteryId == lotteryId && entry.userId == userId }
        onComplete(Result.success(null))
    }
}

private class UiFakeNotificationRepository : NotificationRepository {
    override fun run(command: NotificationCommand) {
        when (command) {
            is NotificationCommand.Save -> command.onDone(Result.success(Unit))
            is NotificationCommand.Read -> command.onSuccess(emptyList())
            is NotificationCommand.Watch -> command.onListening {}
            is NotificationCommand.MarkRead -> command.onDone(Result.success(Unit))
            is NotificationCommand.Delete -> command.onDone(Result.success(Unit))
        }
    }
}

@RunWith(AndroidJUnit4::class)
class LotteryJoinSectionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun openLottery(): Lottery {
        val now = System.currentTimeMillis()
        return Lottery(
            ownerId = "l1",
            campsiteIds = listOf("c1"),
            registrationStart = now - 60_000,
            registrationEnd = now + 3_600_000,
            bookingStart = now + 7_200_000,
            bookingEnd = now + 10_800_000,
            numberOfWinners = 1,
            waitlistCapacity = 10
        )
    }

    private fun makeController(model: LotteryModel, lotteries: List<Lottery>): LotteryController {
        val notificationController = NotificationController(UiFakeNotificationRepository())
        return LotteryController(
            model,
            FakeLotteryForUi(lotteries),
            Database.Lotteries.readEngine(),
            notificationController
        )
    }

    // The Join/Leave action is the Details screen's Lottery bar (covered in
    // CampsiteDetailsScreenUiTest). This section only shows the status, so the test drives
    // the same controller call the bar makes and checks what the section then says.
    @Test
    fun joiningAndLeaving_changesTheStatus() {
        val model = LotteryModel()
        val controller = makeController(model, listOf(openLottery()))
        composeRule.setContent {
            LotteryJoinSection(model, controller, "c1", "u1")
        }
        composeRule.onNodeWithText("Lottery open for entries").assertIsDisplayed()

        composeRule.runOnIdle { controller.toggleEntrantMembership("u1") }
        composeRule.onNodeWithText("You have joined the lottery (Position: 1)").assertIsDisplayed()
        composeRule.onNodeWithText("You have joined the lottery").assertIsDisplayed()

        composeRule.runOnIdle { controller.toggleEntrantMembership("u1") }
        composeRule.onNodeWithText("Lottery open for entries").assertIsDisplayed()
        composeRule.onNodeWithText("You left the lottery").assertIsDisplayed()
    }

    @Test
    fun aCampsiteWithNoOpenLottery_showsNoActiveLottery() {
        val model = LotteryModel()
        val controller = makeController(model, emptyList())
        composeRule.setContent {
            LotteryJoinSection(model, controller, "c1", "u1")
        }
        composeRule.onNodeWithText("No active lottery").assertIsDisplayed()
    }
}