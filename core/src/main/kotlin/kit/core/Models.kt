package kit.core

import kotlinx.serialization.Serializable

/*
 * BlueLiner Kit data. Everything is kept in one Store, saved as JSON on the phone (lifetime format:
 * new fields are added with defaults, nothing is ever renamed).
 */

/** Trip conditions. Each one adds its own building block, and some add before-you-go reminders. */
@Serializable
enum class Cond(val label: String) {
    WET("Wet"), COLD("Cold"), HOT("Hot"), DRIVING("Driving"), DOG("Dog"), ABROAD("Abroad"), FLYING("Flying");

    companion object {
        fun byLabel(label: String): Cond? = entries.firstOrNull { it.label.equals(label, ignoreCase = true) }
    }
}

@Serializable
enum class ListKind { PACKING, BLOCK, CHECKLIST }

/** One thing on a saved list. */
@Serializable
data class Item(
    val id: String,
    val name: String,
    /** The heading it sits under, such as "Clothes". */
    val group: String = "",
    val qty: Int = 1,
    /** One per night (socks, pants). The trip works out the number: nights (or nights until washing) plus [spare]. */
    val perNight: Boolean = false,
    val spare: Int = 0,
    val bag: String = "",
    val room: String = "",
    /** Who it's for. Blank means the list's own person, or "Me". */
    val person: String = "",
    /** A physical cue that makes it hard to forget, such as "in the shoes you'll wear". */
    val cue: String = "",
    /** Go items are checked again at the door. */
    val go: Boolean = false,
    /** Optional items are listed under "If you want" and never count against you. */
    val optional: Boolean = false,
    val weightG: Int = 0,
    /** Shown after the amount, such as "litres" (home emergency supplies). */
    val unit: String = "",
    /** Home emergency supplies: who it scales with ("person", "baby", "pet", "home"); blank = a fixed amount. */
    val per: String = "",
    /** Used up: amount per [per] per day, so it grows with the number of days. */
    val perDay: Double = 0.0,
    /** Not used up: how many per [per] (blankets per person), whatever the length. */
    val perHead: Int = 0,
    /** The ready-made line this came from, so the amounts can be worked out again. */
    val tid: String = "",
)

/** A line in a list's change history ("v6: Head torch added"). */
@Serializable
data class Change(val version: Int, val day: Long, val text: String)

/** A copy of a list's items at one version, so any version can be brought back. */
@Serializable
data class Snapshot(val version: Int, val items: List<Item>)

/** A saved packing list, a building block (dropped into other lists), or a repeat checklist. */
@Serializable
data class KitList(
    val id: String,
    val name: String,
    val kind: ListKind = ListKind.PACKING,
    val items: List<Item> = emptyList(),
    /** Building blocks this list always pulls in (ids). */
    val blocks: List<String> = emptyList(),
    /** A block added by a condition ("Wet") or an activity ("Hill walking"). Blank for ordinary lists. */
    val addedBy: String = "",
    /** Everyone on a trip gets this list's items as theirs unless set ("Dog" for the dog list). */
    val person: String = "",
    val version: Int = 1,
    val history: List<Change> = emptyList(),
    val snapshots: List<Snapshot> = emptyList(),
    /** Trips this list was used on. */
    val trips: Int = 0,
    val lastTrip: String = "",
    /** Per item name (lower case): used on recent trips, oldest first, "1" used, "0" not used. Last 10 kept. */
    val usage: Map<String, String> = emptyMap(),
    /** Things wished for on trips that used this list: item name to the trips' names. */
    val wished: Map<String, List<String>> = emptyMap(),
    /** Suggestions answered "Keep as is" (key such as "optional:smart trousers"). Asked again only if things change a lot. */
    val kept: Set<String> = emptySet(),
    /** Repeat checklists: clear the ticks when opened this many hours after the last tick. */
    val resetHours: Int = 12,
    val order: Int = 0,
    /** Home emergency supplies: how long and for whom. Null for every other list. */
    val emergency: Emergency.Setup? = null,
)

/** A bag, and its weight limit if it has one (airline limits). */
@Serializable
data class Bag(val name: String, val limitG: Int = 0)

/** Something to do before a trip, at a set time before it. */
@Serializable
data class JobRule(
    val id: String,
    val text: String,
    /** Days before the trip it's due. 0 = the morning you leave; [WHEN_YOU_BOOK] = as soon as the trip is planned. */
    val daysBefore: Int,
    /** Time of day it's due, minutes after midnight. */
    val minute: Int = 9 * 60,
    /** Only for trips with this condition. Null means every trip. */
    val cond: Cond? = null,
    val source: String = "Your list",
    val on: Boolean = true,
) {
    companion object { const val WHEN_YOU_BOOK = 9999 }
}

/** One stop on a trip, with its own nights. */
@Serializable
data class Stop(
    val name: String,
    val kind: String = "",
    val nights: Int = 1,
    /** Town or postcode for the forecast link, if the stop's name isn't a place ("the hotel"). */
    val place: String = "",
) {
    /** What to search the forecast for. */
    val forecastFor: String get() = place.trim().ifBlank { name.trim() }
}

/** One thing on a trip's packing list, copied from the saved lists when the trip was planned. */
@Serializable
data class Line(
    val id: String,
    val name: String,
    val group: String = "",
    val qty: Int = 1,
    /** Why the quantity is what it is ("6 nights + 1 spare"). */
    val qtyWhy: String = "",
    val bag: String = "",
    val room: String = "",
    val person: String = "Me",
    val cue: String = "",
    val go: Boolean = false,
    val optional: Boolean = false,
    val weightG: Int = 0,
    /** Where it came from: a list's name, "Always", a condition or activity, "Added", "Bought". */
    val from: String = "",
    /** Not on your last trip: habit won't remind you of it. */
    val isNew: Boolean = false,
    val packed: Boolean = false,
    val packedAt: Long = 0,
    /** Ticked off at a stop's leave-behind sweep or packing there. */
    val lastStop: String = "",
    /** Ticked off on the return check. */
    val back: Boolean = false,
    /** Review: false = didn't use it. */
    val used: Boolean = true,
    /** The saved item and person this line was made from ("socks|Me"), so it is still found after a rename. Blank on older trips. */
    val src: String = "",
    /** What was changed by hand for this trip only: n = name, q = quantity, b = bag, p = person. Kept when the trip is changed. */
    val mine: String = "",
)

/** Something to buy before you go. Ticking it moves it into the packing list. */
@Serializable
data class BuyItem(val id: String, val name: String, val forWho: String = "Me", val shop: String = "", val byDay: Long? = null, val bought: Boolean = false)

@Serializable
enum class Stage { PLANNING, PACKING, AWAY, HOME, DONE }

@Serializable
data class Trip(
    val id: String,
    val name: String,
    /** The day you leave (epoch day). */
    val start: Long,
    /** When you leave, minutes after midnight. */
    val leaveMinute: Int = 9 * 60,
    val stops: List<Stop> = emptyList(),
    val people: List<String> = listOf("Me"),
    val activities: Set<String> = emptySet(),
    val conds: Set<Cond> = emptySet(),
    /** Washing on this day of the trip, so clothes are packed only up to it. Null = no washing. */
    val washDay: Int? = null,
    val listIds: List<String> = emptyList(),
    val lines: List<Line> = emptyList(),
    val buy: List<BuyItem> = emptyList(),
    /** Things on your mind for this trip, written down once. */
    val notes: List<String> = emptyList(),
    val jobsDone: Set<String> = emptySet(),
    /** Door check: key to the time ticked (epoch millis). Keys are line ids and "house:<n>". */
    val door: Map<String, Long> = emptyMap(),
    /** Leave-behind sweep ticks per stop name. */
    val sweeps: Map<String, Set<Int>> = emptyMap(),
    /** Where packing last stopped, to carry on from there. */
    val resumeGroup: String = "",
    val resumeLine: String = "",
    val resumeAt: Long = 0,
    /** Review: things you wished you'd had. */
    val wished: List<String> = emptyList(),
    val reviewed: Boolean = false,
    val created: Long = 0,
    /** Saved-list things taken off this trip by hand ([Line.src] keys). They stay off when the trip is changed. */
    val removed: Set<String> = emptySet(),
) {
    val nights: Int get() = stops.sumOf { it.nights }.coerceAtLeast(0)
    val end: Long get() = start + nights
}

/** Ticks on a repeat checklist: item id to the time ticked (epoch millis). */
@Serializable
data class CheckRun(val listId: String, val ticks: Map<String, Long> = emptyMap())

@Serializable
data class Store(
    val version: Int = 1,
    val lists: List<KitList> = emptyList(),
    /** The things you take every time. They go into every trip by themselves. */
    val always: List<Item> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val checks: List<CheckRun> = emptyList(),
    val bags: List<Bag> = Content.BAGS,
    val jobs: List<JobRule> = Content.JOBS,
    /** House checks on the door check, worded as the state you want ("Front door: locked"). */
    val house: List<String> = Content.HOUSE,
    /** Names never to suggest again, in any list ("Not for me"). Lower case. */
    val notForMe: Set<String> = emptySet(),
) {
    fun list(id: String) = lists.firstOrNull { it.id == id }
    fun trip(id: String) = trips.firstOrNull { it.id == id }
    fun withList(l: KitList) = copy(lists = if (lists.any { it.id == l.id }) lists.map { if (it.id == l.id) l else it } else lists + l)
    fun withTrip(t: Trip) = copy(trips = if (trips.any { it.id == t.id }) trips.map { if (it.id == t.id) t else it } else trips + t)
    fun withoutList(id: String) = copy(lists = lists.filter { it.id != id }.map { l -> l.copy(blocks = l.blocks - id) }, checks = checks.filter { it.listId != id })
    fun withoutTrip(id: String) = copy(trips = trips.filter { it.id != id })
    fun check(listId: String) = checks.firstOrNull { it.listId == listId } ?: CheckRun(listId)
    fun withCheck(c: CheckRun) = copy(checks = checks.filter { it.listId != c.listId } + c)
    fun bag(name: String) = bags.firstOrNull { it.name == name }
}

/** Short ids for new things. */
object Ids {
    private const val CHARS = "abcdefghijkmnpqrstuvwxyz23456789"
    fun new(random: kotlin.random.Random = kotlin.random.Random.Default) = (1..8).map { CHARS[random.nextInt(CHARS.length)] }.joinToString("")
}
