package com.example.campbnb

import com.example.campbnb.controller.CampsiteController
import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.CampsiteModel
import com.example.campbnb.models.SearchFilters
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * NOTICE: This file was AI-assisted. The verbatim prompts for this work are recorded in
 * AI_Disclosure/Wyatt_AI_Use.md.
 */

/**
 * What browsing keeps and drops: the text match, each filter, and how a date filter is
 * answered when it is only half given.
 */

/** A repository that is never reached: search reads only what the model already holds. */
class EmptyCampsiteRepository : CampsiteRepository() {
}

class CampsiteSearchFilterTest {

    private fun campsite(
        name: String,
        location: String,
        tags: List<String>,
        capacity: Int,
        availableFrom: String,
        availableTo: String,
        blocked: List<String>
    ): Campsite = Campsite(
        ownerId = "owner-1",
        campName = name,
        campLoc = location,
        tags = tags,
        maxOccupancy = capacity,
        availableStartDate = availableFrom,
        availableEndDate = availableTo,
        blockedDates = blocked
    )

    @Test
    fun blankQuery_matchesEveryCampsite() {
        val model = CampsiteModel()
        model.setCampsites(listOf(
            campsite("North Ridge", "Banff", listOf("river"), 4, "2026-12-01", "2026-12-31", emptyList()),
            campsite("Pine Hollow", "Revelstoke", emptyList(), 2, "", "", emptyList())
        ))
        CampsiteController(model, EmptyCampsiteRepository()).search("", SearchFilters())
        assertEquals(2, model.visibleCampsites.size)
    }

    @Test
    fun query_matchesNameLocationOrAnyTag_ignoringCase() {
        val model = CampsiteModel()
        val northRidge = campsite("North Ridge", "Banff", listOf("River Access"), 4, "", "", emptyList())
        val pineHollow = campsite("Pine Hollow", "Revelstoke", listOf("quiet", "RIVER side"), 2, "", "", emptyList())
        val cedarFlat = campsite("Cedar Flat", "Okun", listOf("forest"), 6, "", "", emptyList())
        model.setCampsites(listOf(northRidge, pineHollow, cedarFlat))
        val controller = CampsiteController(model, EmptyCampsiteRepository())

        controller.search("river", SearchFilters())
        assertEquals(
            listOf("North Ridge", "Pine Hollow"),
            model.visibleCampsites.map { it.campName }
        )

        controller.search("  OKUN ", SearchFilters())
        assertEquals(
            listOf("Cedar Flat"),
            model.visibleCampsites.map { it.campName }
        )
    }

    @Test
    fun locationFilter_isTrimmedAndCaseInsensitive() {
        val model = CampsiteModel()
        model.setCampsites(listOf(
            campsite("North Ridge", "Banff", emptyList(), 4, "", "", emptyList()),
            campsite("Pine Hollow", "Revelstoke", emptyList(), 2, "", "", emptyList())
        ))
        CampsiteController(model, EmptyCampsiteRepository()).search(
            "",
            SearchFilters(location = "  revel ")
        )
        assertEquals(
            listOf("Pine Hollow"),
            model.visibleCampsites.map { it.campName }
        )
    }

    @Test
    fun guestsFilter_needsCapacityAtLeastTheRequestedNumber() {
        val model = CampsiteModel()
        model.setCampsites(listOf(
            campsite("North Ridge", "Banff", emptyList(), 4, "", "", emptyList()),
            campsite("Cedar Flat", "Okun", emptyList(), 6, "", "", emptyList())
        ))
        val controller = CampsiteController(model, EmptyCampsiteRepository())

        controller.search("", SearchFilters(guests = 5))
        assertEquals(
            listOf("Cedar Flat"),
            model.visibleCampsites.map { it.campName }
        )

        controller.search("", SearchFilters(guests = 4))
        assertEquals(2, model.visibleCampsites.size)
    }

    @Test
    fun dateFilter_requiresTheWholeRequestedRangeInsideTheOwnersAvailability() {
        val openAllDecember = campsite(
            "North Ridge", "Banff", emptyList(), 4,
            "2026-12-01", "2026-12-31", emptyList()
        )
        val model = CampsiteModel()
        model.setCampsites(listOf(openAllDecember))
        val controller = CampsiteController(model, EmptyCampsiteRepository())

        controller.search("", SearchFilters(startDate = "2026-11-30", endDate = "2026-12-05"))
        assertEquals(0, model.visibleCampsites.size)

        controller.search("", SearchFilters(startDate = "2026-12-02", endDate = "2026-12-04"))
        assertEquals(1, model.visibleCampsites.size)
    }

    @Test
    fun dateFilter_withNoEndDate_asksAboutOneDateOnly() {
        val model = CampsiteModel()
        val blockingTheDay = campsite(
            "North Ridge", "Banff", emptyList(), 4,
            "2026-12-01", "2026-12-31", listOf("2026-12-05")
        )
        val notBlockingIt = campsite(
            "Cedar Flat", "Okun", emptyList(), 4,
            "2026-12-01", "2026-12-31", listOf("2026-12-06")
        )
        model.setCampsites(listOf(blockingTheDay, notBlockingIt))
        CampsiteController(model, EmptyCampsiteRepository()).search(
            "",
            SearchFilters(startDate = "2026-12-05")
        )
        assertEquals(
            listOf("Cedar Flat"),
            model.visibleCampsites.map { it.campName }
        )
    }

    @Test
    fun dateFilter_neverMatchesAListingWithNoAvailabilityBounds() {
        val noBounds = campsite("Pine Hollow", "Revelstoke", emptyList(), 2, "", "", emptyList())
        val halfBounds = campsite("Cedar Flat", "Okun", emptyList(), 4, "2026-12-01", "", emptyList())
        val model = CampsiteModel()
        model.setCampsites(listOf(noBounds, halfBounds))
        CampsiteController(model, EmptyCampsiteRepository()).search(
            "",
            SearchFilters(startDate = "2026-12-05", endDate = "2026-12-07")
        )
        assertEquals(0, model.visibleCampsites.size)
    }

    @Test
    fun searchOverload_byGuests_isTheSameFilter() {
        val model = CampsiteModel()
        model.setCampsites(listOf(
            campsite("North Ridge", "Banff", emptyList(), 4, "", "", emptyList()),
            campsite("Cedar Flat", "Okun", emptyList(), 6, "", "", emptyList())
        ))
        val controller = CampsiteController(model, EmptyCampsiteRepository())

        controller.search("", 5)
        assertEquals(
            listOf("Cedar Flat"),
            model.visibleCampsites.map { it.campName }
        )
    }

    @Test
    fun activeCount_endDateIsDeliberatelyNotAFilterOfItsOwn() {
        assertEquals(0, SearchFilters(endDate = "2026-12-31").activeCount())
        assertEquals(1, SearchFilters(startDate = "2026-12-01", endDate = "2026-12-31").activeCount())
        assertEquals(
            3,
            SearchFilters(
                location = "Banff",
                startDate = "2026-12-01",
                endDate = "2026-12-31",
                guests = 4
            ).activeCount()
        )
    }
}
