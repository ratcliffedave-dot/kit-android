package kit.app

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import kit.core.Store
import kit.core.Trip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface Screen {
    // Tabs
    data object Home : Screen
    data object Lists : Screen
    data object Kit : Screen

    // A trip
    /** Plan a new trip (id null) or change one. */
    data class Plan(val id: String?) : Screen
    data class Pack(val id: String) : Screen
    data class Door(val id: String) : Screen
    data class Jobs(val id: String) : Screen
    data class Buy(val id: String) : Screen
    data class Sweep(val id: String, val stop: String) : Screen
    data class Return(val id: String) : Screen
    data class Review(val id: String) : Screen
    data object Trips : Screen

    // Lists
    data class ListPage(val id: String) : Screen
    data class Check(val id: String) : Screen
    /** Paste or share text in; into a list (id) or a new one (null). */
    data class Import(val listId: String?, val text: String = "") : Screen
    data object Always : Screen
    /** Before-you-go reminder rules: turn each on or off, add your own. */
    data object Rules : Screen

    // Menu
    data object Menu : Screen
    data object Settings : Screen
    data object Backup : Screen
    data object Report : Screen
    data object Donate : Screen
    data object About : Screen
    /** "What this app can do": every feature in one line, with Try it (rule M18). */
    data object Features : Screen
    data object Welcome : Screen
}

/** What the screens share: the data, settings, the screen stack and messages. */
class AppState(val app: KitApp, val scope: CoroutineScope, val billing: Billing) {
    val repo get() = app.repo
    val settings get() = app.settings
    val snackbar = SnackbarHostState()

    /** Set when the first trip is planned, so the screen asks for notification permission (Android 13+). */
    val needsNotificationPermission = mutableStateOf(false)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()

    private val tabs = setOf(Screen.Home, Screen.Lists, Screen.Kit)

    /** Main tabs replace the stack; everything else goes on top of it. */
    fun go(s: Screen) {
        if (s in tabs) { stack.clear(); stack.add(s) } else stack.add(s)
    }

    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    fun replaceTop(s: Screen) { stack[stack.lastIndex] = s }

    fun say(text: String) = scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(text, withDismissAction = true) }

    /**
     * Shows a message with Undo that puts the data back as it was (undo everywhere: rival apps have none).
     * Call it straight after the change. The message goes after about 10 seconds (longer with accessibility
     * timeouts), or stays until closed when [stay] is set, as after a restore. Undo only works while nothing
     * else has changed: putting the old data back later would silently throw away everything done since.
     */
    fun sayUndo(text: String, before: Store, stay: Boolean = false): kotlinx.coroutines.Job {
        val after = repo.store.value
        return scope.launch { offerUndo(text, before, after, stay) }
    }

    private suspend fun offerUndo(text: String, before: Store, after: Store, stay: Boolean) {
        snackbar.currentSnackbarData?.dismiss()
        val r = snackbar.showSnackbar(text, actionLabel = "Undo", withDismissAction = true, duration = if (stay) SnackbarDuration.Indefinite else SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) {
            var undone = false
            repo.update { now -> if (now == after) { undone = true; before } else now }
            if (!undone) say("That can't be undone now, because other things have changed since.")
        }
    }

    /** Changes one trip and saves. */
    fun trip(id: String, change: (Trip) -> Trip) = repo.update { s -> s.trip(id)?.let { s.withTrip(change(it)) } ?: s }

    fun now() = System.currentTimeMillis()

    /** Set when the donation card shows, so no tip appears on the same visit (rule M17). */
    val donationThisVisit = mutableStateOf(false)

    /** Tips state, kept on the phone; a copy here so screens update when it changes. */
    val tips = mutableStateOf(app.settings.tips)

    fun setTips(change: (kit.core.Tips.State) -> kit.core.Tips.State) {
        tips.value = change(tips.value); settings.tips = tips.value
    }

    /** Marks a feature as used: its tip never shows again and it is ticked on the "What this app can do" page. */
    fun usedFeature(id: String) { if (id !in tips.value.used) setTips { kit.core.Tips.use(it, id) } }
}
