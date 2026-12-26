package kit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Repo
import kit.app.Screen
import kit.core.Checks
import kit.core.Content
import kit.core.Evolve
import kit.core.Jobs
import kit.core.Planner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

/**
 * The door check: go items, then the house, last thing before you leave. Two styles: tick each at the end
 * (do the jobs from memory first), or one at a time with "look, point, say" (pointing and calling; Shinohara 2013).
 * Every tick keeps its time, so "did I lock the door?" has an answer. It never stops you leaving.
 */
@Composable
fun DoorScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    var stepMode by remember { mutableStateOf(a.settings.stepByStep) }
    val skipped = remember { mutableStateListOf<String>() }
    val steps = Planner.doorSteps(t, s.house)
    val left = steps.count { it.first !in t.door }
    fun mark(key: String) = a.trip(id) { it.copy(door = if (key in it.door) it.door - key else it.door + (key to a.now())) }
    // A door check finished with "Confirm at the end" counts towards the One at a time tip (shown only once it's done).
    androidx.compose.runtime.LaunchedEffect(left, stepMode) {
        if (left == 0 && steps.isNotEmpty() && !stepMode && id !in a.settings.confirmDoorChecks) a.settings.confirmDoorChecks = a.settings.confirmDoorChecks + id
    }

    Column(Modifier.fillMaxSize()) {
        Header("Door check", "Last thing before you leave", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(16.dp)) {
                if (left > 0) Panel(color = Buff) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = InkNavy, modifier = Modifier.size(28.dp))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("$left still to check", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkNavy)
                            Text("You can still leave: this is a check, not a lock.", fontSize = 15.sp, color = InkNavy)
                        }
                    }
                } else Panel {
                    Column {
                        Text("All checked. Have a good trip.", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        t.door[steps.lastOrNull()?.first]?.let { Text("${steps.last().second} at ${clock(it)}. If you wonder later, it's here.", fontSize = 15.sp) }
                    }
                }
                if (left == 0) TipCard(a, kit.core.Tips.ONE_AT_A_TIME, kit.core.Tips.wantsOneAtATime(a.settings.confirmDoorChecks.size + (if (id in a.settings.confirmDoorChecks) 0 else 1), stepMode)) {
                    stepMode = true; a.settings.stepByStep = true
                    a.say("Next door check goes one at a time. Switch back here any time.")
                }
                VSpace(12)
                Segments(listOf("Confirm at the end", "One at a time"), if (stepMode) 1 else 0) { stepMode = it == 1; a.settings.stepByStep = stepMode; if (stepMode) a.usedFeature(kit.core.Tips.ONE_AT_A_TIME) }
                Note(if (stepMode) "Look at each one, point at it and say it out loud. It takes seconds and stops the tick on autopilot." else "Do the jobs from memory, then tick each one to confirm. Each tick keeps its time.", Modifier.padding(top = 8.dp))
            }
            if (stepMode) {
                val cur = steps.firstOrNull { it.first !in t.door && it.first !in skipped }
                if (cur != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp), modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Look at it, point, and say it:", fontSize = 15.sp, color = Muted)
                            Text(cur.second, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
                            BigButton("Seen it") { mark(cur.first) }
                            VSpace(8)
                            LineButton("Skip for now", Modifier.fillMaxWidth()) { skipped.add(cur.first) }
                        }
                    }
                } else if (skipped.any { it !in t.door }) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text("${skipped.count { it !in t.door }} skipped. Check them below.", fontSize = 15.sp)
                        LineButton("Go through the skipped ones") { skipped.clear() }
                    }
                }
                VSpace(12)
            }
            var group = ""
            steps.forEach { (key, name) ->
                val g = if (key.startsWith("house:")) "House" else "Go items"
                if (g != group) { group = g; GroupHead(g, null) }
                val at = t.door[key]
                TickRow(name, at?.let { "Ticked ${clock(it)}" }, at != null, strike = false) { mark(key) }
            }
            VSpace(24)
        }
    }
}

/** Every before-you-go job, at the time it's due, with where the advice comes from. */
@Composable
fun JobsScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    val jobs = Jobs.forTrip(s, t, Repo.nowEpochMinute())
    Column(Modifier.fillMaxSize()) {
        Header("Before you go", "${t.name} · reminders", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Panel(Modifier.padding(16.dp)) {
                Text("For this trip: ${t.conds.joinToString(", ") { it.label }.ifBlank { "no conditions" }}, ${Planner.plural(t.nights, "night")}. Reminders come at the right time before you leave; only the ones that apply are shown.", fontSize = 15.sp)
            }
            jobs.forEach { j ->
                val tappable = j.key != "door" && !j.key.startsWith("sweep:") && j.key != "home"
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(j.whenText, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                    Column(Modifier.weight(1f)) {
                        Text(j.text, fontSize = 16.sp)
                        Text("Source: ${j.source}", fontSize = 12.sp, color = Muted)
                    }
                    val (bg, fg) = when (j.state) {
                        Jobs.State.DONE -> Color(0xFFE3E8F0) to InkNavy
                        Jobs.State.MISSED -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.onError
                        else -> Buff to InkNavy
                    }
                    Surface(
                        onClick = {
                            when {
                                tappable -> a.trip(id) { Jobs.toggle(it, j.key) }
                                j.key == "door" -> a.go(Screen.Door(id))
                                j.key == "home" -> a.go(Screen.Return(id))
                                else -> a.go(Screen.Sweep(id, j.key.removePrefix("sweep:")))
                            }
                        },
                        color = bg, contentColor = fg, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 48.dp).padding(start = 8.dp),
                    ) {
                        Text(if (tappable && j.state != Jobs.State.DONE) "${j.state.label} · tick" else j.state.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp))
                    }
                }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            }
            Note("Turn any reminder off, or add your own, in Lists > Before-you-go reminders.", Modifier.padding(16.dp))
        }
    }
}

/** The leave-behind sweep at a stop: where people most often leave things. */
@Composable
fun SweepScreen(a: AppState, id: String, stop: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    val done = t.sweeps[stop] ?: emptySet()
    val left = Content.SWEEP.size - done.size
    Column(Modifier.fillMaxSize()) {
        Header("Check-out sweep", stop, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Panel(Modifier.padding(16.dp)) { Text("Before you leave $stop. These are what people most often leave behind: chargers, clothes, sunglasses and toiletries.", fontSize = 15.sp) }
            Content.SWEEP.forEachIndexed { i, (name, sub) ->
                TickRow(name, sub, i in done) {
                    a.trip(id) { tr -> val cur = tr.sweeps[stop] ?: emptySet(); tr.copy(sweeps = tr.sweeps + (stop to if (i in cur) cur - i else cur + i)) }
                }
            }
            VSpace(16)
            BigButton(if (left > 0) "$left left to check" else "All checked: leave $stop", Modifier.padding(horizontal = 16.dp), enabled = left == 0) {
                // Everything packed now was last seen here, for the return check.
                a.trip(id) { tr -> tr.copy(lines = tr.lines.map { if (it.packed) it.copy(lastStop = stop) else it }) }
                a.back()
            }
            VSpace(24)
        }
    }
}

/** Home again: tick what came back as you unpack. Anything left goes on "Lost or left" with where you last had it. */
@Composable
fun ReturnScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    val lines = t.lines.filter { it.packed && !it.optional }
    val lost = lines.filter { !it.back }
    Column(Modifier.fillMaxSize()) {
        Header("Return check", "Home · ${kit.core.Format.day(t.end)}", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Panel(Modifier.padding(16.dp)) { Text("Home again. Tick what came back as you unpack. Anything left unticked goes on your \"Lost or left\" list with where you last had it.", fontSize = 15.sp) }
            GroupHead("${lines.size - lost.size} of ${lines.size} back", null)
            lines.forEach { l ->
                TickRow(l.name, l.lastStop.ifBlank { l.bag }.let { if (l.lastStop.isNotBlank()) "Last ticked at $it" else it }, l.back, strike = false) {
                    a.trip(id) { tr -> tr.copy(lines = tr.lines.map { if (it.id == l.id) it.copy(back = !it.back) else it }) }
                }
            }
            if (lost.isNotEmpty() && lost.size < lines.size) {
                GroupHead("Lost or left", null)
                lost.forEach { l ->
                    Panel(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Column {
                            Text(l.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (l.lastStop.isNotBlank()) "Last ticked at ${l.lastStop}. Ring the host or add a note." else "Packed at home. Check the car and bags.", fontSize = 14.sp)
                        }
                    }
                }
            }
            VSpace(16)
            BigButton("Next: 1-minute review", Modifier.padding(horizontal = 16.dp)) { a.replaceTop(Screen.Review(id)) }
            VSpace(24)
        }
    }
}

/** The 1-minute review: what you didn't use and what you wished you'd had. Lists change only when you say yes. */
@Composable
fun ReviewScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val t = s.trip(id) ?: run { a.back(); return }
    var wished by remember { mutableStateOf(t.wished.joinToString(", ")) }
    val lines = t.lines.filter { it.packed }.distinctBy { it.name.lowercase() }
    Column(Modifier.fillMaxSize()) {
        Header("Review", "Make next trip easier", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (!t.reviewed) {
                Text("Mark anything you didn't use, and anything you wished you'd had. Kit suggests changes to your saved lists; nothing changes until you say yes.", fontSize = 16.sp)
                lines.forEach { l ->
                    Label(l.name + if (l.qty > 1) " × ${l.qty}" else "", 12)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Segments(listOf("Didn't use", "Used it"), if (l.used) 1 else 0) { i ->
                            a.trip(id) { tr -> tr.copy(lines = tr.lines.map { if (it.name.equals(l.name, true)) it.copy(used = i == 1) else it }) }
                        }
                    }
                }
                Label("Wished I had")
                OutlinedTextField(wished, { wished = it }, placeholder = { Text("e.g. head torch, spare dog lead") }, modifier = Modifier.fillMaxWidth())
                VSpace(16)
                BigButton("Finish the review") {
                    a.repo.update { st -> Evolve.review(st, id, wished.split(',', '\n')) }
                }
            } else {
                val sources = Planner.sources(s, t.listIds, t.conds, t.activities)
                val sugs = sources.flatMap { Evolve.suggestions(s, it.id) }
                Text("Review done. Thank you.", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                VSpace(8)
                if (sugs.isEmpty()) Note("No changes to suggest yet. Lists suggest changes once there's a pattern over a few trips.")
                else Label("Suggested changes to your lists")
                sugs.forEach { sug -> SuggestionCard(a, sug, s.list(sug.listId)?.name) }
                VSpace(16)
                LineButton("Back to trips", Modifier.fillMaxWidth()) { a.go(Screen.Home) }
            }
        }
    }
}

/** A suggested change with Yes and Keep as is, plus "Not for me" for things never to suggest again. */
@Composable
fun SuggestionCard(a: AppState, sug: Evolve.Suggestion, listName: String?) {
    Panel(Modifier.padding(vertical = 4.dp)) {
        Column {
            Text(sug.title + (listName?.let { " ($it)" } ?: ""), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(sug.why, fontSize = 15.sp)
            VSpace(8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = {
                    val before = a.repo.store.value
                    a.repo.update { Evolve.accept(it, sug, Repo.today()) }
                    a.sayUndo("${sug.name}: changed. Older versions are in the list's history.", before)
                }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(sug.action) }
                LineButton("Keep as is", Modifier.weight(1f)) { a.repo.update { Evolve.keep(it, sug) } }
            }
            if (sug.kind == Evolve.Kind.ADD) androidx.compose.material3.TextButton(onClick = { a.repo.update { Evolve.notForMe(it, sug.name) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not for me, never suggest again") }
        }
    }
}

/** A repeat checklist such as Leaving the house. Ticks keep their time and clear themselves after a set time. */
@Composable
fun CheckScreen(a: AppState, id: String) {
    val s by a.repo.store.collectAsState()
    val l = s.list(id) ?: run { a.back(); return }
    val run = Checks.current(s, id, a.now())
    var stepMode by remember { mutableStateOf(false) }
    val done = l.items.count { it.id in run.ticks }
    Column(Modifier.fillMaxSize()) {
        Header(l.name, "Repeat checklist", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(16.dp)) {
                Segments(listOf("Confirm at the end", "Step by step"), if (stepMode) 1 else 0) { stepMode = it == 1 }
                Note(if (stepMode) "Look at each one, point at it and say it out loud." else "Do the jobs from memory, then tick each one to confirm.", Modifier.padding(top = 8.dp))
                VSpace(8)
                Text("$done of ${l.items.size} done", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            l.emergency?.let { e -> EmergencySetupCard(a, l, e) }
            if (stepMode) {
                val cur = l.items.firstOrNull { it.id !in run.ticks }
                if (cur != null) Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp), modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Look at it, point, and say it:", fontSize = 15.sp, color = Muted)
                        Text(cur.name, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
                        BigButton("Seen it") { a.repo.update { Checks.tick(it, id, cur.id, a.now()) } }
                    }
                }
                VSpace(12)
            }
            var group = "\u0000"
            l.items.forEach { i ->
                if (l.emergency != null && i.group != group) { group = i.group; GroupHead(i.group.ifBlank { "Other" }) }
                val at = run.ticks[i.id]
                val amount = if (l.emergency != null) kit.core.Emergency.amountText(i).ifBlank { null } else null
                TickRow(i.name, listOfNotNull(amount, at?.let { "Ticked ${clock(it)}" }).joinToString(" · ").ifBlank { null }, at != null, tag = if (l.emergency != null && kit.core.Emergency.isExtra(i)) "Kit's extra" else null) { a.repo.update { Checks.tick(it, id, i.id, a.now()) } }
            }
            l.emergency?.let { e -> Note(kit.core.Emergency.credit(e.days), Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
            VSpace(16)
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("Reset all", Modifier.weight(1f)) {
                    val before = a.repo.store.value
                    a.repo.update { Checks.reset(it, id) }
                    a.sayUndo("Ticks cleared", before)
                }
                androidx.compose.material3.Button(onClick = { a.go(Screen.ListPage(id)) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Edit list") }
            }
            Note(if (l.resetHours > 0) "Auto-reset: when you open it ${l.resetHours} hours after the last tick." else "Ticks stay until you reset them.", Modifier.padding(16.dp))
        }
    }
}

/**
 * How long and for whom the home emergency supplies are. Asked the first time; after that one line with Change.
 * Stepping up from 3 days keeps everything already ticked.
 */
@Composable
private fun EmergencySetupCard(a: AppState, l: kit.core.KitList, e: kit.core.Emergency.Setup) {
    var open by remember { mutableStateOf(!e.asked) }
    var days by remember { mutableStateOf(e.days) }
    var people by remember { mutableStateOf(e.people) }
    var babies by remember { mutableStateOf(e.babies) }
    var pets by remember { mutableStateOf(e.pets) }
    val who = listOfNotNull(kit.core.Planner.plural(e.people, "person").replace("persons", "people"),
        if (e.babies > 0) kit.core.Planner.plural(e.babies, "baby").replace("babys", "babies") else null,
        if (e.pets > 0) kit.core.Planner.plural(e.pets, "pet") else null).joinToString(", ")
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column {
            if (!open) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enough for ${kit.core.Emergency.lengthLabel(e.days)}: $who", fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change", fontWeight = FontWeight.Bold) }
                }
            } else {
                Text("How long, and who's at home?", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Note("Start with 3 days and step up later: what you've ticked stays ticked.")
                VSpace(8)
                Segments(kit.core.Emergency.LENGTHS.map { kit.core.Emergency.lengthLabel(it) }, kit.core.Emergency.LENGTHS.indexOf(days).coerceAtLeast(0)) { days = kit.core.Emergency.LENGTHS[it] }
                VSpace(8)
                Row(verticalAlignment = Alignment.CenterVertically) { Text("People", Modifier.weight(1f)); Stepper("$people", { if (people > 1) people-- }, { people++ }, "people") }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Babies", Modifier.weight(1f)); Stepper("$babies", { if (babies > 0) babies-- }, { babies++ }, "babies") }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Pets", Modifier.weight(1f)); Stepper("$pets", { if (pets > 0) pets-- }, { pets++ }, "pets") }
                VSpace(8)
                BigButton("Work out the amounts") {
                    val before = a.repo.store.value
                    a.repo.update { st -> st.list(l.id)?.let { st.withList(kit.core.Emergency.resize(it, kit.core.Emergency.Setup(days, people, babies, pets))) } ?: st }
                    open = false
                    a.sayUndo("Amounts set for ${kit.core.Emergency.lengthLabel(days)}", before)
                }
            }
        }
    }
}
