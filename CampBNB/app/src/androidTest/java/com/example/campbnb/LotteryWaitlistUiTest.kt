package com.example.campbnb

// tests created with the help of Claude Sonnet 5.5

/**
 * Intent (UI) tests for US 02.09.01: a campsite owner views the entrants on the waiting
 * list of one of their lotteries.
 *
 * The real waitlist screen and lottery controller run on top of an in-memory repository,
 * so nothing touches Firebase.
 */

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.campbnb.controller.LotteryController
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.data.LotteryRepository
import com.example.campbnb.data.NotificationCommand
import com.example.campbnb.data.NotificationRepository
import com.example.campbnb.data.UserRepository
import com.example.campbnb.database.Database
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.LotteryModel
import com.example.campbnb.models.User
import com.example.campbnb.models.WaitingListEntry
import com.example.campbnb.ui.lottery.LotteryWaitlistActivity
import com.example.campbnb.viewModels.AppView
import com.example.campbnb.viewModels.AppViewSettingController
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Hands the screen the waiting list entries it asks for; never touches the server. */
private class WaitlistFakeRepository(private val entries: List<WaitingListEntry>) : LotteryRepository() {
    override fun getEntries(
        lotteryId: String,
        onSuccess: (List<WaitingListEntry>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        onSuccess(entries.filter { entry -> entry.lotteryId == lotteryId })
    }
}

/** Hands the screen the saved profiles it asks for, to name the entrants. */
private class WaitlistFakeUsers(private val users: List<User>) : UserRepository() {
    override fun getAll(onSuccess: (List<User>) -> Unit, onFailure: (Exception) -> Unit) {
        onSuccess(users)
    }
}

private class WaitlistFakeNotifications : NotificationRepository {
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
class LotteryWaitlistUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var wentBack = false
    private var wentHome = false

    private fun aLottery(): Lottery {
        val now = System.currentTimeMillis()
        return Lottery(
            ownerId = "owner-1",
            campsiteIds = listOf("c1"),
            registrationStart = now - 60_000,
            registrationEnd = now + 3_600_000,
            bookingStart = now + 7_200_000,
            bookingEnd = now + 10_800_000,
            numberOfWinners = 1,
            waitlistCapacity = 10
        )
    }

    private fun showWaitlist(
        lottery: Lottery?,
        entries: List<WaitingListEntry>,
        view: AppView = AppView.OwnerView,
        users: List<User> = emptyList()
    ) {
        val viewSettings = AppViewSettingController()
        viewSettings.changeViewTo(view)

        val model = LotteryModel()
        val controller = LotteryController(
            model,
            WaitlistFakeRepository(entries),
            Database.Lotteries.readEngine(),
            NotificationController(WaitlistFakeNotifications())
        )
        val screen = LotteryWaitlistActivity(
            returnHome = { wentHome = true },
            navigateBackwards = { wentBack = true },
            appViewSettings = viewSettings.toAppViewSetting()
        )

        composeRule.setContent {
            screen.LotteryWaitlist(model, controller, lottery, WaitlistFakeUsers(users))
        }
    }

    @Test
    fun test_TheOwnerSeesEveryEntrantOnTheWaitingList() {
        val lottery = aLottery()
        val entries = listOf(
            WaitingListEntry(lotteryId = lottery.id, userId = "alice", joinedAt = 1_000_000_000_000),
            WaitingListEntry(lotteryId = lottery.id, userId = "bob", joinedAt = 1_000_000_100_000),
            WaitingListEntry(lotteryId = lottery.id, userId = "carol", joinedAt = 1_000_000_200_000)
        )

        val users = listOf(
            User(deviceId = "alice", name = "Alice Walker"),
            User(deviceId = "bob", name = "Bob Singh"),
            User(deviceId = "carol", name = "Carol Wu")
        )

        showWaitlist(lottery, entries, users = users)

        composeRule.onNodeWithText("Lottery Entrants (3)").assertIsDisplayed()
        composeRule.onNodeWithText("Alice Walker").assertIsDisplayed()
        composeRule.onNodeWithText("Bob Singh").assertIsDisplayed()
        composeRule.onNodeWithText("Carol Wu").assertIsDisplayed()
    }

    @Test
    fun test_EachEntrantShowsWhenTheyJoined() {
        val lottery = aLottery()
        val entries = listOf(
            WaitingListEntry(lotteryId = lottery.id, userId = "alice", joinedAt = 1_000_000_000_000),
            WaitingListEntry(lotteryId = lottery.id, userId = "bob", joinedAt = 1_000_000_100_000)
        )

        showWaitlist(lottery, entries)

        composeRule.onAllNodesWithText("Joined: ", substring = true).assertCountEquals(2)
    }

    @Test
    fun test_AnEntryWithoutAJoinTimeShowsNotAvailable() {
        val lottery = aLottery()
        val entries = listOf(WaitingListEntry(lotteryId = lottery.id, userId = "alice", joinedAt = 0))

        showWaitlist(lottery, entries)

        composeRule.onNodeWithText("Joined: N/A").assertIsDisplayed()
    }

    @Test
    fun test_AnEmptyWaitingListSaysSo() {
        showWaitlist(aLottery(), emptyList())

        composeRule.onNodeWithText("Lottery Entrants (0)").assertIsDisplayed()
        composeRule.onNodeWithText("No one has entered this lottery yet.").assertIsDisplayed()
    }

    @Test
    fun test_OnlyTheEntrantsOfThisLotteryAreListed() {
        val lottery = aLottery()
        val entries = listOf(
            WaitingListEntry(lotteryId = lottery.id, userId = "alice", joinedAt = 1_000_000_000_000),
            WaitingListEntry(lotteryId = "another-lottery", userId = "zed", joinedAt = 1_000_000_000_000)
        )

        val users = listOf(
            User(deviceId = "alice", name = "Alice Walker"),
            User(deviceId = "zed", name = "Zed Young")
        )

        showWaitlist(lottery, entries, users = users)

        composeRule.onNodeWithText("Lottery Entrants (1)").assertIsDisplayed()
        composeRule.onNodeWithText("Alice Walker").assertIsDisplayed()
        composeRule.onNodeWithText("Zed Young").assertDoesNotExist()
    }

    @Test
    fun test_AnEntrantWithNoSavedProfileIsShownByTheirReference() {
        val lottery = aLottery()
        val entries = listOf(WaitingListEntry(lotteryId = lottery.id, userId = "ghost", joinedAt = 1_000_000_000_000))

        showWaitlist(lottery, entries)

        composeRule.onNodeWithText("unknown (ghost)").assertIsDisplayed()
    }

    @Test
    fun test_WithNoLotterySelectedTheScreenSaysSo() {
        showWaitlist(null, emptyList())

        composeRule.onNodeWithText("No lottery selected.").assertIsDisplayed()
    }

    @Test
    fun test_TheBackButtonLeavesTheScreen() {
        showWaitlist(aLottery(), emptyList())

        composeRule.onNodeWithTag("lottery_waitlist_back").performClick()

        assertTrue(wentBack)
    }

    @Test
    fun test_AnEntrantViewIsSentBackHomeInsteadOfShowingTheWaitlist() {
        showWaitlist(aLottery(), emptyList(), AppView.EntrantView)
        composeRule.waitForIdle()

        assertTrue("entrants may not see who else is on a waiting list", wentHome)
    }
}