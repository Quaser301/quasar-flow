package com.example.campbnb.ui.components

// AI-assisted (date-format centralization: one spelling of the display date words): written by Qwen 3.8 Flash Next Coder IQ1_M.

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.campbnb.models.DateUtils

/**
 * The words a date is drawn with, on the screens that show one to a person.
 *
 * The stored form stays the ISO `yyyy-MM-dd` text of models.DateUtils; these are display
 * only. The locale is PINNED to the same one DateUtils pins, so the words are identical
 * on every device — nothing here is asked to read another device&apos;s month names. The
 * UTC variants keep a calendar day that was stored as UTC-midnight millis —
 * formatting those in the device timezone would show the day before on devices west of UTC.
 * PURE, directly unit-reachable (pass epoch millis, or the stored text).
 */
fun dateWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(epochMillis))

/** [dateWordsOf] plus the hour and minute, for the rows that name a moment rather than a day. */
fun dateAndTimeWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.US).format(Date(epochMillis))

/** [dateWordsOf] on the UTC basis: for the calendar days the date pickers keep. */
fun utcDateWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(epochMillis))

/**
 * The words for a day the records hold as `yyyy-MM-dd` TEXT, so a screen that has a
 * record&apos;s own text needs no parse of its own. The text is read on the UTC basis,
 * which is the basis the records keep it on. A blank day draws nothing; a day that is
 * not a date draws its own text rather than an invented one.
 */
fun dateWordsOfIsoText(isoText: String): String {
    if (isoText.isBlank()) {
        return ""
    }
    val dayMillis = try {
        DateUtils.utcDayStartMillis(isoText)
    } catch (unreadable: IllegalArgumentException) {
        return isoText
    }
    return utcDateWordsOf(dayMillis)
}
