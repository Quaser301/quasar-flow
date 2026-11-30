package com.example.campbnb

import com.example.campbnb.controller.CampsiteController
import com.example.campbnb.models.CampsiteModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// implemented with assistance from Claude Sonnet 5.5

/** Unit tests for the rule that only a guest who has stayed can rate or review (US 01.13.01, 01.13.02). */
class CampsiteControllerStayTest {

    @Test
    fun saveRating_withoutAStay_isRefused() {
        val repo = FakeRatingRepository()
        val model = CampsiteModel()

        CampsiteController(model, repo).saveRating("c1", "u1", 5, "Casey")

        assertTrue(repo.saved.isEmpty())
        assertEquals(CampsiteController.STAY_REQUIRED_MESSAGE, model.statusMessage)
    }

    @Test
    fun saveReview_withoutAStay_isRefused() {
        val repo = FakeRatingRepository()
        val model = CampsiteModel()

        CampsiteController(model, repo).saveReview("c1", "u1", "Casey", "Lovely spot")

        assertTrue(repo.saved.isEmpty())
        assertEquals(CampsiteController.STAY_REQUIRED_MESSAGE, model.statusMessage)
    }

    @Test
    fun aStayAtOneCampsite_doesNotAllowRatingAnother() {
        val repo = FakeRatingRepository()
        repo.stayedIds.add("c1")
        val model = CampsiteModel()
        val controller = CampsiteController(model, repo)
        controller.loadStays("u1")

        controller.saveRating("c2", "u1", 4, "Casey")

        assertTrue(repo.saved.isEmpty())
    }

    @Test
    fun afterLoadingStays_theGuestCanRateAndReviewThatCampsite() {
        val repo = FakeRatingRepository()
        repo.stayedIds.add("c1")
        val model = CampsiteModel()
        val controller = CampsiteController(model, repo)
        controller.loadStays("u1")

        controller.saveRating("c1", "u1", 4, "Casey")
        controller.saveReview("c1", "u1", "Casey", "Lovely spot")

        assertEquals(1, repo.saved.size)
        assertEquals("Lovely spot", model.findRating("c1", "u1")!!.review)
    }
}