package kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private var n = 0
    private val id = { "id${++n}" }
    private val today = 20_000L // a fixed day

    private fun trip(vararg lists: String, conds: Set<Cond> = emptySet(), people: List<String> = listOf("Me"), nights: Int = 6, wash: Int? = null, acts: Set<String> = emptySet()) =
        Trip("t1", "Lakes at Christmas", today + 1, 8 * 60 + 30, listOf(Stop("Stafford", "hotel", 1), Stop("Irton", "self-catering", nights - 1)),
            people, acts, conds, wash, lists.toList(), created = today * 86_400_000L)

    private val s = Content.starter()

    // ---- Ready-made content ----

    @Test fun starterContentIsConsistent() {
        val ids = s.lists.flatMap { it.items }.map { it.id } + s.always.map { it.id }
        assertEquals("item ids are unique", ids.size, ids.toSet().size)
        assertEquals("list ids are unique", s.lists.size, s.lists.map { it.id }.toSet().size)
        s.lists.flatMap { it.blocks }.forEach { assertNotNull("block $it exists", s.list(it)) }
        Cond.entries.filter { it != Cond.DOG }.forEach { c -> assertTrue("$c has a block", s.lists.any { it.addedBy == c.label }) }
        Content.ACTIVITIES.forEach { a -> assertTrue("$a has a block", s.lists.any { it.addedBy == a }) }
        assertTrue(s.always.any { it.go })
        assertEquals(6, Content.HOUSE.size)
        Content.HOUSE.forEach { assertTrue("house check worded as an end state: $it", ':' in it) }
    }

    // ---- Quantities ----

    @Test fun perNightItemsCountNightsPlusSpare() {
        val socks = Item("a", "Socks", perNight = true, spare = 1)
        assertEquals(7 to "6 nights + 1 spare", Planner.quantity(socks, 6, null))
        assertEquals(1 to "", Planner.quantity(Item("b", "Hat"), 6, null))
        assertEquals(3, Planner.quantity(Item("c", "Jumpers", qty = 3), 6, null).first)
    }

    @Test fun washingCutsClothesToTheWashDay() {
        val socks = Item("a", "Socks", perNight = true, spare = 1)
        val (q, why) = Planner.quantity(socks, 6, 4)
        assertEquals(5, q)
        assertEquals("4 nights to washing on day 4 + 1 spare", why)
        // A wash day after the trip changes nothing.
        assertEquals(7, Planner.quantity(socks, 6, 9).first)
    }

    // ---- Building a trip ----

    @Test fun tripPullsListsBlocksConditionsAndActivities() {
        val t = trip("weekend", conds = setOf(Cond.WET, Cond.COLD, Cond.DOG), acts = setOf("Hill walking"))
        val lines = Planner.build(s, t, newId = id)
        val names = lines.map { it.name }
        assertTrue("Always", "Phone" in names)
        assertTrue("list", "Socks" in names)
        assertTrue("block pulled in by the list", "Toothpaste" in names)
        assertTrue("Wet", "Waterproof jacket" in names)
        assertTrue("Cold", "Hat, scarf, gloves" in names)
        assertTrue("Dog condition adds the dog list", "Dog towels" in names)
        assertTrue("activity", "Walking poles" in names)
        assertFalse("Hot is off", "Suncream" in names)
        assertEquals("Added by Wet", lines.first { it.name == "Waterproof jacket" }.from)
        assertEquals("Dog", lines.first { it.name == "Food" }.person)
        assertEquals("socks are per night", 7, lines.first { it.name == "Socks" }.qty)
    }

    @Test fun eachPersonGetsTheirOwnPersonalThingsButSharedOnesOnce() {
        val t = trip("weekend", "kitchen", conds = setOf(Cond.DOG), people = listOf("Me", "Partner", "Dog"))
        val lines = Planner.build(s, t, newId = id)
        assertEquals(listOf("Me", "Partner"), lines.filter { it.name == "Socks" }.map { it.person })
        assertEquals(1, lines.count { it.name == "Slow cooker" })
        assertEquals("Shared", lines.first { it.name == "Slow cooker" }.person)
        assertEquals(1, lines.count { it.name == "Leads" })
    }

    @Test fun noThingAppearsTwice() {
        val dup = s.withList(s.list("winter")!!.copy(items = s.list("winter")!!.items + Item("x", "Socks", perNight = true)))
        val lines = Planner.build(dup, trip("weekend", "winter"), newId = id)
        assertEquals(1, lines.count { it.name == "Socks" })
    }

    @Test fun changingDatesOrListsKeepsTicksAndHandAddedThings() {
        var t = trip("weekend")
        t = t.copy(lines = Planner.build(s, t, newId = id))
        val socks = t.lines.first { it.name == "Socks" }
        t = Planner.tick(t, socks.id, 1000L)
        t = Planner.addLine(t, "Christmas presents", newId = id)
        val moved = t.copy(start = t.start + 2, stops = listOf(Stop("Irton", nights = 3)), listIds = listOf("weekend", "winter"))
        val rebuilt = Planner.build(s, moved, newId = id)
        val again = rebuilt.first { it.name == "Socks" }
        assertTrue(again.packed)
        assertEquals(socks.id, again.id)
        assertEquals(4, again.qty)
        assertTrue("Christmas presents" in rebuilt.map { it.name })
        assertTrue("Walking boots" in rebuilt.map { it.name })
    }

    @Test fun newMarksWhatIsntOnYourLastTrip() {
        val first = trip("weekend").let { it.copy(id = "old", start = today - 30, lines = Planner.build(s, it, newId = id)) }
        val store = s.withTrip(first)
        val t = trip("weekend", "kitchen")
        val lines = Planner.build(store, t, newId = id)
        assertFalse(lines.first { it.name == "Socks" }.isNew)
        assertTrue(lines.first { it.name == "Slow cooker" }.isNew)
        // With no earlier trip, nothing is "new".
        assertTrue(Planner.build(s, t, newId = id).none { it.isNew })
    }

    @Test fun packingViewsGroupByListBagRoomAndPerson() {
        val t = trip("weekend", conds = setOf(Cond.DOG), people = listOf("Me", "Dog")).let { it.copy(lines = Planner.build(s, it, newId = id)) }
        val list = Planner.groups(t, Planner.View.LIST)
        assertEquals("go items come first", "Go items", list.first().name)
        assertEquals(listOf("On me", "Day bag", "Main bag", "Car boot"), Planner.groups(t, Planner.View.BAG).map { it.name }.filter { it in Content.BAGS.map { b -> b.name } })
        assertEquals(listOf("Me", "Dog"), Planner.groups(t, Planner.View.PERSON).map { it.name }.take(2))
        assertTrue(Planner.groups(t, Planner.View.ROOM).any { it.name == "Bathroom" })
        val opt = list.first { g -> g.lines.any { it.optional } }
        assertTrue("optional things sit last", opt.lines.last().optional)
    }

    @Test fun bagWeightsAgainstLimits() {
        val t = Trip("w", "W", today, lines = listOf(
            Line("1", "Boots", qty = 1, bag = "Main bag", weightG = 1400),
            Line("2", "Socks", qty = 7, bag = "Main bag", weightG = 50),
            Line("3", "Book", qty = 1, bag = "Main bag", weightG = 999, optional = true),
        ))
        assertEquals(1750, Planner.weight(t, "Main bag"))
        assertEquals("1.8 kg of 23.0 kg", Planner.weightText(t, Bag("Main bag", 23_000)))
        assertEquals("1.8 kg of 1.0 kg: 0.8 kg over", Planner.weightText(t, Bag("Main bag", 1000)))
        assertTrue(Planner.over(t, Bag("Main bag", 1000)))
        assertEquals("no limit", Planner.weightText(t, Bag("Car boot")))
    }

    @Test fun doorCheckCoversGoItemsThenTheHouse() {
        val t = trip("weekend").let { it.copy(lines = Planner.build(s, it, newId = id)) }
        val steps = Planner.doorSteps(t, s.house)
        assertEquals(t.lines.count { it.go && !it.optional } + 6, steps.size)
        assertEquals("Front door: locked", steps.last().second)
        val done = t.copy(door = steps.associate { it.first to 1L })
        assertEquals(0, Planner.doorLeft(done, s.house))
    }

    @Test fun buyingSomethingPutsItInThePackingList() {
        var t = trip("weekend").copy(buy = listOf(BuyItem("b1", "Dog flea treatment", "Dog")))
        t = Planner.buy(t, "b1", newId = id)
        assertTrue(t.buy[0].bought)
        assertEquals("Dog", t.lines.single { it.name == "Dog flea treatment" }.person)
        t = Planner.buy(t, "b1", newId = id)
        assertTrue(t.lines.none { it.name == "Dog flea treatment" })
    }

    @Test fun tickingRemembersWherePackingStopped() {
        var t = trip("weekend").let { it.copy(lines = Planner.build(s, it, newId = id)) }
        val l = t.lines.first { it.name == "Socks" }
        t = Planner.tick(t, l.id, 5000L)
        assertEquals("Clothes", t.resumeGroup)
        assertEquals(5000L, t.lines.first { it.id == l.id }.packedAt)
        t = Planner.tick(t, l.id, 6000L)
        assertFalse(t.lines.first { it.id == l.id }.packed)
    }

    @Test fun countdownAndLeavingText() {
        val t = trip("weekend")
        assertEquals("Leaves tomorrow, 08:30", Format.leaves(t, today))
        assertEquals("11 hours to go", Format.countdown(t, today * 1440 + 21 * 60 + 30))
        assertNull(Format.countdown(t, (today - 5) * 1440))
        assertEquals("0.6 kg", Format.kg(600))
    }

    // ---- Jobs ----

    @Test fun jobsFollowConditionsAndTime() {
        val t = trip("weekend", conds = setOf(Cond.DOG, Cond.DRIVING))
        val now = (today - 20) * 1440L
        val jobs = Jobs.forTrip(s, t, now)
        assertTrue(jobs.none { it.cond == Cond.ABROAD })
        assertTrue(jobs.any { it.text.startsWith("Book dog-friendly") })
        assertTrue(jobs.any { it.key == "sweep:Stafford" })
        assertEquals("job order is by time", jobs.sortedBy { it.dueAt }, jobs)
        val abroad = Jobs.forTrip(s, t.copy(conds = setOf(Cond.ABROAD)), now)
        assertTrue(abroad.any { it.text.startsWith("GHIC") })
        assertEquals("Night before", Jobs.whenText(JobRule("x", "", 1, 20 * 60)))
        assertEquals("4 weeks before", Jobs.whenText(JobRule("x", "", 28)))
        assertEquals("3 months before", Jobs.whenText(JobRule("x", "", 90)))
        assertEquals("When you book", Jobs.whenText(JobRule("x", "", JobRule.WHEN_YOU_BOOK)))
    }

    @Test fun jobStatesAndTicking() {
        var t = trip("weekend", conds = setOf(Cond.DOG))
        val nightBefore = (t.start - 1) * 1440 + 20 * 60
        val charge = Jobs.forTrip(s, t, nightBefore - 60).first { it.text.startsWith("Charge everything") }
        assertEquals(Jobs.State.TONIGHT, charge.state)
        assertEquals(Jobs.State.DUE, Jobs.forTrip(s, t, nightBefore + 1).first { it.key == charge.key }.state)
        t = Jobs.toggle(t, charge.key)
        assertEquals(Jobs.State.DONE, Jobs.forTrip(s, t, nightBefore + 1).first { it.key == charge.key }.state)
        val book = Jobs.forTrip(s, t, nightBefore).first { it.text.startsWith("Book dog") }
        assertEquals(Jobs.State.MISSED, book.state)
    }

    @Test fun stillToPackNudge() {
        var t = trip("weekend").let { it.copy(lines = Planner.build(s, it, newId = id)) }
        assertEquals((t.start - 2) * 1440 + 19 * 60, Jobs.nudgeAt(t))
        assertTrue(Jobs.nudgeText(t)!!.contains("still to pack for Lakes at Christmas"))
        t.lines.filterNot { it.optional }.forEach { t = Planner.tick(t, it.id, 1) }
        assertNull(Jobs.nudgeText(t))
    }

    // ---- Lists that learn ----

    private fun reviewed(store: Store, unused: Set<String>, wished: List<String>, name: String = "Trip"): Store {
        var t = trip("weekend").copy(id = name, name = name)
        t = t.copy(lines = Planner.build(store, t, newId = id).map { it.copy(packed = !it.optional || it.name == "Smart trousers", used = it.name !in unused) })
        return Evolve.review(store.withTrip(t), name, wished)
    }

    @Test fun unusedThreeTimesSuggestsOptional() {
        var st = s
        repeat(2) { st = reviewed(st, setOf("Jumpers"), emptyList(), "T$it") }
        assertTrue(Evolve.suggestions(st, "weekend").none { it.name == "Jumpers" })
        st = reviewed(st, setOf("Jumpers"), emptyList(), "T3")
        val sug = Evolve.suggestions(st, "weekend").single { it.name == "Jumpers" }
        assertEquals(Evolve.Kind.OPTIONAL, sug.kind)
        assertEquals("Not used on the last 3 trips.", sug.why)
        st = Evolve.accept(st, sug, today)
        val l = st.list("weekend")!!
        assertTrue(l.items.first { it.name == "Jumpers" }.optional)
        assertEquals(2, l.version)
        assertTrue(l.history.first().text.startsWith("Jumpers made optional"))
        assertEquals(3, l.trips)
        // Going back to version 1 is a new version, so nothing is lost.
        st = Evolve.restore(st, "weekend", 1, today)
        assertFalse(st.list("weekend")!!.items.first { it.name == "Jumpers" }.optional)
        assertEquals(3, st.list("weekend")!!.version)
    }

    @Test fun wishesBecomeAddSuggestionsThatGoIntoTheList() {
        var st = reviewed(s, emptySet(), listOf("Head torch"), "Lakes")
        st = reviewed(st, emptySet(), listOf("Head torch", " "), "Peak District")
        val sug = Evolve.suggestions(st, "weekend").single { it.kind == Evolve.Kind.ADD }
        assertEquals("You wished you had it on 2 trips (Lakes, Peak District).", sug.why)
        st = Evolve.accept(st, sug, today, newId = id)
        assertTrue(st.list("weekend")!!.items.any { it.name == "Head torch" })
        assertTrue(Evolve.suggestions(st, "weekend").none { it.kind == Evolve.Kind.ADD })
    }

    @Test fun keepAsIsAndNotForMeStopSuggestions() {
        var st = s
        repeat(3) { st = reviewed(st, setOf("Jumpers", "Pyjamas"), listOf("DVDs"), "T$it") }
        val sugs = Evolve.suggestions(st, "weekend")
        st = Evolve.keep(st, sugs.first { it.name == "Jumpers" })
        st = Evolve.notForMe(st, "DVDs")
        val left = Evolve.suggestions(st, "weekend").map { it.name }
        assertFalse("Jumpers" in left)
        assertFalse("DVDs" in left)
        assertTrue("Pyjamas" in left)
    }

    @Test fun rarelyUsedOptionalThingsSuggestDropping() {
        val l = s.list("weekend")!!.copy(usage = mapOf("smart trousers" to "100000"))
        val sug = Evolve.suggestions(s.withList(l), "weekend").single { it.name == "Smart trousers" }
        assertEquals(Evolve.Kind.DROP, sug.kind)
        assertEquals("Used once in 6 trips.", sug.why)
        val st = Evolve.accept(s.withList(l), sug, today)
        assertTrue(st.list("weekend")!!.items.none { it.name == "Smart trousers" })
    }

    @Test fun reviewMarksTheTripDoneAndOnlyCountsPackedThings() {
        var t = trip("weekend")
        t = t.copy(lines = Planner.build(s, t, newId = id))
        val st = Evolve.review(s.withTrip(t), t.id, listOf("Spare dog lead"))
        assertTrue(st.trip(t.id)!!.reviewed)
        assertTrue("nothing was packed, so nothing is counted", st.list("weekend")!!.usage.isEmpty())
        assertEquals(Stage.DONE, Planner.stage(st.trip(t.id)!!, today))
    }

    // ---- Paste a list in ----

    @Test fun pastedTextBecomesItemsWithGroups() {
        val found = Paste.parse("Walking boots, waterproof jacket and trousers, 7 pairs socks, head torch, dog towels x2, slow cooker, tin opener")
        assertEquals(listOf("Walking boots", "Waterproof jacket", "Waterproof trousers", "Socks", "Head torch", "Dog towels", "Slow cooker", "Tin opener"), found.map { it.name })
        assertEquals(7, found.first { it.name == "Socks" }.qty)
        assertEquals(2, found.first { it.name == "Dog towels" }.qty)
        assertEquals("Foul weather", found.first { it.name == "Waterproof trousers" }.group)
        assertEquals("Clothes", found.first { it.name == "Socks" }.group)
        assertEquals("Dog", found.first { it.name == "Dog towels" }.group)
        assertEquals("Kitchen", found.first { it.name == "Slow cooker" }.group)
        assertEquals("Kit", found.first { it.name == "Head torch" }.group)
    }

    @Test fun pastedListsWithBulletsNumbersAndRepeats() {
        val found = Paste.parse("- Passport\n• Phone charger (2)\n3. Tea and coffee\n[ ] passport\n two jumpers\n\n:")
        assertEquals(listOf("Passport", "Phone charger", "Tea and coffee", "Jumpers"), found.map { it.name })
        assertEquals(2, found[1].qty)
        assertEquals(2, found[3].qty)
        assertEquals("Documents", found[0].group)
    }

    // ---- Repeat checklists ----

    @Test fun checklistTicksClearThemselvesAfterTheResetTime() {
        val hour = 3_600_000L
        var st = Checks.tick(s, "leave", "x1", 10 * hour)
        st = Checks.tick(st, "leave", "x2", 11 * hour)
        assertEquals(2, Checks.current(st, "leave", 12 * hour).ticks.size)
        assertEquals(0, Checks.current(st, "leave", 24 * hour).ticks.size)
        st = Checks.tick(st, "leave", "x1", 12 * hour)
        assertEquals(setOf("x2"), Checks.current(st, "leave", 12 * hour).ticks.keys)
        assertEquals(0, Checks.current(Checks.reset(st, "leave"), "leave", 12 * hour).ticks.size)
    }

    // ---- Backup and CSV ----

    @Test fun backupRoundTrips() {
        val t = trip("weekend").let { it.copy(lines = Planner.build(s, it, newId = id)) }
        val st = s.withTrip(t)
        assertEquals(st, Backup.decode(Backup.encode(st)))
        assertEquals("BlueLiner-Kit-backup-2024-10-04.json", Backup.fileName(20_000))
    }

    @Test fun badBackupsAreRefusedPlainly() {
        val e = runCatching { Backup.decode("{not json") }.exceptionOrNull()
        assertEquals("This file isn't a BlueLiner Kit backup, or it's damaged.", e?.message)
        val newer = Backup.encode(Store(version = 99))
        assertTrue(runCatching { Backup.decode(newer) }.exceptionOrNull()!!.message!!.contains("newer version"))
    }

    @Test fun csvRoundTripsKitLists() {
        val weird = s.list("weekend")!!.copy(items = listOf(Item("a", "Tea, \"proper\" bags", "Kitchen", qty = 2, weightG = 120, go = true)))
        val csv = Backup.listsCsv(listOf(weird, s.list("dog")!!))
        val back = Backup.readCsv(csv, id)
        assertEquals(listOf("Weekend away", "Dog"), back.keys.toList())
        val tea = back.getValue("Weekend away").single()
        assertEquals("Tea, \"proper\" bags", tea.name)
        assertEquals(2, tea.qty); assertEquals(120, tea.weightG); assertTrue(tea.go)
        assertEquals(s.list("dog")!!.items.map { it.name }, back.getValue("Dog").map { it.name })
    }

    @Test fun lighterPackFilesImport() {
        val csv = "Item Name,Category,desc,qty,weight,unit,url,price,worn,consumable\n" +
            "Tent,Shelter,,1,1.2,kg,,,,\nSocks,Clothing,,2,50,g,,,Worn,\nPeanuts,Food,,1,4,oz,,,,consumable\n"
        val back = Backup.readCsv(csv, id, defaultList = "Camping trip").getValue("Camping trip")
        assertEquals(1200, back[0].weightG)
        assertEquals("Shelter", back[0].group)
        assertEquals("On me", back[1].bag)
        assertEquals(113, back[2].weightG)
    }

    @Test fun csvWithoutAnItemColumnIsRefused() {
        assertEquals("No column called Item or Name was found.", runCatching { Backup.readCsv("a,b\n1,2", id) }.exceptionOrNull()?.message)
    }

    @Test fun tripTextIsReadableWithoutTheApp() {
        val t = trip("weekend").let { it.copy(lines = Planner.build(s, it, newId = id)) }
        val text = Backup.tripText(Planner.tick(t, t.lines.first { it.name == "Socks" }.id, 1))
        assertTrue(text.startsWith("Lakes at Christmas\n"))
        assertTrue(text.contains("Stafford, then Irton"))
        assertTrue(text.contains("[x] Socks x7"))
        assertTrue(text.contains("(if you want)"))
    }

    // ---- Reports and donations ----

    @Test fun reportReferencesAndFixes() {
        val r = Reports.newId(kotlin.random.Random(1))
        assertTrue(Reports.isId(r))
        val sent = listOf(SentReport(r, "Problem", 1, "x"))
        assertEquals("1.0.1", Reports.newlyFixed(sent, Reports.parseFixed(listOf("# c", "$r 1.0.1")))[0].fixedIn)
    }

    @Test fun donationPromptIsRare() {
        assertFalse(Donations.shouldPrompt(13, 0, false, false))
        assertTrue(Donations.shouldPrompt(14, 0, false, false))
        assertFalse(Donations.shouldPrompt(30, 14, false, false))
        assertFalse(Donations.shouldPrompt(99, 0, false, true))
    }

    @Test fun forecastUsesTheTownOrPostcodeWhenGiven() {
        assertEquals("Irton", Stop("Irton").forecastFor)
        assertEquals("CA19 1TA", Stop("the cottage", place = " CA19 1TA ").forecastFor)
        assertEquals("", Stop(" ").forecastFor)
        // Old backups without a place still load.
        assertEquals("", Backup.decode(Backup.encode(Store(trips = listOf(Trip("t", "T", 1, stops = listOf(Stop("A"))))))).trips[0].stops[0].place)
    }

    // ---- Home emergency supplies ----

    private fun qty(l: KitList, tid: String) = l.items.firstOrNull { it.tid == tid }?.qty

    @Test fun emergencyAmountsScaleWithLengthAndHousehold() {
        var n = 0
        val three = Emergency.newList(Emergency.Setup(3, people = 2)) { "x${++n}" }
        assertEquals("3 litres per person per day", 18, qty(three, "water"))
        assertEquals(1, qty(three, "torch"))
        assertEquals(2, qty(three, "blankets"))
        assertNull("no baby, no baby things", qty(three, "nappies"))
        assertNull(qty(three, "petfood"))
        assertEquals(0, three.resetHours)
        assertEquals(Emergency.GROUPS.take(7).toSet(), three.items.map { it.group }.toSet())
        val week = Emergency.resize(three, Emergency.Setup(7, people = 2, babies = 1, pets = 1))
        assertEquals(42, qty(week, "water"))
        assertEquals("only used-up things grow", 2, qty(week, "blankets"))
        assertEquals(1, qty(week, "torch"))
        assertEquals(56, qty(week, "nappies"))
        assertEquals(14, qty(week, "petfood"))
        val weeks3 = Emergency.resize(week, Emergency.Setup(21, people = 1))
        assertEquals(63, qty(weeks3, "water"))
        assertEquals(7, qty(weeks3, "batteries"))
        assertNull(qty(weeks3, "nappies"))
    }

    @Test fun steppingUpKeepsTicksEditsAndAddedThings() {
        var n = 0
        var l = Emergency.newList(Emergency.Setup(3, people = 2)) { "x${++n}" }
        val water = l.items.first { it.tid == "water" }
        l = l.copy(items = l.items.map { if (it.tid == "torch") it.copy(name = "Head torch") else it } + Item("mine", "Camping stove"))
        l = Emergency.remove(l, l.items.first { it.tid == "radio" }.id)
        var st = s.withList(l)
        st = Checks.tick(st, Emergency.LIST_ID, water.id, 1000)
        val bigger = Emergency.resize(st.list(Emergency.LIST_ID)!!, Emergency.Setup(21, people = 2))
        st = st.withList(bigger)
        assertEquals("same item, so the tick stays", water.id, bigger.items.first { it.tid == "water" }.id)
        assertTrue(water.id in Checks.current(st, Emergency.LIST_ID, 10L * 24 * 3_600_000).ticks)
        assertEquals(126, qty(bigger, "water"))
        assertEquals("Head torch", bigger.items.first { it.tid == "torch" }.name)
        assertTrue(bigger.items.any { it.name == "Camping stove" })
        assertNull("taken off stays off", qty(bigger, "radio"))
        assertEquals(21, bigger.emergency!!.days)
    }

    @Test fun onlyThreeDaysIsCreditedToBeReady() {
        assertTrue(Emergency.credit(3).contains("Be Ready"))
        assertTrue(Emergency.credit(3).contains("not connected to the government"))
        listOf(7, 21).forEach { d ->
            val c = Emergency.credit(d)
            assertTrue(c.contains("BlueLiner Kit's own"))
            assertTrue(c.contains("not government advice"))
        }
        assertEquals("27 litres", Emergency.amountText(Item("a", "Water", qty = 27, unit = "litres")))
        assertTrue(Content.starter().list(Emergency.LIST_ID) != null)
    }

    @Test fun threeDayListMatchesTheBeReadyChecklist() {
        val l = Emergency.newList(Emergency.Setup(3, people = 1, babies = 1, pets = 1)) { Ids.new() }
        val names = l.items.joinToString("\n") { it.name }
        // Every line of the Be Ready checklist (Oct 2026) has a line in the list.
        listOf("Bottled drinking water", "cooking and washing", "tinned meat, fish or vegetables, dried fruit, nuts",
            "Hand sanitiser", "Wet wipes", "bathroom products", "Torch", "batteries", "sleeping bag", "Warm clothing",
            "FM radio (battery or wind-up)", "Power bank, charged", "coins and notes) and bank cards", "Copies of ID",
            "medication and doses", "First aid", "Essential medication and medical supplies", "Baby formula", "ready-to-feed",
            "Nappies", "Baby wipes", "Pet food", "Bottled water for pets").forEach { assertTrue(it, names.contains(it)) }
        assertEquals(9, qty(l, "water"))
        val extras = l.items.filter { Emergency.isExtra(it) }.map { it.tid }.toSet()
        assertEquals(setOf("opener", "cables", "painkillers", "binbags", "petkit"), extras)
    }

    @Test fun oldWordingIsUpdatedButUserRenamesAreKept() {
        val old = Emergency.newList(Emergency.Setup(3, people = 1)) { Ids.new() }
        val l = old.copy(items = old.items.map {
            when (it.tid) { "cash" -> it.copy(name = "Cash in small notes"); "torch" -> it.copy(name = "Head torch"); else -> it }
        })
        val r = Emergency.resize(l, Emergency.Setup(3, people = 1))
        assertEquals("Cash (a mix of coins and notes) and bank cards", r.items.first { it.tid == "cash" }.name)
        assertEquals("Head torch", r.items.first { it.tid == "torch" }.name)
    }

    // ---- Feature tips (trial rules M16 to M21) ----

    @Test fun atMostOneTipADayAndEachOnTwoDaysAtMost() {
        var st = Tips.State()
        assertTrue(Tips.canShow(st, Tips.PASTE, 100))
        st = Tips.shown(st, Tips.PASTE, 100)
        assertTrue("the same tip can stay up that day", Tips.canShow(st, Tips.PASTE, 100))
        assertFalse("a second tip waits for another day", Tips.canShow(st, Tips.ONE_AT_A_TIME, 100))
        assertTrue(Tips.canShow(st, Tips.ONE_AT_A_TIME, 101))
        st = Tips.shown(st, Tips.PASTE, 102)
        assertFalse("shown on two days already", Tips.canShow(st, Tips.PASTE, 103))
    }

    @Test fun neverAgainOnceUsedOrClosedAndNeverMidJobOrWithDonation() {
        val st = Tips.State()
        assertFalse(Tips.canShow(Tips.close(st, Tips.PASTE), Tips.PASTE, 5))
        assertFalse(Tips.canShow(Tips.use(st, Tips.PASTE), Tips.PASTE, 5))
        assertFalse(Tips.canShow(st, Tips.PASTE, 5, midJob = true))
        assertFalse(Tips.canShow(st, Tips.PASTE, 5, donationThisVisit = true))
        assertFalse("Show tips switch off", Tips.canShow(st.copy(on = false), Tips.PASTE, 5))
    }

    @Test fun tipsAppearOnlyAfterAClearSign() {
        assertFalse(Tips.wantsPaste(2)); assertTrue(Tips.wantsPaste(3))
        assertFalse(Tips.wantsOneAtATime(1, false)); assertTrue(Tips.wantsOneAtATime(2, false)); assertFalse(Tips.wantsOneAtATime(5, true))
        val t = trip("weekend")
        val built = t.copy(lines = Planner.build(s, t))
        val twoBags = built.lines.map { it.bag }.filter { it.isNotBlank() }.distinct().size >= 2
        assertEquals(twoBags, Tips.wantsPackByBag(built, "LIST"))
        assertFalse(Tips.wantsPackByBag(built, "BAG"))
        assertEquals(Tips.FEATURES.size, Tips.FEATURES.map { it.id }.toSet().size)
        assertTrue(Tips.usedFeatures(s, Tips.State(), stepByStep = true, packView = "BAG", backedUp = false).containsAll(setOf(Tips.ONE_AT_A_TIME, Tips.PACK_BY_BAG)))
    }

    // ---- Second review, 28 Dec 2026: faults found by reading the code ----

    @Test fun changingATripKeepsWhatWasChangedByHand() {
        var t = trip("weekend")
        t = t.copy(lines = Planner.build(s, t, newId = id))
        val socks = t.lines.first { it.name == "Socks" }
        val phone = t.lines.first { it.name == "Phone" }
        val jumper = t.lines.first { it.from == "Weekend away" && it.id != socks.id }
        // Rename the socks, take 3, put them in another bag, and tick them. Then take the jumper off this trip.
        t = Planner.editLine(t, socks.id, "Walking socks", 3, "Day bag", "Me")
        t = Planner.tick(t, socks.id, 1000L)
        t = Planner.tick(t, phone.id, 1000L)
        t = Planner.removeLine(t, jumper.id)
        val changed = t.copy(start = t.start + 2, stops = listOf(Stop("Irton", nights = 3)))
        val rebuilt = Planner.build(s, changed, newId = id)
        val again = rebuilt.first { it.id == socks.id }
        assertEquals("Walking socks", again.name)
        assertEquals(3, again.qty)
        assertEquals("Day bag", again.bag)
        assertTrue("the tick survives a rename", again.packed)
        assertFalse("the old name does not come back as a second line", rebuilt.any { it.name == "Socks" })
        assertFalse("a thing taken off this trip stays off", rebuilt.any { it.name == jumper.name })
        assertTrue(rebuilt.first { it.id == phone.id }.packed)
        // An untouched per-night line still follows the new number of nights.
        val untouched = rebuilt.firstOrNull { it.qtyWhy.startsWith("3 nights") }
        assertNotNull(untouched)
    }

    @Test fun changingATripKeepsAMoveToAnotherPersonAndTheReturnTicks() {
        var t = trip("weekend", people = listOf("Me", "Partner"))
        t = t.copy(lines = Planner.build(s, t, newId = id))
        val mine = t.lines.first { it.name == "Socks" && it.person == "Me" }
        t = Planner.editLine(t, mine.id, mine.name, mine.qty, mine.bag, "Shared")
        t = Planner.tick(t, mine.id, 1000L)
        t = t.copy(lines = t.lines.map { if (it.id == mine.id) it.copy(back = true, used = false) else it })
        val rebuilt = Planner.build(s, t.copy(start = t.start + 1), newId = id)
        val again = rebuilt.first { it.id == mine.id }
        assertEquals("Shared", again.person)
        assertTrue(again.packed && again.back && !again.used)
        assertEquals("no second copy for Me", 2, rebuilt.count { it.name == "Socks" })
    }

    @Test fun tripsMadeBeforeThisVersionStillKeepTheirTicks() {
        var t = trip("weekend")
        // Lines as an older version saved them: no src and nothing marked as changed by hand.
        t = t.copy(lines = Planner.build(s, t, newId = id).map { it.copy(src = "", mine = "") })
        val socks = t.lines.first { it.name == "Socks" }
        t = Planner.tick(t, socks.id, 1000L)
        val rebuilt = Planner.build(s, t.copy(start = t.start + 3), newId = id)
        assertTrue(rebuilt.first { it.name == "Socks" }.packed)
        assertEquals(socks.id, rebuilt.first { it.name == "Socks" }.id)
        assertEquals(t.lines.size, rebuilt.size)
    }

    @Test fun aFileThatIsNotAKitBackupIsRefused() {
        val msg = "This file isn't a BlueLiner Kit backup, or it's damaged."
        // Each of these used to read as an empty Kit, and restoring it would have replaced every list with nothing.
        for (text in listOf("{}", "{\"version\":1}", "{\"habits\":[],\"version\":1}", "[]", "\"hello\"", "{\"lists\":{},\"version\":1}")) {
            assertEquals(text, msg, runCatching { Backup.decode(text) }.exceptionOrNull()?.message)
        }
        // A backup with no lists left in it is still a backup.
        assertEquals(0, Backup.decode(Backup.encode(Store(lists = emptyList()))).lists.size)
    }

    @Test fun backupsFromBeforeThisVersionStillOpen() {
        // A 0.1.4 backup has none of the fields added since (src, mine, removed).
        val old = """{"version":1,"lists":[{"id":"a","name":"Old list","items":[{"id":"i1","name":"Torch"}]}],"always":[],
            "trips":[{"id":"t","name":"Old trip","start":20000,"lines":[{"id":"l1","name":"Torch","packed":true,"person":"Me"}]}]}"""
        val st = Backup.decode(old)
        assertEquals("Old list", st.lists.single().name)
        assertTrue(st.trips.single().lines.single().packed)
        assertEquals(emptySet<String>(), st.trips.single().removed)
    }

    @Test fun aHalfPlannedTripCanBeKeptAndReadBack() {
        val t = trip("weekend", conds = setOf(Cond.WET), people = listOf("Me", "Partner"), wash = 3)
        assertEquals(t, Backup.decodeDraft(Backup.encodeDraft(t)))
        assertNull(Backup.decodeDraft(null))
        assertNull(Backup.decodeDraft(""))
        assertNull(Backup.decodeDraft("{broken"))
    }

    @Test fun sizesInPastedNamesAreNotCounts() {
        val found = Paste.parse("3 season sleeping bag\n65 L rucksack\n2 man tent\n50 ml sun cream\n3 pin plug\nTwo way radio\n2 in 1 shampoo\n3 torches\n2 x maps")
        assertEquals(listOf("3 season sleeping bag", "65 L rucksack", "2 man tent", "50 ml sun cream", "3 pin plug", "Two way radio", "2 in 1 shampoo", "Torches", "Maps"), found.map { it.name })
        assertEquals(listOf(1, 1, 1, 1, 1, 1, 1, 3, 2), found.map { it.qty })
    }

    @Test fun homeShowsTheNextTripNotOneThatIsOver() {
        val over = Trip("old", "Lakes", today - 8, stops = listOf(Stop("Irton", nights = 6)), created = 1)
        val next = Trip("new", "Weekend", today + 1, stops = listOf(Stop("York", nights = 2)), created = 2)
        val later = Trip("later", "Summer", today + 100, stops = listOf(Stop("Skye", nights = 7)), created = 3)
        // Home from one trip two days ago and not reviewed yet, leaving on another tomorrow.
        val st = Store(trips = listOf(over, later, next))
        assertEquals("new", Planner.current(st, today)?.id)
        assertEquals(listOf("old"), Planner.toReview(st, today).map { it.id })
        // Nothing coming: the finished trip keeps the card for two weeks, then goes.
        assertEquals("old", Planner.current(Store(trips = listOf(over)), today)?.id)
        assertEquals(emptyList<Trip>(), Planner.toReview(Store(trips = listOf(over)), today))
        assertNull(Planner.current(Store(trips = listOf(over)), today + 20))
        // A trip under way beats one still to come, and a reviewed trip never shows.
        val away = Trip("away", "Now", today - 1, stops = listOf(Stop("Bath", nights = 3)), created = 4)
        assertEquals("away", Planner.current(Store(trips = listOf(next, away, over.copy(reviewed = true))), today)?.id)
        assertEquals(emptyList<Trip>(), Planner.toReview(Store(trips = listOf(next, away, over.copy(reviewed = true))), today))
    }

    @Test fun moveUpAndDownStaysInsideTheGroupYouCanSee() {
        val items = listOf(Item("a", "Socks", "Clothes"), Item("b", "Torch", "Kit"), Item("c", "Jumper", "Clothes"), Item("d", "Map", "Kit"))
        // Under group headings, Jumper sits just below Socks, so "Move up" must swap those two.
        assertEquals(listOf("c", "b", "a", "d"), Evolve.move(items, "c", -1, grouped = true).map { it.id })
        assertEquals(listOf("a", "d", "c", "b"), Evolve.move(items, "b", 1, grouped = true).map { it.id })
        // Already first or last in its group: nothing changes.
        assertEquals(items, Evolve.move(items, "a", -1, grouped = true))
        assertEquals(items, Evolve.move(items, "d", 1, grouped = true))
        // A checklist has no headings, so it moves one place.
        assertEquals(listOf("a", "c", "b", "d"), Evolve.move(items, "c", -1, grouped = false).map { it.id })
        assertEquals(items, Evolve.move(items, "zz", 1, grouped = false))
    }
}
