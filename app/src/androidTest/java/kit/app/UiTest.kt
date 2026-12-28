package kit.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kit.core.Content
import kit.core.Planner
import kit.core.Stop
import kit.core.Store
import kit.core.Trip
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opens the real app with known data and walks the main screens. */
@RunWith(AndroidJUnit4::class)
class UiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app: KitApp get() = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun start(welcomed: Boolean = true, store: Store = Content.starter(), tips: kit.core.Tips.State = kit.core.Tips.State(on = false)) {
        // Planning a trip asks for notification permission on Android 13+. Grant it here so the system
        // dialog doesn't cover the app during the test (a real user sees the prompt once).
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        app.settings.welcomed = welcomed
        app.settings.appLock = false
        app.settings.packView = "LIST"
        app.settings.stepByStep = false
        app.settings.tips = tips
        app.settings.confirmDoorChecks = emptySet()
        app.settings.planDraft = null
        app.repo.replace(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun tearDown() { scenario?.close(); app.repo.replace(Content.starter()) }

    private fun withTrip(): Store {
        val s = Content.starter()
        val t = Trip("t1", "Lakes at Christmas", Repo.today() + 1, 8 * 60 + 30, listOf(Stop("Stafford", nights = 1), Stop("Irton", nights = 5)), listIds = listOf("weekend"), created = 1)
        return s.withTrip(t.copy(lines = Planner.build(s, t)))
    }

    @Test fun firstRunShowsWelcomeAndSkipGoesHome() {
        start(welcomed = false)
        rule.onNodeWithText("Pack once, properly").assertIsDisplayed()
        rule.onNodeWithText("Skip").performClick()
        rule.onNodeWithText("No trips planned").assertIsDisplayed()
    }

    @Test fun planningATripMakesThePackingList() {
        start()
        rule.onNodeWithText("Plan a trip").performClick()
        rule.onNodeWithText("Trip name").performTextInput("Test trip")
        rule.onNodeWithText("Make the packing list").performScrollTo().performClick()
        rule.waitForIdle()
        val t = app.repo.store.value.trips.single()
        assertEquals("Test trip", t.name)
        assertTrue(t.lines.isNotEmpty())
        rule.onAllNodesWithText("0 of ${t.lines.size} packed").onFirst().assertIsDisplayed()
    }

    @Test fun tickingPacksAndUndoPutsItBack() {
        start(store = withTrip())
        rule.onNodeWithText("Start packing").performClick()
        rule.onNodeWithText("Phone").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(app.repo.store.value.trip("t1")!!.lines.first { it.name == "Phone" }.packed)
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        assertTrue(!app.repo.store.value.trip("t1")!!.lines.first { it.name == "Phone" }.packed)
    }

    @Test fun doorCheckKeepsTheTimeOfEachTick() {
        start(store = withTrip())
        rule.onNodeWithText("Door check").performClick()
        rule.onAllNodesWithText("still to check", substring = true).onFirst().assertIsDisplayed()
        rule.onNodeWithText("Front door: locked").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(app.repo.store.value.trip("t1")!!.door.containsKey("house:5"))
        rule.onAllNodesWithText("Ticked", substring = true).onFirst().assertExists()
    }

    @Test fun listsTabOpensAListWithItsHistory() {
        start()
        rule.onNodeWithContentDescription("Lists", substring = true).performClick()
        rule.onNodeWithText("Weekend away").performClick()
        rule.onNodeWithText("How this list has changed").performScrollTo().assertIsDisplayed()
    }

    @Test fun pastedTextBecomesAList() {
        start()
        rule.onNodeWithContentDescription("Lists", substring = true).performClick()
        rule.onNodeWithText("Paste a list in").performScrollTo().performClick()
        rule.onNodeWithText("Pasted text").performTextInput("Walking boots, 7 pairs socks, head torch")
        rule.onNodeWithText("Add 3 items to Pasted list").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(app.repo.store.value.lists.any { l -> l.name == "Pasted list" && l.items.map { it.name } == listOf("Walking boots", "Socks", "Head torch") })
    }

    @Test fun repeatChecklistTicks() {
        start()
        rule.onNodeWithContentDescription("Lists", substring = true).performClick()
        rule.onNodeWithText("Leaving the house").performScrollTo().performClick()
        rule.onNodeWithText("Taps off").performClick()
        rule.onNodeWithText("1 of 9 done").assertIsDisplayed()
    }

    @Test fun reportScreenShowsDetailsBeforeSending() {
        start()
        rule.onNodeWithContentDescription("Menu").performClick()
        rule.onNodeWithText("Report a problem or suggest an idea").performScrollTo().performClick()
        rule.onAllNodesWithText("BlueLiner.apps@protonmail.com", substring = true).onFirst().performScrollTo().assertIsDisplayed()
    }

    /** Nothing usable may sit under the phone's navigation bar; the BlueLiner band fills that space. */
    @Test fun tabsSitAboveTheNavigationBar() {
        start()
        val band = rule.onNodeWithTag("brand-band").assertExists().getBoundsInRoot()
        var navPx = 0
        var density = 1f
        scenario!!.onActivity {
            navPx = ViewCompat.getRootWindowInsets(it.window.decorView)!!.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            density = it.resources.displayMetrics.density
        }
        val bandHeight = (band.bottom - band.top).value
        assertTrue("band $bandHeight dp, nav bar ${navPx / density} dp", bandHeight + 0.5f >= navPx / density + 4f)
        listOf("Trips", "Lists", "Kit").forEach { tab ->
            val b = rule.onNodeWithContentDescription(tab, substring = true).getBoundsInRoot()
            assertTrue("$tab bottom ${b.bottom} is below band top ${band.top}", b.bottom <= band.top)
        }
    }

    /** Home emergency supplies: asks how long and who's at home, scales the amounts, and keeps ticks on step-up. */
    @Test fun emergencyListAsksThenScalesAndKeepsTicks() {
        start()
        rule.onNodeWithContentDescription("Lists", substring = true).performClick()
        rule.onNodeWithText("Home emergency supplies").performScrollTo().performClick()
        rule.onNodeWithText("How long, and who's at home?").assertIsDisplayed()
        rule.onNodeWithText("Work out the amounts").performScrollTo().performClick()
        rule.waitForIdle()
        fun list() = app.repo.store.value.list(kit.core.Emergency.LIST_ID)!!
        fun water() = list().items.first { it.tid == "water" }
        assertEquals("2 people, 3 days", 18, water().qty)
        rule.onNodeWithText("Enough for 3 days: 2 people", substring = true).assertIsDisplayed()
        rule.onAllNodesWithText("Be Ready", substring = true).onFirst().performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Bottled drinking water").performScrollTo().performClick()
        rule.waitForIdle()
        val n = list().items.size
        rule.onNodeWithText("1 of $n done").performScrollTo().assertIsDisplayed()
        // Step up to 3 weeks with a baby: the water tick stays and baby things appear.
        rule.onNodeWithText("Change").performScrollTo().performClick()
        rule.onNodeWithText("3 weeks").performScrollTo().performClick()
        rule.onNodeWithContentDescription("More babies").performScrollTo().performClick()
        rule.onNodeWithText("Work out the amounts").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(126, water().qty)
        assertTrue(list().items.any { it.tid == "nappies" && it.qty == 168 })
        rule.onAllNodesWithText("BlueLiner Kit's own", substring = true).onFirst().performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("1 of ${list().items.size} done").performScrollTo().assertIsDisplayed()
    }

    /** Tips trial (rules M16 to M21): three things typed in a row brings the paste tip; Not now closes it for good. */
    @Test fun pasteTipAfterThreeTypedAndNotNowClosesIt() {
        start(tips = kit.core.Tips.State())
        rule.onNodeWithContentDescription("Lists", substring = true).performClick()
        rule.onNodeWithText("Weekend away").performClick()
        listOf("Kettle", "Mugs", "Teabags").forEachIndexed { n, thing ->
            rule.onNodeWithTag("tip-paste").assertDoesNotExist()
            rule.onNodeWithTag("add-thing-field").performScrollTo().performTextInput(thing)
            rule.onNodeWithTag("add-thing").performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithTag("tip-paste").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Not now").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("tip-paste").assertDoesNotExist()
        assertTrue("closed for good", kit.core.Tips.PASTE in app.settings.tips.closed)
        assertTrue(Repo.today() in app.settings.tips.shownOn[kit.core.Tips.PASTE].orEmpty())
    }

    /** The "What this app can do" page lists closed tips, and Settings has a Show tips switch kept on the phone. */
    @Test fun featuresPageAndShowTipsSwitch() {
        start(tips = kit.core.Tips.State(closed = setOf(kit.core.Tips.PASTE)))
        rule.onNodeWithContentDescription("Menu").performClick()
        rule.onNodeWithText("What this app can do").performScrollTo().performClick()
        rule.onNodeWithText("You closed this tip; it's here if you want it").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Try it").onFirst().assertIsDisplayed()
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Settings").performScrollTo().performClick()
        rule.onNodeWithText("Show tips").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue("switch is off", !app.settings.showTips)
    }

    // ---- Second review, 28 Dec 2026 ----

    /** A half-planned trip survives leaving the form: Home offers it back, and Start again clears it. */
    @Test fun halfPlannedTripIsKeptUntilFinishedOrStartedAgain() {
        start()
        rule.onNodeWithText("Plan a trip").performClick()
        rule.onNodeWithText("Trip name").performTextInput("Skye in May")
        rule.onNodeWithText("\u2713 Me").assertExists()
        rule.onNodeWithText("Wet").performScrollTo().performClick()
        rule.waitForIdle()
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        assertTrue("nothing is made until the user says so", app.repo.store.value.trips.isEmpty())
        rule.onNodeWithText("Carry on planning: Skye in May").assertIsDisplayed().performClick()
        rule.onNodeWithText("Skye in May").assertIsDisplayed()
        rule.onNodeWithText("\u2713 Wet").performScrollTo().assertExists()
        rule.onNodeWithText("Start again").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Skye in May").assertDoesNotExist()
        assertEquals(null, app.settings.planDraft)
        // Typing it again and finishing makes the trip and clears the draft.
        rule.onNodeWithText("Trip name").performTextInput("Skye in May")
        rule.onNodeWithText("Make the packing list").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("Skye in May", app.repo.store.value.trips.single().name)
        assertEquals(null, app.settings.planDraft)
    }

    /** Undo puts back one change. It must never throw away other changes made since. */
    @Test fun undoIsRefusedOnceSomethingElseHasChanged() {
        start(store = withTrip())
        rule.onNodeWithText("Start packing").performClick()
        rule.onNodeWithText("Phone").performScrollTo().performClick()
        rule.waitForIdle()
        // Something else changes while the Undo message is still up (a reminder's Done button, say).
        app.repo.update { s -> s.withTrip(Planner.addLine(s.trip("t1")!!, "Spare keys")) }
        rule.waitForIdle()
        rule.onNodeWithText("Undo").performClick()
        rule.waitForIdle()
        val t = app.repo.store.value.trip("t1")!!
        assertTrue("the later change is still there", t.lines.any { it.name == "Spare keys" })
        assertTrue(t.lines.first { it.name == "Phone" }.packed)
        rule.onNodeWithText("can't be undone now", substring = true).assertIsDisplayed()
    }

    /** Home from one trip and leaving on the next: the next trip has the card, and the review is still offered. */
    @Test fun homeShowsTheNextTripAndStillOffersTheReview() {
        val s = Content.starter()
        val over = Trip("old", "Lakes at Christmas", Repo.today() - 8, stops = listOf(Stop("Irton", nights = 6)), listIds = listOf("weekend"), created = 1)
        val next = Trip("new", "York weekend", Repo.today() + 1, stops = listOf(Stop("York", nights = 2)), listIds = listOf("weekend"), created = 2)
        start(store = s.withTrip(over.copy(lines = Planner.build(s, over))).withTrip(next.copy(lines = Planner.build(s, next))))
        rule.onNodeWithText("York weekend").assertIsDisplayed()
        rule.onNodeWithText("Start packing").assertIsDisplayed()
        rule.onNodeWithText("Home from Lakes at Christmas").performScrollTo().performClick()
        rule.onNodeWithText("Return check").assertIsDisplayed()
    }

    /** A thing renamed for this trip keeps its tick, and a thing taken off stays off, when the trip is changed. */
    @Test fun changingATripKeepsHandChanges() {
        start(store = withTrip())
        val before = app.repo.store.value.trip("t1")!!
        val phone = before.lines.first { it.name == "Phone" }
        val other = before.lines.first { it.from == "Weekend away" }
        app.repo.update { s -> s.withTrip(Planner.removeLine(Planner.tick(Planner.editLine(s.trip("t1")!!, phone.id, "Work phone", 1, phone.bag, phone.person), phone.id, 1L), other.id)) }
        rule.onNodeWithText("Change trip").performClick()
        rule.onNodeWithText("Save changes").performScrollTo().performClick()
        rule.waitForIdle()
        val after = app.repo.store.value.trip("t1")!!
        assertTrue(after.lines.first { it.id == phone.id }.let { it.name == "Work phone" && it.packed })
        assertTrue(after.lines.none { it.name == "Phone" || it.id == other.id })
    }
}
