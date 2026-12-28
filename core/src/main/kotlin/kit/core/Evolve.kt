package kit.core

/**
 * Lists that learn. After each trip's review, every list the trip used records what was used and what was
 * wished for, and suggests changes. Nothing changes until the user says yes, and every change is a new
 * version that can be undone ("Military kit lists ... just copy paste, never evolve": Dave, 21 Dec 2026).
 */
object Evolve {
    const val KEEP_USAGE = 10
    const val KEEP_SNAPSHOTS = 10

    enum class Kind { OPTIONAL, ADD, DROP }

    data class Suggestion(val listId: String, val kind: Kind, val name: String, val title: String, val why: String, val action: String) {
        val key get() = "${kind.name.lowercase()}:${name.lowercase()}"
    }

    private fun k(name: String) = name.trim().lowercase()

    /**
     * Records a finished trip's review into each list it used: which items were used, and what was wished for
     * (wishes go to the trip's first packing list). Marks the trip reviewed.
     */
    fun review(s: Store, tripId: String, wished: List<String>): Store {
        val t = s.trip(tripId) ?: return s
        // Only things that were packed count: something never taken says nothing about whether it's needed.
        val usedByName = t.lines.filter { it.packed }.groupBy { k(it.name) }.mapValues { (_, ls) -> ls.any { it.used } }
        val sources = Planner.sources(s, t.listIds, t.conds, t.activities)
        val first = sources.firstOrNull { it.kind == ListKind.PACKING }?.id
        var out = s
        for (l in sources) {
            val usage = l.usage.toMutableMap()
            for (item in l.items) {
                val u = usedByName[k(item.name)] ?: continue
                usage[k(item.name)] = ((usage[k(item.name)] ?: "") + if (u) "1" else "0").takeLast(KEEP_USAGE)
            }
            var wish = l.wished
            if (l.id == first) {
                val cleaned = wished.map { it.trim() }.filter { it.isNotEmpty() }
                for (w in cleaned) wish = wish + (w to ((wish[w] ?: emptyList()) + t.name).distinct())
            }
            out = out.withList(l.copy(usage = usage, wished = wish, trips = l.trips + 1, lastTrip = t.name))
        }
        return out.withTrip(t.copy(reviewed = true, wished = wished.map { it.trim() }.filter { it.isNotEmpty() }))
    }

    /** Changes waiting for the user on this list. */
    fun suggestions(s: Store, listId: String): List<Suggestion> {
        val l = s.list(listId) ?: return emptyList()
        val out = ArrayList<Suggestion>()
        for (item in l.items) {
            val name = k(item.name)
            if (name in s.notForMe) continue
            val u = l.usage[name] ?: continue
            if (!item.optional && u.length >= 3 && u.takeLast(3) == "000") {
                out += Suggestion(l.id, Kind.OPTIONAL, item.name, "${item.name}: make optional?", "Not used on the last 3 trips.", "Make optional")
            } else if (item.optional && u.length >= 6 && u.count { it == '1' } <= 1) {
                out += Suggestion(l.id, Kind.DROP, item.name, "${item.name}: drop?", "Used ${times(u.count { it == '1' })} in ${u.length} trips.", "Drop it")
            }
        }
        for ((w, trips) in l.wished) {
            if (k(w) in s.notForMe || l.items.any { k(it.name) == k(w) }) continue
            val why = if (trips.size == 1) "You wished you had it on ${trips[0]}." else "You wished you had it on ${trips.size} trips (${trips.takeLast(3).joinToString(", ")})."
            out += Suggestion(l.id, Kind.ADD, w, "$w: add to the list?", why, "Add it")
        }
        return out.filter { it.key !in l.kept }
    }

    private fun times(n: Int) = when (n) { 0 -> "never"; 1 -> "once"; 2 -> "twice"; else -> "$n times" }

    /** A new version of a list, with a history line and a snapshot of the old items to go back to. */
    fun change(l: KitList, items: List<Item>, text: String, today: Long): KitList {
        val v = l.version + 1
        return l.copy(
            items = items, version = v,
            history = (listOf(Change(v, today, text)) + l.history),
            snapshots = (listOf(Snapshot(l.version, l.items)) + l.snapshots).take(KEEP_SNAPSHOTS),
        )
    }

    /** Says yes to a suggestion. */
    fun accept(s: Store, sug: Suggestion, today: Long, newId: () -> String = { Ids.new() }): Store {
        val l = s.list(sug.listId) ?: return s
        val name = k(sug.name)
        val changed = when (sug.kind) {
            Kind.OPTIONAL -> change(l, l.items.map { if (k(it.name) == name) it.copy(optional = true) else it }, "${sug.name} made optional (${sug.why.trimEnd('.').lowercase()}).", today)
            Kind.DROP -> change(l, l.items.filterNot { k(it.name) == name }, "${sug.name} dropped (${sug.why.trimEnd('.').lowercase()}).", today)
            Kind.ADD -> change(l, l.items + Item(newId(), sug.name, group = guessGroup(l, sug.name)), "${sug.name} added (wished for).", today)
                .copy(wished = l.wished - l.wished.keys.filter { k(it) == name }.toSet())
        }
        return s.withList(changed.copy(usage = changed.usage - name + if (sug.kind == Kind.OPTIONAL) mapOf(name to "") else emptyMap()))
    }

    private fun guessGroup(l: KitList, name: String): String {
        val g = Paste.guessGroup(name)
        return if (g == "Other" && l.items.isNotEmpty()) l.items.groupingBy { it.group }.eachCount().maxBy { it.value }.key else g
    }

    /** "Keep as is": not suggested again for this list. */
    fun keep(s: Store, sug: Suggestion): Store {
        val l = s.list(sug.listId) ?: return s
        return s.withList(l.copy(kept = l.kept + sug.key))
    }

    /** "Not for me, never suggest again", in any list. */
    fun notForMe(s: Store, name: String): Store = s.copy(notForMe = s.notForMe + k(name))

    /** Brings back an older version as a new version (nothing is lost). */
    fun restore(s: Store, listId: String, version: Int, today: Long): Store {
        val l = s.list(listId) ?: return s
        val snap = l.snapshots.firstOrNull { it.version == version } ?: return s
        return s.withList(change(l, snap.items, "Brought back v$version.", today))
    }

    /**
     * Moves an item up (-1) or down (+1). When the list is shown under group headings ([grouped]), it swaps
     * places with the nearest item in the same group, so the move is always one you can see.
     */
    fun move(items: List<Item>, id: String, by: Int, grouped: Boolean): List<Item> {
        val from = items.indexOfFirst { it.id == id }
        if (from < 0 || by == 0) return items
        val step = if (by < 0) -1 else 1
        var to = from + step
        if (grouped) while (to in items.indices && items[to].group != items[from].group) to += step
        if (to !in items.indices) return items
        return items.toMutableList().apply { val a = this[from]; this[from] = this[to]; this[to] = a }
    }

    /** How each item has done on this list: used on n of the last trips. */
    fun record(l: KitList): List<Triple<String, Int, Int>> =
        l.items.mapNotNull { i -> l.usage[k(i.name)]?.takeIf { it.isNotEmpty() }?.let { Triple(i.name, it.count { c -> c == '1' }, it.length) } }
}
