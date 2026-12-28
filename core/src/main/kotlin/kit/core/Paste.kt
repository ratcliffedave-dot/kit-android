package kit.core

/** Turns pasted text (joining instructions, an event kit list, a note, an old packing list) into items. Works offline. */
object Paste {
    data class Found(val name: String, val qty: Int, val group: String)

    private val bullet = Regex("^\\s*(?:[-*•·▪◦‣–—]|\\[[ xX✓]?]|☐|☑|✓|\\d+[.)])\\s*")
    private val trailingQty = Regex("^(.*?)\\s*(?:[x×]\\s*(\\d{1,3})|\\((\\d{1,3})\\))\\s*$", RegexOption.IGNORE_CASE)
    private val leadingQty = Regex("^(\\d{1,3})\\s*(?:x|×|pairs? of|pairs|pair|sets? of|of)?\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val words = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10)

    /** Splits text into items, keeps the first of any repeats, and guesses a group for each. */
    fun parse(text: String): List<Found> {
        val parts = text.split('\n', ',', ';', '\t')
            .flatMap { splitAnd(it.replace(bullet, "").trim()) }
            .map { it.trim().trimEnd('.', ':') }
            .filter { it.length in 2..80 && it.any(Char::isLetter) }
        val seen = HashSet<String>()
        return parts.mapNotNull { p ->
            val (name, qty) = quantity(p)
            val clean = name.replaceFirstChar { it.uppercase() }
            if (!seen.add(clean.lowercase())) null else Found(clean, qty, guessGroup(clean))
        }
    }

    /** "waterproof jacket and trousers" becomes "waterproof jacket" and "waterproof trousers"; "salt and pepper" stays. */
    private fun splitAnd(s: String): List<String> {
        val bits = s.split(Regex("\\s+(?:and|&)\\s+", RegexOption.IGNORE_CASE))
        if (bits.size != 2) return listOf(s)
        val first = bits[0].trim().split(Regex("\\s+"))
        val second = bits[1].trim().split(Regex("\\s+"))
        return when {
            // A short pair such as "tea and coffee" or "salt and pepper" is one thing.
            first.size == 1 && second.size == 1 -> listOf(s)
            second.size == 1 && first.size >= 2 -> listOf(bits[0].trim(), (first.dropLast(1) + second).joinToString(" "))
            else -> bits.map { it.trim() }
        }
    }

    /**
     * Words that make a leading number part of the name, not a count: "3 season sleeping bag", "65 L rucksack",
     * "2 man tent", "50 ml sun cream", "3 pin plug", "2 in 1 shampoo".
     */
    private val sizeWords = setOf(
        "season", "seasons", "man", "person", "berth", "way", "piece", "pin", "in", "ply", "tog", "day", "days", "night", "nights", "week", "weeks",
        "l", "ltr", "litre", "litres", "liter", "liters", "ml", "cl", "g", "kg", "oz", "lb", "lbs", "mm", "cm", "m", "ft", "inch", "inches",
        "w", "v", "mah", "gb", "tb", "spf", "factor", "deet",
    )

    private fun quantity(p: String): Pair<String, Int> {
        trailingQty.matchEntire(p)?.let { m ->
            val n = (m.groupValues[2].ifEmpty { m.groupValues[3] }).toIntOrNull()
            if (n != null && m.groupValues[1].isNotBlank()) return m.groupValues[1].trim() to n.coerceIn(1, 99)
        }
        val first = p.substringBefore(' ').lowercase()
        val text = words[first]?.let { "$it" + p.substring(first.length) } ?: p
        leadingQty.matchEntire(text)?.let { m ->
            val n = m.groupValues[1].toInt()
            val rest = m.groupValues[2].trim()
            if (rest.substringBefore(' ').lowercase().trimEnd('.') in sizeWords) return p to 1
            if (n in 1..99) return rest to n
        }
        return p to 1
    }

    private val groups = listOf(
        "Dog" to listOf("dog", "lead", "poo bag", "kibble", "pet "),
        "Foul weather" to listOf("waterproof", "boots", "gaiter", "umbrella", "wellies", "wellington", "hat, scarf", "gloves"),
        "Documents" to listOf("passport", "ticket", "boarding", "licence", "license", "insurance", "ghic", "ehic", "visa", "booking"),
        "Medicines" to listOf("medicine", "tablets", "inhaler", "plasters", "paracetamol", "ibuprofen", "prescription"),
        "Chargers and power" to listOf("charger", "cable", "power bank", "powerbank", "adaptor", "adapter", "batteries"),
        "Wash kit" to listOf("toothbrush", "toothpaste", "shampoo", "razor", "deodorant", "wash", "soap", "hairbrush", "towel"),
        "Kitchen" to listOf("cooker", "opener", "peeler", "pan", "kettle", "knife", "plate", "cutlery", "mug", "coffee", "tea"),
        "Clothes" to listOf("sock", "pants", "underwear", "t-shirt", "tshirt", "shirt", "jumper", "trousers", "jeans", "pyjama", "fleece", "coat", "jacket", "shorts", "dress", "shoes", "trainers"),
        "Kit" to listOf("torch", "map", "compass", "rucksack", "tent", "sleeping", "stove", "flask", "first aid", "binoculars", "camera"),
    )

    fun guessGroup(name: String): String {
        val n = name.lowercase()
        return groups.firstOrNull { (_, keys) -> keys.any { it in n } }?.first ?: "Other"
    }

    fun toItems(found: List<Found>, newId: () -> String = { Ids.new() }): List<Item> =
        found.map { Item(newId(), it.name, it.group, qty = it.qty) }
}

/** Repeat checklists (Leaving the house, Car before a long drive): ticks with times that clear themselves. */
object Checks {
    /** The run to show now: ticks are cleared if the last one is older than the list's reset time. */
    fun current(s: Store, listId: String, nowMs: Long): CheckRun {
        val l = s.list(listId) ?: return CheckRun(listId)
        val run = s.check(listId)
        val last = run.ticks.values.maxOrNull() ?: return run
        return if (l.resetHours > 0 && nowMs - last > l.resetHours * 3_600_000L) CheckRun(listId) else run
    }

    fun tick(s: Store, listId: String, itemId: String, nowMs: Long): Store {
        val run = current(s, listId, nowMs)
        val ticks = if (itemId in run.ticks) run.ticks - itemId else run.ticks + (itemId to nowMs)
        return s.withCheck(run.copy(ticks = ticks))
    }

    fun reset(s: Store, listId: String): Store = s.withCheck(CheckRun(listId))
}
