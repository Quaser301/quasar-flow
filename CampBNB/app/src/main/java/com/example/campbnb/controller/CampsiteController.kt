package com.example.campbnb.controller

import com.example.campbnb.data.CampsiteRepository
import com.example.campbnb.models.Campsite
import com.example.campbnb.models.CampsiteModel
import com.example.campbnb.models.QRCode
import com.example.campbnb.models.Rating
import com.example.campbnb.models.SearchFilters
import com.example.campbnb.models.qrCodeOfScannedText

/**
 * Controller for CampsiteModel, campsite search, details, and ratings for entrants.
 * Owner methods like register, update, and QR code generation (US 01.12.01); scanning
 * a code is here too, since a scan loads and selects a campsite.
 */
class CampsiteController (
    private val model: CampsiteModel,
    private val repo: CampsiteRepository
){
    /** Loads every campsite and every rating into the model (US 01.01.03, 01.01.04). */
    fun loadAll() {
        repo.getAll(
            onSuccess = { campsites -> model.setCampsites(campsites) },
            onFailure = { error -> model.setStatusMessage("Could not load campsites: " + error.message) }
        )
        loadRatings()
    }

    /** Loads every rating into the model, so averages and the user's own rating can be shown. */
    fun loadRatings() {
        repo.getAllRatings(
            onSuccess = { ratings -> model.setRatings(ratings) },
            onFailure = { error -> model.setStatusMessage("Could not load ratings: " + error.message) }
        )
    }

    /**
     * Loads the campsites this user has finished a stay at. Only those campsites can be rated
     * or reviewed by them (US 01.13.01, 01.13.02).
     */
    fun loadStays(userId: String) {
        if (userId.isBlank()) {
            return
        }
        repo.getStayedCampsiteIds(
            userId,
            onSuccess = { ids -> model.setStayedCampsites(ids) },
            onFailure = { error -> model.setStatusMessage("Could not check your stays: " + error.message) }
        )
    }

    /**
     * Shows only the campsites whose name, location or a tag contains [query] (ignoring case)
     * and that hold at least [guests] people. Blank text or null guests means no filter
     * (US 01.01.01, 01.01.03).
     */
    /**
     * Shows only the campsites that match [query] (name, location or a tag) and every filter
     * set in [filters] (US 01.01.01, 01.01.02, 01.01.03).
     */
    fun search(query: String, filters: SearchFilters) {
        val results = mutableListOf<Campsite>()
        for (campsite in model.allCampsites) {
            if (matchesText(campsite, query) &&
                matchesLocation(campsite, filters.location) &&
                matchesGuests(campsite, filters.guests) &&
                matchesDates(campsite, filters.startDate, filters.endDate)
            ) {
                results.add(campsite)
            }
        }
        model.setVisibleCampsites(results)
    }

    /** Kept so existing callers and tests still compile. */
    fun search(query: String, guests: Int?) {
        search(query, SearchFilters(guests = guests))
    }

    private fun matchesLocation(campsite: Campsite, location: String): Boolean {
        val text = location.trim()
        if (text.isEmpty()) {
            return true
        }
        return campsite.campLoc.contains(text, ignoreCase = true)
    }

    /**
     * True if every date from [startDate] to [endDate] is inside the owner's available range
     * and none is blocked. Dates are yyyy-MM-dd, so comparing them as text is correct.
     * No date filter (empty [startDate]) matches everything.
     */
    private fun matchesDates(campsite: Campsite, startDate: String, endDate: String): Boolean {
        if (startDate.isEmpty()) {
            return true
        }
        var lastDate = endDate
        if (lastDate.isEmpty()) {
            lastDate = startDate
        }
        if (campsite.availableStartDate.isEmpty() || campsite.availableEndDate.isEmpty()) {
            return false
        }
        if (startDate < campsite.availableStartDate) {
            return false
        }
        if (lastDate > campsite.availableEndDate) {
            return false
        }
        for (blocked in campsite.blockedDates) {
            if (blocked >= startDate && blocked <= lastDate) {
                return false
            }
        }
        return true
    }

    /** Loads every campsite, then shows the ones matching [query] and [filters] (US 01.01.01, 01.01.03). */
    fun loadAndSearch(query: String, filters: SearchFilters = SearchFilters()) {
        repo.getAll(
            onSuccess = { campsites ->
                model.setCampsites(campsites)
                search(query, filters)
            },
            onFailure = { error -> model.setStatusMessage("Could not load campsites: " + error.message) }
        )
        loadRatings()
    }

    private fun matchesText(campsite: Campsite, query: String): Boolean {
        val text = query.trim()
        if (text.isEmpty()) {
            return true
        }
        if (campsite.campName.contains(text, ignoreCase = true)) {
            return true
        }
        if (campsite.campLoc.contains(text, ignoreCase = true)) {
            return true
        }
        for (tag in campsite.tags) {
            if (tag.contains(text, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun matchesGuests(campsite: Campsite, guests: Int?): Boolean {
        if (guests == null) {
            return true
        }
        return campsite.maxOccupancy >= guests
    }

    /** Puts the campsite with this id into the model for the Details screen (US 01.01.05). */
    fun selectCampsite(campsiteId: String) {
        var found: Campsite? = null
        for (campsite in model.allCampsites) {
            if (campsite.id == campsiteId) {
                found = campsite
            }
        }
        model.selectCampsite(found)
    }

    /**
     * Saves a 1-5 star rating; rating again replaces the old one (US 01.13.01). The review
     * the user already wrote stays attached to the new rating. The user must have completed a
     * stay at the campsite.
     *
     * @param userName The name shown beside the rating on the reviews screen. If blank, the
     * name saved with the user's earlier rating (if any) is kept.
     */
    fun saveRating(campsiteId: String, userId: String, stars: Int, userName: String = "") {
        if (userId.isBlank()) {
            model.setStatusMessage("Please sign in before rating")
            return
        }
        if (!model.hasStayed(campsiteId)) {
            model.setStatusMessage(STAY_REQUIRED_MESSAGE)
            return
        }
        if (stars < 1 || stars > 5) {
            model.setStatusMessage("Rating must be between 1 and 5 stars")
            return
        }
        var review = ""
        var shownName = userName
        val earlier = model.findRating(campsiteId, userId)
        if (earlier != null) {
            review = earlier.review
            if (shownName.isBlank()) {
                shownName = earlier.userName
            }
        }
        val rating = Rating(campsiteId, userId, stars, shownName, review)
        repo.saveRating(
            rating,
            onComplete = { result ->
                if (result.isSuccess) {
                    replaceRating(rating)
                    model.setStatusMessage("Thanks for rating!")
                } else {
                    model.setStatusMessage("Could not save your rating")
                }
            }
        )
    }

    /**
     * Posts the written review attached to the user's star rating of a campsite, or replaces
     * their earlier review (US 01.13.02). The user must have completed a stay at the campsite,
     * and must have rated it first, because the rating and the review are saved together.
     *
     * @param userName The name shown beside the review on the reviews screen.
     * @param text The review. Blank text is refused; surrounding spaces are removed.
     */
    fun saveReview(campsiteId: String, userId: String, userName: String, text: String) {
        if (userId.isBlank()) {
            model.setStatusMessage("Please sign in before posting a review")
            return
        }
        if (!model.hasStayed(campsiteId)) {
            model.setStatusMessage(STAY_REQUIRED_MESSAGE)
            return
        }
        val earlier = model.findRating(campsiteId, userId)
        if (earlier == null) {
            model.setStatusMessage("Tap a star rating first, then post your review")
            return
        }
        val review = text.trim()
        if (review.isEmpty()) {
            model.setStatusMessage("Please write a review before posting")
            return
        }
        if (review.length > MAX_REVIEW_LENGTH) {
            model.setStatusMessage("Reviews can be at most " + MAX_REVIEW_LENGTH + " characters")
            return
        }
        var shownName = userName
        if (shownName.isBlank()) {
            shownName = earlier.userName
        }
        val rating = Rating(campsiteId, userId, earlier.stars, shownName, review)
        repo.saveRating(
            rating,
            onComplete = { result ->
                if (result.isSuccess) {
                    replaceRating(rating)
                    model.setStatusMessage("Review posted!")
                } else {
                    model.setStatusMessage("Could not post your review")
                }
            }
        )
    }

    /** Puts [rating] into the model's list, replacing the same user's old rating of the campsite. */
    private fun replaceRating(rating: Rating) {
        val updated = mutableListOf<Rating>()
        for (old in model.ratings) {
            if (old.id != rating.id) {
                updated.add(old)
            }
        }
        updated.add(rating)
        model.setRatings(updated)
    }
    // Registers a new campsite for the current user
    fun registerCampsite(
        campsite: Campsite,
        ownerId: String,
        onComplete: (boolean: Boolean) -> Unit

    ){
        if (ownerId.isBlank()) {
            model.setStatusMessage("Please log in to register a campsite")
            onComplete(false)
            return
        }
        val newCampsite = Campsite(
            ownerId = ownerId,
            campName = campsite.campName,
            campLoc = campsite.campLoc,
            campDesc = campsite.campDesc,
            campAmenities = campsite.campAmenities,
            geoLocation = campsite.geoLocation,
            campImg = campsite.campImg,
            maxOccupancy = campsite.maxOccupancy,
            tags = campsite.tags,
            cancelPolicy = campsite.cancelPolicy,
            campPrice = campsite.campPrice
        )
        repo.SaveCampsite(newCampsite) { result ->
            if (result.isSuccess) {
                model.setStatusMessage("Campsite registered successfully")
                onComplete(true)
            } else {
                model.setStatusMessage("Failed to register campsite")
                onComplete(false)
            }
        }
    }


    /**
     * Updates a campsite only if it belongs to the current owner.
     */
    fun updateCampsite(
        campsite: Campsite,
        ownerId: String,
        onComplete: (Boolean) -> Unit
    ) {
        if (ownerId.isBlank() || campsite.id.isBlank()) {
            model.setStatusMessage("Invalid owner or campsite")
            onComplete(false)
            return
        }

        repo.getAll(
            onSuccess = { allCampsites ->

                val existing = allCampsites.find {
                    it.id == campsite.id
                }

                // Verify that the campsite belongs to this owner.
                if (existing == null || existing.ownerId != ownerId) {
                    model.setStatusMessage(
                        "You cannot update this campsite"
                    )
                    onComplete(false)
                    return@getAll
                }

                // Prevent changing the original owner.
                if (campsite.ownerId != existing.ownerId) {
                    model.setStatusMessage(
                        "Campsite owner cannot be changed"
                    )
                    onComplete(false)
                    return@getAll
                }

                // Preserve the original owner and document ID.
                val campsiteToSave = Campsite(
                    ownerId = existing.ownerId,
                    campName = campsite.campName,
                    campLoc = campsite.campLoc,
                    campDesc = campsite.campDesc,
                    campAmenities = campsite.campAmenities,
                    geoLocation = campsite.geoLocation,
                    campImg = campsite.campImg,
                    maxOccupancy = campsite.maxOccupancy,
                    tags = campsite.tags,
                    cancelPolicy = campsite.cancelPolicy,
                    campPrice = campsite.campPrice,
                    availableStartDate = campsite.availableStartDate,
                    availableEndDate = campsite.availableEndDate,
                    blockedDates = campsite.blockedDates
                ).apply {
                    id = existing.id
                }

                repo.SaveCampsite(campsiteToSave) { result ->
                    if (result.isSuccess) {
                        model.setStatusMessage(
                            "Campsite updated successfully"
                        )
                        onComplete(true)
                    } else {
                        model.setStatusMessage(
                            "Failed to update campsite"
                        )
                        onComplete(false)
                    }
                }
            },
            onFailure = {
                model.setStatusMessage(
                    "Could not verify campsite owner"
                )
                onComplete(false)
            }
        )
    }

    /** Loads every campsite, then puts the one with [campsiteId] on the Details screen (US 01.01.05). */
    fun loadAndSelect(campsiteId: String) {
        repo.getAll(
            onSuccess = { campsites ->
                model.setCampsites(campsites)
                selectCampsite(campsiteId)
            },
            onFailure = { error -> model.setStatusMessage("Could not load campsites: " + error.message) }
        )
        loadRatings()
    }

    /**
     * Makes the text of a QR code to print at a registered campsite (US 01.12.01): the
     * code names [campsiteId] and stops working at [stopsAtMillis], where the reserved 0
     * (January 1, 1970) keeps it working forever. The result is printable text, not a
     * stored record: a code means what it says, so nothing has to remember it. Only a
     * registered campsite gets a code, so the id is checked against the store first.
     *
     * @param campsiteId The campsite to make a code for.
     * @param stopsAtMillis When the code should stop working; 0 means never.
     * @param onPayload Called with the text to print, once the store confirms it.
     */
    fun makeQrCode(
        campsiteId: String,
        stopsAtMillis: Long = 0,
        onPayload: (String) -> Unit = {}
    ) {
        if (campsiteId.isBlank()) {
            model.setStatusMessage("Please pick a campsite to make a code for")
            return
        }
        repo.getAll(
            onSuccess = { campsites ->
                val registered = campsites.filter { it.id == campsiteId }
                if (registered.isEmpty()) {
                    model.setStatusMessage("That campsite is not registered yet")
                } else {
                    model.setStatusMessage("QR code made for that campsite")
                    onPayload(QRCode(campsiteId, stopsAtMillis).payload())
                }
            },
            onFailure = { error ->
                model.setStatusMessage("Could not make the QR code: " + error.message)
            }
        )
    }

    /**
     * Opens the campsite a scanned QR code names, while the code still works (US 01.12.01).
     * The code text carries its own campsite and stop-working moment, so the scan needs no
     * lookup to decide whether it is stale: [onExpired] reports a code that stopped working,
     * [onUnreadable] reports text that is not usable code text or names a campsite that is
     * not registered, and [onOpened] receives the campsite a working code names, with the
     * model selecting it so a details page can open right away. Exactly one of the three
     * runs, except when the store fails and only the model's status message reports.
     *
     * @param payload The text read from the scanned code.
     * @param onOpened Called with the campsite the working code names.
     * @param onExpired Called with the code that stopped working.
     * @param onUnreadable Called with the text that names nothing usable.
     * @param clock The moment the code is read, injectable so scans test at any time.
     */
    fun scanQr(
        payload: String,
        onOpened: (Campsite) -> Unit,
        onExpired: (QRCode) -> Unit,
        onUnreadable: (String) -> Unit,
        clock: () -> Long = { System.currentTimeMillis() }
    ) {
        val code = qrCodeOfScannedText(payload)
        if (code == null) {
            model.setStatusMessage("That text is not CampBNB code text")
            onUnreadable(payload)
            return
        }
        if (!code.isValidAt(clock())) {
            model.setStatusMessage("That code stopped working")
            onExpired(code)
            return
        }
        repo.getAll(
            onSuccess = { campsites ->
                val named = campsites.filter { it.id == code.campsiteId }
                if (named.isEmpty()) {
                    model.setStatusMessage("No campsite matches that code")
                    onUnreadable(payload)
                } else {
                    model.setCampsites(campsites)
                    model.selectCampsite(named.first())
                    onOpened(named.first())
                }
            },
            onFailure = { error ->
                model.setStatusMessage("Could not open that campsite: " + error.message)
            }
        )
    }

    /** Loads the campsites registered by [ownerId] for the owner's My Campsites list (US 02.03.01). */
    fun loadOwnerCampsites(ownerId: String) {
        repo.getByOwner(
            ownerId,
            onSuccess = { campsites -> model.setOwnedCampsites(campsites) },
            onFailure = { error -> model.setStatusMessage("Could not load your campsites: " + error.message) }
        )
    }

    companion object {
        /** The longest review allowed, so a review card stays a sensible size. */
        const val MAX_REVIEW_LENGTH = 500
        const val STAY_REQUIRED_MESSAGE = "Only guests who have stayed at this campsite can rate or review it"
    }
}