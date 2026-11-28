package com.example.campbnb.ui.components

// AI-assisted (date-format centralization: one spelling of the display date words): written by Qwen 3.8 Flash Next Coder IQ1_M.

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The words a date is drawn with, on the screens that show one to a person.
 *
 * The stored form stays the ISO `yyyy-MM-dd` text of models.DateUtils; these are display
 * only. Month names are the viewer's own locale, so the words read naturally wherever the
 * app runs. The UTC variants keep a calendar day that was stored as UTC-midnight millis —
 * formatting those in the device timezone would show the day before on devices west of UTC.
 * PURE, directly unit-reachable (pass epoch millis).
 */
fun dateWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(epochMillis))

/** [dateWordsOf] plus the hour and minute, for the rows that name a moment rather than a day. */
fun dateAndTimeWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date(epochMillis))

/** [dateWordsOf] on the UTC basis: for the calendar days the date pickers keep. */
fun utcDateWordsOf(epochMillis: Long): String =
    SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(epochMillis))
