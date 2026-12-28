package kit.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.time.LocalDate

/**
 * Backups and exports. The backup is the whole [Store] as JSON (lifetime format). Restoring checks the file
 * before anything on the phone is replaced. Lists also go out and come in as CSV, including LighterPack files.
 */
object Backup {
    const val CURRENT = 1
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    fun encode(s: Store): String = json.encodeToString(Store.serializer(), s)

    fun decode(text: String): Store {
        val s = try {
            // Any JSON object would read as an empty Kit (every field has a default), and restoring that would
            // wipe the phone's lists. A real backup always names its lists, so anything else is refused.
            val root = json.parseToJsonElement(text) as? JsonObject
            require(root != null && root["lists"] is JsonArray && root["version"] != null)
            json.decodeFromJsonElement(Store.serializer(), root)
        } catch (e: Exception) {
            throw IllegalArgumentException("This file isn't a BlueLiner Kit backup, or it's damaged.")
        }
        require(s.version <= CURRENT) { "This backup is from a newer version of the app. Update the app, then try again." }
        val ids = s.lists.map { it.id }
        require(ids.size == ids.toSet().size) { "This backup is damaged: two lists share an id." }
        return s
    }

    /** A half-planned trip, kept as it is typed so it survives the app being closed. Null if there is none or it can't be read. */
    fun encodeDraft(t: Trip): String = json.encodeToString(Trip.serializer(), t)

    fun decodeDraft(text: String?): Trip? =
        if (text.isNullOrBlank()) null else try { json.decodeFromString(Trip.serializer(), text) } catch (e: Exception) { null }

    fun fileName(day: Long) = "BlueLiner-Kit-backup-${LocalDate.ofEpochDay(day)}.json"

    // ---- CSV ----

    private fun cell(s: String): String = if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    const val HEADER = "list,group,item,qty,per_night,spare,bag,room,person,go,optional,weight_g,cue"

    /** Every saved list (or the ones given), one row per item, for spreadsheets or another phone. */
    fun listsCsv(lists: List<KitList>): String = buildString {
        append(HEADER).append('\n')
        for (l in lists) for (i in l.items) {
            append(listOf(l.name, i.group, i.name, "${i.qty}", yn(i.perNight), "${i.spare}", i.bag, i.room, i.person, yn(i.go), yn(i.optional), "${i.weightG}", i.cue)
                .joinToString(",") { cell(it) }).append('\n')
        }
    }

    /** A trip's packing list as CSV, with what was packed. */
    fun tripCsv(t: Trip): String = buildString {
        append("item,qty,group,bag,person,packed,go,optional\n")
        for (l in t.lines) append(listOf(l.name, "${l.qty}", l.group, l.bag, l.person, yn(l.packed), yn(l.go), yn(l.optional)).joinToString(",") { cell(it) }).append('\n')
    }

    /** A trip as plain text to print, share or email: readable without the app. */
    fun tripText(t: Trip, view: Planner.View = Planner.View.LIST): String = buildString {
        append(t.name).append('\n')
        append(Format.day(t.start)).append(" for ").append(Planner.plural(t.nights, "night"))
        if (t.stops.isNotEmpty()) append(": ").append(t.stops.joinToString(", then ") { it.name })
        append('\n')
        for (g in Planner.groups(t, view)) {
            append('\n').append(g.name).append('\n')
            for (l in g.lines) {
                append(if (l.packed) "[x] " else "[ ] ").append(l.name)
                if (l.qty > 1) append(" x").append(l.qty)
                if (l.optional) append(" (if you want)")
                append('\n')
            }
        }
    }

    private fun yn(b: Boolean) = if (b) "yes" else "no"

    /** Splits CSV text into rows, honouring quotes. */
    fun rows(text: String): List<List<String>> {
        val out = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cur = StringBuilder()
        var q = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                q && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> q = !q
                !q && c == ',' -> { row.add(cur.toString()); cur.clear() }
                !q && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row.add(cur.toString()); cur.clear()
                    if (row.any { it.isNotBlank() }) out.add(row)
                    row = ArrayList()
                }
                else -> cur.append(c)
            }
            i++
        }
        row.add(cur.toString())
        if (row.any { it.isNotBlank() }) out.add(row)
        return out
    }

    /**
     * Reads a CSV of lists: BlueLiner Kit's own export, a LighterPack export (Item Name, Category, qty, weight, unit)
     * or any file with an item or name column. Returns lists by name. Throws with a plain message if it can't.
     */
    fun readCsv(text: String, newId: () -> String = { Ids.new() }, defaultList: String = "Imported list"): Map<String, List<Item>> {
        val rows = rows(text.removePrefix("\uFEFF"))
        require(rows.isNotEmpty()) { "The file is empty." }
        val head = rows[0].map { it.trim().lowercase() }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> head.indexOf(n).takeIf { it >= 0 } }
        val name = col("item", "item name", "name", "title") ?: throw IllegalArgumentException("No column called Item or Name was found.")
        val list = col("list")
        val group = col("group", "category")
        val qty = col("qty", "quantity")
        val weight = col("weight_g", "weight")
        val unit = col("unit")
        val bag = col("bag"); val room = col("room"); val person = col("person")
        val perNight = col("per_night"); val spare = col("spare"); val go = col("go"); val optional = col("optional"); val cue = col("cue")
        val worn = col("worn")
        val out = LinkedHashMap<String, MutableList<Item>>()
        for (r in rows.drop(1)) {
            fun v(i: Int?) = i?.let { r.getOrNull(it)?.trim() } ?: ""
            val n = v(name)
            if (n.isEmpty()) continue
            val grams = grams(v(weight), v(unit).ifEmpty { "g" })
            val item = Item(
                id = newId(), name = n, group = v(group).ifEmpty { Paste.guessGroup(n) },
                qty = v(qty).toDoubleOrNull()?.toInt()?.coerceIn(1, 99) ?: 1,
                perNight = yes(v(perNight)), spare = v(spare).toIntOrNull() ?: 0,
                bag = v(bag).ifEmpty { if (yes(v(worn))) "On me" else "" }, room = v(room), person = v(person),
                cue = v(cue), go = yes(v(go)), optional = yes(v(optional)), weightG = grams,
            )
            out.getOrPut(v(list).ifEmpty { defaultList }) { ArrayList() }.add(item)
        }
        require(out.isNotEmpty()) { "No items were found in the file." }
        return out
    }

    private fun yes(s: String) = s.lowercase() in setOf("yes", "y", "true", "1", "worn")

    private fun grams(w: String, unit: String): Int {
        val n = w.toDoubleOrNull() ?: return 0
        val g = when (unit.lowercase()) {
            "kg" -> n * 1000
            "oz" -> n * 28.3495
            "lb" -> n * 453.592
            else -> n
        }
        return g.toInt().coerceAtLeast(0)
    }
}

/** When to show the gentle donation card: rarely, never before the app has proved useful, never after a donation. */
object Donations {
    const val FIRST_AFTER = 14
    const val THEN_EVERY = 30

    fun shouldPrompt(uses: Int, lastPromptAt: Int, off: Boolean, donated: Boolean): Boolean = when {
        off || donated -> false
        uses < FIRST_AFTER -> false
        lastPromptAt == 0 -> true
        else -> uses - lastPromptAt >= THEN_EVERY
    }
}
