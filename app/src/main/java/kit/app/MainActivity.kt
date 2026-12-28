package kit.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kit.app.ui.AboutScreen
import kit.app.ui.FeaturesScreen
import kit.app.ui.AlwaysScreen
import kit.app.ui.BackupScreen
import kit.app.ui.BrandFrame
import kit.app.ui.BuyScreen
import kit.app.ui.CheckScreen
import kit.app.ui.DonateScreen
import kit.app.ui.DoorScreen
import kit.app.ui.FixedDialog
import kit.app.ui.HomeScreen
import kit.app.ui.ImportScreen
import kit.app.ui.JobsScreen
import kit.app.ui.KitScreen
import kit.app.ui.KitTheme
import kit.app.ui.ListPageScreen
import kit.app.ui.ListsScreen
import kit.app.ui.LockScreen
import kit.app.ui.MenuScreen
import kit.app.ui.PackScreen
import kit.app.ui.PlanScreen
import kit.app.ui.ReportScreen
import kit.app.ui.ReturnScreen
import kit.app.ui.ReviewScreen
import kit.app.ui.SettingsScreen
import kit.app.ui.SweepScreen
import kit.app.ui.TripsScreen
import kit.app.ui.WelcomeScreen
import kit.app.ui.blueLinerEdgeToEdge
import kit.core.SentReport

class MainActivity : FragmentActivity() {
    private lateinit var a: AppState
    private var locked by mutableStateOf(false)
    private var lockMessage by mutableStateOf<String?>(null)
    private var leftAt = 0L
    private var fixedNews by mutableStateOf<List<SentReport>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        blueLinerEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as KitApp
        val billing = Billing(this, app.settings, lifecycleScope)
        a = AppState(app, lifecycleScope, billing)
        billing.connect()
        locked = app.settings.appLock
        fixedNews = runCatching { Feedback.newlyFixed(this, app.settings) }.getOrDefault(emptyList())
        if (!app.settings.welcomed) a.stack.add(Screen.Welcome)
        openFrom(intent)
        setContent { KitTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { BrandFrame { Root() } } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    /** A tap on a reminder opens that trip's screen; shared text opens "Paste a list in". */
    private fun openFrom(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            intent.action = null
            if (text.isNotBlank()) { a.stack.clear(); a.stack.add(Screen.Lists); a.stack.add(Screen.Import(null, text)) }
            return
        }
        val id = intent.getStringExtra(Alarms.EXTRA_TRIP) ?: return
        val open = intent.getStringExtra(Alarms.EXTRA_OPEN)
        intent.removeExtra(Alarms.EXTRA_TRIP)
        if (a.repo.store.value.trip(id) == null) return
        a.stack.clear(); a.stack.add(Screen.Home)
        a.stack.add(when (open) { "pack" -> Screen.Pack(id); "door" -> Screen.Door(id); else -> Screen.Jobs(id) })
    }

    override fun onStart() {
        super.onStart()
        val st = a.settings
        if (st.appLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (st.appLock && leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > AppLock.GRACE_MS) locked = true
        if (locked) unlock()
        val today = Repo.today()
        if (st.lastUsedDay != today) { st.lastUsedDay = today; st.daysUsed = st.daysUsed + 1 }
    }

    override fun onDestroy() {
        a.billing.close()
        super.onDestroy()
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun unlock() {
        if (!AppLock.available(this)) { locked = false; return } // screen lock removed: never trap the user out
        AppLock.prompt(this, onUnlocked = { locked = false; lockMessage = null }, onFailed = { lockMessage = it })
    }

    @Composable
    private fun Root() {
        if (locked) { LockScreen(onUnlock = { unlock() }, message = lockMessage); return }

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (!ok) a.say("Trip reminders are off until notifications are allowed. You can turn them on in Settings.")
        }
        val asking = a.needsNotificationPermission.value
        LaunchedEffect(asking) {
            if (asking) {
                a.needsNotificationPermission.value = false
                if (Build.VERSION.SDK_INT >= 33 && !Alarms.notificationsAllowed(this@MainActivity)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        BackHandler(enabled = a.stack.size > 1) { a.back() }

        // Packing and checking are done with full hands: keep the screen on (can be turned off in Settings).
        val s = a.screen
        val busy = s is Screen.Pack || s is Screen.Door || s is Screen.Check || s is Screen.Sweep || s is Screen.Return
        DisposableEffect(busy) {
            if (busy && a.settings.screenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { }
        }

        Box(Modifier.fillMaxSize()) {
            when (s) {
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
                Screen.Rules -> kit.app.ui.RulesScreen(a)
                Screen.Menu -> MenuScreen(a)
                Screen.Settings -> SettingsScreen(a, AppLock.available(this@MainActivity))
                Screen.Backup -> BackupScreen(a)
                Screen.Report -> ReportScreen(a)
                Screen.Donate -> DonateScreen(a, this@MainActivity)
                Screen.About -> AboutScreen(a)
                Screen.Features -> FeaturesScreen(a)
                Screen.Welcome -> WelcomeScreen(a)
            }
            SnackbarHost(a.snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
            if (fixedNews.isNotEmpty()) FixedDialog(fixedNews) {
                Feedback.markTold(a.settings, fixedNews)
                fixedNews = emptyList()
            }
        }
    }
}
