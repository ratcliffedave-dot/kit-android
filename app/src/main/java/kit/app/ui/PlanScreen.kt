package kit.app.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Repo
import kit.app.Screen
import kit.core.Backup
import kit.core.Cond
import kit.core.Content
import kit.core.Format
import kit.core.Ids
import kit.core.ListKind
import kit.core.Planner
import kit.core.Stop
import kit.core.Trip
import java.time.LocalDate

/** Plan a trip: stops, who's going, what you'll be doing, conditions and saved lists. Three taps to a list. */
@Composable
fun PlanScreen(a: AppState, id: String?) {
    // "Start again" throws the half-planned trip away and gives a clean form.
    var round by remember { mutableIntStateOf(0) }
    key(round) { PlanForm(a, id) { a.settings.planDraft = null; round++ } }
}

@Composable
private fun PlanForm(a: AppState, id: String?, startAgain: () -> Unit) {
    val c = LocalContext.current
    val s by a.repo.store.collectAsState()
    val old = id?.let { s.trip(it) }
    // A new trip is saved as it is typed, so leaving for the forecast, pressing Back by mistake, or Android
    // closing Kit never loses it. Opening "Plan a trip" again carries on from there.
    val draft = remember { if (id == null) Backup.decodeDraft(a.settings.planDraft) else null }
    val from = old ?: draft
    var name by remember { mutableStateOf(from?.name ?: "") }
    var start by remember { mutableLongStateOf(from?.start ?: (Repo.today() + 1)) }
    var leave by remember { mutableIntStateOf(from?.leaveMinute ?: (9 * 60)) }
    val stops = remember { (from?.stops?.ifEmpty { null } ?: listOf(Stop("", "", 2))).toMutableStateList() }
    val people = remember { (from?.people?.ifEmpty { null } ?: listOf("Me")).toMutableStateList() }
    val acts = remember { mutableStateListOf<String>().apply { addAll(from?.activities ?: emptySet()) } }
    val conds = remember { mutableStateListOf<Cond>().apply { addAll(from?.conds ?: emptySet()) } }
    val lists = remember { (from?.listIds?.filter { s.list(it) != null } ?: s.lists.filter { it.kind == ListKind.PACKING }.take(1).map { it.id }).toMutableStateList() }
    var wash by remember { mutableStateOf(from?.washDay != null) }
    var washDay by remember { mutableIntStateOf(from?.washDay ?: 4) }
    var adding by remember { mutableStateOf(false) }
    val nights = stops.sumOf { it.nights }
    val previewTrip = Trip(old?.id ?: "preview", name, start, leave, stops.toList(), people.toList(), acts.toSet(), conds.toSet(), if (wash) washDay else null, lists.toList())
    val count = Planner.build(s, previewTrip, old?.lines ?: emptyList()) { "p" }.size
    if (id == null) {
        val untouched = remember { previewTrip }
        LaunchedEffect(previewTrip) { if (draft != null || previewTrip != untouched) a.settings.planDraft = Backup.encodeDraft(previewTrip) }
    }

    fun save() {
        val t = (old ?: Trip(Ids.new(), "", start, created = System.currentTimeMillis())).copy(
            name = name.trim().ifBlank { "Trip on ${Format.day(start)}" }, start = start, leaveMinute = leave,
            stops = stops.mapIndexed { i, st -> st.copy(name = st.name.trim().ifBlank { if (stops.size == 1) "Away" else "Stop ${i + 1}" }) },
            people = people.toList(), activities = acts.toSet(), conds = conds.toSet(), washDay = if (wash) washDay else null, listIds = lists.toList(),
        )
        val before = a.repo.store.value
        a.repo.update { st -> st.withTrip(t.copy(lines = Planner.build(st, t))) }
        if (old == null) {
            a.settings.planDraft = null
            a.needsNotificationPermission.value = true
            a.replaceTop(Screen.Pack(t.id))
            a.say("${Planner.plural(Planner.total(a.repo.store.value.trip(t.id)!!), "thing")} to pack. Reminders are set.")
        } else {
            a.back()
            a.sayUndo("Trip changed. Ticks are kept.", before)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(if (old == null) "Plan a trip" else "Change trip", "Lists, stops and conditions", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (draft != null) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("This is the trip you started planning. Carry on from here.", fontSize = 15.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = startAgain, modifier = Modifier.heightIn(min = 48.dp)) { Text("Start again", fontWeight = FontWeight.Bold) }
                    }
                }
                VSpace(12)
            }
            OutlinedTextField(name, { name = it }, label = { Text("Trip name") }, placeholder = { Text("e.g. Lakes at Christmas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            VSpace(12)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("Leave ${Format.day(start)}", Modifier.weight(1f)) {
                    val d = LocalDate.ofEpochDay(start)
                    android.app.DatePickerDialog(c, { _, y, m, day -> start = LocalDate.of(y, m + 1, day).toEpochDay() }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }
                LineButton("at ${Format.time(leave)}") {
                    android.app.TimePickerDialog(c, { _, h, m -> leave = h * 60 + m }, leave / 60, leave % 60, true).show()
                }
            }
            Note("${Planner.plural(nights, "night")}, home ${Format.day(start + nights)}", Modifier.padding(top = 6.dp))

            Label("Stops (each can have its own sweep before check-out)")
            stops.forEachIndexed { i, st ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(st.name, { v -> stops[i] = st.copy(name = v) }, placeholder = { Text("Where") }, singleLine = true, modifier = Modifier.weight(1f))
                    Stepper(Planner.plural(st.nights, "night"), { if (st.nights > 1 || stops.size > 1 && st.nights > 0) stops[i] = st.copy(nights = st.nights - 1) }, { stops[i] = st.copy(nights = st.nights + 1) })
                    if (stops.size > 1) IconButton(onClick = { stops.removeAt(i) }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(Icons.Filled.Close, contentDescription = "Remove stop ${i + 1}") }
                }
                OutlinedTextField(st.place, { v -> stops[i] = st.copy(place = v) }, placeholder = { Text("Town or postcode, for the forecast") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                if (st.forecastFor.isNotBlank()) TextButton(onClick = { forecast(c, st.forecastFor) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Forecast for ${st.forecastFor} ↗") }
                VSpace(6)
            }
            TextButton(onClick = { stops.add(Stop("", "", 1)) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add a stop") }

            Label("Who's going (each gets their own list and bags)")
            Choices {
                (listOf("Me", "Partner", "Dog") + people.filter { it !in listOf("Me", "Partner", "Dog") }).forEach { p ->
                    val on = p in people
                    Choice((if (on) "✓ " else "") + p, on) {
                        if (on) { if (people.size > 1) people.remove(p) } else people.add(p)
                        if (p == "Dog") { if (p in people) { if (Cond.DOG !in conds) conds.add(Cond.DOG) } else conds.remove(Cond.DOG) }
                    }
                }
                Choice("+ Add someone", false) { adding = true }
            }

            Label("What you'll be doing")
            Choices { Content.ACTIVITIES.forEach { act -> val on = act in acts; Choice((if (on) "✓ " else "") + act, on) { if (on) acts.remove(act) else acts.add(act) } } }

            Label("Conditions (rules you can see and change in Lists)")
            Choices { Cond.entries.forEach { cd -> val on = cd in conds; Choice((if (on) "✓ " else "") + cd.label, on) { if (on) conds.remove(cd) else conds.add(cd) } } }
            Note(condNote(conds.toSet()), Modifier.padding(top = 6.dp))
            Note("Forecast links open a web search on your phone for each stop's town or postcode. Kit itself stays offline.", Modifier.padding(top = 6.dp))

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Washing there", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Text(if (wash) "Clothes packed up to day $washDay" else "Clothes packed for every night", fontSize = 13.sp, color = Muted)
                }
                Switch(checked = wash, onCheckedChange = { wash = it })
            }
            if (wash) Stepper("Day $washDay", { if (washDay > 1) washDay-- }, { washDay++ })

            Label("Start from your saved lists")
            Choices {
                s.lists.filter { it.kind == ListKind.PACKING }.sortedBy { it.order }.forEach { l ->
                    val on = l.id in lists
                    Choice((if (on) "✓ " else "") + l.name, on) { if (on) lists.remove(l.id) else lists.add(l.id) }
                }
            }
            VSpace(16)
            Panel { Text("$count things on this trip's list, from ${Planner.plural(Planner.sources(s, lists, conds.toSet(), acts.toSet()).size, "list")} and your Always list.", fontSize = 15.sp) }
            VSpace(16)
            BigButton(if (old == null) "Make the packing list" else "Save changes") { save() }
            VSpace(24)
        }
    }
    if (adding) NameDialog("Add someone", "Name", onDone = { if (it.isNotBlank() && it !in people) people.add(it.trim()) }, onDismiss = { adding = false })
}

fun condNote(conds: Set<Cond>): String = buildString {
    append("Wet adds waterproofs and bags for muddy things. Cold adds hat, scarf, gloves. Abroad adds passport, GHIC and the travel reminders. ")
    append(if (Cond.ABROAD in conds) "Abroad is on." else "Abroad is off for this trip.")
}

@Composable
fun Stepper(text: String, minus: () -> Unit, plus: () -> Unit, label: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = minus, modifier = Modifier.heightIn(min = 48.dp).width(48.dp).then(if (label.isBlank()) Modifier else Modifier.semantics { contentDescription = "Fewer $label" })) { Text("−", fontSize = 22.sp) }
        Text(text, fontSize = 15.sp, modifier = Modifier.width(76.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = plus, modifier = Modifier.heightIn(min = 48.dp).width(48.dp).then(if (label.isBlank()) Modifier else Modifier.semantics { contentDescription = "More $label" })) { Text("+", fontSize = 22.sp) }
    }
}

/** A small dialog asking for one line of text. */
@Composable
fun NameDialog(title: String, label: String, initial: String = "", confirm: String = "Add", keyboard: KeyboardType = KeyboardType.Text, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, label = { Text(label) }, singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboard)) },
        confirmButton = { TextButton(onClick = { onDone(text); onDismiss() }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Opens a forecast search for a place in the phone's own search app (whatever search engine the user chose),
 * or in the browser if there isn't one. Kit itself never goes online (Dave, 21 Dec 2026: search the destination).
 */
fun forecast(c: android.content.Context, place: String) {
    val q = "Met Office weather forecast $place"
    val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { c.startActivity(search) }.isSuccess) return
    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
