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
        if (days == 3) "The 3-day list follows the UK government's Be Ready checklist (GOV.UK/BeReady), including 3 litres of drinking water per person per day. Lines tagged \"Kit's extra\" and the amounts for cooking water, food, batteries and toiletries are BlueLiner Kit's own. BlueLiner Kit is not connected to the government."
        else "The ${lengthLabel(days)} amounts are BlueLiner Kit's own, scaled up from the 3-day Be Ready advice. They are not government advice, and BlueLiner Kit is not connected to the government."

    private data class T(val tid: String, val name: String, val group: String, val per: String, val perDay: Double = 0.0, val perHead: Int = 0, val unit: String = "", val fixed: Int = 1, val own: Boolean = false)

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

    // Checked line by line against the Be Ready checklist PDF (GOV.UK, Oct 2026) on 22 Dec 2026.
    // own = true: a BlueLiner Kit extra that the checklist doesn't list; shown with a "Kit's extra" tag.
    private val TEMPLATE = listOf(
        T("water", "Bottled drinking water", WATER, "person", perDay = 3.0, unit = "litres"),
        T("water-extra", "Extra water for cooking and washing", WATER, "person", perDay = 1.0, unit = "litres"),
        T("food", "Long-life food that needs no fridge or cooking: tinned meat, fish or vegetables, dried fruit, nuts (food you'd usually eat)", FOOD, "person", perDay = 3.0, unit = "meals"),
        T("opener", "Tin opener", FOOD, "home", own = true),
        T("torch", "Torch", LIGHT, "home"),
        T("batteries", "Spare torch batteries", LIGHT, "home", perDay = 1.0 / 3, unit = "packs"),
        T("blankets", "Blanket or sleeping bag", LIGHT, "person", perHead = 1),
        T("layers", "Warm clothing", LIGHT, "person", perHead = 1),
        T("radio", "FM radio (battery or wind-up)", POWER, "home"),
        T("powerbank", "Power bank, charged", POWER, "home"),
        T("cables", "Phone charging cables", POWER, "home", own = true),
        T("cash", "Cash (a mix of coins and notes) and bank cards", PAPERS, "home"),
        T("docs", "Copies of ID and important documents", PAPERS, "home"),
        T("numbers", "Important phone numbers and information, such as regular medication and doses", PAPERS, "home"),
        T("firstaid", "First aid kit or first aid items", AID, "home"),
        T("meds", "Essential medication and medical supplies", AID, "home", perDay = 1.0, unit = "days' supply"),
        T("painkillers", "Painkillers", AID, "home", own = true),
        T("sanitiser", "Hand sanitiser", HYGIENE, "home", perDay = 1.0 / 7, unit = "bottles"),
        T("wipes", "Wet wipes", HYGIENE, "person", perDay = 1.0 / 3, unit = "packs"),
        T("bathroom", "Hygiene and bathroom products: soap, toothpaste, sanitary products", HYGIENE, "home"),
        T("loo", "Toilet roll", HYGIENE, "person", perDay = 0.5, unit = "rolls"),
        T("binbags", "Bin bags for rubbish", HYGIENE, "home", perDay = 0.5, unit = "bags", own = true),
        T("babymilk", "Baby formula, ready-made (\"ready-to-feed\") is best, as you may not be able to boil water", BABY, "baby", perDay = 1.0, unit = "days' supply"),
        T("nappies", "Nappies", BABY, "baby", perDay = 8.0),
        T("babywipes", "Baby wipes", BABY, "baby", perDay = 1.0 / 3, unit = "packs"),
        T("petfood", "Pet food", PETS, "pet", perDay = 2.0, unit = "meals"),
        T("petwater", "Bottled water for pets", PETS, "pet", perDay = 1.0, unit = "litres"),
        T("petkit", "Lead or carrier, and pet medicines", PETS, "pet", perHead = 1, own = true),
    )

    /** Names used before the Be Ready check, so a list made with them picks up the new wording. */
    private val OLD_NAMES = mapOf(
        "food" to "Tins with ring pulls, cereal bars, dried fruit, long-life drinks",
        "batteries" to "Spare batteries",
        "blankets" to "Warm blanket or sleeping bag",
        "layers" to "Warm layers and a hat",
        "radio" to "Wind-up or battery radio",
        "powerbank" to "Power bank, kept charged",
        "cash" to "Cash in small notes",
        "docs" to "Copies of important documents in a waterproof bag",
        "numbers" to "Printed list of important phone numbers",
        "firstaid" to "First aid kit",
        "meds" to "Prescription medicines",
        "babymilk" to "Baby milk or food",
        "petwater" to "Water for pets",
    )

    private val OWN = TEMPLATE.filter { it.own }.map { it.tid }.toSet()

    /** True for a ready-made line that is a BlueLiner Kit extra, not on the Be Ready checklist. */
    fun isExtra(i: Item) = i.tid in OWN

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
        // Not asked yet: the screen shows the length and household questions the first time it opens.
        return resize(l, s, newId).copy(emergency = s.copy(asked = false))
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
            val had = byTid[t.tid]?.let { if (it.name == OLD_NAMES[t.tid]) it.copy(name = t.name) else it }
            val base = had ?: Item(newId(), t.name, t.group, qty = t.fixed, unit = t.unit, per = t.per, perDay = t.perDay, perHead = t.perHead, tid = t.tid)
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
