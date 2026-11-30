package com.example.campbnb

// AI-assisted (US 01.05.02): written by Qwen 3.8 Flash IQ1_M. The verbatim prompts for
// this work are recorded in AI_Disclosure/Wyatt_AI_Use.md.

import com.example.campbnb.models.DateUtils
import java.text.ParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOTICE: This file was AI-assisted; see the disclosure record above.
 *
 * The date arithmetic every other seam compares on (models.md, DateUtils). It is pure,
 * so it is tested directly. The cases stay on the two bases the spec names: the UTC
 * basis for what a date picker hands back, and text comparison for everything the app
 * stores. Nothing here asserts a device-timezone or device-locale rendering, since
 * models.md leaves those to the device.
 */
class DateUtilsTest {

    /** Inclusive both ends, in order (models.md). */
    @Test
    fun test_dates_between_includes_both_ends() {
        assertEquals(
            listOf("2020-01-01", "2020-01-02", "2020-01-03"),
            DateUtils.datesBetween("2020-01-01", "2020-01-03")
        )
    }

    /** A one-day range is the day itself; the walk has no off-by-one. */
    @Test
    fun test_dates_between_of_one_day_names_only_that_day() {
        assertEquals(listOf("2020-01-01"), DateUtils.datesBetween("2020-01-01", "2020-01-01"))
    }

    /** `end` before `start` is an empty list, not a reversed walk. */
    @Test
    fun test_dates_between_answers_nothing_when_the_end_precedes_the_start() {
        assertEquals(0, DateUtils.datesBetween("2020-01-03", "2020-01-01").size)
    }

    /** A malformed date throws and lets the caller decide — it is never a silent empty
     * (models.md: Availability routes it to its failure). */
    @Test
    fun test_dates_between_throws_for_a_malformed_date() {
        var thrown: Exception? = null
        try {
            DateUtils.datesBetween("not-a-date", "2020-01-03")
        } catch (e: Exception) {
            thrown = e
        }
        assertTrue(thrown is ParseException)
    }

    /** The step the range-joining rule walks by, over the month, year and leap edges. */
    @Test
    fun test_day_after_steps_over_the_calendar_edges() {
        assertEquals("2020-12-01", DateUtils.dayAfter("2020-11-30"))
        assertEquals("2021-01-01", DateUtils.dayAfter("2020-12-31"))
        assertEquals("2024-02-29", DateUtils.dayAfter("2024-02-28"))
    }

    /** The calendar day a UTC-midnight stamp stands for, on the UTC basis — the reading
     * a picker's milliseconds go through. The millisecond before a UTC midnight is the
     * day before, which is what formatting on the device basis would get wrong. */
    @Test
    fun test_utc_date_names_the_day_a_utc_midnight_stamp_stands_for() {
        assertEquals("1970-01-01", DateUtils.utcDate(0L))
        // 2026-11-29T00:00:00Z and the millisecond before it
        assertEquals("2026-11-29", DateUtils.utcDate(1795910400000L))
        assertEquals("2026-11-28", DateUtils.utcDate(1795910400000L - 1L))
    }

    /** Runs of consecutive days join into one pair; a gap starts a new one. The input
     * order does not matter and repeats collapse (models.md: sorts the distinct dates). */
    @Test
    fun test_group_into_ranges_joins_runs_and_splits_at_gaps() {
        val scattered = listOf(
            "2020-01-05",
            "2020-01-02",
            "2020-01-01",
            "2020-01-02",
            "2020-01-03",
            "2020-01-09"
        )
        assertEquals(
            listOf("2020-01-01" to "2020-01-03", "2020-01-05" to "2020-01-05", "2020-01-09" to "2020-01-09"),
            DateUtils.groupIntoRanges(scattered)
        )
    }

    /** No dates is no ranges. */
    @Test
    fun test_group_into_ranges_answers_nothing_for_no_dates() {
        assertEquals(0, DateUtils.groupIntoRanges(emptyList<String>()).size)
    }

    /** A run that wraps a month edge is ONE pair, not two. */
    @Test
    fun test_group_into_ranges_joins_across_a_month_edge() {
        assertEquals(
            listOf("2020-11-29" to "2020-12-02"),
            DateUtils.groupIntoRanges(listOf("2020-12-01", "2020-11-30", "2020-12-02", "2020-11-29"))
        )
    }

    /** The display form never invents a day: text that will not parse answers as its
     * OWN text (models.md). */
    @Test
    fun test_pretty_answers_its_own_text_for_an_unreadable_date() {
        assertEquals("not a date", DateUtils.pretty("not a date"))
        assertEquals("", DateUtils.pretty(""))
    }
}
