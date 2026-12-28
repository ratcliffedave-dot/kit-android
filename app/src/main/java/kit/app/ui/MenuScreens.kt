package kit.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kit.app.Alarms
import kit.app.AppState
import kit.app.BuildConfig
import kit.app.Feedback
import kit.app.Folder
import kit.app.R
import kit.app.Repo
import kit.app.Screen
import kit.core.Backup
import kit.core.Store
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Reads a picked file as text. Anything too big to be a list or a backup is refused before it is all read,
 * so picking the wrong file (a video, say) can't freeze or crash the app.
 */
fun readPickedText(context: android.content.Context, uri: Uri, maxBytes: Int = 20_000_000): String =
    (context.contentResolver.openInputStream(uri) ?: throw IllegalArgumentException("That file couldn't be opened.")).use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= maxBytes) { "That file is too big to be a BlueLiner Kit list or backup." }
        }
        out.toByteArray().decodeToString()
    }

fun open(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun MenuScreen(a: AppState) {
    Column(Modifier.fillMaxSize()) {
        Header("Menu", "BlueLiner Kit", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MenuRow("What this app can do", "Every feature in one line, with Try it") { a.go(Screen.Features) }
            MenuRow("Conditions and rules", "Wet, Cold, Driving, Dog, Abroad, Flying: see what each adds") { a.go(Screen.Lists) }
            MenuRow("Before-you-go reminders", "Turn each one on or off · rules last checked 19 Dec 2026") { a.go(Screen.Rules) }
            MenuRow("Paste a list in", "Joining instructions, notes, old lists, CSV or LighterPack files") { a.go(Screen.Import(null)) }
            MenuRow("Backup and export", backupLine(a)) { a.go(Screen.Backup) }
            MenuRow("Settings", "Reminders, screen stays on while packing, app lock") { a.go(Screen.Settings) }
            MenuRow("Report a problem or suggest an idea", "Goes to BlueLiner; you see it before it sends") { a.go(Screen.Report) }
            MenuRow("Donate", "£1 to £5, optional. Everything stays free") { a.go(Screen.Donate) }
            MenuRow("About", "Version ${BuildConfig.VERSION_NAME} · your lists stay on this phone") { a.go(Screen.About) }
        }
    }
}

private fun backupLine(a: AppState): String {
    val st = a.settings
    st.lastBackupError?.let { return it }
    if (st.backupFolder == null) return "Not set up: choose a folder for daily backups"
    if (st.lastBackup == 0L) return "Daily backup to ${st.backupFolderName ?: "your folder"}"
    val t = java.time.Instant.ofEpochMilli(st.lastBackup).atZone(java.time.ZoneId.systemDefault())
    return "Last backup " + t.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.UK)) + " to " + (st.backupFolderName ?: "your folder")
}

@Composable
fun SettingsScreen(a: AppState, lockAvailable: Boolean) {
    val st = a.settings
    val c = LocalContext.current
    var lock by remember { mutableStateOf(st.appLock) }
    var reminders by remember { mutableStateOf(st.reminders) }
    var screen by remember { mutableStateOf(st.screenOn) }
    Column(Modifier.fillMaxSize()) {
        Header("Settings", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            SwitchRow("Trip reminders", if (Alarms.notificationsAllowed(c)) "Before-you-go jobs and the still-to-pack reminder" else "Notifications are off for Kit in your phone's settings", reminders) {
                reminders = it; st.reminders = it; Alarms.rescheduleAll(c, a.repo.store.value)
                if (it) a.needsNotificationPermission.value = true
            }
            if (!Alarms.notificationsAllowed(c)) LineButton("Open notification settings") {
                runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            SwitchRow("Screen stays on while packing", "On the packing, door check and checklist screens", screen) { screen = it; st.screenOn = it }
            val tips by a.tips
            SwitchRow("Show tips", "Now and then, a one-line tip beside a feature that could help. At most one a day", tips.on) { on -> a.setTips { it.copy(on = on) } }
            SwitchRow("App lock", if (lockAvailable) "Uses your phone's fingerprint, face, PIN or pattern" else "Set a screen lock on your phone first", lock, enabled = lockAvailable) { lock = it; st.appLock = it }
            VSpace(12)
            Note("Door check when you get in the car (car Bluetooth) is planned for a later test build. It will be off until you turn it on.")
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    // The whole row toggles, so the switch's name is read with it and the target is large.
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).toggleable(value = on, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(sub, fontSize = 13.sp, color = Muted)
        }
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun BackupScreen(a: AppState) {
    val c = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var pendingRestore by remember { mutableStateOf<Store?>(null) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Some folders (a few cloud drives) won't give lasting permission. Say so; never crash.
        if (uri != null && runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isFailure) {
            a.say("Kit can't keep using that folder. Try another.")
        } else if (uri != null) {
            a.settings.backupFolder = uri.toString()
            a.settings.backupFolderName = uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { null } ?: "chosen folder"
            runCatching { Folder.write(c, uri); a.settings.lastBackup = System.currentTimeMillis(); a.settings.lastBackupError = null }
                .onFailure { a.say("Couldn't write to that folder. Try another.") }
                .onSuccess { a.say("Backed up. It will back up every day.") }
            a.app.scheduleBackup(); refresh++
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.encode(a.repo.store.value).toByteArray()) } }
            .onSuccess { a.say("Backup saved") }.onFailure { a.say("The backup couldn't be saved there. Try another place.") }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.listsCsv(a.repo.store.value.lists).toByteArray()) } }
            .onSuccess { a.say("Spreadsheet saved") }.onFailure { a.say("The file couldn't be saved there.") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Backup.decode(readPickedText(c, uri)) }
            .onSuccess { pendingRestore = it }.onFailure { a.say(it.message ?: "That file couldn't be read.") }
    }
    Column(Modifier.fillMaxSize()) {
        Header("Backup and export", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            androidx.compose.runtime.key(refresh) { Panel { Text(backupLine(a), fontSize = 15.sp) } }
            VSpace(8)
            Note("Choose a folder once (on the phone, an SD card, or a Google Drive folder) and Kit backs up there every day, keeping the last 7. If your phone is lost, install Kit again and restore.")
            VSpace(12)
            BigButton(if (a.settings.backupFolder == null) "Choose a backup folder" else "Change backup folder") { folder.launch(null) }
            VSpace(12)
            LineButton("Save a backup now", Modifier.fillMaxWidth()) { save.launch(Backup.fileName(Repo.today())) }
            VSpace(8)
            LineButton("Restore from a backup", Modifier.fillMaxWidth()) { restore.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
            VSpace(8)
            LineButton("Export all lists (CSV)", Modifier.fillMaxWidth()) { csv.launch("BlueLiner-Kit-lists-${LocalDate.now()}.csv") }
        }
    }
    pendingRestore?.let { s ->
        ConfirmDialog("Restore this backup?", "It has ${s.lists.size} lists and ${s.trips.size} trips. It replaces what's on this phone now. You can undo straight afterwards.", "Restore",
            onConfirm = { val before = a.repo.store.value; a.repo.replace(s); a.sayUndo("Restored ${s.lists.size} lists", before, stay = true) }, onDismiss = { pendingRestore = null })
    }
}

@Composable
fun ReportScreen(a: AppState) {
    val c = LocalContext.current
    var kind by remember { mutableStateOf("Problem") }
    var text by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        Header("Report a problem or idea", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Choices { listOf("Problem", "Idea").forEach { k -> Choice(k, kind == k) { kind = k } } }
            VSpace(12)
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(if (kind == "Problem") "What went wrong?" else "What would make it better?") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = details, onCheckedChange = { details = it })
                Text("Include app version and phone model")
            }
            if (details) Note(Feedback.details())
            Note("This opens your email app with the message ready, to ${c.getString(R.string.feedback_email)}. Nothing is sent until you press send. We use your feedback to improve our service.", Modifier.padding(top = 8.dp))
            VSpace(16)
            BigButton("Write the email", enabled = text.isNotBlank()) {
                val ref = Feedback.send(c, a.settings, kind, text, details)
                if (ref == null) a.say("No email app found. Email ${c.getString(R.string.feedback_email)}") else { a.back(); a.say("Reference $ref") }
            }
        }
    }
}

@Composable
fun DonateScreen(a: AppState, activity: android.app.Activity) {
    LaunchedEffect(Unit) { a.billing.connect() }
    a.billing.message?.let { m -> LaunchedEffect(m) { a.say(m); a.billing.message = null } }
    Column(Modifier.fillMaxSize()) {
        Header("Support BlueLiner", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("We want to keep this app free, with no ads, no subscriptions and nothing locked. If it's helped you, a small donation keeps us working and making more apps.", fontSize = 16.sp)
            VSpace(16)
            kit.app.Billing.DONATIONS.forEach { id ->
                BigButton("Donate ${a.billing.price(id)}") { a.billing.buy(activity, id) }
                VSpace(8)
            }
            Note("Payments go through Google Play. Donating changes nothing in the app: everything is already yours.")
        }
    }
}

@Composable
fun AboutScreen(a: AppState) {
    val c = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Header("About", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("BlueLiner Kit", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · by BlueLiner Apps", color = Muted)
            VSpace(12)
            Text("Free, with no ads, no subscriptions, no account and no limits on lists or trips. Your lists stay on this phone. The app only goes online for optional Google Play donations, and links only open when you tap them.", fontSize = 15.sp)
            VSpace(12)
            Text("Military-style checks for everyday trips: go items checked again at the door, end-state wording, a leave-behind sweep at every stop and a return check. Lists learn from every trip, and only change when you say yes.", fontSize = 15.sp)
            VSpace(12)
            Text("Open source under the GNU GPL version 3. The BlueLiner name and icons are not covered by that licence.", fontSize = 15.sp)
            TextButton(onClick = { open(c, "https://github.com/ratcliffedave-dot/kit-android") }) { Text("See the code") }
        }
    }
}

/** First run: three short screens, no manual needed. */
@Composable
fun WelcomeScreen(a: AppState) {
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf(
        "Pack once, properly" to "Plan a trip and Kit builds the packing list from your saved lists, who's going and the conditions: wet, cold, abroad, the dog.",
        "Checks that catch what habit misses" to "Go items are checked again at the door, every stop gets a leave-behind sweep, and the return check tells you what's lost or left.",
        "Lists that learn" to "After each trip, mark what you didn't use and what you wished you had. Kit suggests changes; nothing changes until you say yes. Free, no account, everything stays on this phone.",
    )
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(pages[page].first, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        VSpace(12)
        Text(pages[page].second, fontSize = 18.sp, lineHeight = 26.sp)
        VSpace(32)
        BigButton(if (page < 2) "Next" else "Plan your first trip") {
            if (page < 2) page++ else { a.settings.welcomed = true; a.stack.clear(); a.stack.add(Screen.Home); a.go(Screen.Plan(null)) }
        }
        TextButton(onClick = { a.settings.welcomed = true; a.stack.clear(); a.stack.add(Screen.Home) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
    }
}

/**
 * "What this app can do" (trial rule M18): every feature in one line, named by its result, with Try it.
 * Used features are ticked; closed tips can be found here. No percentage, badge or reminder to finish.
 */
@Composable
fun FeaturesScreen(a: AppState) {
    val s by a.repo.store.collectAsState()
    val tips by a.tips
    val used = kit.core.Tips.usedFeatures(s, tips, a.settings.stepByStep, a.settings.packView, a.settings.lastBackup > 0)
    val trip = s.trips.filter { it.end >= Repo.today() }.minByOrNull { it.start } ?: s.trips.maxByOrNull { it.start }
    fun tryIt(id: String) {
        when (id) {
            "plan" -> a.go(Screen.Plan(null))
            kit.core.Tips.PASTE -> a.go(Screen.Import(null))
            kit.core.Tips.PACK_BY_BAG -> if (trip != null) { a.settings.packView = "BAG"; a.usedFeature(id); a.go(Screen.Pack(trip.id)) } else a.go(Screen.Plan(null))
            "door" -> if (trip != null) a.go(Screen.Door(trip.id)) else a.go(Screen.Plan(null))
            kit.core.Tips.ONE_AT_A_TIME -> { a.settings.stepByStep = true; a.usedFeature(id); if (trip != null) a.go(Screen.Door(trip.id)) else a.say("Your next door check goes one at a time. Switch back on the door check screen.") }
            "jobs" -> if (trip != null) a.go(Screen.Jobs(trip.id)) else a.go(Screen.Rules)
            "buy" -> if (trip != null) a.go(Screen.Buy(trip.id)) else a.go(Screen.Plan(null))
            "sweep", "review" -> if (s.trips.isNotEmpty()) a.go(Screen.Trips) else a.go(Screen.Plan(null))
            "check" -> a.go(if (s.list("leave") != null) Screen.Check("leave") else Screen.Lists)
            "emergency" -> {
                if (s.list(kit.core.Emergency.LIST_ID) == null) a.repo.update { it.withList(kit.core.Emergency.newList().copy(order = it.lists.size)) }
                a.go(Screen.Check(kit.core.Emergency.LIST_ID))
            }
            "backup" -> a.go(Screen.Backup)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header("What this app can do", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            kit.core.Tips.FEATURES.forEach { f ->
                val done = f.id in used
                MenuRow(
                    (if (done) "✓ " else "") + f.result,
                    if (f.id in tips.closed && !done) "You closed this tip; it's here if you want it" else null,
                    trailing = { TextButton(onClick = { tryIt(f.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Try it", fontWeight = FontWeight.Bold) } },
                ) { tryIt(f.id) }
            }
            Note("Ticks show what you've used already. Turn tips off in Settings.", Modifier.padding(16.dp))
        }
    }
}
