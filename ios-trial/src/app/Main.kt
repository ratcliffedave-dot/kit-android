package kit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeUIViewController
import kit.app.ui.*
import kit.core.Planner
import kit.core.Stop
import kit.core.Trip
import platform.Foundation.NSProcessInfo

fun MainViewController() = ComposeUIViewController {
    val scope = rememberCoroutineScope()
    val a = remember { AppState(KitApp(), scope, Billing()).also(::openForPicture) }
    KitTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val home = WindowInsets.navigationBars
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(home)) {
                    Screens(a)
                    SnackbarHost(a.snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
                }
                // The BlueLiner band (rule S16), here behind the iPhone's home bar.
                Box(Modifier.fillMaxWidth().background(BandNavy).windowInsetsPadding(home).height(4.dp))
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Screens(a: AppState) = when (val s = a.screen) {
    Screen.Home -> HomeScreen(a)
    Screen.Lists -> ListsScreen(a)
    Screen.Kit -> KitScreen(a)
    is Screen.Plan -> PlanScreen(a, s.id)
    is Screen.Pack -> PackScreen(a, s.id)
    is Screen.Door -> DoorScreen(a, s.id)
    is Screen.Jobs -> JobsScreen(a, s.id)
    is Screen.Buy -> BuyScreen(a, s.id)
    is Screen.Sweep -> SweepScreen(a, s.id, s.stop)
    is Screen.Return -> ReturnScreen(a, s.id)
    is Screen.Review -> ReviewScreen(a, s.id)
    Screen.Trips -> TripsScreen(a)
    is Screen.ListPage -> ListPageScreen(a, s.id)
    is Screen.Check -> CheckScreen(a, s.id)
    is Screen.Import -> ImportScreen(a, s.listId, s.text)
    Screen.Always -> AlwaysScreen(a)
    Screen.Rules -> RulesScreen(a)
    else -> Column { Header("Not in this trial", onBack = { a.back() }); Text("This screen isn't in the iPhone trial.", Modifier.padding(16.dp)) }
}

/** The test run starts the app with "-open pack" (and so on) to take a picture of each screen with a made-up trip. */
private fun openForPicture(a: AppState) {
    val args = NSProcessInfo.processInfo.arguments.map { it.toString() }
    val what = args.getOrNull(args.indexOf("-open") + 1)?.takeIf { "-open" in args } ?: return
    if (a.repo.store.value.trips.isEmpty()) a.repo.update { samplePictureTrip(it) }
    val id = a.repo.store.value.trips.first().id
    when (what) {
        "pack" -> a.go(Screen.Pack(id))
        "door" -> a.go(Screen.Door(id))
        "plan" -> a.go(Screen.Plan(null))
        "lists" -> a.go(Screen.Lists)
        "jobs" -> a.go(Screen.Jobs(id))
    }
}

private fun samplePictureTrip(s: kit.core.Store): kit.core.Store {
    val t = Trip("sample", "Weekend in the hills", Repo.today() + 3, 8 * 60 + 30, listOf(Stop("Hill cottage", "self-catering", 3)),
        listIds = s.lists.filter { it.kind == kit.core.ListKind.PACKING && it.addedBy.isBlank() }.take(1).map { it.id }, conds = setOf(kit.core.Cond.WET))
    val built = t.copy(lines = Planner.build(s, t))
    return s.withTrip(built.copy(lines = built.lines.mapIndexed { i, l -> l.copy(packed = i % 3 == 0) }))
}
