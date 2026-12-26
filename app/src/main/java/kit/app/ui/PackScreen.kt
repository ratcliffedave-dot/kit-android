package kit.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Repo
import kit.app.Screen
import kit.core.Backup
import kit.core.Evolve
import kit.core.Format
import kit.core.Line
import kit.core.Planner
import kit.core.Trip
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Packing: by list, bag, room or person, with undo, bag weights, and "carry on from where you stopped". */
@Composable
fun PackScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    val c = LocalContext.current
    val views = Planner.View.entries
    var view by remember { mutableIntStateOf(views.indexOfFirst { it.name == a.settings.packView }.coerceAtLeast(0)) }
    var resume by remember { mutableStateOf(t.resumeAt > 0 && t.lines.any { !it.packed && !it.optional }) }
    var editing by remember { mutableStateOf<Line?>(null) }
    val groups = Planner.groups(t, views[view], s.bags)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val packed = Planner.packed(t)

    fun tick(l: Line) {
        val before = a.repo.store.value
        a.trip(id) { Planner.tick(it, l.id, a.now()) }
        a.sayUndo((if (l.packed) "Unticked: " else "Packed: ") + l.name, before)
    }

    Column(Modifier.fillMaxSize()) {
        Header("Packing", "${t.name} · leave ${Format.day(t.start).substringBefore(' ')} ${Format.time(t.leaveMinute)}", onBack = { a.back() }, onMenu = { a.go(Screen.Menu) })
        LazyColumn(Modifier.weight(1f), state = listState) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Segments(views.map { it.label }, view) { view = it; a.settings.packView = views[it].name; if (views[it] != Planner.View.LIST && views[it] != Planner.View.PERSON) a.usedFeature(kit.core.Tips.PACK_BY_BAG) }
                    TipCard(a, kit.core.Tips.PACK_BY_BAG, kit.core.Tips.wantsPackByBag(t, views[view].name)) {
                        view = views.indexOf(Planner.View.BAG); a.settings.packView = Planner.View.BAG.name
                    }
                    if (resume) {
                        VSpace(12)
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(resumeText(t), fontSize = 15.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    resume = false
                                    if (view != 0) { view = 0; a.settings.packView = views[0].name }
                                    val gs = Planner.groups(t, Planner.View.LIST, s.bags)
                                    var index = 1
                                    for (g in gs) { if (g.name == t.resumeGroup) break; index += 1 + g.lines.size }
                                    scope.launch { listState.animateScrollToItem(index.coerceAtMost(t.lines.size + gs.size)) }
                                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("OK", fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                    VSpace(12)
                    Text("$packed of ${t.lines.size} packed", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Note("Ticks never move the list. Tap again to untick. NEW marks what's different from your last trip, where habit won't remind you.")
                }
            }
            for (g in groups) {
                item(key = "g-" + g.name) {
                    val bag = if (views[view] == Planner.View.BAG) s.bag(g.name) else null
                    GroupHead(g.name + (bag?.let { " · " + Planner.weightText(t, it) } ?: ""), "${g.done} of ${g.lines.size}")
                }
                items(g.lines, key = { it.id }) { l ->
                    TickRow(
                        title = l.name + if (l.qty > 1) " × ${l.qty}" else "",
                        sub = lineSub(l, views[view]),
                        on = l.packed,
                        tag = when { l.go -> "GO"; l.isNew -> "NEW"; else -> null },
                        trailing = { IconButton(onClick = { editing = l }) { Icon(Icons.Filled.MoreVert, contentDescription = "Options for ${l.name}") } },
                    ) { tick(l) }
                }
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    AddBox("Add something to this trip") { name ->
                        val before = a.repo.store.value
                        a.trip(id) { Planner.addLine(it, name) }
                        a.sayUndo("Added: $name", before)
                    }
                    VSpace(16)
                    BigButton("Door check") { a.go(Screen.Door(id)) }
                    VSpace(8)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LineButton("To buy (${t.buy.count { !it.bought }})", Modifier.weight(1f)) { a.go(Screen.Buy(id)) }
                        LineButton("Jobs", Modifier.weight(1f)) { a.go(Screen.Jobs(id)) }
                    }
                    t.stops.map { it.forecastFor }.filter { it.isNotBlank() }.distinct().forEach { place ->
                        VSpace(8)
                        LineButton("Forecast for $place ↗", Modifier.fillMaxWidth()) { forecast(c, place) }
                    }
                    VSpace(8)
                    LineButton("Share or print the list", Modifier.fillMaxWidth()) {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, t.name).putExtra(Intent.EXTRA_TEXT, Backup.tripText(t, views[view]))
                        runCatching { c.startActivity(Intent.createChooser(send, "Share the packing list")) }
                    }
                    VSpace(24)
                }
            }
        }
    }
    editing?.let { l -> LineDialog(a, t, l) { editing = null } }
}

private fun resumeText(t: Trip): String {
    val at = Instant.ofEpochMilli(t.resumeAt).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    val next = t.lines.firstOrNull { !it.packed && !it.optional && (if (it.go) "Go items" else it.group) == t.resumeGroup }
        ?: t.lines.firstOrNull { !it.packed && !it.optional }
    return "You stopped at $at in ${t.resumeGroup}." + (next?.let { " Carry on from ${it.name}." } ?: "")
}

private fun lineSub(l: Line, view: Planner.View): String = listOfNotNull(
    l.cue.takeIf { it.isNotBlank() }?.let { "Cue: ${it.replaceFirstChar { c -> c.lowercase() }}" },
    l.qtyWhy.takeIf { it.isNotBlank() },
    l.from.takeIf { it.startsWith("Added by") },
    if (l.optional) "If you want" else null,
    l.bag.takeIf { it.isNotBlank() && view != Planner.View.BAG },
    l.person.takeIf { view != Planner.View.PERSON && l.person != "Me" },
).joinToString(" · ")

/** Options for one thing on the trip: move bag, change who it's for, rename, remove, or never suggest again. */
@Composable
private fun LineDialog(a: AppState, t: Trip, l: Line, onDismiss: () -> Unit) {
    val s by a.repo.store.collectAsState()
    var name by remember { mutableStateOf(l.name) }
    var qty by remember { mutableIntStateOf(l.qty) }
    var bag by remember { mutableStateOf(l.bag) }
    var person by remember { mutableStateOf(l.person) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(l.name) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                Stepper("× $qty", { if (qty > 1) qty-- }, { qty++ })
                Label("Bag", 4)
                Choices { s.bags.forEach { b -> Choice(b.name, bag == b.name) { bag = b.name } } }
                if (t.people.size > 1) {
                    Label("For", 12)
                    Choices { (t.people + "Shared").distinct().forEach { p -> Choice(p, person == p) { person = p } } }
                }
                VSpace(12)
                Note("Changes here are for this trip only. Change a saved list in Lists.")
                TextButton(onClick = {
                    val before = a.repo.store.value
                    a.trip(t.id) { tr -> tr.copy(lines = tr.lines.filterNot { it.id == l.id }) }
                    a.sayUndo("Removed from this trip: ${l.name}", before); onDismiss()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove from this trip", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = {
                    val before = a.repo.store.value
                    a.repo.update { st -> Evolve.notForMe(st, l.name).let { x -> x.trip(t.id)?.let { tr -> x.withTrip(tr.copy(lines = tr.lines.filterNot { it.id == l.id })) } ?: x } }
                    a.sayUndo("${l.name}: never suggested again", before); onDismiss()
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not for me, never suggest again") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                a.trip(t.id) { tr -> tr.copy(lines = tr.lines.map { if (it.id == l.id) it.copy(name = name.trim().ifBlank { l.name }, qty = qty, bag = bag, person = person) else it }) }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Things to buy before you go. Ticking one moves it into the packing list for whoever needs it. */
@Composable
fun BuyScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    var forWho by remember { mutableStateOf(t.people.first()) }
    Column(Modifier.fillMaxSize()) {
        Header("To buy first", t.name, onBack = { a.back() })
        LazyColumn(Modifier.weight(1f)) {
            item { Panel(Modifier.padding(16.dp)) { Text("Things to buy before you go. Tick one when it's bought and it moves into the packing list for whoever needs it.", fontSize = 15.sp) } }
            items(t.buy, key = { it.id }) { b ->
                TickRow(b.name, listOfNotNull("For: ${b.forWho}", b.shop.ifBlank { null }).joinToString(" · "), b.bought,
                    trailing = { b.byDay?.let { Text("by " + Format.day(it).substringBefore(' '), fontSize = 13.sp, fontWeight = FontWeight.Bold) } }) {
                    a.trip(id) { Planner.buy(it, b.id) }
                    if (!b.bought) a.say("Bought. Added to the packing list.")
                }
            }
            item {
                Column(Modifier.padding(16.dp)) {
                    Label("For", 0)
                    Choices { (t.people + "Shared").distinct().forEach { p -> Choice(p, forWho == p) { forWho = p } } }
                    VSpace(8)
                    AddBox("e.g. travel-size toothpaste") { name ->
                        a.trip(id) { it.copy(buy = it.buy + kit.core.BuyItem(kit.core.Ids.new(), name, forWho, byDay = it.start - 1)) }
                    }
                    Note("Each one is due the day before you leave. Shop names are optional.", Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

