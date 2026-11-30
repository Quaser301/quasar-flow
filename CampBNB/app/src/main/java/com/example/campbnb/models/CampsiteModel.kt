package com.example.campbnb.models

/**
 * Observable state for the entrant campsite screens: the campsites loaded, the ones that
 * match the current search, the campsite open on Details, and all ratings.
 */
class CampsiteModel : ObservableModel<CampsiteModel>() {
    var allCampsites: List<Campsite> = emptyList()
        private set
    var visibleCampsites: List<Campsite> = emptyList()
        private set
    var selectedCampsite: Campsite? = null
        private set
    var ratings: List<Rating> = emptyList()
        private set
    var statusMessage: String = ""
        private set

    /** The ids of the campsites the signed-in user has finished a stay at. */
    var stayedCampsiteIds: Set<String> = emptySet()
        private set

    var ownerId: String = ""
        private set

    var ownedCampsites: List<Campsite> = emptyList()
        private set

    // Why the owner's own list could not be read. It is kept apart from statusMessage on
    // purpose: that one carries what an ACTION answered (a rating, a review), and a message
    // set while the owner was on another screen would otherwise read as a missing list.
    var listReadFailure: String = ""
        private set

    /** Stores every campsite and shows all of them. */
    fun setCampsites(list: List<Campsite>) {
        allCampsites = list
        visibleCampsites = list
        notifyViews()
    }

    /** Sets the campsites shown on the Browse screen (after a search). */
    fun setVisibleCampsites(list: List<Campsite>) {
        visibleCampsites = list
        notifyViews()
    }

    /** Sets the campsite shown on the Details screen. */
    fun selectCampsite(campsite: Campsite?) {
        selectedCampsite = campsite
        notifyViews()
    }

    fun setRatings(list: List<Rating>) {
        ratings = list
        notifyViews()
    }

    fun setStayedCampsites(ids: Set<String>) {
        stayedCampsiteIds = ids
        notifyViews()
    }

    /** True if the signed-in user has finished a stay at this campsite, so they may rate and review it. */
    fun hasStayed(campsiteId: String): Boolean {
        return stayedCampsiteIds.contains(campsiteId)
    }

    fun setStatusMessage(message: String) {
        statusMessage = message
        notifyViews()
    }

    /** Average stars for a campsite, or 0.0 if nobody has rated it. */
    fun averageRating(campsiteId: String): Double {
        var total = 0
        var count = 0
        for (rating in ratings) {
            if (rating.campsiteId == campsiteId) {
                total = total + rating.stars
                count = count + 1
            }
        }
        if (count == 0) {
            return 0.0
        }
        return total.toDouble() / count
    }

    /** How many people rated a campsite. */
    fun ratingCount(campsiteId: String): Int {
        var count = 0
        for (rating in ratings) {
            if (rating.campsiteId == campsiteId) {
                count = count + 1
            }
        }
        return count
    }

    /** The stars this user gave a campsite, or 0 if they have not rated it. */
    fun myRating(campsiteId: String, userId: String): Int {
        for (rating in ratings) {
            if (rating.campsiteId == campsiteId && rating.userId == userId) {
                return rating.stars
            }
        }
        return 0
    }

    /** The rating (with its review) this user gave a campsite, or null if they have not rated it. */
    fun findRating(campsiteId: String, userId: String): Rating? {
        for (rating in ratings) {
            if (rating.campsiteId == campsiteId && rating.userId == userId) {
                return rating
            }
        }
        return null
    }

    /** Every rating (with its review) one campsite has received, for the reviews screen. */
    fun ratingsFor(campsiteId: String): List<Rating> {
        val found = mutableListOf<Rating>()
        for (rating in ratings) {
            if (rating.campsiteId == campsiteId) {
                found.add(rating)
            }
        }
        return found
    }

    /** Stores the campsites that belong to the signed-in owner (US 02.03.01). */
    fun setOwnedCampsites(list: List<Campsite>) {
        ownedCampsites = list
        // A list that arrived answers the reason an earlier read gave for not arriving.
        listReadFailure = ""
        notifyViews()
    }

    /** Records why the owner's list could not be read, so the list screen can say so. */
    fun setListReadFailure(reason: String) {
        listReadFailure = reason
        notifyViews()
    }
}