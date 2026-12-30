package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Angling
import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.Digging
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.Hand
import io.github.abecedapo.tabiji.rules.Intent
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Move
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Stroke
import io.github.abecedapo.tabiji.rules.Tracking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class WorldTest {
    private val content = Content.load()
    private val world = World(content)
    private val noon = Moment(20_000L * Moment.DAY + Moment.DAY / 4 + 1)
    private fun at(part: DayPart, day: Long = 20_000) = Moment(day * Moment.DAY + part.ordinal * (Moment.DAY / 4) + 1)

    private fun hero(style: Style = Style.BLADE, name: String = "Ana") = world.create(name, Look(), style, Difficulty.NORMAL, Reading.NEW).hero

    /** Someone who knows nothing and tries everything. */
    private val milestones = (1..8).map { "lesson.h$it" } + "chapter.hiragana" + (1..8).map { "lesson.k$it" } + "chapter.katakana" + (1..6).map { "lesson.g$it" } + "chapter.being" +
        listOf("p" to 4, "a" to 6, "v" to 7, "o" to 5, "c" to 5).zip(listOf("particles", "adjectives", "verbs", "places", "clauses")).flatMap { (l, c) -> (1..l.second).map { "lesson.${l.first}$it" } + "chapter.$c" } +
        (1..5).map { "lesson.e$it" } + "chapter.polite" + (6..10).map { "lesson.e$it" } + "chapter.questions" + (11..17).map { "lesson.e$it" } + "chapter.joining" +
        (18..22).map { "lesson.e$it" } + "chapter.doing" + (23..27).map { "lesson.e$it" } + "chapter.conditions" + (28..32).map { "lesson.e$it" } + "chapter.wishes" + (33..38).map { "lesson.e$it" } + "chapter.giving" + (1..12).map { "story.r$it" }

    /** One cast, with a hand that is right most of the time. */
    private fun fish(hero: Hero, now: Moment, random: Random): Hero {
        val spot = content.place(hero.place).spots.random(random).id
        val bait = (world.baits(hero).map { it.id } + CRUMBS).random(random)
        val (after, cast) = world.cast(hero, spot, bait, now, random) ?: return hero
        var line = cast.hooked()
        while (!line.over) line = Angling.answer(line, if (random.nextInt(8) == 0) Hand.entries.random(random) else Angling.best(line))
        return if (line.end == LineEnd.LANDED) world.landed(after.hero, cast, if (random.nextInt(5) == 0) Landing.RELEASE else Landing.KEEP, now).hero else world.missed(after.hero).hero
    }

    /** One walk, in which every second pair of plants is told apart. */
    private fun gather(hero: Hero, now: Moment, random: Random): Hero {
        var (result, walk) = world.walk(hero, now, random)
        while (!walk.over) {
            walk = world.approach(walk, walk.offers.random(random), random)
            if (walk.rightFirst != null) world.tell(result.hero, walk, random.nextBoolean(), now, random).let { result = it.result; walk = it.walk }
            if (walk.at == null) continue
            val before = walk
            world.pick(result.hero, walk, random.nextInt(4) == 0 || world.harvest(result.hero, walk.at!!, now).first == 0, now, random).let { result = it.result; walk = it.walk }
            if (walk == before) break
        }
        return result.hero
    }

    private fun build(hero: Hero, random: Random): Hero {
        var h = hero
        if (h.work == null) content.recipes.values.flatMap { r -> r.choose.ifEmpty { listOf(null) }.map { r to it } }.filter { (r, m) -> r.at == world.station(h) && world.knows(h, r) && world.enough(h, r, m) }.randomOrNull(random)?.let { (r, m) -> h = world.lay(h, r.id, m, random).hero }
        while (h.work != null) h = world.work(h, random.nextInt(3) == 0, noon).result.hero
        return h
    }

    /** One of the activities that came with the hill, if this place has any. */
    private fun outing(hero: Hero, now: Moment, random: Random, n: Int): Hero {
        val place = content.place(hero.place)
        if (world.canBrew(hero) && random.nextBoolean()) {
            var h = hero
            if (h.brew == null) world.brews().filter { world.enough(h, it, null) }.randomOrNull(random)?.let { h = world.steep(h, it.id, random).hero }
            if (random.nextInt(4) == 0) h = world.tell(h)
            while (h.brew != null) h = world.ladle(h, world.brew(h.brew!!).let { if (random.nextInt(8) == 0) Ladle.entries.random(random) else it.right(it.now!!) }, now).result.hero
            return h
        }
        if (world.canDig(hero)) place.veins.filter { it.skill <= hero.skill(Skill.MINING) }.random(random).let { v ->
            world.dig(hero, v.id, now, random)?.let { (r, first) ->
                var h = r.hero
                var shaft = first
                while (!shaft.over) if (shaft.firm <= shaft.worst && random.nextInt(3) > 0) {
                    if (h.count(WOOD) > 2) world.stroke(h, shaft, Stroke.PROP).let { h = it.first.hero; shaft = it.second } else shaft = Digging.leave(shaft)
                } else world.stroke(h, shaft, if (random.nextInt(5) == 0) Stroke.TAP else Stroke.SWING).let { h = it.first.hero; shaft = it.second }
                return world.surface(h, shaft, now).hero
            }
        }
        if (random.nextBoolean()) world.runs(hero).randomOrNull(random)?.let { id ->
            val end = if (random.nextInt(3) == 0) DelveEnd.entries.random(random) else DelveEnd.CLEARED
            return world.afterDelve(hero, id, "d$n", end, List(random.nextInt(3, 16)) { Loot.entries.random(random) }, 7, 0, now, random).hero
        }
        world.follow(hero, now, random)?.let { (r, trail) ->
            var s = world.approach(r.hero, trail, random.nextInt(4) > 0 == trail.freshFirst)
            while (!s.over) s = Tracking.move(s, if (s.near && random.nextInt(3) == 0) Move.LOOK else Tracking.best(s))
            return world.home(r.hero, trail.quarry, s, now).hero
        }
        if (world.canCook(hero)) {
            var h = hero
            if (h.pot == null) content.dishes.values.flatMap { d -> d.choose.map { d to it } }.filter { (d, m) -> world.enough(h, d, m) }.randomOrNull(random)?.let { (d, m) -> h = world.put(h, d.id, m, random).hero }
            while (h.pot != null) h = world.cook(h, Cooking.best(world.pot(h.pot!!)), noon).result.hero
            return h
        }
        if (place.id == "market") world.orders(now).fold(hero) { h, o -> world.deliver(h, o.id, now).hero }.let { if (it != hero) return it }
        return hero
    }

    /** Whatever there is to do in the valley. */
    private fun valley(hero: Hero, now: Moment, random: Random): Hero {
        var h = hero
        world.offers(h).randomOrNull(random)?.let { return world.donate(h, it).hero }
        world.shy(h, now)?.let { pet ->
            val food = world.treats(h, pet).randomOrNull(random) ?: return h
            val (r, first) = world.lure(h, pet.id, food, now, random) ?: return h
            var t = first
            while (!t.over) t = t.answer(if (random.nextInt(6) == 0) Patience.entries.random(random) else t.mood!!.right)
            return world.befriend(r.hero, pet.id, t, now).hero
        }
        if (world.atHome(h)) when (random.nextInt(7)) {
            0, 1 -> world.plans(h).filter { world.canAdd(h, it) }.randomOrNull(random)?.let { h = world.add(h, it.id).hero }
            2 -> for (i in 0 until BEDS) h = world.harvest(h, i, now).hero.let { if (world.beds(it)[i] == null) world.plant(it, i, it.bag.keys.filter { c -> c in content.crops }.randomOrNull(random) ?: return@let it, now).hero else it }
            3 -> h = world.bathe(h, now).hero
            4 -> h.bag.keys.filter { content.item(it).kind == Kind.KEEPSAKE }.randomOrNull(random)?.let { h = world.show(h, it).hero }
            5 -> h.bag.keys.random(random).let { h = world.stow(h, it, 1).hero }
            else -> h.chest.keys.randomOrNull(random)?.let { h = world.fetch(h, it, 1).hero }
        }
        h.pets.keys.randomOrNull(random)?.let { id ->
            h = when (random.nextInt(4)) {
                0 -> world.treats(h, content.pets.getValue(id)).randomOrNull(random)?.let { world.feed(h, id, it, now).hero } ?: h
                1 -> world.train(h, id, now).hero
                2 -> world.open(h, id).firstOrNull()?.let { l -> world.teach(h, id, l, content.pets.getValue(id).learns[Raising.CHOICES.indexOf(l)].random(random).id) } ?: h
                else -> world.lead(h, id.takeIf { random.nextBoolean() }, now)
            }
        }
        return h
    }

    /** Where people have said that something is to be had. */
    private val told = mapOf("fire.gifts" to listOf("lanterns", "kettle", "ashgate"), "names.ask" to listOf("harbour", "forum", "temple", "kettle"), "names.star" to listOf("ashfield", "ashgate"), "names.make" to listOf("ashgate", "ashfield", "crater"), "lantern.make" to listOf("beach", "home", "lanterns"))

    private inner class Wanderer(var hero: Hero, val random: Random) {
        var talking: Talking? = null
        var fights = 0

        fun move(now: Moment, fight: Boolean = true) {
            talking?.let { t ->
                val view = world.view(hero, t, now)
                assertTrue("${t.talk} says nothing", view.say.isNotBlank() && '{' !in view.say)
                assertTrue("${t.talk} has no reply for ${hero.done}", view.replies.isNotEmpty())
                val a = world.answer(hero, t, view.replies[random.nextInt(view.replies.size)].index, now)
                hero = a.result.hero
                talking = a.next
                return
            }
            // Whoever tries everything also has to tidy up now and then.
            if (world.space(hero) < 8) world.beings(hero, now).firstOrNull { it.sells.isNotEmpty() }?.let { b -> hero.bag.keys.filter { content.item(it).quality != null || content.item(it).kind == Kind.FISH }.randomOrNull(random)?.let { hero = world.sell(hero, it, b.id, now).hero } }
            hero = world.digest(hero, now)
            // Trade goods go to whoever has none of them.
            world.beings(hero, now).firstOrNull { it.sells.isNotEmpty() }?.let { b -> hero.bag.keys.firstOrNull { content.item(it).kind == Kind.GOODS && it !in b.sells }?.takeIf { random.nextInt(4) == 0 }?.let { hero = world.sell(hero, it, b.id, now).hero }
                b.sells.filter { content.item(it).kind == Kind.GOODS }.randomOrNull(random)?.takeIf { random.nextInt(20) == 0 }?.let { hero = world.buy(hero, it, b.id).hero } }
            when (random.nextInt(16)) {
                14, 15 -> hero = valley(hero, now, random)
                11, 12 -> hero = outing(hero, now, random, fights++)
                13 -> if (random.nextInt(6) == 0 && world.loadout(hero).skills.isNotEmpty()) hero = world.spoken(hero).hero
                    else hero.bag.keys.filter { content.item(it).kind == Kind.MEAL }.randomOrNull(random)?.let { hero = world.eat(world.digest(hero, now), it, now).hero }
                        .let { hero.bag.keys.filter { content.item(it).kind == Kind.DRAUGHT }.randomOrNull(random)?.let { hero = world.drink(hero, it, now).hero } }
                8 -> if (world.canFish(hero)) hero = fish(hero, now, random) else if (world.canGather(hero)) hero = gather(hero, now, random)
                9 -> if (random.nextBoolean() && world.canGather(hero)) hero = gather(hero, now, random) else world.master(hero)?.let { hero = world.afterMaster(hero, it, "m${fights++}", random.nextBoolean(), now).hero }
                10 -> {
                    hero.bag.keys.filter { content.item(it).parts.isNotEmpty() }.randomOrNull(random)?.let { hero = world.clean(hero, it).hero }
                    if (world.canBuild(hero)) hero = build(hero, random)
                }
                // The world has become large, so every third time somebody looks at the list of tasks first.
                0 -> world.paths(hero).filter { it.open }.let { p -> hero = world.travel(hero, world.quests(hero).mapNotNull { it.current }.flatMap { told[it.id] ?: listOfNotNull(it.place) }.filter { it in world.reachable(hero) }.randomOrNull(random)?.takeIf { random.nextInt(3) == 0 }
                    // And now and then a look at the map, because a place that is new may lie at the other end of it.
                    ?: world.reachable(hero).randomOrNull(random)?.takeIf { random.nextInt(4) == 0 } ?: p[random.nextInt(p.size)].place.id).hero; world.encounter(hero, now, random)?.let { (h, t) -> hero = h; talking = t } }
                1 -> hero = world.search(hero, now, random).hero
                2 -> world.foe(hero)?.let { if (fight) hero = world.afterFight(hero, it, "f${fights++}", Outcome.WON, 0, now, random).hero }
                3 -> world.decision(hero)?.let { hero = world.choose(hero, it.id, it.choice!!.options[random.nextInt(2)].id, now).hero }
                4 -> world.puzzle(hero)?.let { hero = world.afterPuzzle(hero, it, "p${fights++}", random.nextInt(3), now).hero }
                5 -> if (random.nextInt(8) == 0) hero = world.studied(hero, listOf(milestones.first { it !in hero.learned || it == milestones.last() }), fresh = true).hero
                6 -> hero.bag.keys.toList().let { b -> if (b.isNotEmpty()) hero = world.wear(hero, b[random.nextInt(b.size)]).hero }
                else -> world.beings(hero, now).let { b -> if (b.isNotEmpty()) talking = world.begin(hero, b[random.nextInt(b.size)].id, now) }
            }
        }
    }

    @Test
    fun `someone who tries everything finishes every quest alone`() {
        val levels = mutableListOf<Int>()
        val all = mutableListOf<Int>()
        repeat(30) { n ->
            val random = Random(n)
            val w = Wanderer(hero(Style.entries[n % 4]), random)
            var steps = 0
            while (!w.hero.doneSteps.containsAll(content.steps.keys)) {
                if (++steps > 400_000) fail("stuck $n at ${w.hero.place} space ${world.space(w.hero)} star ${w.hero.count("iron.star")} holding ${w.hero.bag.keys.filter { content.item(it).kind == Kind.QUEST }} seen ${w.hero.seen.filter { "gift" in it || "pillow" in it }} with ${world.quests(w.hero).mapNotNull { it.current?.id }} missing ${content.steps.keys - w.hero.doneSteps} unlocked ${w.hero.unlocked} ${w.hero.learned.filter { it.startsWith("chapter") }} ${w.hero.skills} pot ${w.hero.pot} work ${w.hero.work}")
                w.move(Moment(noon.millis + steps * 60_000L))
            }
            levels += w.hero.level
            all += steps
            assertEquals(content.unlocks.map { it.id }.toSet(), w.hero.unlocked)
            assertFalse("a quest item was left over", w.hero.bag.keys.any { content.item(it).kind == Kind.QUEST })
            assertTrue(w.hero.bag.values.all { it > 0 } && w.hero.coins > 0)
            assertEquals(w.hero, Saves.read(Saves.write(w.hero)))
        }
        println("steps: $all"); println("levels at the end of everything: ${levels.min()} to ${levels.max()}, on average ${levels.average().toInt()}")
        assertTrue(levels.average() in 18.0..36.0)
    }

    /** The shared part of the server: a numbered list of steps, the votes and the gifts. */
    private class Table {
        val steps = mutableListOf<Pair<Int, String>>()
        val votes = mutableMapOf<Pair<Int, String>, String>()
        val gifts = mutableListOf<Triple<Int, Gift, Boolean>>()

        fun answer(seat: Int, r: Report, friend: Card): Letter {
            r.steps.forEach { s -> if (steps.none { it.second == s }) steps += seat to s }
            r.votes.forEach { (step, option) -> votes[seat to step] = option }
            return Letter(
                "duo", friend,
                steps.withIndex().filter { it.index + 1 > r.after }.map { SharedStep(it.index + 1, it.value.second, it.value.first == seat) },
                votes.filterKeys { it.first != seat }.map { FriendVote(it.key.second, it.value) },
            )
        }
    }

    @Test
    fun `a pair finishes every quest together, in any order and with a bad connection`() {
        var shared = 0
        repeat(8) { n ->
            val random = Random(n)
            val table = Table()
            val pair = listOf("Ana", "Bor").mapIndexed { i, name -> Wanderer(world.pair(hero(Style.entries[(n + i) % 4], name), "duo", "?"), random) }
            var steps = 0
            val all = content.steps.keys
            while (pair.any { !it.hero.doneSteps.containsAll(all) }) {
                if (++steps > 500_000) fail("stuck $n: ${pair.map { p -> p.hero.let { "${it.place} level ${it.level} coins ${it.coins} space ${world.space(it)} worn ${it.worn.values} star ${it.count("iron.star")} obsidian ${it.count("obsidian")} learned ${it.learned.size}" } }} ${pair.map { p -> world.quests(p.hero).mapNotNull { it.current?.id } }} votes ${pair.map { it.hero.votes }}")
                val now = Moment(noon.millis + steps * 30_000L)
                val seat = random.nextInt(2)
                val me = pair[seat]
                me.move(now)
                if (random.nextInt(4) == 0) me.hero.bag.keys.filter { content.item(it).tradable }.randomOrNull(random)?.let { item ->
                    val id = "g$n-$steps"
                    val after = world.send(me.hero, item, 1, "", id)
                    if (after.hero !== me.hero) {
                        me.hero = world.arrived(after.hero, id)
                        table.gifts += Triple(seat, Gift(id, item, 1, "", mine = false, taken = false), false)
                    }
                }
                // Opening the same gift twice, as after a lost answer, gives it once.
                if (random.nextInt(5) == 0) {
                    val waiting = world.waiting(me.hero, table.gifts.filter { it.first != seat }.map { it.second })
                    waiting.forEach { g -> repeat(2) { me.hero = world.unwrap(me.hero, g).hero } }
                    table.gifts.removeAll { g -> waiting.any { it.id == g.second.id } }
                }
                if (random.nextInt(3) == 0) {
                    val report = world.report(me.hero)
                    val letter = table.answer(seat, report, world.card(pair[1 - seat].hero))
                    // Sometimes the answer is lost, sometimes the hero has moved on before it arrives.
                    if (random.nextInt(4) > 0) {
                        if (random.nextBoolean()) me.move(now)
                        me.hero = world.absorb(me.hero, report, letter, now).hero
                    }
                }
            }
            val (a, b) = pair.map { it.hero }
            assertEquals("fight $n: one decision for both", a.choices, b.choices)
            shared += a.done.count { it.by == "Bor" } + b.done.count { it.by == "Ana" }
            assertTrue(a.done.map { it.step }.toSet().size == a.done.size && b.done.map { it.step }.toSet().size == b.done.size)
            assertFalse(pair.any { p -> p.hero.bag.keys.any { content.item(it).kind == Kind.QUEST } })
        }
        println("steps that one did for the other: $shared")
        assertTrue(shared > 300)
    }

    @Test
    fun `old steps stay private and new ones count for both`() {
        val a = hero().let { it.copy(done = it.done + Done("boar.elder") + Done("boar.smith")) }
        val paired = world.pair(a, "duo", "Bor")
        assertTrue(world.report(paired).steps.isEmpty())
        assertEquals(0, world.report(paired).after)
        val b = world.pair(hero(name = "Bor"), "duo", "Ana")
        val r = world.report(b)
        val after = world.absorb(b, r, Letter("duo", world.card(a), listOf(SharedStep(8, "parcel.umi", mine = false))), noon)
        assertEquals("Ana", after.hero.done.first { it.step == "parcel.umi" }.by)
        assertEquals("the parcel is gone as well", 0, after.hero.count("parcel"))
        assertEquals("both get the reward", 1, after.hero.count("trout.smoked"))
        assertTrue(News.Finished("parcel") in after.news)
        assertTrue("what the friend did is not sent back", world.report(after.hero).steps.isEmpty())
    }

    @Test
    fun `a friendship begins and ends with the server`() {
        val a = hero()
        val letter = Letter("one", Card("Bor"), listOf(SharedStep(1, "boar.elder", mine = false)))
        val r = world.report(a)
        val met = world.absorb(a, r, letter, noon).hero
        assertEquals(Bond("one", "Bor", 0), met.friend)
        assertFalse("steps wait for the next report", "boar.elder" in met.doneSteps)
        val next = world.absorb(met, world.report(met), letter, noon).hero
        assertTrue("boar.elder" in next.doneSteps)
        assertEquals(1, next.friend!!.cursor)
        assertNull(world.absorb(next, world.report(next), null, noon).hero.friend)
        assertEquals("a new friend starts from zero", Bond("two", "Cene", 0), world.absorb(next, world.report(next), Letter("two", Card("Cene")), noon).hero.friend)
    }

    @Test
    fun `a pair decides together, a missing friend does not block`() {
        val done = content.quests.getValue("boar").steps.takeWhile { it.id != "boar.choice" }.map { Done(it.id) }
        val a = world.pair(hero().let { it.copy(done = it.done + done, bag = it.bag + ("charm.broken" to 1)) }, "duo", "Bor")
        val mine = world.choose(a, "boar.choice", "promise", noon).hero
        assertNull("not decided yet", mine.choices["boar.choice"])
        val r = world.report(mine)
        fun answer(vote: String?, later: Long = 0) = world.absorb(
            mine, r, Letter("duo", Card("Bor"), votes = listOfNotNull(vote?.let { FriendVote("boar.choice", it) })), Moment(noon.millis + later),
        ).hero
        assertNull(answer(null).choices["boar.choice"])
        assertNull("they disagree", answer("clasp", World.PATIENCE * 3).choices["boar.choice"])
        assertEquals("promise", answer("promise").choices["boar.choice"])
        assertEquals(1, answer("promise").count("charm.forest"))
        assertEquals(0, answer("promise").count("charm.broken"))
        assertEquals("promise", answer(null, World.PATIENCE + 1).choices["boar.choice"])
        assertEquals("alone again, the own choice counts", "promise", world.part(mine).hero.choices["boar.choice"])
        val alone = world.choose(a.copy(friend = null), "boar.choice", "clasp", noon).hero
        assertEquals(1, alone.count("clasp.boarstone"))
    }

    @Test
    fun `equipment moves between bag and body without getting lost`() {
        var h = hero().copy(bag = mapOf("shield.round" to 1, "bow.hunting" to 1, "ring.sun" to 1, "charm.forest" to 1, "clasp.boarstone" to 1))
        fun total() = (h.bag.values.sum() + h.worn.size)
        val before = total()
        h = world.wear(h, "shield.round").hero
        assertEquals("shield.round", h.worn[Slot.SHIELD])
        h = world.wear(h, "bow.hunting").hero
        assertNull("a bow needs both hands", h.worn[Slot.SHIELD])
        h = world.wear(h, "shield.round").hero
        assertNull(h.worn[Slot.WEAPON])
        listOf("ring.sun", "charm.forest", "clasp.boarstone").forEach { h = world.wear(h, it).hero }
        assertEquals(setOf("clasp.boarstone", "charm.forest"), setOf(h.worn[Slot.TRINKET], h.worn[Slot.TRINKET_2]))
        assertEquals(before, total())
        h = world.takeOff(h, Slot.TRINKET).hero
        assertEquals(before, total())
        assertEquals(h, world.wear(h, "sword.militia").hero)
    }

    @Test
    fun `trade never makes money from nothing`() {
        for (charisma in 2..30) for (bond in 0..100 step 10) {
            val stalls = content.beings.values.filter { it.sells.isNotEmpty() }
            val h = hero().copy(attributes = mapOf(Attribute.CHARISMA to charisma), bonds = stalls.associate { it.id to bond })
            // At one stall nothing pays. Between two of them only trade goods do.
            for (to in stalls) for (from in stalls) from.sells.filter { from == to || content.item(it).kind != Kind.GOODS }.forEach { assertTrue("$it from ${from.id} to ${to.id}", world.sellPrice(h, it, to.id) < world.buyPrice(h, it, from.id) || content.item(it).value < 6) }
        }
        val poor = hero()
        assertEquals("nothing happens without coins", poor, world.buy(poor, "sword.militia", "mina").hero)
        val rich = world.buy(poor.copy(coins = 500), "sword.militia", "mina").hero
        assertEquals(1, rich.count("sword.militia"))
        assertEquals("Tetsu does not trade", rich, world.buy(rich, "sword.militia", "tetsu").hero)
        assertTrue(world.sell(rich, "sword.militia", "mina", noon).hero.coins < 500)
        val parcel = poor.copy(bag = mapOf("parcel" to 1))
        assertEquals(parcel, world.sell(parcel, "parcel", "mina", noon).hero)
        assertEquals(parcel, world.discard(parcel, "parcel").hero)
    }

    @Test
    fun `a reward is paid once, and the same fight pays less each time`() {
        val h = hero().let { it.copy(place = "clearing", done = it.done + content.quests.getValue("boar").steps.take(4).map { s -> Done(s.id) }) }
        val foe = world.foe(h)!!
        val won = world.afterFight(h, foe, "one", Outcome.WON, 2, noon, Random(1)).hero
        assertTrue("boar.fight" in won.doneSteps)
        assertEquals("used remedies are gone", 0, won.count("remedy"))
        assertEquals(won, world.afterFight(won, foe, "one", Outcome.WON, 0, noon, Random(1)).hero)
        val second = world.afterFight(won, foe, "two", Outcome.WON, 0, noon, Random(1)).hero
        val third = world.afterFight(second, foe, "three", Outcome.WON, 0, noon, Random(1)).hero
        assertEquals(30, second.xp - won.xp)
        assertEquals(21, third.xp - second.xp)
        assertEquals(60, world.afterFight(third, foe, "four", Outcome.WON, 0, Moment(noon.millis + Moment.DAY), Random(1)).hero.xp - third.xp)
        val lost = world.afterFight(h.copy(meal = "berries"), foe, "x", Outcome.LOST, 1, noon, Random(1)).hero
        assertFalse("boar.fight" in lost.doneSteps)
        assertNull(lost.meal)
    }

    private fun upTo(step: String) = content.quests.getValue("letters").steps.takeWhile { it.id != step }.map { Done(it.id) }

    @Test
    fun `learning finishes the steps that wait for it, even if it happened before`() {
        val school = hero().copy(place = "school")
        val begun = world.answer(school, Talking("shiro", "shiro.light"), 0, noon)
        assertTrue(begun.study && "letters.shiro" in begun.result.hero.doneSteps)
        assertEquals("letters.first", world.quests(begun.result.hero).last().current!!.id)
        val one = world.studied(begun.result.hero, listOf("lesson.h1"), fresh = true)
        assertEquals("letters.hiragana", world.quests(one.hero).last().current!!.id)
        assertEquals(World.LESSON_XP, one.hero.xp - begun.result.hero.xp)
        assertEquals("nothing is paid twice", one.hero, world.studied(one.hero, listOf("lesson.h1"), fresh = true).hero)

        // Somebody who knew hiragana before they ever met Shiro.
        val before = world.studied(school, listOf("lesson.h1", "chapter.hiragana"), fresh = false).hero
        assertEquals("knowledge from another hero pays nothing", school.xp, before.xp)
        assertEquals("letters.umi", world.quests(world.answer(before, Talking("shiro", "shiro.light"), 0, noon).result.hero).last().current!!.id)
    }

    @Test
    fun `a friend cannot learn for the other, but can take them along`() {
        val a = world.pair(hero().let { it.copy(done = it.done + Done("start.letters") + upTo("letters.umi"), learned = setOf("lesson.h1", "chapter.hiragana")) }, "duo", "Bor")
        val told = world.report(a.copy(done = a.done.map { it.copy(sent = false) })).steps
        assertTrue("letters.shiro" in told && "letters.hiragana" !in told)
        val b = world.pair(hero(name = "Bor"), "duo", "Ana")
        val letter = Letter("duo", world.card(a), listOf("start.letters", "letters.shiro", "letters.hiragana", "letters.umi").mapIndexed { i, s -> SharedStep(i + 1, s, mine = false) })
        val after = world.absorb(b, world.report(b), letter, noon).hero
        assertFalse("letters.hiragana" in after.doneSteps)
        assertEquals("letters.first", world.quests(after).last().current!!.id)
        val lake = world.travel(world.travel(after, "riverbank").hero, "lake").hero
        assertEquals("the friend borrowed the boat for both", "lake", lake.place)
        assertEquals("reeds", world.puzzle(lake)!!.id)
        val crossed = world.afterPuzzle(lake, world.puzzle(lake)!!, "c", 0, noon).hero
        assertTrue("letters.reeds" in crossed.doneSteps)
        assertEquals("the own lesson still waits", "letters.first", world.quests(crossed).last().current!!.id)
    }

    @Test
    fun `mistakes in a puzzle cost the coins and nothing else`() {
        val h = hero().let { it.copy(place = "lake", done = it.done + Done("start.letters") + upTo("letters.reeds")) }
        val p = world.puzzle(h)!!
        val clean = world.afterPuzzle(h, p, "a", 0, noon).hero
        val messy = world.afterPuzzle(h, p, "a", 4, noon).hero
        assertEquals(clean.xp, messy.xp)
        assertEquals(clean.doneSteps, messy.doneSteps)
        assertEquals(p.coins, clean.coins - messy.coins)
        assertEquals(clean, world.afterPuzzle(clean, p, "a", 0, noon).hero)
        assertTrue(world.afterPuzzle(clean, p, "b", 0, noon).hero.xp - clean.xp == p.xp / 2)
        assertNull(world.puzzle(hero().copy(place = "lake")))
    }

    @Test
    fun `small rewards for learning are paid once a day`() {
        val h = hero()
        val day = 20_816L
        val one = world.reviewed(h, day).hero
        assertEquals(World.REVIEW_XP, one.xp - h.xp)
        assertEquals(one, world.reviewed(one, day).hero)
        assertEquals(World.REVIEW_XP, world.reviewed(one, day + 1).hero.xp - one.xp)
        assertEquals(World.TIMER_XP, world.sat(one, day).hero.xp - one.xp)
        var helper = h
        repeat(6) { helper = world.helped(world.helped(helper, "x$it", day).hero, "x$it", day).hero }
        assertEquals("three a day, each once", 3 * World.HELP_XP, helper.xp - h.xp)
    }

    /** From the plan: learning gives at most about two fifths of all growth. */
    @Test
    fun `lessons do not outweigh the journey`() {
        val learning = milestones.sumOf { if (it.startsWith("chapter.")) World.CHAPTER_XP else World.LESSON_XP } + 21 * World.REVIEW_XP
        val journey = content.steps.values.sumOf { it.second.xp } + content.puzzles.values.sumOf { it.second.xp } + content.foes.values.sumOf { it.second.xp } * 3
        println("experience: $learning from learning, $journey from the journey")
        assertTrue(learning * 100 / (learning + journey) in 20..40)
    }

    @Test
    fun `every quest has a way for one`() {
        val h = hero().let { it.copy(done = it.done + Done("start.gift"), bag = mapOf("berries" to 2)) }
        assertTrue("your friend" !in world.task(h, content.steps.getValue("gift.send").second))
        assertTrue("your friend" in world.task(world.pair(h, "duo", "Bor"), content.steps.getValue("gift.send").second))
        val talk = world.begin(h, "haru", noon)!!
        content.quests.values.flatMap { it.steps }.forEach { s -> assertTrue("${s.id} needs a friend", "friend" !in world.task(h, s)) }
        assertEquals("the story comes first", "haru.first", talk.talk)
    }

    @Test
    fun `greetings follow the clock`() {
        val h = hero().copy(words = setOf("ohayou", "konnichiwa", "konbanwa"), done = listOf(Done("start.boar")) + content.quests.getValue("boar").steps.map { Done(it.id) })
        for ((part, right) in listOf(DayPart.MORNING to 0, DayPart.DAY to 1, DayPart.EVENING to 2, DayPart.NIGHT to 2)) {
            val now = at(part)
            assertEquals(part, now.part)
            val talk = world.begin(h, "haru", now)!!
            assertEquals("haru.greet", talk.talk)
            val good = world.answer(h, talk, right, now)
            assertEquals(3, world.bond(good.result.hero, "haru"))
            assertEquals("haru.light", good.next!!.talk)
            assertNotEquals("haru.greet", world.begin(good.result.hero, "haru", now)!!.talk)
            assertEquals(0, world.bond(world.answer(h, talk, (right + 1) % 3, now).result.hero, "haru"))
        }
    }

    @Test
    fun `the hidden place shows itself at night`() {
        val h = hero().copy(place = "trail", known = setOf("square", "edge", "trail"))
        assertFalse(world.paths(h).any { it.place.id == "hollow" })
        assertTrue("hollow" in world.search(h, at(DayPart.NIGHT), Random(4)).hero.known)
        val day = world.search(h, at(DayPart.DAY), Random(4)).hero
        assertFalse("once a day is enough", world.canSearch(day, at(DayPart.DAY)))
        assertTrue(world.canSearch(day, at(DayPart.DAY, 20_001)))
        assertFalse(world.canSearch(h.copy(place = "square"), noon))
    }

    @Test
    fun `gifts leave one bag and arrive in the other`() {
        val a = world.pair(hero(), "duo", "Bor")
        assertEquals("without a friend nothing leaves", hero(), world.send(hero(), "remedy", 1, "", "g").hero)
        assertEquals("not more than there is", a, world.send(a, "remedy", 3, "", "g").hero)
        val sent = world.send(a, "remedy", 2, "  for the boar ", "g1").hero
        assertEquals(0, sent.count("remedy"))
        assertEquals("for the boar", sent.outbox.single().note)
        assertEquals("an unsent gift returns when the friendship ends", 2, world.part(sent).hero.count("remedy"))
        assertFalse("no way back past a gift", world.mayRestore(sent, a))
        val gift = Gift("g1", "remedy", 2, "", mine = false, taken = false)
        val b = world.pair(hero(name = "Bor"), "duo", "Ana")
        assertEquals(4, world.unwrap(world.unwrap(b, gift).hero, gift).hero.count("remedy"))
        assertTrue(world.waiting(b, listOf(gift, gift.copy(id = "own", mine = true), gift.copy(id = "new", item = "from.a.newer.game"))).single() == gift)
    }

    @Test
    fun `levels follow the curve and give points`() {
        assertEquals(1, Levels.of(0)); assertEquals(1, Levels.of(99)); assertEquals(2, Levels.of(100)); assertEquals(3, Levels.of(383))
        assertEquals(Levels.MAX, Levels.of(Int.MAX_VALUE))
        val h = hero().copy(points = 1)
        val up = world.raise(h, Attribute.WISDOM).hero
        assertEquals(world.loadout(h).healing + 3, world.loadout(up).healing)
        assertEquals(up, world.raise(up, Attribute.WISDOM).hero)
    }

    private fun careful(s: FightState): Choice {
        val me = s.fighters[0]
        val i = s.intent
        return when {
            i is Intent.Heavy -> Choice.entries.first { it.braces == i.direction }
            Choice.POTION in Fight.choicesFor(s, 0) && me.hp <= 24 -> Choice.POTION
            i == Intent.Harden -> Choice.BREAK
            else -> Choice.ATTACK
        }
    }

    private fun rate(l: Loadout, pick: (FightState) -> Choice) = (1..2000).count {
        var s = Fight.start(it * 7919L, listOf(l))
        while (!s.over) s = Fight.resolve(s, mapOf(0 to pick(s))).state
        s.outcome == Outcome.WON
    } / 20

    @Test
    fun `the opening fight is fair for every style`() {
        for (style in Style.entries) {
            var h = hero(style).let { it.copy(xp = 100, bag = it.bag + ("remedy" to 3) + ("boots.trail" to 1)) }
            h = world.wear(h, "boots.trail").hero
            val good = rate(world.loadout(h), ::careful)
            val mash = rate(world.loadout(h)) { s -> if (Choice.ATTACK in Fight.choicesFor(s, 0)) Choice.ATTACK else Choice.GUARD }
            println("$style ${world.loadout(h)} careful=$good% mash=$mash%")
            assertTrue("$style careful $good", good in 78..98)
            assertTrue("$style mash $mash", mash <= good - 15)
        }
    }
}
