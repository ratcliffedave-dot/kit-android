package kit.core

/**
 * Before-you-go jobs and reminders for a trip, each at the moment you can act on it
 * (Rogers and Milkman 2016: cues at the right moment beat early plans).
 */
object Jobs {
    enum class State(val label: String) { DONE("Done"), DUE("Due"), TONIGHT("Tonight"), LATER("Later"), MISSED("Overdue") }

    data class Job(
        val key: String,
        val text: String,
        /** "4 weeks before", "Night before"... */
        val whenText: String,
        /** Due time, in minutes since the epoch (local). */
        val dueAt: Long,
        val source: String,
        val state: State,
        /** Only shown because of a condition, such as Abroad. */
        val cond: Cond? = null,
    )

    fun whenText(r: JobRule): String = when (r.daysBefore) {
        JobRule.WHEN_YOU_BOOK -> "When you book"
        0 -> "Morning you leave"
        1 -> if (r.minute >= 17 * 60) "Night before" else "Day before"
        in 2..6 -> "${r.daysBefore} days before"
        7 -> "1 week before"
        in 8..55 -> if (r.daysBefore % 7 == 0) "${r.daysBefore / 7} weeks before" else "${r.daysBefore} days before"
        else -> if (r.daysBefore % 30 == 0) "${r.daysBefore / 30} months before" else if (r.daysBefore % 7 == 0) "${r.daysBefore / 7} weeks before" else "${r.daysBefore} days before"
    }

    /** Every job for this trip, in time order. Rules for conditions the trip doesn't have are left out. */
    fun forTrip(s: Store, t: Trip, nowMin: Long): List<Job> {
        val out = ArrayList<Job>()
        val leave = t.start * 1440 + t.leaveMinute
        for (r in s.jobs.filter { it.on && (it.cond == null || it.cond in t.conds) }) {
            val due = when (r.daysBefore) {
                JobRule.WHEN_YOU_BOOK -> t.created / 60_000
                0 -> leave - 60
                else -> (t.start - r.daysBefore) * 1440 + r.minute
            }
            out += Job(r.id, r.text, whenText(r), due, r.source, state(r.id in t.jobsDone, due, nowMin), r.cond)
        }
        // The morning you leave: house checks, then the door check.
        out += Job("door", "Heating, lights, windows, alarm. Then the door check", "Morning you leave", leave - 30, "Your list",
            state(t.door.isNotEmpty() && Planner.doorLeft(t, s.house) == 0, leave - 30, nowMin))
        // A leave-behind sweep before each check-out.
        var day = t.start
        for (stop in t.stops) {
            day += stop.nights
            val key = "sweep:${stop.name}"
            val done = (t.sweeps[stop.name]?.size ?: 0) >= Content.SWEEP.size
            out += Job(key, "Leave-behind sweep at ${stop.name}", "Before check-out, ${Format.day(day)}", day * 1440 + 9 * 60,
                "Confused.com survey, May 2026", state(done || key in t.jobsDone, day * 1440 + 9 * 60, nowMin))
        }
        out += Job("home", "Return check, then a 1-minute review", "When you're home", t.end * 1440 + 18 * 60, "Kit",
            state(t.reviewed, t.end * 1440 + 18 * 60, nowMin))
        return out.sortedBy { it.dueAt }
    }

    private fun state(done: Boolean, due: Long, now: Long): State = when {
        done -> State.DONE
        due <= now && now - due > 24 * 60 -> State.MISSED
        due <= now -> State.DUE
        due - now <= 12 * 60 && due / 1440 == now / 1440 -> State.TONIGHT
        else -> State.LATER
    }

    /** The next few jobs not done, for Home. */
    fun next(s: Store, t: Trip, nowMin: Long, count: Int = 2) =
        forTrip(s, t, nowMin).filter { it.state != State.DONE && it.key != "home" }.take(count)

    /** The "still to pack" nudge: 2 days before at 19:00, only if anything is unpacked (count shown). */
    fun nudgeAt(t: Trip): Long = (t.start - 2) * 1440 + 19 * 60

    fun nudgeText(t: Trip): String? {
        val left = t.lines.count { !it.packed && !it.optional }
        return if (left == 0) null else "${Planner.plural(left, "thing")} still to pack for ${t.name}. Tap to carry on."
    }

    /** Reminder times worth a notification for this trip (jobs with a set time, not done, and the nudge). */
    fun alarms(s: Store, t: Trip, nowMin: Long): List<Pair<String, Long>> {
        val jobs = forTrip(s, t, nowMin).filter { it.state == State.LATER || it.state == State.TONIGHT }.map { it.key to it.dueAt }
        val nudge = if (nudgeText(t) != null && nudgeAt(t) > nowMin) listOf("nudge" to nudgeAt(t)) else emptyList()
        return (jobs + nudge).filter { it.second > nowMin }
    }

    fun toggle(t: Trip, key: String) = t.copy(jobsDone = if (key in t.jobsDone) t.jobsDone - key else t.jobsDone + key)
}
