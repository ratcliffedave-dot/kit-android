package kit.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Repo
import kit.app.Screen
import kit.core.Format
import kit.core.Jobs
import kit.core.Planner
import kit.core.Stage
import kit.core.Trip

/** Trips tab: the next trip front and centre, what to do next, and a place to write down what's on your mind. */
@Composable
fun HomeScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    val today = Repo.today()
    val trip = Planner.current(s, today)
    Column(Modifier.fillMaxSize()) {
        Header("Kit", Format.day(today), onAdd = { a.go(Screen.Plan(null)) }, onMenu = { a.go(Screen.Menu) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (a.repo.recoveredFromBackup) {
                Panel { Text("Kit's data file was damaged, so the last good copy was loaded. Check your latest changes are there.", fontSize = 15.sp) }
                VSpace(12)
            }
            if (a.repo.startedFresh) {
                Panel { Text("Kit couldn't read its saved lists, so it has started again with the ready-made ones. If you have a backup, restore it from Menu, Backup and export. The file that couldn't be read is kept inside the app, so tell us with Menu, Report a problem and we'll help you get it back.", fontSize = 15.sp) }
                VSpace(12)
            }
            val draft = remember { kit.core.Backup.decodeDraft(a.settings.planDraft) }
            if (draft != null) {
                MenuRow("Carry on planning" + draft.name.trim().let { if (it.isBlank()) "" else ": $it" }, "You started planning a trip and didn't finish. It's as you left it") { a.go(Screen.Plan(null)) }
                VSpace(12)
            }
            if (trip == null) EmptyHome(a) else {
                TripCard(a, trip, today)
                VSpace(12)
                MindCard(a, trip)
                VSpace(16)
                NextJobs(a, s, trip)
            }
            // A trip that is over still needs its return check and review, even when the next trip has the card.
            Planner.toReview(s, today).forEach { t ->
                MenuRow("Home from ${t.name}", "Return check and 1-minute review still to do") { a.go(Screen.Return(t.id)) }
            }
            DonationCard(a)
            val others = s.trips.filter { it.id != trip?.id }
            if (others.isNotEmpty()) {
                VSpace(8)
                MenuRow("All trips", "${Planner.plural(others.size, "other trip")}: past and planned") { a.go(Screen.Trips) }
            }
        }
        BottomTabs(a)
    }
}

@Composable
private fun EmptyHome(a: AppState) {
    Text("No trips planned", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    VSpace(8)
    Text("Plan a trip and Kit builds the packing list from your saved lists, the weather and who's going. It reminds you of jobs before you go, checks the door as you leave, and learns from every trip.", fontSize = 16.sp, lineHeight = 22.sp)
    VSpace(16)
    BigButton("Plan a trip") { a.go(Screen.Plan(null)) }
    VSpace(8)
    LineButton("Use a checklist: Leaving the house", Modifier.fillMaxWidth()) { a.go(Screen.Check("leave")) }
}

/** The navy trip card from the mock-up. */
@Composable
private fun TripCard(a: AppState, t: Trip, today: Long) {
    val packed = Planner.packed(t)
    val total = Planner.total(t)
    val stage = Planner.stage(t, today)
    val countdown = Format.countdown(t, Repo.nowEpochMinute())
    val toBuy = t.buy.count { !it.bought }
    Surface(color = BandNavy, contentColor = Color.White, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(Format.leaves(t, today) + (countdown?.let { " · $it" } ?: ""), fontSize = 14.sp, color = Buff)
            Text(t.name, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            val conds = t.conds.joinToString(", ") { it.label }
            Text(listOfNotNull(Planner.plural(t.nights, "night"), t.stops.takeIf { it.isNotEmpty() }?.joinToString(", then ") { it.name }, conds.ifBlank { null }).joinToString(" · "), fontSize = 15.sp)
            VSpace(12)
            Bar(if (total == 0) 0f else packed.toFloat() / total, color = Buff, track = Color.White.copy(alpha = 0.25f))
            Text("$packed of $total packed", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
            if (toBuy > 0) {
                VSpace(10)
                Button(onClick = { a.go(Screen.Buy(t.id)) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White), modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("To buy first: ${Planner.plural(toBuy, "thing")} ›", fontSize = 15.sp)
                }
            }
            VSpace(14)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (stage) {
                    Stage.HOME -> Button(onClick = { a.go(Screen.Return(t.id)) }, colors = ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Return check", fontSize = 16.sp) }
                    Stage.AWAY -> Button(onClick = { a.go(Screen.Sweep(t.id, nextStop(t, today))) }, colors = ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Leaving now", fontSize = 16.sp) }
                    else -> Button(onClick = { a.go(Screen.Pack(t.id)) }, colors = ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(if (packed == 0) "Start packing" else "Carry on packing", fontSize = 16.sp)
                    }
                }
                OutlinedButton(onClick = { a.go(if (stage == Stage.HOME) Screen.Review(t.id) else Screen.Door(t.id)) }, border = androidx.compose.foundation.BorderStroke(2.dp, Buff), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                    Text(if (stage == Stage.HOME) "Review" else "Door check", fontSize = 16.sp)
                }
            }
            Row {
                TextButton(onClick = { a.go(Screen.Plan(t.id)) }, colors = ButtonDefaults.textButtonColors(contentColor = Buff)) { Text("Change trip") }
                TextButton(onClick = { a.go(Screen.Pack(t.id)) }, colors = ButtonDefaults.textButtonColors(contentColor = Buff)) { Text("Packing list") }
            }
        }
    }
}

/** The stop being left: the first stop whose check-out is today or later. */
fun nextStop(t: Trip, today: Long): String {
    var day = t.start
    for (s in t.stops) { day += s.nights; if (day >= today) return s.name }
    return t.stops.lastOrNull()?.name ?: t.name
}

/** "Something on your mind for this trip?": write it down once and stop carrying it in your head. */
@Composable
private fun MindCard(a: AppState, t: Trip) {
    Panel(color = MaterialTheme.colorScheme.surface) {
        Column {
            Text("Something on your mind for this trip?", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            VSpace(8)
            AddBox("e.g. dog's flea treatment") { text ->
                val before = a.repo.store.value
                a.trip(t.id) { Planner.addLine(it, text) }
                a.sayUndo("Added to the packing list", before)
            }
            Note("Write it down once and stop carrying it in your head. It goes on the packing list.", Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun NextJobs(a: AppState, s: kit.core.Store, t: Trip) {
    val next = Jobs.next(s, t, Repo.nowEpochMinute())
    Row(Modifier.fillMaxWidth()) {
        Text("Before you go: next jobs", fontSize = 15.sp, color = Muted, modifier = Modifier.weight(1f).padding(top = 12.dp))
        TextButton(onClick = { a.go(Screen.Jobs(t.id)) }) { Text("See all", fontWeight = FontWeight.Bold) }
    }
    if (next.isEmpty()) Note("Nothing due. Kit will remind you.")
    next.forEach { j ->
        Panel(Modifier.padding(bottom = 8.dp)) {
            Column {
                Text(j.whenText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(j.text, fontSize = 16.sp)
            }
        }
    }
}

/** All trips, newest first. */
@Composable
fun TripsScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    val today = Repo.today()
    Column(Modifier.fillMaxSize()) {
        Header("All trips", null, onBack = { a.back() }, onAdd = { a.go(Screen.Plan(null)) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            s.trips.sortedByDescending { it.start }.forEach { t ->
                val st = Planner.stage(t, today)
                MenuRow(t.name, "${Format.day(t.start)} · ${Planner.plural(t.nights, "night")} · " + when (st) {
                    Stage.DONE -> "reviewed"
                    Stage.HOME -> "home: return check and review to do"
                    Stage.AWAY -> "away now"
                    else -> "${Planner.packed(t)} of ${Planner.total(t)} packed"
                }) { a.go(if (st == Stage.HOME) Screen.Return(t.id) else Screen.Pack(t.id)) }
            }
            Spacer(Modifier.width(1.dp))
        }
    }
}
