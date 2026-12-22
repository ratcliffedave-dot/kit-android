package kit.core

import kotlinx.serialization.Serializable
import kotlin.math.ceil

/**
 * Home emergency supplies (agreed by Dave, 22 Dec 2026): a ready-made list for 3 days, 7 days or 3 weeks,
 * scaled for the people, babies and pets at home. Only used-up things grow with the length. Everything is
 * editable, and stepping up keeps what is ticked.
 *
 * Wording rule: only the 3-day length may be credited to the UK government's Be Ready advice. The 7-day and
 * 3-week amounts are BlueLiner Kit's own, and nothing may suggest government approval.
 */
object Emergency {
    const val LIST_ID = "emergency"
    val LENGTHS = listOf(3, 7, 21)

    @Serializable
    data class Setup(val days: Int = 3, val people: Int = 2, val babies: Int = 0, val pets: Int = 0, val asked: Boolean = false)

    fun lengthLabel(days: Int) = when (days) { 3 -> "3 days"; 7 -> "7 days"; 21 -> "3 weeks"; else -> "$days days" }

    /** The line under the list that says where the amounts come from. */
    fun credit(days: Int): String =
        if (days == 3) "The 3-day list follows the UK government's Be Ready advice, including 3 litres of drinking water per person per day. BlueLiner Kit is not connected to the government."
        else "The ${lengthLabel(days)} amounts are BlueLiner Kit's own, scaled up from the 3-day Be Ready advice. They are not government advice, and BlueLiner Kit is not connected to the government."

    private data class T(val tid: String, val name: String, val group: String, val per: String, val perDay: Double = 0.0, val perHead: Int = 0, val unit: String = "", val fixed: Int = 1)

    private const val WATER = "Water"
    private const val FOOD = "Food that needs no fridge or cooking"
    private const val LIGHT = "Light and warmth"
    private const val POWER = "Radio and power"
    private const val PAPERS = "Cash, documents and phone numbers"
    private const val AID = "First aid and medicines"
    private const val HYGIENE = "Hygiene"
    private const val BABY = "Baby"
    private const val PETS = "Pets"

    val GROUPS = listOf(WATER, FOOD, LIGHT, POWER, PAPERS, AID, HYGIENE, BABY, PETS)

    private val TEMPLATE = listOf(
        T("water", "Bottled drinking water", WATER, "person", perDay = 3.0, unit = "litres"),
        T("water-extra", "Extra water for cooking and washing", WATER, "person", perDay = 1.0, unit = "litres"),
        T("food", "Tins with ring pulls, cereal bars, dried fruit, long-life drinks", FOOD, "person", perDay = 3.0, unit = "meals"),
        T("opener", "Tin opener", FOOD, "home"),
        T("torch", "Torch", LIGHT, "home"),
        T("batteries", "Spare batteries", LIGHT, "home", perDay = 1.0 / 3, unit = "packs"),
        T("blankets", "Warm blanket or sleeping bag", LIGHT, "person", perHead = 1),
        T("layers", "Warm layers and a hat", LIGHT, "person", perHead = 1),
        T("radio", "Wind-up or battery radio", POWER, "home"),
        T("powerbank", "Power bank, kept charged", POWER, "home"),
        T("cables", "Phone charging cables", POWER, "home"),
        T("cash", "Cash in small notes", PAPERS, "home"),
        T("docs", "Copies of important documents in a waterproof bag", PAPERS, "home"),
        T("numbers", "Printed list of important phone numbers", PAPERS, "home"),
        T("firstaid", "First aid kit", AID, "home"),
        T("meds", "Prescription medicines", AID, "home", perDay = 1.0, unit = "days' supply"),
        T("painkillers", "Painkillers", AID, "home"),
        T("sanitiser", "Hand sanitiser", HYGIENE, "home", perDay = 1.0 / 7, unit = "bottles"),
        T("loo", "Toilet roll", HYGIENE, "person", perDay = 0.5, unit = "rolls"),
        T("wipes", "Wet wipes", HYGIENE, "person", perDay = 1.0 / 3, unit = "packs"),
        T("binbags", "Bin bags for rubbish", HYGIENE, "home", perDay = 0.5, unit = "bags"),
        T("nappies", "Nappies", BABY, "baby", perDay = 8.0),
        T("babymilk", "Baby milk or food", BABY, "baby", perDay = 1.0, unit = "days' supply"),
        T("babywipes", "Baby wipes", BABY, "baby", perDay = 1.0 / 3, unit = "packs"),
        T("petfood", "Pet food", PETS, "pet", perDay = 2.0, unit = "meals"),
        T("petwater", "Water for pets", PETS, "pet", perDay = 1.0, unit = "litres"),
        T("petkit", "Lead or carrier, and pet medicines", PETS, "pet", perHead = 1),
    )

    private fun count(per: String, s: Setup) = when (per) {
        "person" -> s.people
        "baby" -> s.babies
        "pet" -> s.pets
        "home" -> 1
        else -> 1
    }

    /** How many of a scaling item for this setup. Fixed items keep their own quantity. */
    fun amount(i: Item, s: Setup): Int {
        val n = count(i.per, s)
        return when {
            i.per.isBlank() -> i.qty
            n <= 0 -> 0
            i.perDay > 0 -> ceil(i.perDay * n * s.days - 1e-9).toInt().coerceAtLeast(1)
            i.perHead > 0 -> i.perHead * n
            else -> i.qty
        }
    }

    /** The new list, made for a setup. */
    fun newList(s: Setup = Setup(), newId: () -> String = { Ids.new() }): KitList {
        val l = KitList(
            LIST_ID, "Home emergency supplies", ListKind.CHECKLIST, resetHours = 0, order = 12,
            history = listOf(Change(1, 0, "Ready-made list from BlueLiner Kit")), emergency = s,
        )
        return resize(l, s, newId)
    }

    /**
     * Works the amounts out again for a new length or household. Keeps item ids (so ticks stay), names and
     * other changes the user made, and things they added. Ready-made lines they took off stay off.
     * Baby and pet lines appear only when there is a baby or a pet.
     */
    fun resize(l: KitList, s: Setup, newId: () -> String = { Ids.new() }): KitList {
        val byTid = l.items.filter { it.tid.isNotBlank() }.associateBy { it.tid }
        val removed = l.kept.filter { it.startsWith("removed:") }.map { it.removePrefix("removed:") }.toSet()
        val out = ArrayList<Item>()
        for (t in TEMPLATE) {
            if (t.tid in removed || count(t.per, s) <= 0) continue
            val base = byTid[t.tid] ?: Item(newId(), t.name, t.group, qty = t.fixed, unit = t.unit, per = t.per, perDay = t.perDay, perHead = t.perHead, tid = t.tid)
            out += base.copy(qty = amount(base, s))
        }
        out += l.items.filter { it.tid.isBlank() }
        return l.copy(items = out, emergency = s.copy(asked = true))
    }

    /** Takes a ready-made line off for good (it isn't put back when the amounts change). */
    fun remove(l: KitList, itemId: String): KitList {
        val i = l.items.firstOrNull { it.id == itemId } ?: return l
        return l.copy(items = l.items - i, kept = if (i.tid.isNotBlank()) l.kept + "removed:${i.tid}" else l.kept)
    }

    /** "27 litres", "8 nappies"-style amount text for a line. */
    fun amountText(i: Item): String = if (i.unit.isBlank()) (if (i.qty > 1) "× ${i.qty}" else "") else "${i.qty} ${i.unit}"
}
