package kit.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns saved lists, conditions, activities and people into a trip's packing list, and reads it back. */
object Planner {
    /** Building blocks that a trip pulls in because of its conditions and activities. */
    fun extraBlocks(s: Store, conds: Set<Cond>, activities: Set<String>): List<KitList> {
        val keys = conds.map { it.label.lowercase() }.toSet() + activities.map { it.lowercase() }
        return s.lists.filter { it.kind == ListKind.BLOCK && it.addedBy.isNotBlank() && it.addedBy.lowercase() in keys }
    }

    /** Every list a trip draws from, in order, with the building blocks each pulls in. No list appears twice. */
    fun sources(s: Store, listIds: List<String>, conds: Set<Cond>, activities: Set<String>): List<KitList> {
        val out = LinkedHashMap<String, KitList>()
        fun add(l: KitList?) {
            if (l == null || l.id in out) return
            out[l.id] = l
            l.blocks.forEach { add(s.list(it)) }
        }
        listIds.forEach { add(s.list(it)) }
        if (Cond.DOG in conds) add(s.lists.firstOrNull { it.kind == ListKind.PACKING && it.person.equals("Dog", true) })
        extraBlocks(s, conds, activities).forEach { add(it) }
        return out.values.toList()
    }

    /** How many of a per-night item to take: nights (or nights until washing) plus spares. */
    fun quantity(item: Item, nights: Int, washDay: Int?): Pair<Int, String> {
        if (!item.perNight) return item.qty.coerceAtLeast(1) to ""
        val wash = washDay?.takeIf { it in 1 until nights }
        val n = (wash ?: nights).coerceAtLeast(1)
        val qty = n + item.spare.coerceAtLeast(0)
        val why = buildString {
            append(if (wash != null) "$n nights to washing on day $wash" else plural(n, "night"))
            if (item.spare > 0) append(" + ").append(item.spare).append(" spare")
        }
        return qty to why
    }

    private fun key(name: String) = name.trim().lowercase()

    /** The saved item and person a line came from. Older trips didn't record it, so fall back to its name. */
    fun srcOf(l: Line) = l.src.ifBlank { key(l.name) + "|" + l.person }

    private fun fromSavedList(l: Line) = l.from != "Added" && l.from != "Bought"

    /**
     * Builds the packing lines. Things already on [old] keep their ticks (so changing dates or lists never loses packing),
     * and keep what was changed by hand for this trip: a new name, quantity, bag or person. Things taken off this trip
     * by hand stay off. Lines the user added by hand or bought are kept. Each person on the trip gets their own copy of
     * personal items; items for the dog or "Shared" appear once.
     */
    fun build(s: Store, trip: Trip, old: List<Line> = trip.lines, newId: () -> String = { Ids.new() }): List<Line> {
        val previous = lastTrip(s, trip)?.lines?.map { key(it.name) }?.toSet()
        val oldBySrc = HashMap<String, Line>()
        for (o in old) { val k = srcOf(o); if (k !in oldBySrc) oldBySrc[k] = o }
        val people = trip.people.filter { it.isNotBlank() }.ifEmpty { listOf("Me") }
        val humans = people.filterNot { it.equals("Dog", true) }.ifEmpty { listOf("Me") }
        val seen = HashSet<String>()
        val out = ArrayList<Line>()

        fun emit(item: Item, from: String, listPerson: String) {
            val k = key(item.name)
            if (k.isEmpty()) return
            val owner = item.person.ifBlank { listPerson }
            val owners = when {
                owner.isNotBlank() -> listOf(owner)
                else -> humans
            }
            val (qty, why) = quantity(item, trip.nights, trip.washDay)
            for (p in owners) {
                val src = "$k|$p"
                if (!seen.add(src) || src in trip.removed) continue
                val was = oldBySrc[src]
                val mine = was?.mine.orEmpty()
                out += Line(
                    id = was?.id ?: newId(), name = if ('n' in mine) was!!.name else item.name, group = item.group.ifBlank { "Other" },
                    qty = if ('q' in mine) was!!.qty else qty, qtyWhy = if ('q' in mine) "" else why,
                    bag = if ('b' in mine) was!!.bag else item.bag, room = item.room, person = if ('p' in mine) was!!.person else p,
                    cue = item.cue, go = item.go, optional = item.optional, weightG = item.weightG, from = from,
                    isNew = previous != null && k !in previous,
                    packed = was?.packed ?: false, packedAt = was?.packedAt ?: 0, lastStop = was?.lastStop ?: "",
                    back = was?.back ?: false, used = was?.used ?: true, src = src, mine = mine,
                )
            }
        }

        s.always.forEach { emit(it, "Always", "") }
        for (l in sources(s, trip.listIds, trip.conds, trip.activities)) {
            val from = if (l.addedBy.isNotBlank()) "Added by ${l.addedBy}" else l.name
            l.items.forEach { emit(it, from, l.person) }
        }
        // Keep what was added by hand or bought, even though it isn't on a saved list.
        old.filterNot { fromSavedList(it) }.forEach { o ->
            if (seen.add(key(o.name) + "|" + o.person)) out += o
        }
        return out
    }

    /** Changes one line for this trip only. What was changed is remembered, so changing the trip later keeps it. */
    fun editLine(t: Trip, lineId: String, name: String, qty: Int, bag: String, person: String): Trip = t.copy(lines = t.lines.map { l ->
        if (l.id != lineId) l else {
            val n = name.trim().ifBlank { l.name }
            val q = qty.coerceAtLeast(1)
            val mine = buildString {
                append(l.mine)
                if (n != l.name && 'n' !in l.mine) append('n')
                if (q != l.qty && 'q' !in l.mine) append('q')
                if (bag != l.bag && 'b' !in l.mine) append('b')
                if (person != l.person && 'p' !in l.mine) append('p')
            }
            // Keep where it came from before the name or person changes, so it is still matched to its saved item.
            l.copy(name = n, qty = q, qtyWhy = if (q != l.qty) "" else l.qtyWhy, bag = bag, person = person, src = srcOf(l), mine = mine)
        }
    })

    /** Takes one line off this trip only. A thing from a saved list stays off when the trip is changed. */
    fun removeLine(t: Trip, lineId: String): Trip {
        val l = t.lines.firstOrNull { it.id == lineId } ?: return t
        return t.copy(lines = t.lines - l, removed = if (fromSavedList(l)) t.removed + srcOf(l) else t.removed)
    }

    /** The most recent other trip that started before this one. */
    fun lastTrip(s: Store, trip: Trip): Trip? =
        s.trips.filter { it.id != trip.id && it.lines.isNotEmpty() && (it.start < trip.start || (it.start == trip.start && it.created < trip.created)) }
            .maxWithOrNull(compareBy({ it.start }, { it.created }))

    fun packed(t: Trip) = t.lines.count { it.packed }
    fun total(t: Trip) = t.lines.size

    /** A group of lines on the packing screen. */
    data class Group(val name: String, val lines: List<Line>) {
        val done get() = lines.count { it.packed }
    }

    enum class View(val label: String) { LIST("List"), BAG("Bag"), ROOM("Room"), PERSON("Person") }

    /** Groups for each packing view. Go items come first in the list view; optional items sit last in every group. */
    fun groups(t: Trip, view: View, bags: List<Bag> = Content.BAGS): List<Group> {
        fun order(lines: List<Line>) = lines.sortedBy { if (it.optional) 1 else 0 }
        val g: Map<String, List<Line>> = when (view) {
            View.LIST -> t.lines.groupBy { if (it.go) "Go items" else it.group }
            View.BAG -> t.lines.groupBy { it.bag.ifBlank { "No bag yet" } }
            View.ROOM -> t.lines.groupBy { it.room.ifBlank { "Anywhere" } }
            View.PERSON -> t.lines.groupBy { it.person }
        }
        val rank: (String) -> Int = when (view) {
            View.LIST -> { k -> if (k == "Go items") -1 else t.lines.indexOfFirst { (if (it.go) "Go items" else it.group) == k } }
            View.BAG -> { k -> bags.indexOfFirst { it.name == k }.let { if (it < 0) 99 else it } }
            View.ROOM -> { k -> Content.ROOMS.indexOf(k).let { if (it < 0) 99 else it } }
            View.PERSON -> { k -> t.people.indexOf(k).let { if (it < 0) (if (k == "Shared") 98 else 99) else it } }
        }
        return g.entries.sortedBy { rank(it.key) }.map { Group(it.key, order(it.value)) }
    }

    /** Total weight of a bag, in grams (weight times quantity). */
    fun weight(t: Trip, bag: String) = t.lines.filter { it.bag == bag && !it.optional }.sumOf { it.weightG.toLong() * it.qty }.toInt()

    /** "9.2 kg of 23 kg", "0.6 kg", or a warning when over the limit. */
    fun weightText(t: Trip, bag: Bag): String {
        val w = weight(t, bag.name)
        return when {
            bag.limitG <= 0 -> if (w == 0) "no limit" else Format.kg(w)
            w > bag.limitG -> "${Format.kg(w)} of ${Format.kg(bag.limitG)}: ${Format.kg(w - bag.limitG)} over"
            else -> "${Format.kg(w)} of ${Format.kg(bag.limitG)}"
        }
    }

    fun over(t: Trip, bag: Bag) = bag.limitG > 0 && weight(t, bag.name) > bag.limitG

    /** The lines checked at the door: go items for the trip. */
    fun goLines(t: Trip) = t.lines.filter { it.go && !it.optional }

    /** Door check steps in order: go items, then house checks. Keys match [Trip.door]. */
    fun doorSteps(t: Trip, house: List<String>): List<Pair<String, String>> =
        goLines(t).map { it.id to it.name } + house.mapIndexed { i, h -> "house:$i" to h }

    fun doorLeft(t: Trip, house: List<String>) = doorSteps(t, house).count { it.first !in t.door }

    /** Ticks a line, keeping where packing got to so it can carry on later. */
    fun tick(t: Trip, lineId: String, now: Long, stop: String = ""): Trip {
        val l = t.lines.firstOrNull { it.id == lineId } ?: return t
        val on = !l.packed
        return t.copy(
            lines = t.lines.map { if (it.id == lineId) it.copy(packed = on, packedAt = if (on) now else 0, lastStop = if (on && stop.isNotBlank()) stop else it.lastStop) else it },
            resumeGroup = if (l.go) "Go items" else l.group, resumeLine = l.id, resumeAt = now,
        )
    }

    /** The trip's stage today. */
    fun stage(t: Trip, today: Long): Stage = when {
        t.reviewed -> Stage.DONE
        today > t.end -> Stage.HOME
        today >= t.start && today <= t.end && today > t.start -> Stage.AWAY
        else -> if (t.lines.any { it.packed }) Stage.PACKING else Stage.PLANNING
    }

    /**
     * The trip to show on Home: the one under way or the next one to leave. A trip that is over and not yet
     * reviewed shows only when nothing else is coming, for two weeks (the newest first).
     */
    fun current(s: Store, today: Long): Trip? {
        val open = s.trips.filter { !it.reviewed }
        return open.filter { it.end >= today }.minWithOrNull(compareBy({ it.start }, { it.created }))
            ?: open.filter { it.end + REVIEW_DAYS >= today }.maxWithOrNull(compareBy({ it.end }, { it.created }))
    }

    /** How long a finished trip keeps asking for its return check and review. */
    const val REVIEW_DAYS = 14

    /** Finished trips still waiting for their return check and review, newest first, apart from the one Home shows. */
    fun toReview(s: Store, today: Long): List<Trip> {
        val shown = current(s, today)?.id
        return s.trips.filter { !it.reviewed && it.id != shown && it.end < today && it.end + REVIEW_DAYS >= today }.sortedByDescending { it.end }
    }

    /** Ticks a bought item: it goes into the packing list for whoever needs it. */
    fun buy(t: Trip, buyId: String, newId: () -> String = { Ids.new() }): Trip {
        val b = t.buy.firstOrNull { it.id == buyId } ?: return t
        val on = !b.bought
        val buy = t.buy.map { if (it.id == buyId) it.copy(bought = on) else it }
        val lines = if (on) {
            if (t.lines.any { it.name.equals(b.name, true) && it.person == b.forWho }) t.lines
            else t.lines + Line(newId(), b.name, "Bought", person = b.forWho, from = "Bought", isNew = true)
        } else t.lines.filterNot { it.from == "Bought" && it.name.equals(b.name, true) && it.person == b.forWho && !it.packed }
        return t.copy(buy = buy, lines = lines)
    }

    /** A thing added by hand to this trip only. */
    fun addLine(t: Trip, name: String, person: String = "Me", group: String = "Added", newId: () -> String = { Ids.new() }): Trip =
        if (name.isBlank()) t else t.copy(lines = t.lines + Line(newId(), name.trim(), group, person = person, from = "Added", isNew = true))

    fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
}

object Format {
    private val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

    fun kg(g: Int): String {
        val tenths = (g + 50) / 100
        return "${tenths / 10}.${tenths % 10} kg"
    }

    fun day(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(day)

    fun time(minute: Int): String = "%02d:%02d".format((minute / 60) % 24, minute % 60)

    /** "Leaves tomorrow, 08:30", "Leaves today, 08:30", "Leaves in 5 days", "Left 2 days ago". */
    fun leaves(t: Trip, today: Long): String {
        val d = t.start - today
        return when {
            d == 0L -> "Leaves today, ${time(t.leaveMinute)}"
            d == 1L -> "Leaves tomorrow, ${time(t.leaveMinute)}"
            d > 1 -> "Leaves ${day(t.start)} (in $d days), ${time(t.leaveMinute)}"
            today <= t.end -> "Away: day ${-d + 1} of ${t.nights + 1}"
            else -> "Home since ${day(t.end)}"
        }
    }

    /** "11 hours to go" when leaving within a day, otherwise null. */
    fun countdown(t: Trip, nowEpochMinute: Long): String? {
        val leave = t.start * 1440 + t.leaveMinute
        val m = leave - nowEpochMinute
        return when {
            m <= 0 -> null
            m < 60 -> "$m minutes to go"
            m < 48 * 60 -> "${m / 60} hours to go"
            else -> null
        }
    }
}
