package com.example.campbnb.ui.components

// AI-assisted (night sweep: shared campsite label so no owner-facing listing draws a raw key): written by Qwen 3.8 Flash Next Coder IQ1_M.

import com.example.campbnb.models.Campsite

/**
 * The label a campsite reference takes in a listing that names it.
 *
 * A listing holds the record, not a name of its own, so the label is read from the record
 * it was able to find: the campsite's name when the record has one, a placeholder when the
 * record names no place, and a placeholder when no such record was found. No listing draws
 * the database key: only the admin's debug view reads raw keys at all, and it reads them
 * from the records themselves, never through a name.
 *
 * @param campsite The campsite the listing found for the reference, or nothing when none
 *     was found.
 * @return The label that reference draws.
 */
fun campsiteLabelOf(campsite: Campsite?): String {
    if (campsite == null) {
        return "unknown campsite"
    }
    val name = campsite.campName.trim()
    if (name.isEmpty()) {
        return "(no name)"
    }
    return name
}
