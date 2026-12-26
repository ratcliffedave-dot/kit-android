package kit.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.AppState
import kit.app.Screen
import kit.core.Donations

/** The three tabs from the mock-up: Trips, Lists, Kit. */
@Composable
fun BottomTabs(a: AppState) {
    val tabs = listOf(Triple(Screen.Home, "Trips", Icons.Filled.Home), Triple(Screen.Lists, "Lists", Icons.AutoMirrored.Filled.List), Triple(Screen.Kit, "Kit", Icons.Filled.Inventory2))
    val active = a.stack.firstOrNull()
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        tabs.forEach { (screen, name, icon) ->
            val on = active == screen
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp).clickable { a.go(screen) }.semantics { contentDescription = name + if (on) ", selected" else "" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.width(56.dp).clip(RoundedCornerShape(14.dp)).background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                }
                Text(name, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) MaterialTheme.colorScheme.onSurface else Muted)
            }
        }
    }
}

/** The 32 dp tick box from the mock-up, inside a whole-row 56 dp target. */
@Composable
fun TickBox(on: Boolean) {
    val navy = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(if (on) navy else MaterialTheme.colorScheme.surface).border(2.dp, navy, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp)) }
}

/**
 * A row you tick: the whole row is the target. Ticked rows are struck through and greyed a little, never hidden,
 * so a tick never moves the list under your thumb.
 */
@Composable
fun TickRow(
    title: String,
    sub: String? = null,
    on: Boolean,
    strike: Boolean = true,
    tag: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .background(if (on) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f) else Color.Transparent)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics(mergeDescendants = true) { stateDescription = if (on) "Ticked" else "Not ticked" }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(on)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, textDecoration = if (on && strike) TextDecoration.LineThrough else null)
            if (!sub.isNullOrBlank()) Text(sub, fontSize = 13.sp, color = Muted)
        }
        if (tag != null) Tag(tag)
        trailing?.invoke(this)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
}

/** A small buff tag such as GO or NEW. */
@Composable
fun Tag(text: String) {
    Surface(color = Buff, shape = RoundedCornerShape(10.dp), modifier = Modifier.padding(start = 6.dp)) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = InkNavy, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

/** A group heading with a count on the right ("Clothes ... 4 of 5"). */
@Composable
fun GroupHead(title: String, right: String? = null) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (right != null) Text(right, fontSize = 13.sp, color = Muted)
    }
}

/** Segmented buttons, such as List / Bag / Room / Person. */
@Composable
fun Segments(options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Surface(
                onClick = { onPick(i) }, shape = RoundedCornerShape(24.dp),
                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { stateDescription = if (on) "Selected" else "Not selected" },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) { Text(o, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
            }
        }
    }
}

/** A thin progress bar. */
@Composable
fun Bar(fraction: Float, color: Color = MaterialTheme.colorScheme.primary, track: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 8.dp).clip(RoundedCornerShape(4.dp)).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).heightIn(min = 8.dp).background(color))
    }
}

/** A one-line text box with an Add button beside it. */
@Composable
fun AddBox(hint: String, label: String = "Add", onAdd: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text(hint) }, singleLine = true, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.Button(
            onClick = { if (text.isNotBlank()) { onAdd(text.trim()); text = "" } }, enabled = text.isNotBlank(),
            modifier = Modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 18.dp),
        ) { Text(label, fontSize = 16.sp) }
    }
}

/** A gentle, rare donation card (after 14 days of use, then every 30, never after a donation). */
@Composable
fun DonationCard(a: AppState) {
    val st = a.settings
    var shown by remember { mutableStateOf(Donations.shouldPrompt(st.daysUsed, st.donationPromptAt, st.donationPromptOff, st.donated)) }
    if (!shown) return
    androidx.compose.runtime.LaunchedEffect(Unit) { a.donationThisVisit.value = true }
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column {
            Text("We want to keep this app free. If it's helped you, a small donation keeps us working and making more apps.", fontSize = 15.sp)
            Row {
                TextButton(onClick = { st.donationPromptAt = st.daysUsed; shown = false; a.go(Screen.Donate) }) { Text("Donate") }
                TextButton(onClick = { st.donationPromptAt = st.daysUsed; shown = false }) { Text("Not now") }
                TextButton(onClick = { st.donationPromptOff = true; shown = false }) { Text("Don't ask again") }
            }
        }
    }
}

/** An icon helper for rows. */
@Composable
fun RowIcon(icon: ImageVector) = Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 12.dp).size(24.dp), tint = MaterialTheme.colorScheme.primary)

/**
 * A feature tip beside the control it's about (trial rules M16 to M21): what to do and why it appeared, with
 * Try it and Not now. Shows only when the rules allow; Not now closes it for good (it stays on the
 * "What this app can do" page). Pass [wanted] = the clear sign that it would help.
 */
@Composable
fun TipCard(a: AppState, id: String, wanted: Boolean, midJob: Boolean = false, onTry: () -> Unit) {
    val st by a.tips
    val today = kit.app.Repo.today()
    val donation by a.donationThisVisit
    val show = wanted && kit.core.Tips.canShow(st, id, today, midJob, donation)
    if (!show) return
    androidx.compose.runtime.LaunchedEffect(id, today) { a.setTips { kit.core.Tips.shown(it, id, today) } }
    val f = kit.core.Tips.feature(id)
    Panel(Modifier.padding(vertical = 6.dp).testTag("tip-$id")) {
        Column {
            Text("Tip", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Muted)
            Text(f.tip ?: f.result, fontSize = 15.sp)
            Row {
                TextButton(onClick = { a.usedFeature(id); onTry() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Try it", fontWeight = FontWeight.Bold) }
                TextButton(onClick = { a.setTips { kit.core.Tips.close(it, id) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not now") }
            }
        }
    }
}
