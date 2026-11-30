package com.example.campbnb.notificationTests

import com.example.campbnb.Screen
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.controller.OptOutChecker
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.CampsiteWaitlist
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.Notification
import com.example.campbnb.models.NotificationAudience
import com.example.campbnb.models.NotificationIntent
import com.example.campbnb.models.NotificationType
import com.example.campbnb.models.WaitingListEntry
import com.example.campbnb.models.groupWaitlistsByCampsite
import com.example.campbnb.notifications.NotificationRoutes
import com.example.campbnb.ui.screens.ReservationsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The owner's manual notice to everyone waiting on a campsite. */
class WaitlistNotificationTest {

    private fun campsite(id: String, name: String) =
        Campsite(ownerId = "owner1", campName = name).also { it.id = id }

    private fun lottery(id: String, vararg campsiteIds: String) =
        Lottery(ownerId = "owner1", campsiteIds = campsiteIds.toList()).also { it.id = id }

    private fun entry(lotteryId: String, userId: String, joinedAt: Long = 0L) =
        WaitingListEntry(lotteryId = lotteryId, userId = userId, joinedAt = joinedAt)

    private fun send(
        repo: FakeNotificationRepository,
        optOut: OptOutChecker = OptOutChecker.AllowAll,
        lotteryIdByEntrant: Map<String, String> = mapOf("u1" to "lot1", "u2" to "lot1")
    ): Result<Int> {
        var captured: Result<Int>? = null
        NotificationController(repo, optOut).notify(
            NotificationIntent.WaitlistNotice(
                ownerId = "owner1",
                campsiteName = "Banff",
                title = "  Site news ",
                message = " The gate code changed. ",
                lotteryIdByEntrant = lotteryIdByEntrant
            )
        ) { captured = it }
        return captured!!
    }

    @Test
    fun every_entrant_gets_one_record_written_by_the_owner() {
        val repo = FakeNotificationRepository()

        val result = send(repo)

        assertEquals(2, result.getOrNull())
        val saved = repo.saved.values.toList()
        assertEquals(setOf("u1", "u2"), saved.map { it.recipientId }.toSet())
        saved.forEach {
            assertEquals("owner1", it.senderId)
            assertEquals("Site news", it.title)
            assertEquals("The gate code changed.", it.message)
            assertEquals(NotificationAudience.ENTRANT, it.audience)
            assertEquals("lot1", it.lotteryId)
        }
    }

    @Test
    fun the_owner_is_never_told_their_own_notice() {
        val repo = FakeNotificationRepository()

        send(repo, lotteryIdByEntrant = mapOf("owner1" to "lot1", "u1" to "lot1"))

        assertEquals(listOf("u1"), repo.saved.values.map { it.recipientId })
    }

    @Test
    fun an_entrant_who_opted_out_still_gets_the_record_but_no_push() {
        val repo = FakeNotificationRepository()
        val onlyU1AllowsPush = OptOutChecker { ids, done -> done(ids.filter { it == "u1" }) }

        send(repo, onlyU1AllowsPush)

        val byUser = repo.saved.values.associateBy { it.recipientId }
        assertTrue(byUser.getValue("u1").pushAllowed)
        assertFalse(byUser.getValue("u2").pushAllowed)
    }

    @Test
    fun a_waitlist_notice_expands_in_the_inbox_instead_of_leaving_it() {
        val notice = Notification(
            type = NotificationType.OWNER_NOTICE,
            audience = NotificationAudience.ENTRANT,
            lotteryId = "lot1"
        )

        assertFalse(NotificationRoutes.opensScreen(notice))
    }

    @Test
    fun only_notices_with_business_elsewhere_leave_the_inbox() {
        val leaves = setOf(NotificationType.WIN, NotificationType.INVITE, NotificationType.MESSAGE)

        NotificationType.values().forEach { type ->
            assertEquals(
                type.name,
                type in leaves,
                NotificationRoutes.opensScreen(Notification(type = type))
            )
        }
    }

    @Test
    fun other_owner_notices_still_open_the_notices_view() {
        val general = Notification(type = NotificationType.OWNER_NOTICE)

        assertEquals(Screen.Notifications, NotificationRoutes.screenFor(general))
        assertEquals("notifications", NotificationRoutes.routeFor(general))
    }

    @Test
    fun the_lottery_tab_is_the_default_booking_tab() {
        assertEquals(ReservationsTab.LOTTERY, Screen.Bookings().initialTab)
        assertEquals(ReservationsTab.LOTTERY, ReservationsTab.values().first())
    }

    @Test
    fun waitlists_are_regrouped_by_campsite_and_empty_ones_are_left_out() {
        val lotteries = listOf(
            lottery("lotA", "c1", "c2"),
            lottery("lotB", "c1"),
            lottery("lotC", "c3")
        )
        val entries = mapOf(
            "lotA" to listOf(entry("lotA", "u1", 10)),
            "lotB" to listOf(entry("lotB", "u1", 5), entry("lotB", "u2", 7)),
            "lotC" to emptyList()
        )
        val campsites = listOf(campsite("c1", "Banff"), campsite("c2", "Alder"), campsite("c3", "Zed"))

        val result = groupWaitlistsByCampsite(lotteries, entries, campsites)

        assertEquals(listOf("Alder", "Banff"), result.map { it.campsite.campName })
        val banff = result.first { it.campsite.id == "c1" }
        assertEquals(listOf("u1", "u2"), banff.entrantIds.sorted())
    }

    @Test
    fun an_entrant_in_two_lotteries_is_told_once_through_the_one_they_joined_first() {
        val waitlist = CampsiteWaitlist(
            campsite("c1", "Banff"),
            listOf(entry("lotB", "u1", 50), entry("lotA", "u1", 10))
        )

        assertEquals(listOf("u1"), waitlist.entrantIds)
        assertEquals(mapOf("u1" to "lotA"), waitlist.lotteryIdByEntrant)
    }
}