package kit.core

/**
 * What ships in the app: starter lists, building blocks, condition and activity blocks, repeat checklists,
 * before-you-go jobs, house checks and the leave-behind sweep. All of it can be changed by the user.
 * Sources for the jobs are shown in the app; abroad rules last checked 19 Dec 2026.
 */
object Content {
    val BAGS = listOf(Bag("On me"), Bag("Day bag", 10_000), Bag("Main bag", 23_000), Bag("Car boot"))

    val ROOMS = listOf("Bedroom", "Bathroom", "Kitchen", "Utility room", "Hall cupboard", "Garage", "Hall")

    val ACTIVITIES = listOf("Hill walking", "Pub dinner", "Swimming", "Gym", "Beach", "Work", "Wedding", "Camping")

    /** Worded as the state you want, so a tick means "I saw it like this" (Degani and Wiener 1990). */
    val HOUSE = listOf(
        "Heating: frost setting", "Lights: on timers", "Windows and back door: locked",
        "Fridge: cleared", "Alarm: set", "Front door: locked",
    )

    /** What people most often leave behind at a stop (Confused.com survey, May 2026). */
    val SWEEP = listOf(
        "Chargers and cables" to "Check every socket",
        "Clothes" to "Wardrobe, drawers, back of the door, bathroom hook",
        "Sunglasses and glasses" to "Bedside tables",
        "Toiletries" to "Shower and sink",
        "Dog bed, bowls and toys" to "",
        "Hidden places" to "Room safe, fridge, under the bed, back of the door",
        "Phone, wallet, keys, ID cards" to "Go items",
    )

    private var n = 0
    private fun j(text: String, days: Int, minute: Int = 9 * 60, cond: Cond? = null, source: String = "Your list") =
        JobRule("job${++n}", text, days, minute, cond, source)

    val JOBS: List<JobRule> = listOf(
        j("Travel insurance. Declare medical conditions", JobRule.WHEN_YOU_BOOK, cond = Cond.ABROAD, source = "GOV.UK foreign travel checklist"),
        j("Passport check: under 10 years old on arrival, 3 months left after you leave (EU)", JobRule.WHEN_YOU_BOOK, cond = Cond.ABROAD, source = "Which?, from EU rules"),
        j("Renew the passport if it fails the check. Allow up to 3 weeks", 90, cond = Cond.ABROAD, source = "HM Passport Office"),
        j("Vaccinations and rules for taking medicines abroad", 56, cond = Cond.ABROAD, source = "GOV.UK, NHS"),
        j("GHIC: free on the NHS website only. Arrives in up to 15 working days", 28, cond = Cond.ABROAD, source = "NHS"),
        j("Driving abroad: IDP if needed, insurance for every country, UK sticker", 28, cond = Cond.ABROAD, source = "GOV.UK driving abroad"),
        j("Book dog-friendly rooms and parking", 28, cond = Cond.DOG),
        j("Car check: oil, tyres, screenwash. Breakdown cover in date", 14, cond = Cond.DRIVING, source = "Driving"),
        j("Arrange a neighbour for post and bins", 14),
        j("Check in online and download boarding passes", 1, 12 * 60, cond = Cond.FLYING),
        j("Charge everything. Go items by the door. Bins out if collection falls while away", 1, 20 * 60),
    )

    private var m = 0
    private fun i(name: String, group: String, bag: String = "", room: String = "", qty: Int = 1, perNight: Boolean = false, spare: Int = 0, go: Boolean = false, optional: Boolean = false, cue: String = "", weightG: Int = 0) =
        Item("i${++m}", name, group, qty, perNight, spare, bag, room, "", cue, go, optional, weightG)

    private fun list(id: String, name: String, kind: ListKind, items: List<Item>, addedBy: String = "", person: String = "", blocks: List<String> = emptyList(), order: Int = 0) =
        KitList(id, name, kind, items, blocks, addedBy, person, history = listOf(Change(1, 0, "Ready-made list from BlueLiner Kit")), order = order)

    private val always = listOf(
        i("Phone", "Go items", "On me", "Hall", go = true, cue = "By the door the night before", weightG = 200),
        i("Wallet and bank cards", "Go items", "On me", "Hall", go = true, weightG = 150),
        i("Car and house keys", "Go items", "On me", "Hall", go = true, weightG = 100),
        i("Medicines", "Go items", "Day bag", "Bathroom", go = true, cue = "Bag hung on the front door", weightG = 150),
        i("Glasses", "Go items", "On me", "Bedroom", go = true, weightG = 50),
        i("Toothbrush", "Wash kit", "Main bag", "Bathroom", weightG = 30),
        i("Underwear", "Clothes", "Main bag", "Bedroom", perNight = true, spare = 1, weightG = 60),
        i("Power bank", "Chargers and power", "Day bag", "Hall", weightG = 250),
    )

    private val lists: List<KitList> by lazy {
        listOf(
            list("weekend", "Weekend away", ListKind.PACKING, listOf(
                i("Socks", "Clothes", "Main bag", "Bedroom", perNight = true, spare = 1, weightG = 50),
                i("T-shirts", "Clothes", "Main bag", "Bedroom", perNight = true, spare = 1, weightG = 150),
                i("Jumpers", "Clothes", "Main bag", "Bedroom", qty = 2, weightG = 500),
                i("Trousers", "Clothes", "Main bag", "Bedroom", qty = 2, weightG = 500),
                i("Comfy house clothes", "Clothes", "Main bag", "Bedroom", weightG = 600),
                i("Pyjamas", "Clothes", "Main bag", "Bedroom", weightG = 300),
                i("Smart trousers", "Clothes", "Main bag", "Bedroom", optional = true, weightG = 450),
                i("Book or e-reader", "Other", "Day bag", "Bedroom", optional = true, weightG = 250),
            ), blocks = listOf("wash", "power"), order = 0),
            list("winter", "Winter walking", ListKind.PACKING, listOf(
                i("Walking boots", "Outdoors", "Car boot", "Hall cupboard", weightG = 1400),
                i("Walking socks", "Outdoors", "Main bag", "Bedroom", qty = 3, weightG = 80),
                i("Fleece", "Outdoors", "Day bag", "Hall cupboard", weightG = 400),
                i("Map and compass", "Outdoors", "Day bag", "Hall cupboard", weightG = 150),
                i("Flask", "Outdoors", "Day bag", "Kitchen", weightG = 400),
                i("Head torch", "Outdoors", "Day bag", "Hall cupboard", weightG = 100),
                i("First aid kit", "Outdoors", "Day bag", "Hall cupboard", weightG = 300),
                i("Rucksack", "Outdoors", "Car boot", "Hall cupboard", weightG = 1200),
            ), order = 1),
            list("dog", "Dog", ListKind.PACKING, listOf(
                i("Food", "Dog", "Car boot", "Utility room", weightG = 2000),
                i("Bowls", "Dog", "Car boot", "Utility room", qty = 2, weightG = 300),
                i("Leads", "Dog", "Car boot", "Hall", qty = 2, weightG = 150),
                i("Bed and blanket", "Dog", "Car boot", "Utility room", weightG = 1500),
                i("Poo bags and treats", "Dog", "Day bag", "Hall", weightG = 200),
                i("Dog towels", "Dog", "Car boot", "Utility room", qty = 2, weightG = 400),
                i("Vaccination record", "Dog", "Day bag", "Hall", optional = true, weightG = 20),
            ), person = "Dog", order = 2),
            list("kitchen", "Self-catering kitchen", ListKind.PACKING, listOf(
                i("Slow cooker", "Kitchen", "Car boot", "Kitchen", weightG = 3000),
                i("Sharp knife", "Kitchen", "Car boot", "Kitchen", weightG = 150),
                i("Tin opener and peeler", "Kitchen", "Car boot", "Kitchen", weightG = 150),
                i("Tea, coffee, sugar", "Kitchen", "Car boot", "Kitchen", weightG = 600),
                i("Washing-up liquid and cloth", "Kitchen", "Car boot", "Kitchen", weightG = 400),
                i("Tea towels", "Kitchen", "Car boot", "Kitchen", qty = 2, weightG = 150),
            ), person = "Shared", order = 3),
            list("fly", "Flying hand luggage", ListKind.PACKING, listOf(
                i("Liquids bag (100 ml each)", "Hand luggage", "Day bag", "Bathroom", weightG = 400),
                i("Headphones", "Hand luggage", "Day bag", "Bedroom", weightG = 200),
                i("Travel adaptor", "Hand luggage", "Day bag", "Hall", weightG = 150),
                i("Empty water bottle", "Hand luggage", "Day bag", "Kitchen", weightG = 150),
                i("Neck pillow", "Hand luggage", "Day bag", "Bedroom", optional = true, weightG = 300),
            ), order = 4),
            // Building blocks: dropped into other lists.
            list("wash", "Wash kit", ListKind.BLOCK, listOf(
                i("Toothpaste", "Wash kit", "Main bag", "Bathroom", weightG = 100),
                i("Deodorant", "Wash kit", "Main bag", "Bathroom", weightG = 150),
                i("Shampoo", "Wash kit", "Main bag", "Bathroom", weightG = 250),
                i("Razor", "Wash kit", "Main bag", "Bathroom", weightG = 100),
                i("Hairbrush", "Wash kit", "Main bag", "Bathroom", weightG = 100),
            )),
            list("power", "Chargers and power", ListKind.BLOCK, listOf(
                i("Phone charger", "Chargers and power", "Main bag", "Bedroom", weightG = 100),
                i("Watch charger", "Chargers and power", "Main bag", "Bedroom", optional = true, weightG = 50),
                i("Long cable", "Chargers and power", "Main bag", "Bedroom", weightG = 80),
            )),
            // Condition blocks: switched on in the trip plan.
            list("c-wet", "Wet weather", ListKind.BLOCK, listOf(
                i("Waterproof jacket", "Foul weather", "Day bag", "Hall cupboard", weightG = 500),
                i("Waterproof trousers", "Foul weather", "Day bag", "Hall cupboard", weightG = 350),
                i("Bags for wet and muddy things", "Foul weather", "Car boot", "Utility room", weightG = 50),
                i("Umbrella", "Foul weather", "Car boot", "Hall", optional = true, weightG = 350),
            ), addedBy = Cond.WET.label),
            list("c-cold", "Cold weather", ListKind.BLOCK, listOf(
                i("Hat, scarf, gloves", "Foul weather", "Day bag", "Hall cupboard", weightG = 300),
                i("Thermal top", "Clothes", "Main bag", "Bedroom", weightG = 200),
            ), addedBy = Cond.COLD.label),
            list("c-hot", "Hot weather", ListKind.BLOCK, listOf(
                i("Suncream", "Sun", "Main bag", "Bathroom", weightG = 250),
                i("Sunglasses", "Sun", "On me", "Bedroom", weightG = 50),
                i("Sun hat", "Sun", "Day bag", "Hall cupboard", weightG = 100),
            ), addedBy = Cond.HOT.label),
            list("c-driving", "Car", ListKind.BLOCK, listOf(
                i("Spare litre of oil", "Car", "Car boot", "Garage", weightG = 1000),
                i("Ice scraper and de-icer", "Car", "Car boot", "Garage", weightG = 400),
                i("Phone holder and car charger", "Car", "Car boot", "Garage", weightG = 150),
            ), addedBy = Cond.DRIVING.label),
            list("c-abroad", "Abroad", ListKind.BLOCK, listOf(
                i("Passport", "Documents", "On me", "Hall", go = true, weightG = 50),
                i("GHIC card", "Documents", "On me", "Hall", weightG = 10),
                i("Travel insurance details", "Documents", "Day bag", "Hall", weightG = 10),
                i("Euros or other currency", "Documents", "On me", "Hall", weightG = 20),
            ), addedBy = Cond.ABROAD.label),
            list("c-flying", "Flying", ListKind.BLOCK, listOf(
                i("Boarding passes", "Documents", "On me", "Hall", go = true, weightG = 10),
                i("Luggage scales", "Other", "Main bag", "Hall cupboard", optional = true, weightG = 150),
            ), addedBy = Cond.FLYING.label),
            // Activity blocks: picked in "What you'll be doing".
            list("a-walk", "Hill walking", ListKind.BLOCK, listOf(
                i("Walking poles", "Outdoors", "Car boot", "Hall cupboard", weightG = 500),
                i("Gaiters", "Outdoors", "Day bag", "Hall cupboard", optional = true, weightG = 250),
            ), addedBy = "Hill walking"),
            list("a-pub", "Pub dinner", ListKind.BLOCK, listOf(
                i("Smart-casual outfit", "Clothes", "Main bag", "Bedroom", weightG = 800),
            ), addedBy = "Pub dinner"),
            list("a-swim", "Swimming", ListKind.BLOCK, listOf(
                i("Swimming costume", "Swim", "Main bag", "Bedroom", weightG = 150),
                i("Swim towel", "Swim", "Main bag", "Bathroom", weightG = 400),
                i("Goggles", "Swim", "Main bag", "Bathroom", optional = true, weightG = 50),
            ), addedBy = "Swimming"),
            list("a-gym", "Gym", ListKind.BLOCK, listOf(
                i("Gym kit", "Gym", "Main bag", "Bedroom", qty = 2, weightG = 400),
                i("Trainers", "Gym", "Main bag", "Hall", weightG = 700),
            ), addedBy = "Gym"),
            list("a-beach", "Beach", ListKind.BLOCK, listOf(
                i("Beach towel", "Beach", "Car boot", "Bathroom", weightG = 500),
                i("Windbreak", "Beach", "Car boot", "Garage", optional = true, weightG = 2000),
            ), addedBy = "Beach"),
            list("a-work", "Work", ListKind.BLOCK, listOf(
                i("Laptop and charger", "Work", "Day bag", "Hall", weightG = 1800),
                i("Work pass", "Work", "On me", "Hall", go = true, weightG = 10),
            ), addedBy = "Work"),
            list("a-wedding", "Wedding", ListKind.BLOCK, listOf(
                i("Wedding outfit", "Wedding", "Main bag", "Bedroom", weightG = 1200),
                i("Smart shoes", "Wedding", "Main bag", "Hall", weightG = 900),
                i("Card and gift", "Wedding", "Day bag", "Hall", go = true, weightG = 200),
            ), addedBy = "Wedding"),
            list("a-camp", "Camping", ListKind.BLOCK, listOf(
                i("Tent", "Camping", "Car boot", "Garage", weightG = 4000),
                i("Sleeping bag", "Camping", "Car boot", "Garage", weightG = 1500),
                i("Sleeping mat", "Camping", "Car boot", "Garage", weightG = 800),
                i("Stove and gas", "Camping", "Car boot", "Garage", weightG = 1200),
            ), addedBy = "Camping"),
            // Repeat checklists.
            list("leave", "Leaving the house", ListKind.CHECKLIST, listOf(
                i("Hob and oven off", ""), i("Taps off", ""), i("Back door locked", ""), i("Windows shut", ""),
                i("Heating set", ""), i("Lights off or on timer", ""), i("Phone, wallet, keys", ""),
                i("Dog water down", ""), i("Front door locked", ""),
            ), order = 10),
            list("car", "Car before a long drive", ListKind.CHECKLIST, listOf(
                i("Oil level", ""), i("Tyre pressures", ""), i("Tyre tread and damage", ""), i("Screenwash", ""),
                i("Lights and indicators", ""), i("Fuel or charge", ""), i("Breakdown cover number in phone", ""), i("Spare wheel or repair kit", ""),
            ), order = 11),
        )
    }

    /** The first-run data: ready-made lists to change, the Always list and nothing else. */
    fun starter(): Store = Store(lists = lists + Emergency.newList(newId = { "e${++m}" }), always = always)
}
