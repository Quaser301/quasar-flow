package com.example.campbnb.models

/**
 * Everyone waiting on one campsite, gathered across the lotteries that cover it.
 *
 * A waitlist is saved per lottery and a lottery can cover several campsites, so the owner's
 * "Waitlists" view regroups the saved entries by campsite: this is the one record that view
 * lists, opens and notifies from.
 *
 * @property campsite The campsite the waitlist is for.
 * @property entries Every waiting-list entry of every lottery covering [campsite].
 */
data class CampsiteWaitlist(
    val campsite: Campsite,
    val entries: List<WaitingListEntry>
) {
    /** Each entrant once, even when they joined more than one lottery for this campsite. */
    val entrantIds: List<String>
        get() = entries.map { it.userId }.filter { it.isNotBlank() }.distinct()

    /**
     * The lottery to open for each entrant when they tap the notice: the first one they
     * joined. One notice is stored per entrant, so one lottery has to be named.
     */
    val lotteryIdByEntrant: Map<String, String>
        get() = entries
            .filter { it.userId.isNotBlank() }
            .sortedBy { it.joinedAt }
            .groupBy { it.userId }
            .mapValues { (_, theirs) -> theirs.first().lotteryId }
}

/**
 * Regroups saved waiting-list entries by the campsites their lotteries cover.
 *
 * Only campsites that have at least one entrant are returned, which is what makes the
 * owner's Waitlists view a list of "campsites with waitlists". Result is sorted by name.
 *
 * @param lotteries The lotteries the owner may see.
 * @param entriesByLottery The entries read for each lottery, keyed by lottery id.
 * @param campsites Campsites the lotteries may cover; a covered id with no campsite here is skipped.
 */
fun groupWaitlistsByCampsite(
    lotteries: List<Lottery>,
    entriesByLottery: Map<String, List<WaitingListEntry>>,
    campsites: List<Campsite>
): List<CampsiteWaitlist> {
    val campsitesById = campsites.associateBy { it.id }
    val entriesByCampsite = mutableMapOf<String, MutableList<WaitingListEntry>>()
    for (lottery in lotteries) {
        val entries = entriesByLottery[lottery.id].orEmpty()
        if (entries.isEmpty()) continue
        for (campsiteId in lottery.campsiteIds.distinct()) {
            entriesByCampsite.getOrPut(campsiteId) { mutableListOf() }.addAll(entries)
        }
    }
    return entriesByCampsite
        .mapNotNull { (campsiteId, entries) ->
            campsitesById[campsiteId]?.let { CampsiteWaitlist(it, entries.toList()) }
        }
        .sortedBy { it.campsite.campName.lowercase() }
}