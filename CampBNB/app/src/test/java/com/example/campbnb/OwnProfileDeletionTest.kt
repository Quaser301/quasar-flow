package com.example.campbnb

import com.example.campbnb.controller.AdminController
import com.example.campbnb.controller.NotificationController
import com.example.campbnb.controller.UserController
import com.example.campbnb.data.CampsiteRemovalRepository
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.data.LotteryRepository
import com.example.campbnb.data.UserRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.Lottery
import com.example.campbnb.models.Rating
import com.example.campbnb.models.ReservationModel
import com.example.campbnb.models.Role
import com.example.campbnb.models.User
import com.example.campbnb.models.UserModel
import com.example.campbnb.models.WaitingListEntry
import com.example.campbnb.notificationTests.FakeNotificationRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A user deleting their own profile (US 01.08.01) takes the same data with it as an admin's
 * removal does: ratings, waiting-list entries, upcoming reservations and, for an owner, the
 * campsites. Nobody is sent a "your profile was removed" notice, an admin cannot do it, and a
 * failed clean-up keeps the profile.
 */
class OwnProfileDeletionTest {

    private class FakeUserRepository(users: List<User>) : UserRepository() {
        val users = users.toMutableList()

        override fun findByDeviceId(
            deviceId: String,
            onSuccess: (User?) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(users.firstOrNull { it.id == deviceId })
        }

        override fun delete(userId: String, onComplete: (Result<Exception?>) -> Unit) {
            users.removeAll { it.id == userId }
            onComplete(Result.success(null))
        }

        // The removal watcher is not part of these cases.
        override fun listenForRemoval(userId: String, onRemoved: () -> Unit): () -> Unit {
            return {}
        }
    }

    private class FakeCampsiteRepository(
        ratings: List<Rating>,
        campsites: List<Campsite>
    ) : CampsiteRepository() {
        val ratings = ratings.toMutableList()
        val campsites = campsites.toMutableList()
        var failRatingDelete = false

        override fun getRatingsByCampsite(
            campsiteId: String,
            onSuccess: (List<Rating>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(ratings.filter { it.campsiteId == campsiteId })
        }

        override fun getRatingsByUser(
            userId: String,
            onSuccess: (List<Rating>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(ratings.filter { it.userId == userId })
        }

        override fun getByOwner(
            ownerId: String,
            onSuccess: (List<Campsite>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(campsites.filter { it.ownerId == ownerId })
        }

        override fun deleteRating(ratingId: String, onComplete: (Result<Exception?>) -> Unit) {
            if (failRatingDelete) {
                onComplete(Result.failure(Exception("fake failure")))
                return
            }
            ratings.removeAll { it.id == ratingId }
            onComplete(Result.success(null))
        }

        override fun deleteCampsite(
            campsiteId: String,
            onComplete: (Result<Exception?>) -> Unit
        ) {
            campsites.removeAll { it.id == campsiteId }
            onComplete(Result.success(null))
        }
    }

    private class FakeLotteryRepository(entries: List<WaitingListEntry>) : LotteryRepository() {
        val entries = entries.toMutableList()

        override fun getAllLotteries(
            onSuccess: (List<Lottery>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(emptyList())
        }

        override fun getEntriesByUser(
            userId: String,
            onSuccess: (List<WaitingListEntry>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(entries.filter { it.userId == userId })
        }

        override fun removeEntry(
            lotteryId: String,
            userId: String,
            onComplete: (Result<Exception?>) -> Unit
        ) {
            entries.removeAll { it.id == WaitingListEntry.makeId(lotteryId, userId) }
            onComplete(Result.success(null))
        }
    }

    private class FakeRemovalRepository : CampsiteRemovalRepository() {
        val reservations = mutableListOf<ReservationModel>()
        val cancelled = mutableListOf<String>()

        override fun getActiveReservations(
            campsiteId: String,
            onSuccess: (List<ReservationModel>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(reservations.filter { it.campsiteId == campsiteId })
        }

        override fun getActiveReservationsOfEntrant(
            entrantId: String,
            onSuccess: (List<ReservationModel>) -> Unit,
            onFailure: (Exception) -> Unit
        ) {
            onSuccess(reservations.filter { it.entrantId == entrantId })
        }

        override fun cancelReservation(reservationId: String, onComplete: (Result<Unit>) -> Unit) {
            cancelled.add(reservationId)
            onComplete(Result.success(Unit))
        }
    }

    /** The signed-in user is "user-9" with [roles]; "user-2" is somebody else. */
    private class Setup(roles: List<Role>) {
        val me = User(deviceId = "user-9", name = "Bo", roles = roles)
        val other = User(deviceId = "user-2", name = "Cy", roles = listOf(Role.ENTRANT))

        val userRepo = FakeUserRepository(listOf(me, other))
        val campsiteRepo = FakeCampsiteRepository(
            listOf(
                Rating("camp-1", "user-9", 4),
                Rating("camp-1", "user-2", 3)
            ),
            listOf(
                Campsite(ownerId = "user-9", campName = "Lakeside").apply { id = "camp-1" },
                Campsite(ownerId = "user-2", campName = "Ridge").apply { id = "camp-2" }
            )
        )
        val lotteryRepo = FakeLotteryRepository(
            listOf(
                WaitingListEntry("lot-1", "user-9"),
                WaitingListEntry("lot-1", "user-2")
            )
        )
        val removalRepo = FakeRemovalRepository()
        val notificationRepo = FakeNotificationRepository()
        val userModel = UserModel()
        val userController = UserController(userModel, userRepo)
        val controller = AdminController(
            userController,
            userRepo,
            campsiteRepo,
            lotteryRepo,
            NotificationController(notificationRepo),
            removalRepo
        )

        var success: Boolean? = null
        var message = ""

        init {
            userModel.setCurrentUser(me)
        }

        fun deleteOwnProfile() {
            controller.deleteOwnProfile { ok, text ->
                success = ok
                message = text
            }
        }
    }

    @Test
    fun test_an_entrants_own_deletion_removes_their_ratings_and_waiting_list_entries() {
        val setup = Setup(listOf(Role.ENTRANT))

        setup.deleteOwnProfile()

        assertEquals(true, setup.success)
        assertTrue("their profile is gone", setup.userRepo.users.none { it.id == "user-9" })
        assertTrue("their rating is gone", setup.campsiteRepo.ratings.none { it.userId == "user-9" })
        assertEquals("somebody else's rating stays", 1, setup.campsiteRepo.ratings.size)
        assertTrue("their waiting-list entry is gone", setup.lotteryRepo.entries.none { it.userId == "user-9" })
        assertEquals("somebody else's entry stays", 1, setup.lotteryRepo.entries.size)
    }

    @Test
    fun test_their_upcoming_reservations_are_cancelled() {
        val setup = Setup(listOf(Role.ENTRANT))
        setup.removalRepo.reservations.add(
            ReservationModel(lotteryEntryId = "res-1", entrantId = "user-9", campsiteId = "camp-2")
        )

        setup.deleteOwnProfile()

        assertEquals(listOf("res-1"), setup.removalRepo.cancelled)
    }

    @Test
    fun test_an_owners_own_deletion_removes_their_campsites_too() {
        val setup = Setup(listOf(Role.OWNER))

        setup.deleteOwnProfile()

        assertEquals(true, setup.success)
        assertTrue("their campsite is gone", setup.campsiteRepo.campsites.none { it.ownerId == "user-9" })
        assertEquals("somebody else's campsite stays", 1, setup.campsiteRepo.campsites.size)
        assertTrue("their profile is gone", setup.userRepo.users.none { it.id == "user-9" })
    }

    @Test
    fun test_the_user_is_signed_out_and_not_told_their_profile_was_removed() {
        val setup = Setup(listOf(Role.ENTRANT))

        setup.deleteOwnProfile()

        assertNull("nobody is signed in any more", setup.userModel.currentUser)
        assertTrue(
            "no notice is left behind for a profile that no longer exists",
            setup.notificationRepo.saved.values.none { it.recipientId == "user-9" }
        )
    }

    @Test
    fun test_an_admin_cannot_delete_their_own_profile() {
        val setup = Setup(listOf(Role.ADMIN))

        setup.deleteOwnProfile()

        assertEquals(false, setup.success)
        assertTrue("the profile is kept", setup.userRepo.users.any { it.id == "user-9" })
        assertEquals("the data is kept", 2, setup.campsiteRepo.ratings.size)
    }

    @Test
    fun test_a_failed_cleanup_keeps_the_profile() {
        val setup = Setup(listOf(Role.ENTRANT))
        setup.campsiteRepo.failRatingDelete = true

        setup.deleteOwnProfile()

        assertEquals(false, setup.success)
        assertTrue("the profile is kept so the user can try again", setup.userRepo.users.any { it.id == "user-9" })
    }
}