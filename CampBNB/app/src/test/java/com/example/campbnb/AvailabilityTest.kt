package com.example.campbnb

// AI-assisted (US 01.05.02): written by Qwen 3.8 Flash IQ1_M. The verbatim prompts for
// this work are recorded in AI_Disclosure/Wyatt_AI_Use.md.

import com.example.campbnb.models.Availability
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.Lottery
import com.example.campbnb.database.QueryEngine
import java.text.ParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import io.mockk.every
import io.mockk.mockk
import io.mockk.slot

/**
 * NOTICE: This file was AI-assisted; see the disclosure record above.
 *
 * The dates a WINNER may choose at one of a lottery's campsites (models.md,
 * Availability.getOpenDatesForLottery): the window and BOTH sets of blocked dates
 * are checked in the model, so no caller can forget them. The class is stood up
 * over a stubbed campsite engine and tested through what it answers.
 *
 * The fixtures sit in 2099 so the device's own today can never fall inside them;
 * the boundary that matters here is the lottery's booking end, named as a UTC-midnight
 * stamp.
 */
class AvailabilityTest {

    /** 2099-06-04T00:00:00Z — a stay may only start after the day this names. */
    private val bookingEndUtc = 4084214400000L

    private fun campsiteRecord(
        id: String,
        start: String,
        end: String,
        blocked: List<String>
    ): Campsite = Campsite(
        campName = "Test Camp",
        availableStartDate = start,
        availableEndDate = end,
        blockedDates = blocked
    ).also { it.id = id }

    private fun lottery(
        campsiteIds: List<String>,
        start: String,
        end: String,
        blocked: List<String>
    ): Lottery = Lottery(
        ownerId = "owner-1",
        campsiteIds = campsiteIds,
        registrationStart = 1000L,
        registrationEnd = 2000L,
        bookingStart = 3000L,
        bookingEnd = bookingEndUtc,
        numberOfWinners = 1,
        availableStartDate = start,
        availableEndDate = end,
        blockedDates = blocked
    )

    /** Runs the read over a stubbed campsite engine and hands back what it answered. */
    private fun openDatesFor(
        winner: Lottery,
        campsiteId: String,
        campsite: Campsite?
    ): Set<String> {
        val engine = mockk<QueryEngine<Campsite>>()
        val onCampsite = slot<Function1<Campsite?, Unit>>()
        every {
            engine.getById(any(), capture(onCampsite), any())
        } answers {
            onCampsite.captured.invoke(campsite)
        }

        var answered: Set<String>? = null
        Availability(engine).getOpenDatesForLottery(
            winner,
            campsiteId,
            onSuccess = { dates -> answered = dates },
            onFailure = {}
        )
        return answered ?: setOf<String>()
    }

    /** The lottery's own range, kept after the booking period ends and outside BOTH
     * sets of blocks: the day the booking end names is excluded, the day after it is
     * the first one offered, and blocks from either side are gone. */
    @Test
    fun test_open_dates_start_after_the_booking_period_and_drop_both_kinds_of_blocks() {
        val winner = lottery(
            campsiteIds = listOf("camp-one"),
            start = "2099-06-01",
            end = "2099-06-10",
            blocked = listOf("2099-06-07")
        )
        val campsite = campsiteRecord(
            id = "camp-one",
            start = "2000-01-01",
            end = "2099-12-31",
            blocked = listOf("2099-06-08")
        )

        assertEquals(
            setOf("2099-06-05", "2099-06-06", "2099-06-09", "2099-06-10"),
            openDatesFor(winner, "camp-one", campsite)
        )
    }

    /** A campsite the lottery does not offer answers nothing, whatever its record holds. */
    @Test
    fun test_a_campsite_the_lottery_does_not_offer_has_no_open_dates() {
        val winner = lottery(
            campsiteIds = listOf("camp-one"),
            start = "2099-06-01",
            end = "2099-06-10",
            blocked = listOf<String>()
        )

        assertEquals(
            setOf<String>(),
            openDatesFor(winner, "camp-two", campsiteRecord("camp-two", "2000-01-01", "2099-12-31", listOf<String>()))
        )
    }

    /** A stay that has already passed is not offered: the device's today cuts the
     * front off the lottery's range. */
    @Test
    fun test_dates_before_today_are_not_offered() {
        val winner = lottery(
            campsiteIds = listOf("camp-one"),
            start = "2020-06-01",
            end = "2020-06-10",
            blocked = listOf<String>()
        )

        assertEquals(
            setOf<String>(),
            openDatesFor(winner, "camp-one", campsiteRecord("camp-one", "2000-01-01", "2099-12-31", listOf<String>()))
        )
    }

    /** A malformed range the lottery holds is a failure, not a silent empty
     * (models.md: the parse error is routed to onFailure). */
    @Test
    fun test_a_malformed_lottery_range_reports_the_parse_error() {
        val winner = lottery(
            campsiteIds = listOf("camp-one"),
            start = "not-a-date",
            end = "2099-06-10",
            blocked = listOf<String>()
        )
        val engine = mockk<QueryEngine<Campsite>>()
        val onCampsite = slot<Function1<Campsite?, Unit>>()
        every {
            engine.getById(any(), capture(onCampsite), any())
        } answers {
            onCampsite.captured.invoke(campsiteRecord("camp-one", "2000-01-01", "2099-12-31", listOf<String>()))
        }

        var routed: Exception? = null
        Availability(engine).getOpenDatesForLottery(
            winner,
            "camp-one",
            onSuccess = {},
            onFailure = { error -> routed = error }
        )

        assertTrue(routed is ParseException)
    }
}
