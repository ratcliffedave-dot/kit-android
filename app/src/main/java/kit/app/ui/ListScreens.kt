package kit.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Repo
import kit.app.Screen
import kit.core.Backup
import kit.core.Change
import kit.core.Content
import kit.core.Evolve
import kit.core.Format
import kit.core.Ids
import kit.core.Item
import kit.core.JobRule
import kit.core.Jobs
import kit.core.KitList
import kit.core.ListKind
import kit.core.Paste
import kit.core.Store

/** Lists tab: packing lists, building blocks, condition and activity rules, repeat checklists. */
@Composable
fun ListsScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    var newKind by remember { mutableStateOf<ListKind?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Lists", "Saved lists and checklists", onAdd = { newKind = ListKind.PACKING }, onMenu = { a.go(Screen.Menu) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MenuRow("Always", "${Planner_plural(s.always.size, "thing")} you take every time · goes into every trip") { a.go(Screen.Always) }
            GroupHead("Packing lists")
            s.lists.filter { it.kind == ListKind.PACKING }.sortedBy { it.order }.forEach { l ->
                MenuRow(l.name, listSub(l)) { a.go(Screen.ListPage(l.id)) }
            }
            GroupHead("Building blocks (drop into any list)")
            s.lists.filter { it.kind == ListKind.BLOCK && it.addedBy.isBlank() }.forEach { l ->
                val inLists = s.lists.count { l.id in it.blocks }
                MenuRow(l.name, "${Planner_plural(l.items.size, "item")} · in ${Planner_plural(inLists, "list")}") { a.go(Screen.ListPage(l.id)) }
            }
            GroupHead("What each condition and activity adds")
            s.lists.filter { it.kind == ListKind.BLOCK && it.addedBy.isNotBlank() }.forEach { l ->
                MenuRow(l.addedBy, l.items.take(3).joinToString(", ") { it.name } + if (l.items.size > 3) " and ${l.items.size - 3} more" else "") { a.go(Screen.ListPage(l.id)) }
            }
            GroupHead("Repeat checklists")
            s.lists.filter { it.kind == ListKind.CHECKLIST }.sortedBy { it.order }.forEach { l ->
                val e = l.emergency
                MenuRow(l.name, if (e != null) "Enough for ${kit.core.Emergency.lengthLabel(e.days)} · ${Planner_plural(l.items.size, "item")}" else "${Planner_plural(l.items.size, "item")} · resets itself") { a.go(Screen.Check(l.id)) }
            }
            if (s.list(kit.core.Emergency.LIST_ID) == null) MenuRow("Add: Home emergency supplies", "Ready-made list for 3 days, 7 days or 3 weeks, for everyone at home") {
                a.repo.update { it.withList(kit.core.Emergency.newList().copy(order = it.lists.size)) }
                a.go(Screen.Check(kit.core.Emergency.LIST_ID))
            }
            GroupHead("More")
            MenuRow("Paste a list in", "Joining instructions, notes, old lists") { a.go(Screen.Import(null)) }
            MenuRow("Before-you-go reminders", "Turn each one on or off, or add your own") { a.go(Screen.Rules) }
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("New checklist", Modifier.weight(1f)) { newKind = ListKind.CHECKLIST }
                LineButton("New block", Modifier.weight(1f)) { newKind = ListKind.BLOCK }
            }
        }
        BottomTabs(a)
    }
    newKind?.let { k ->
        NameDialog(when (k) { ListKind.PACKING -> "New packing list"; ListKind.BLOCK -> "New building block"; ListKind.CHECKLIST -> "New checklist" }, "Name", onDone = { name ->
            val l = KitList(Ids.new(), name.trim(), k, history = listOf(Change(1, Repo.today(), "Made by you")), order = s.lists.size)
            a.repo.update { it.withList(l) }
            a.go(Screen.ListPage(l.id))
        }, onDismiss = { newKind = null })
    }
}

fun Planner_plural(n: Int, word: String) = kit.core.Planner.plural(n, word)

private fun listSub(l: KitList) = buildString {
    append(Planner_plural(l.items.size, "item"))
    if (l.trips > 0) append(" · used ").append(Planner_plural(l.trips, "time"))
    if (l.lastTrip.isNotBlank()) append(" · last: ").append(l.lastTrip)
}

/** One list: changes waiting, its items, how each has done, and its history. Every change can be undone. */
@Composable
fun ListPageScreen(a: AppState, id: String) {
    var typedInARow by remember(id) { mutableStateOf(0) }
    val s by a.repo.store.collectAsState()
    val l = s.list(id) ?: run { a.back(); return }
    val c = LocalContext.current
    var editing by remember { mutableStateOf<Item?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val sugs = Evolve.suggestions(s, id)
    fun setItems(items: List<Item>, what: String) {
        val before = a.repo.store.value
        a.repo.update { st -> st.list(id)?.let { st.withList(Evolve.change(it, items, what, Repo.today())) } ?: st }
        a.sayUndo(what, before)
    }
    Column(Modifier.fillMaxSize()) {
        Header(l.name, if (l.kind == ListKind.CHECKLIST) "Repeat checklist · v${l.version}" else "v${l.version} · learns from every trip", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (sugs.isNotEmpty()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Changes waiting for you", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Note("From your last trips. Nothing changes until you say yes.")
                    sugs.forEach { SuggestionCard(a, it, null) }
                }
            }
            if (l.addedBy.isNotBlank()) Panel(Modifier.padding(16.dp)) { Text("Added to a trip when \"${l.addedBy}\" is picked in the trip plan.", fontSize = 15.sp) }
            var group = "\u0000"
            l.items.sortedBy { it.group }.let { if (l.kind == ListKind.CHECKLIST) l.items else it }.forEach { i ->
                if (l.kind != ListKind.CHECKLIST && i.group != group) { group = i.group; GroupHead(i.group.ifBlank { "Other" }) }
                MenuRow(
                    i.name + if (i.unit.isNotBlank()) " · ${kit.core.Emergency.amountText(i)}" else if (i.perNight) " (per night)" else if (i.qty > 1) " × ${i.qty}" else "",
                    listOfNotNull(i.bag.ifBlank { null }, if (i.go) "Go item" else null, if (i.optional) "If you want" else null, i.cue.ifBlank { null }?.let { "Cue: $it" },
                        if (i.weightG > 0) Format.kg(i.weightG) else null).joinToString(" · ").ifBlank { null },
                ) { editing = i }
            }
            Column(Modifier.padding(16.dp)) {
                TipCard(a, kit.core.Tips.PASTE, kit.core.Tips.wantsPaste(typedInARow)) { a.go(Screen.Import(id)) }
                ItemAdder(s) { name ->
                    typedInARow++
                    setItems(l.items + Item(Ids.new(), name, if (l.kind == ListKind.CHECKLIST) "" else Paste.guessGroup(name).let { g -> if (g == "Other" && l.items.isNotEmpty()) l.items.last().group else g }), "Added: $name")
                }
                Note("Tap a thing to change it, move it up or down, or take it off. Old versions are kept below.", Modifier.padding(top = 8.dp))
                if (l.kind != ListKind.CHECKLIST) {
                    Label("Building blocks in this list")
                    Choices {
                        s.lists.filter { it.kind == ListKind.BLOCK && it.addedBy.isBlank() && it.id != id }.forEach { b ->
                            val on = b.id in l.blocks
                            Choice((if (on) "✓ " else "") + b.name, on) { a.repo.update { st -> st.withList(l.copy(blocks = if (on) l.blocks - b.id else l.blocks + b.id)) } }
                        }
                    }
                }
                if (l.kind == ListKind.PACKING) {
                    Label("Whose things (blank means each person gets their own)")
                    Choices { listOf("", "Shared", "Dog").forEach { p -> Choice(p.ifBlank { "Each person" }, l.person == p) { a.repo.update { st -> st.withList(l.copy(person = p)) } } } }
                }
                if (l.kind == ListKind.CHECKLIST) {
                    Label("Clear the ticks after")
                    Choices { listOf(0, 4, 12, 24, 72).forEach { h -> Choice(if (h == 0) "Never" else "$h hours", l.resetHours == h) { a.repo.update { st -> st.withList(l.copy(resetHours = h)) } } } }
                }
                val record = Evolve.record(l)
                if (record.isNotEmpty()) {
                    Label("How each item has done")
                    record.forEach { (name, used, of) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(name, fontSize = 15.sp); Text("Used on $used of $of trips", fontSize = 13.sp, color = Muted) }
                            Bar(used.toFloat() / of, modifier = Modifier.width(90.dp))
                        }
                    }
                }
                Label("How this list has changed")
                l.history.forEach { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("v${h.version}", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.text, fontSize = 15.sp)
                            if (h.day > 0) Text(Format.day(h.day), fontSize = 12.sp, color = Muted)
                        }
                        if (l.snapshots.any { it.version == h.version - 1 } && h.version == l.version) TextButton(onClick = {
                            val before = a.repo.store.value
                            a.repo.update { Evolve.restore(it, id, h.version - 1, Repo.today()) }
                            a.sayUndo("Brought back v${h.version - 1}", before)
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo this") }
                    }
                    VSpace(6)
                }
                VSpace(12)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton("Rename", Modifier.weight(1f)) { renaming = true }
                    LineButton("Duplicate", Modifier.weight(1f)) {
                        val copy = l.copy(id = Ids.new(), name = l.name + " (copy)", version = 1, history = listOf(Change(1, Repo.today(), "Copied from ${l.name}")), snapshots = emptyList(),
                            trips = 0, lastTrip = "", usage = emptyMap(), wished = emptyMap(), kept = emptySet(), items = l.items.map { it.copy(id = Ids.new()) }, order = s.lists.size)
                        a.repo.update { it.withList(copy) }
                        a.replaceTop(Screen.ListPage(copy.id)); a.say("Copied. This is the copy.")
                    }
                }
                VSpace(8)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton("Paste items in", Modifier.weight(1f)) { a.go(Screen.Import(id)) }
                    LineButton("Share as CSV", Modifier.weight(1f)) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, l.name).putExtra(Intent.EXTRA_TEXT, Backup.listsCsv(listOf(l)))
                        runCatching { c.startActivity(Intent.createChooser(send, "Share ${l.name}")) }
                    }
                }
                VSpace(8)
                TextButton(onClick = { deleting = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete this list", color = MaterialTheme.colorScheme.error) }
                VSpace(24)
            }
        }
    }
    editing?.let { i ->
        ItemDialog(i, s, onSave = { n -> setItems(l.items.map { if (it.id == i.id) n else it }, "Changed: ${n.name}") },
            onDelete = {
                val before = a.repo.store.value
                val what = "Taken off: ${i.name}"
                // One change, so Undo puts all of it back. A ready-made emergency line stays off when the amounts are worked out again.
                a.repo.update { st ->
                    st.list(id)?.let { cur ->
                        val next = Evolve.change(cur, cur.items.filterNot { it.id == i.id }, what, Repo.today())
                        st.withList(if (i.tid.isNotBlank()) next.copy(kept = next.kept + "removed:${i.tid}") else next)
                    } ?: st
                }
                a.sayUndo(what, before)
            },
            // Packing lists and blocks are shown under group headings, so a move swaps with the neighbour in the same group.
            onMove = { by -> a.repo.update { st -> st.list(id)?.let { cur -> st.withList(cur.copy(items = Evolve.move(cur.items, i.id, by, grouped = cur.kind != ListKind.CHECKLIST))) } ?: st } },
            onDismiss = { editing = null })
    }
    if (renaming) NameDialog("Rename", "Name", l.name, "Save", onDone = { n -> a.repo.update { it.withList(l.copy(name = n.trim())) } }, onDismiss = { renaming = false })
    if (deleting) ConfirmDialog("Delete ${l.name}?", "Trips already planned keep their packing lists. You can undo straight afterwards.", "Delete",
        onConfirm = { val before = a.repo.store.value; a.back(); a.repo.update { it.withoutList(id) }; a.sayUndo("${l.name} deleted", before) }, onDismiss = { deleting = false })
}

/** Add a thing, with suggestions from everything you own and things used recently (autocomplete). */
@Composable
fun ItemAdder(s: Store, onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val known = remember(s) { (s.always + s.lists.flatMap { it.items }).map { it.name }.distinctBy { it.lowercase() } }
    val matches = if (text.length >= 2) known.filter { it.contains(text.trim(), ignoreCase = true) && !it.equals(text.trim(), true) }.take(4) else emptyList()
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, placeholder = { Text("Add a thing") }, singleLine = true, modifier = Modifier.weight(1f).testTag("add-thing-field"))
        androidx.compose.material3.Button(onClick = { onAdd(text.trim()); text = "" }, enabled = text.isNotBlank(), modifier = Modifier.padding(start = 8.dp).heightIn(min = 56.dp).testTag("add-thing")) { Text("Add") }
    }
    if (matches.isNotEmpty()) {
        VSpace(6)
        Choices { matches.forEach { m -> Choice(m, false) { onAdd(m); text = "" } } }
    }
}

/** Change one thing: name, group, how many, bag, room, who, go item, optional, cue, weight. */
@Composable
fun ItemDialog(i: Item, s: Store, onSave: (Item) -> Unit, onDelete: (() -> Unit)?, onMove: ((Int) -> Unit)?, onDismiss: () -> Unit) {
    var it by remember { mutableStateOf(i) }
    var weight by remember { mutableStateOf(if (i.weightG > 0) "${i.weightG}" else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change ${i.name}") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(it.name, { v -> it = it.copy(name = v) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(it.group, { v -> it = it.copy(group = v) }, label = { Text("Group") }, singleLine = true, modifier = Modifier.padding(top = 6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(it.perNight, { v -> it = it.copy(perNight = v) })
                    Text("One per night", modifier = Modifier.weight(1f))
                }
                if (it.perNight) Stepper("+${it.spare} spare", { if (it.spare > 0) it = it.copy(spare = it.spare - 1) }, { it = it.copy(spare = it.spare + 1) })
                else Stepper("× ${it.qty}", { if (it.qty > 1) it = it.copy(qty = it.qty - 1) }, { it = it.copy(qty = it.qty + 1) })
                Label("Bag", 4)
                Choices { s.bags.forEach { b -> Choice(b.name, it.bag == b.name) { it = it.copy(bag = if (it.bag == b.name) "" else b.name) } } }
                Label("Room it lives in", 10)
                Choices { Content.ROOMS.forEach { r -> Choice(r, it.room == r) { it = it.copy(room = if (it.room == r) "" else r) } } }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Column(Modifier.weight(1f)) { Text("Go item"); Text("Checked again at the door", fontSize = 13.sp, color = Muted) }
                    Switch(it.go, { v -> it = it.copy(go = v) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("If you want"); Text("Optional: never counts against you", fontSize = 13.sp, color = Muted) }
                    Switch(it.optional, { v -> it = it.copy(optional = v) })
                }
                OutlinedTextField(it.cue, { v -> it = it.copy(cue = v) }, label = { Text("Cue (e.g. in the shoes you'll wear)") }, singleLine = true, modifier = Modifier.padding(top = 6.dp))
                OutlinedTextField(weight, { v -> weight = v.filter(Char::isDigit).take(6) }, label = { Text("Weight in grams (optional)") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.padding(top = 6.dp))
                if (onMove != null) Row {
                    TextButton(onClick = { onMove(-1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Move up") }
                    TextButton(onClick = { onMove(1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Move down") }
                }
                if (onDelete != null) TextButton(onClick = { onDelete(); onDismiss() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Take it off this list", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(it.copy(name = it.name.trim().ifBlank { i.name }, weightG = weight.toIntOrNull() ?: 0)); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Paste joining instructions, a note or an old list; Kit turns it into items and guesses the group. Offline. */
@Composable
fun ImportScreen(a: AppState, listId: String?, initial: String) {
    val s by a.repo.store.collectAsState()
    val c = LocalContext.current
    var text by remember { mutableStateOf(initial) }
    val found = Paste.parse(text)
    val off = remember { mutableStateListOf<String>() }
    var target by remember { mutableStateOf(listId ?: "") }
    var newName by remember { mutableStateOf("") }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Backup.readCsv(readPickedText(c, uri)) }
            .onSuccess { lists ->
                val before = a.repo.store.value
                a.repo.update { st -> lists.entries.fold(st) { acc, (name, items) -> acc.withList(KitList(Ids.new(), name, ListKind.PACKING, items, history = listOf(Change(1, Repo.today(), "Imported from a file")), order = acc.lists.size)) } }
                a.back(); a.go(Screen.Lists); a.sayUndo("Imported ${Planner_plural(lists.size, "list")}", before)
            }
            .onFailure { a.say(it.message ?: "That file couldn't be read.") }
    }
    val picked = found.filter { it.name !in off }
    Column(Modifier.fillMaxSize()) {
        Header("Paste a list in", "Turns text into items", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Panel { Text("Paste joining instructions, an event kit list, a note or an old packing list. Kit turns each line or comma into an item and guesses the group. Works on the phone, no internet.", fontSize = 15.sp) }
            VSpace(12)
            OutlinedTextField(text, { text = it }, label = { Text("Pasted text") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
            if (found.isNotEmpty()) {
                Label("Kit found ${found.size} items (untick any you don't want)")
                found.forEach { f ->
                    TickRow(f.name + if (f.qty > 1) " × ${f.qty}" else "", f.group, f.name !in off, strike = false) { if (f.name in off) off.remove(f.name) else off.add(f.name) }
                }
                Label("Add them to")
                Choices {
                    s.lists.filter { it.kind != ListKind.BLOCK || it.addedBy.isBlank() }.sortedBy { it.kind }.forEach { l -> Choice(l.name, target == l.id) { target = l.id } }
                    Choice("A new list", target == "") { target = "" }
                }
                if (target == "") OutlinedTextField(newName, { newName = it }, label = { Text("New list's name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                VSpace(16)
                val name = if (target == "") newName.ifBlank { "Pasted list" } else s.list(target)?.name ?: ""
                BigButton("Add ${Planner_plural(picked.size, "item")} to $name", enabled = picked.isNotEmpty()) {
                    a.usedFeature(kit.core.Tips.PASTE)
                    val items = Paste.toItems(picked)
                    val before = a.repo.store.value
                    if (target == "") {
                        val l = KitList(Ids.new(), name, ListKind.PACKING, items, history = listOf(Change(1, Repo.today(), "Made from pasted text: ${items.size} items")), order = s.lists.size)
                        a.repo.update { it.withList(l) }
                        a.replaceTop(Screen.ListPage(l.id))
                    } else {
                        a.repo.update { st -> st.list(target)?.let { l -> st.withList(Evolve.change(l, l.items + items.filter { n -> l.items.none { it.name.equals(n.name, true) } }, "${items.size} items pasted in", Repo.today())) } ?: st }
                        a.replaceTop(Screen.ListPage(target))
                    }
                    a.sayUndo("Added ${Planner_plural(items.size, "item")}", before)
                }
            }
            VSpace(16)
            LineButton("Import a CSV or LighterPack file", Modifier.fillMaxWidth()) { file.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) }
            VSpace(24)
        }
    }
}

/** Kit tab: everything you own, once. Change it here and every list that uses it updates. */
@Composable
fun KitScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    var find by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Item?>(null) }
    val all = (s.always.map { it to "Always" } + s.lists.filter { it.kind != ListKind.CHECKLIST }.flatMap { l -> l.items.map { it to (l.addedBy.ifBlank { l.name }) } })
        .groupBy { it.first.name.lowercase() }.values.map { g -> g.first().first to g.map { it.second }.distinct() }
        .filter { find.isBlank() || it.first.name.contains(find.trim(), true) }.sortedBy { it.first.name.lowercase() }
    Column(Modifier.fillMaxSize()) {
        Header("Kit", "Everything you own, once", onMenu = { a.go(Screen.Menu) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(find, { find = it }, label = { Text("Find an item") }, placeholder = { Text("e.g. charger") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                VSpace(8)
                Panel { Text("Every item you own, once. Change it here and every list that uses it updates.", fontSize = 15.sp) }
            }
            all.forEach { (i, where) ->
                MenuRow(i.name, "In " + where.take(3).joinToString(", ") + if (where.size > 3) " and ${where.size - 3} more" else "",
                    trailing = { Text(i.bag, fontSize = 13.sp, color = Muted) }) { editing = i }
            }
            Panel(Modifier.padding(16.dp)) { Text("Coming in version 1.1: serial numbers and photos, loans (who has it), and expiry dates.", fontSize = 14.sp) }
        }
        BottomTabs(a)
    }
    editing?.let { old ->
        ItemDialog(old, s, onSave = { n ->
            val before = a.repo.store.value
            val k = old.name.lowercase()
            fun upd(i: Item) = if (i.name.lowercase() == k) i.copy(name = n.name, bag = n.bag, room = n.room, weightG = n.weightG, cue = n.cue) else i
            a.repo.update { st -> st.copy(always = st.always.map(::upd), lists = st.lists.map { l -> if (l.items.any { it.name.lowercase() == k }) l.copy(items = l.items.map(::upd)) else l }) }
            a.sayUndo("${n.name} changed in every list", before)
        }, onDelete = null, onMove = null, onDismiss = { editing = null })
    }
}

/** The Always list: generic things everyone takes everywhere, in every trip by itself. */
@Composable
fun AlwaysScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    var editing by remember { mutableStateOf<Item?>(null) }
    fun set(items: List<Item>, what: String) { val before = a.repo.store.value; a.repo.update { it.copy(always = items) }; a.sayUndo(what, before) }
    Column(Modifier.fillMaxSize()) {
        Header("Always", "The things you take every time", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Panel(Modifier.padding(16.dp)) { Text("These go into every trip and every list by themselves. Change one here and it changes everywhere. Go items are checked again at the door.", fontSize = 15.sp) }
            s.always.forEach { i -> MenuRow(i.name, listOfNotNull(if (i.go) "Go item" else null, i.bag.ifBlank { null }, if (i.perNight) "per night" else null).joinToString(" · ").ifBlank { null }) { editing = i } }
            Column(Modifier.padding(16.dp)) { ItemAdder(s) { n -> set(s.always + Item(Ids.new(), n, Paste.guessGroup(n)), "Added: $n") } }
        }
    }
    editing?.let { i ->
        ItemDialog(i, s, onSave = { n -> set(s.always.map { if (it.id == i.id) n else it }, "Changed: ${n.name}") },
            onDelete = { set(s.always.filterNot { it.id == i.id }, "Taken off: ${i.name}") }, onMove = null, onDismiss = { editing = null })
    }
}

/** Before-you-go reminder rules: on or off, and your own. */
@Composable
fun RulesScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var days by remember { mutableIntStateOf(7) }
    Column(Modifier.fillMaxSize()) {
        Header("Before-you-go reminders", "Rules last checked 19 Dec 2026", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            s.jobs.forEach { r ->
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.text, fontSize = 16.sp)
                        Text(Jobs.whenText(r) + (r.cond?.let { " · ${it.label} trips" } ?: " · every trip") + " · ${r.source}", fontSize = 13.sp, color = Muted)
                    }
                    Switch(r.on, { v -> a.repo.update { st -> st.copy(jobs = st.jobs.map { if (it.id == r.id) it.copy(on = v) else it }) } })
                }
            }
            Column(Modifier.padding(16.dp)) {
                Label("Add your own: how many days before?", 0)
                Stepper(Planner_plural(days, "day"), { if (days > 1) days-- }, { days++ })
                LineButton("Add a reminder", Modifier.fillMaxWidth()) { adding = true }
            }
        }
    }
    if (adding) NameDialog("New reminder, ${Planner_plural(days, "day")} before", "What to do", onDone = { text ->
        a.repo.update { it.copy(jobs = it.jobs + JobRule(Ids.new(), text.trim(), days, if (days == 1) 20 * 60 else 9 * 60)) }
    }, onDismiss = { adding = false })
}
