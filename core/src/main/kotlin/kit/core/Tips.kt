package kit.core

/**
 * Feature tips, trial rules M16 to M21 of the Feature discovery guide (Dave chose on 26 Dec 2026 to try them
 * in Kit first). A tip appears beside its control only after a clear sign it would help. At most one tip a
 * day, each shown on at most two days, never again once the feature is used or the tip is closed, never
 * during a job, and never on the same visit as the donation card. Everything is kept on the phone.
 */
object Tips {
    /** One line per feature, named by its result. [tip] is the short tip text, if this feature has a tip. */
    data class Feature(val id: String, val result: String, val tip: String? = null)

    const val PASTE = "paste"
    const val ONE_AT_A_TIME = "steps"
    const val PACK_BY_BAG = "bags"

    val FEATURES = listOf(
        Feature("plan", "A packing list made for your trip: nights, people, weather and what you're doing"),
        Feature(PASTE, "A whole list typed in one go, pasted from notes, a message, CSV or LighterPack",
            "Typing lots of things? Paste a whole list in one go from notes or a message."),
        Feature(PACK_BY_BAG, "Packing one bag at a time, or one room at a time",
            "Your things are in more than one bag. Pack by bag to fill one bag at a time."),
        Feature("door", "A door check with the time of every tick, so \"did I lock it?\" has an answer"),
        Feature(ONE_AT_A_TIME, "A door check one thing at a time: look, point and say it",
            "You've done two door checks. One at a time shows each check on its own, so nothing gets ticked on autopilot."),
        Feature("jobs", "Reminders for jobs before you go, at the right time"),
        Feature("buy", "A list of things to buy before the trip"),
        Feature("sweep", "A check of the room before you leave each place you stay"),
        Feature("review", "Lists that learn: what you didn't use or wished you had"),
        Feature("check", "Repeat checklists that reset themselves, such as leaving the house"),
        Feature("emergency", "Home emergency supplies for 3 days, 7 days or 3 weeks"),
        Feature("backup", "A backup file of all your lists, kept where you choose"),
    )

    fun feature(id: String) = FEATURES.first { it.id == id }

    /** What is kept on the phone about tips. [shownOn] = the days each tip was shown. */
    data class State(
        val on: Boolean = true,
        val shownOn: Map<String, Set<Long>> = emptyMap(),
        val closed: Set<String> = emptySet(),
        val used: Set<String> = emptySet(),
    )

    /**
     * Whether tip [id] may show today. The same tip may stay up for the rest of a day it was already shown on;
     * another tip waits until a later day.
     */
    fun canShow(st: State, id: String, today: Long, midJob: Boolean = false, donationThisVisit: Boolean = false): Boolean {
        if (!st.on || midJob || donationThisVisit) return false
        if (id in st.closed || id in st.used) return false
        val mine = st.shownOn[id].orEmpty()
        if (today in mine) return true
        if (mine.size >= 2) return false
        val anyToday = st.shownOn.any { (k, days) -> k != id && today in days }
        return !anyToday
    }

    fun shown(st: State, id: String, today: Long) = st.copy(shownOn = st.shownOn + (id to (st.shownOn[id].orEmpty() + today)))
    fun close(st: State, id: String) = st.copy(closed = st.closed + id)
    fun use(st: State, id: String) = st.copy(used = st.used + id)

    /** Features used, worked out from the data (plus the ones marked as used directly). */
    fun usedFeatures(s: Store, st: State, stepByStep: Boolean, packView: String, backedUp: Boolean): Set<String> {
        val u = st.used.toMutableSet()
        if (s.trips.isNotEmpty()) u += "plan"
        if (s.trips.any { it.door.isNotEmpty() }) u += "door"
        if (stepByStep) u += ONE_AT_A_TIME
        if (packView == "BAG" || packView == "ROOM") u += PACK_BY_BAG
        if (s.trips.any { it.jobsDone.isNotEmpty() }) u += "jobs"
        if (s.trips.any { it.buy.isNotEmpty() }) u += "buy"
        if (s.trips.any { it.sweeps.isNotEmpty() }) u += "sweep"
        if (s.trips.any { it.reviewed }) u += "review"
        if (s.checks.any { it.ticks.isNotEmpty() && it.listId != Emergency.LIST_ID }) u += "check"
        if (s.list(Emergency.LIST_ID)?.emergency?.asked == true) u += "emergency"
        if (backedUp) u += "backup"
        return u
    }

    /** Clear signs: three things typed one after another; two door checks finished with Confirm at the end; two bags in use. */
    fun wantsPaste(typedInARow: Int) = typedInARow >= 3
    fun wantsOneAtATime(confirmChecksFinished: Int, stepByStep: Boolean) = !stepByStep && confirmChecksFinished >= 2
    fun wantsPackByBag(t: Trip, packView: String) = packView == "LIST" && t.lines.none { it.packed } && t.lines.map { it.bag }.filter { it.isNotBlank() }.distinct().size >= 2
}
