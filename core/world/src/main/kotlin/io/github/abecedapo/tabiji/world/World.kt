package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.rules.Trait
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** One game day lasts an hour. It comes from the clock alone, so friends share the same evening. */
data class Moment(val millis: Long) {
    val day: Long get() = millis.floorDiv(DAY)
    /** The day on the real calendar, for festivals. */
    val date: LocalDate get() = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val part: DayPart get() = DayPart.entries[(millis.mod(DAY) / (DAY / 4)).toInt()]

    companion object {
        const val DAY = 3_600_000L
    }
}

/** Something the player should hear about. */
sealed interface News {
    data class Got(val item: String, val count: Int) : News
    data class Gave(val item: String, val count: Int) : News
    data class Coins(val amount: Int) : News
    data class Experience(val amount: Int) : News
    data class Level(val level: Int) : News
    data class Started(val quest: String, val by: String?) : News
    data class Stepped(val step: String, val by: String?) : News
    data class Finished(val quest: String) : News
    data class Opened(val place: String) : News
    data class Learned(val word: String) : News
    data class Closer(val being: String) : News
    data class Unlocked(val activity: String) : News
    data class Better(val skill: Skill, val level: Int) : News

    /** An attribute grew because of what was learned. */
    data class Schooled(val attribute: Attribute, val value: Int) : News

    /** Something from the workbench is ready, or a fish entered the book. */
    data class First(val fish: String) : News
    data class Record(val fish: String, val size: Int) : News

    /** A room is ready, by whom if it was the friend. */
    data class Built(val room: String, val by: String?) : News
    data class Donated(val item: String, val by: String?) : News
    data class Tamed(val pet: String) : News
    data class Grown(val pet: String, val level: Int) : News

    /** A sentence, mostly why something did not work. */
    data class Said(val text: String) : News
}

data class Result(val hero: Hero, val news: List<News> = emptyList())

/** Where a conversation stands. [before] is said first, an answer to what the hero just said. */
data class Talking(val being: String, val talk: String, val before: String? = null)

data class ReplyView(val index: Int, val text: String?, val word: Word?, /** What the word means, unless that is the question. */ val meaning: String? = null)

data class TalkView(val being: Being, val before: String?, val say: String, val words: List<Word>, val replies: List<ReplyView>)

data class Answered(val result: Result, val next: Talking?, val shop: Boolean = false, val study: Boolean = false)

data class PathView(val place: Place, val known: Boolean, val open: Boolean)

data class StepView(val step: Step, val done: Done?, val current: Boolean)

data class QuestView(val quest: Quest, val steps: List<StepView>) {
    val finished: Boolean get() = steps.all { it.done != null }
    val current: Step? get() = steps.firstOrNull { it.current }?.step
}

/** A step as the server lists it. */
data class SharedStep(val seq: Int, val step: String, val mine: Boolean)

data class Gift(val id: String, val item: String, val count: Int, val note: String, val mine: Boolean, val taken: Boolean)

data class FriendVote(val step: String, val option: String)

/** A question about one sign, from one friend to the other. */
data class Help(val id: String, val card: String, /** This player asked. */ val mine: Boolean, val text: String? = null, val solved: Boolean = false)

/** Both learn at the same time. Below zero it has just ended. */
data class SharedTimer(val minutes: Int, val leftSeconds: Int, val mine: Boolean)

/** What one device tells the server about its hero. */
data class Report(val card: Card, val steps: List<String>, val votes: Map<String, String>, val after: Int)

/** What the server answers about the friendship [duo]. */
data class Letter(
    val duo: String,
    val friend: Card,
    val steps: List<SharedStep> = emptyList(),
    val votes: List<FriendVote> = emptyList(),
    /** Seconds since the friend's game last spoke to the server. */
    val idle: Int = 0,
    /** The friend is waiting at this fight or puzzle right now. */
    val callsTo: String? = null,
    val helps: List<Help> = emptyList(),
    val timer: SharedTimer? = null,
)

/** The rules of the world. What grows, swims and is built has its own files: Outdoors, Fishing, Workbench, Underground, Kitchen, Brewery, Hunting, Orders, House, Pets, Contests and Circle. Nothing in here remembers anything: a hero goes in, a changed hero comes out. */
class World(val content: Content) {

    // ---- Beginning

    fun create(name: String, look: Look, style: Style, difficulty: Difficulty, reading: Reading): Result {
        val info = content.styles.first { it.id == style }
        val hero = Hero(
            name = name.trim().take(NAME).ifEmpty { "Traveller" }, look = look, style = style, difficulty = difficulty, reading = reading,
            attributes = Attribute.entries.associateWith { Hero.BASE + info.raises.count { r -> r == it } },
            coins = 20,
            worn = mapOf(Slot.WEAPON to info.weapon),
            bag = mapOf(REMEDY to 2),
        )
        return change(hero) { start(content.story.first().id) }
    }

    /** A new haircut costs nothing, and neither do new clothes. */
    fun restyle(hero: Hero, look: Look): Result = if (look == hero.look) Result(hero) else change(hero) { here = here.copy(look = look) }

    // ---- Strength

    fun attribute(hero: Hero, attribute: Attribute): Int =
        (hero.attributes[attribute] ?: Hero.BASE) + (hero.schooled[attribute] ?: 0) + if (attribute == Attribute.PERCEPTION) bonus(hero).perception else 0

    /** Everything worn, the animal that comes along, and what a full shelf at home does for the heart. */
    fun bonus(hero: Hero): Bonus = hero.worn.values.fold(Bonus()) { sum, id -> sum + content.item(id).bonus } + petBonus(hero) + Bonus(health = 2 * hero.shelf.size)

    /** What the hero brings into a fight right now. */
    fun loadout(hero: Hero): Loadout {
        val b = bonus(hero)
        val by = hero.worn[Slot.WEAPON]?.let { content.item(it).by } ?: Attribute.STRENGTH
        val meal = (hero.meal?.let { content.item(it).bonus } ?: Bonus()) + (hero.draught?.let { content.item(it).bonus } ?: Bonus())
        return Loadout(
            health = 56 + 4 * hero.level + b.health + meal.health,
            attack = 10 + 2 * attribute(hero, by) + b.attack + meal.attack,
            defense = 14 + 2 * attribute(hero, Attribute.DEFENSE) + b.defense + meal.defense,
            critical = 6 + 2 * attribute(hero, Attribute.AGILITY) + b.critical + meal.critical,
            breaking = 100 + b.breaking + meal.breaking,
            healing = 22 + 3 * attribute(hero, Attribute.WISDOM) + b.healing + meal.healing,
            potions = minOf(2 + b.potions, hero.count(REMEDY)),
            taken = hero.difficulty.taken,
            traits = traits(hero).filterTo(LinkedHashSet()) { it.fights },
            skills = content.unlocks.filter { it.skill != null && can(hero, it.id) }.mapNotNullTo(LinkedHashSet()) { it.skill },
            focus = 1 + b.focus + meal.focus,
            signs = FIRST_KANJI in hero.learned,
        )
    }

    /** Everything that worn things can do beyond their numbers. */
    fun traits(hero: Hero): Set<Trait> = hero.worn.values.mapNotNullTo(LinkedHashSet()) { content.item(it).awake } + petTraits(hero) + setOfNotNull(hero.draught?.let { content.item(it).awake })

    /** The level of a skill with everything that helps right now. */
    fun hand(hero: Hero, skill: Skill): Int {
        val b = bonus(hero) + (hero.meal?.let { content.item(it).bonus } ?: Bonus())
        return hero.skill(skill) + when (skill) { Skill.FISHING -> b.fishing; Skill.GATHERING -> b.gathering; Skill.MINING -> b.mining; Skill.TRACKING -> b.tracking; else -> 0 }
    }

    fun card(hero: Hero) = Card(hero.name, hero.level, hero.place, hero.appearance, loadout(hero), pet = hero.pet?.let { id -> hero.pets[id]?.let { listOfNotNull(id, it.coat) } }.orEmpty())

    fun raise(hero: Hero, attribute: Attribute): Result =
        if (hero.points <= 0) Result(hero)
        else Result(hero.copy(points = hero.points - 1, attributes = hero.attributes + (attribute to (hero.attributes[attribute] ?: Hero.BASE) + 1)))

    // ---- Places

    fun paths(hero: Hero): List<PathView> = content.place(hero.place).paths
        .filter { !it.hidden || it.to in hero.known }
        .map { p -> PathView(content.place(p.to), p.to in hero.known, content.place(p.to).closed == null && open(hero, p)) }

    private fun open(hero: Hero, path: Path): Boolean = holds(hero, path.need, null) || path.also.any { holds(hero, it, null) }

    fun travel(hero: Hero, to: String): Result {
        if (paths(hero).none { it.place.id == to && it.open } && to !in reachable(hero)) return Result(hero)
        return change(hero) { go(to) }
    }

    /** What the calendar has in store today. */
    fun festival(now: Moment): Festival? = content.festivals.firstOrNull { it.holds(now.date) }

    /** Somebody on the way to the place where the hero is now. Not more than once in a game day, and by no means always. */
    fun encounter(hero: Hero, now: Moment, random: Random): Pair<Hero, Talking>? {
        if (hero.days["road"] == now.day || random.nextInt(100) >= ENCOUNTER) return null
        val region = content.place(hero.place).region
        val met = content.beings.values.filter { region in it.road && holds(hero, it.need, now) }.shuffled(random).firstNotNullOfOrNull { b -> begin(hero, b.id, now) } ?: return null
        return hero.copy(days = hero.days + ("road" to now.day)) to met
    }

    /** A friend shows the way, so the hero gets there whatever is still closed. */
    fun follow(hero: Hero, to: String): Result = if (hero.place == to) Result(hero) else change(hero) { here = here.copy(place = to); open(to) }

    fun learn(hero: Hero, word: String): Result = if (word !in content.words) Result(hero) else change(hero) { learn(word) }

    /** Every known place that can be walked to over known ground. */
    fun reachable(hero: Hero): Set<String> {
        val found = linkedSetOf(hero.place)
        val open = ArrayDeque(found)
        while (open.isNotEmpty()) {
            for (p in content.place(open.removeFirst()).paths) {
                if (p.to in hero.known && open(hero, p) && found.add(p.to)) open += p.to
            }
        }
        return found - hero.place
    }

    /** The next place on the shortest open way to [to], or null if no way leads there yet. */
    fun towards(hero: Hero, to: String): String? {
        val first = LinkedHashMap<String, String?>().apply { put(hero.place, null) }
        val open = ArrayDeque(listOf(hero.place))
        while (open.isNotEmpty()) {
            val at = open.removeFirst()
            if (at == to) return first[at]
            for (p in content.place(at).paths) {
                if ((p.hidden && p.to !in hero.known) || content.place(p.to).closed != null || !open(hero, p) || p.to in first) continue
                first[p.to] = first[at] ?: p.to
                open += p.to
            }
        }
        return null
    }

    fun beings(hero: Hero, now: Moment? = null): List<Being> = content.beingsAt(hero.place).filter { holds(hero, it.need, now) }

    fun canSearch(hero: Hero, now: Moment): Boolean =
        content.place(hero.place).finds.isNotEmpty() && hero.days["search.${hero.place}"] != now.day

    fun search(hero: Hero, now: Moment, random: Random): Result {
        val place = content.place(hero.place)
        if (!canSearch(hero, now)) return Result(hero)
        val sight = attribute(hero, Attribute.PERCEPTION)
        // A full bag brings nothing home, but it does not close anybody's eyes.
        if (space(hero) <= 0) return change(hero) {
            news += News.Said("Your bag is full. Sell or give something away first." + if (lives(hero)) " There is also a chest at home." else "")
            notice(place, now, sight, random)
        }
        val luck = attribute(hero, Attribute.LUCK)
        return change(hero) {
            here = here.copy(days = here.days + ("search.${place.id}" to now.day))
            val table = place.finds.filter { it.time.isEmpty() || now.part in it.time }
                .map { it to if (it.rare) it.weight * (2 + luck) / 4 else it.weight * 4 }
            val rolls = 1 + (if (random.nextInt(100) < 15 * sight) 1 else 0) + (if (random.nextInt(100) < 6 * sight) 1 else 0)
            repeat(rolls) { give(pick(table, random).item, 1) }
            if (random.nextInt(100) < sniffs(here)) {
                news += News.Said("${here.pets.getValue(here.pet!!).name} has found something as well.")
                give(pick(table, random).item, 1)
            }
            along(3)
            notice(place, now, sight, random)
        }
    }

    /** A place that is on no map. At the right hour nobody can miss it. */
    private fun Change.notice(place: Place, now: Moment, sight: Int, random: Random) {
        val h = place.hidden?.takeIf { it.place !in here.known } ?: return
        if (now.part == h.time || random.nextInt(100) < 8 * (sight - Hero.BASE)) {
            news += News.Said(h.text)
            open(h.place)
        }
    }

    private fun pick(table: List<Pair<Find, Int>>, random: Random): Find {
        var roll = random.nextInt(table.sumOf { it.second })
        return table.first { (_, weight) -> roll -= weight; roll < 0 }.first
    }

    // ---- People and things

    /** The conversation that this person or thing starts now. */
    fun begin(hero: Hero, being: String, now: Moment, before: String? = null): Talking? =
        content.beings.getValue(being).talks.firstOrNull { it.entry && !(it.once && it.id in hero.seen) && holds(hero, it.need, now, being) }
            ?.let { Talking(being, it.id, before) }

    private fun talk(at: Talking): Talk = content.beings.getValue(at.being).talks.first { it.id == at.talk }

    fun view(hero: Hero, at: Talking, now: Moment): TalkView {
        val being = content.beings.getValue(at.being)
        val talk = talk(at)
        val replies = if (talk.greeting) GREETINGS.mapIndexed { i, w -> ReplyView(i, null, content.words.getValue(w)) }
        else talk.replies.withIndex().filter { holds(hero, it.value.need, now, at.being) }
            .map { (i, r) -> ReplyView(i, r.text?.let { fill(it, hero, now) }, r.word?.let(content.words::getValue), r.word?.takeIf { !talk.test }?.let { content.words.getValue(it).meaning }) }
        // An answer that explains itself needs no second explanation below the talk.
        val told = replies.filter { it.meaning != null }.mapNotNull { it.word?.id }
        return TalkView(being, at.before, fill(talk.say, hero, now), talk.words.filter { it !in told }.map(content.words::getValue), replies)
    }

    private fun fill(text: String, hero: Hero, now: Moment) = text
        .replace("{you}", hero.name)
        .replace("{friend}", hero.friend?.name ?: "your friend")
        .replace("{greeting}", content.words.getValue(now.part.greeting).kana)

    fun answer(hero: Hero, at: Talking, index: Int, now: Moment): Answered {
        val talk = talk(at)
        if (talk.greeting) return greet(hero, at, index, now)
        val reply = talk.replies.getOrNull(index)?.takeIf { holds(hero, it.need, now, at.being) } ?: return Answered(Result(hero), null)
        val result = change(hero) {
            today = now
            talk.words.forEach(::learn)
            if (talk.once) here = here.copy(seen = here.seen + talk.id)
            apply(reply.effects, at.being)
        }
        return Answered(result, reply.to?.let { Talking(at.being, it) }, reply.shop, reply.study)
    }

    private fun greet(hero: Hero, at: Talking, index: Int, now: Moment): Answered {
        val right = now.part.greeting
        val word = content.words.getValue(right)
        val good = GREETINGS.getOrNull(index) == right
        val result = change(hero) {
            here = here.copy(days = here.days + ("greet.${at.being}" to now.day))
            if (good) {
                closer(at.being, 3)
                experience(4)
            }
        }
        val time = now.part.title.lowercase()
        val before = if (good) "${word.kana}! That is the one for the $time." else "Not at this hour. In the $time we say ${word.kana}."
        return Answered(result, begin(result.hero, at.being, now, before))
    }

    // ---- Bag

    fun space(hero: Hero): Int = SPACE - hero.bag.keys.count { content.item(it).kind != Kind.QUEST }

    fun wear(hero: Hero, id: String): Result {
        val item = content.item(id)
        val slot = item.slot
        if (slot == null || hero.count(id) == 0) return Result(hero)
        val target = if (slot == Slot.TRINKET && hero.worn[Slot.TRINKET] != null && hero.worn[Slot.TRINKET_2] == null) Slot.TRINKET_2 else slot
        return change(hero) {
            here.worn[target]?.let { bare(target) }
            // A bow or a staff needs both hands.
            if (item.twoHanded) bare(Slot.SHIELD)
            if (slot == Slot.SHIELD && here.worn[Slot.WEAPON]?.let { content.item(it).twoHanded } == true) bare(Slot.WEAPON)
            remove(id, 1)
            here = here.copy(worn = here.worn + (target to id))
        }
    }

    fun takeOff(hero: Hero, slot: Slot): Result = change(hero) { bare(slot) }

    /** What wearing [id] would change, as a loadout before and after. */
    fun compare(hero: Hero, id: String): Pair<Loadout, Loadout> = loadout(hero) to loadout(wear(hero, id).hero)

    fun eat(hero: Hero, id: String, now: Moment): Result {
        val item = content.item(id)
        if (item.kind != Kind.MEAL || hero.count(id) == 0 || hero.meal == id) return Result(hero)
        return change(hero) {
            remove(id, 1)
            here = here.copy(meal = id, mealUntil = now.millis + Moment.DAY)
            news += News.Said("That did you good. It lasts for an hour, or until your next fight.")
        }
    }

    /** Something from the kettle. It goes with a meal, but not with a second one of its kind. */
    fun drink(hero: Hero, id: String, now: Moment): Result {
        if (content.item(id).kind != Kind.DRAUGHT || hero.count(id) == 0 || hero.draught == id) return Result(hero)
        return change(hero) {
            remove(id, 1)
            here = here.copy(draught = id, draughtUntil = now.millis + Moment.DAY)
            news += News.Said("It tastes as strong as it smells. It lasts for an hour, or until your next fight.")
        }
    }

    /** A meal helps for one game day, and no longer than the next fight. The same goes for a draught. */
    fun digest(hero: Hero, now: Moment): Hero = hero
        .let { if (it.meal != null && it.mealUntil in 1..now.millis) it.copy(meal = null, mealUntil = 0) else it }
        .let { if (it.draught != null && it.draughtUntil in 1..now.millis) it.copy(draught = null, draughtUntil = 0) else it }
        .let { starve(it, now) }

    fun discard(hero: Hero, id: String): Result =
        if (content.item(id).kind == Kind.QUEST || hero.count(id) == 0) Result(hero)
        else change(hero) { remove(id, 1); news += News.Gave(id, 1) }

    // ---- Trade

    fun buyPrice(hero: Hero, id: String, from: String): Int =
        maxOf(1, content.item(id).let { if (it.kind == Kind.GOODS) it.value * 70 / 100 else it.value * (124 - 2 * attribute(hero, Attribute.CHARISMA) - bond(hero, from) / 5).coerceAtLeast(100) / 100 })

    /** In percent of its value: what a trade good brings in. Little where it comes from, and elsewhere the price moves from day to day. */
    private fun abroad(hero: Hero, item: Item, stall: Being, now: Moment?): Int {
        val charm = minOf(20, 2 * (attribute(hero, Attribute.CHARISMA) - Hero.BASE) + bond(hero, stall.id) / 10)
        return if (item.id in stall.sells) 40 else 100 + charm + if (now == null) 0 else Random(now.day * 31 + item.id.hashCode()).nextInt(-12, 31)
    }

    /** What a stall pays for one more. The more of a thing was sold, the less it is wanted, and used gear is worth half. */
    fun sellPrice(hero: Hero, id: String, to: String, more: Int = 0, now: Moment? = null): Int {
        val item = content.item(id)
        val stall = content.beings.getValue(to)
        val percent = if (item.kind == Kind.GOODS) abroad(hero, item, stall, now) else (46 + 2 * attribute(hero, Attribute.CHARISMA) + bond(hero, to) / 5).coerceAtMost(80) * (stall.wants[item.kind] ?: 100) / 100
        val wanted = maxOf(LEAST_WANTED, 100 - 4 * (glut(hero, id, now) + more))
        return maxOf(1, item.value * percent * wanted / 10_000 / if (item.kind == Kind.EQUIPMENT) 2 else 1)
    }

    /** How many pieces of this the stall still has. A few of them are gone with every day. */
    private fun glut(hero: Hero, id: String, now: Moment?): Int {
        val base = "sold.${id.substringBefore('_')}"
        val days = if (now == null) 0 else now.day - (hero.days[base] ?: now.day)
        return maxOf(0L, (hero.wins[base] ?: 0) - SOLD_A_DAY * maxOf(0, days)).toInt()
    }

    fun buy(hero: Hero, id: String, from: String): Result {
        val price = buyPrice(hero, id, from)
        return when {
            id !in content.beings.getValue(from).sells -> Result(hero)
            hero.coins < price -> Result(hero, listOf(News.Said("You need ${price - hero.coins} more coins.")))
            hero.count(id) == 0 && space(hero) <= 0 -> Result(hero, listOf(News.Said("Your bag is full.")))
            hero.count(id) >= STACK -> Result(hero, listOf(News.Said("You cannot carry more of these.")))
            else -> change(hero) { here = here.copy(coins = here.coins - price); give(id, 1) }
        }
    }

    fun sell(hero: Hero, id: String, to: String, now: Moment): Result {
        if (!content.item(id).tradable || hero.count(id) == 0) return Result(hero)
        val price = sellPrice(hero, id, to, now = now)
        val base = "sold.${id.substringBefore('_')}"
        return change(hero) {
            remove(id, 1)
            coins(price)
            here = here.copy(days = here.days + (base to now.day), wins = here.wins + (base to glut(hero, id, now) + 1))
            if (content.item(id).kind == Kind.GOODS && id !in content.beings.getValue(to).sells) deed("trade", id)
        }
    }

    fun bond(hero: Hero, being: String): Int = hero.bonds[being] ?: 0

    // ---- Fights

    /** The fight at this place, once the story has led there. */
    fun foe(hero: Hero): Foe? = content.place(hero.place).foe?.takeIf { it.step in hero.doneSteps || current(hero, it.step) }

    /** Running away. Only what was drunk is gone. */
    fun flee(hero: Hero, used: Int): Result = if (used <= 0) Result(hero) else change(hero) { remove(REMEDY, used) }

    /** [key] names the fight, so coming back to a finished one pays only once. */
    fun afterFight(hero: Hero, foe: Foe, key: String, outcome: Outcome, used: Int, now: Moment, random: Random): Result {
        val claim = "fight.$key"
        if (claim in hero.claimed || outcome == Outcome.ONGOING) return Result(hero)
        return change(hero) {
            claim(claim)
            here = here.copy(meal = null, mealUntil = 0, draught = null, draughtUntil = 0, foes = here.foes + (foe.id to (here.foes[foe.id] ?: 0) + if (outcome == Outcome.WON) 1 else 0))
            if (used > 0) remove(REMEDY, used)
            if (outcome != Outcome.WON) {
                experience(if (outcome == Outcome.ENEMY_LEFT) 15 else 10)
                return@change
            }
            along(5)
            val share = share(foe.id, now)
            experience(foe.xp * share / 100 * here.difficulty.xp / 100)
            if (random.nextInt(100) < share) give(foe.loot, if (share == 100) foe.pieces else 1)
            if (random.nextInt(100) < 5 * attribute(here, Attribute.LUCK) * share / 100) give(foe.loot, 1)
            if (foe.step !in here.doneSteps && content.steps.getValue(foe.step).first.id in here.started) finish(foe.step, null)
        }
    }

    // ---- Puzzles

    /** The puzzle at this place, once the story has led there. A friend who is further ahead opens it as well. */
    fun puzzle(hero: Hero): Puzzle? = content.place(hero.place).puzzle?.takeIf { it.step in hero.doneSteps || reached(hero, it.step) }

    /** Everything before [step] is done, apart from what the hero still has to learn. */
    private fun reached(hero: Hero, step: String): Boolean {
        val quest = content.steps.getValue(step).first
        return quest.id in hero.started && quest.steps.takeWhile { it.id != step }.all { it.id in hero.doneSteps || it.learned != null }
    }

    /** Mistakes cost the coins, never the way. [key] works as in [afterFight]. */
    fun afterPuzzle(hero: Hero, puzzle: Puzzle, key: String, slips: Int, now: Moment): Result {
        val claim = "fight.$key"
        if (claim in hero.claimed) return Result(hero)
        return change(hero) {
            claim(claim)
            val share = share(puzzle.id, now)
            experience(puzzle.xp * share / 100)
            if (slips == 0) coins(puzzle.coins * share / 100)
            if (puzzle.step !in here.doneSteps && content.steps.getValue(puzzle.step).first.id in here.started) finish(puzzle.step, null)
        }
    }

    // ---- Learning

    /** Notes what was learned. Only something [fresh] pays, not what is brought along from an earlier hero. */
    fun studied(hero: Hero, reached: Collection<String>, fresh: Boolean): Result {
        val new = reached.filter { it !in hero.learned }
        if (new.isEmpty()) return Result(hero)
        return change(hero) {
            here = here.copy(learned = here.learned + new)
            if (fresh) experience(new.sumOf { if (it.startsWith("chapter.")) CHAPTER_XP else if (it.startsWith("story.")) STORY_XP else LESSON_XP })
            catchUp()
        }
    }

    /** The first review of a [day] pays a little. Further ones are their own reward. */
    fun reviewed(hero: Hero, day: Long): Result = daily(hero, "review", day, 1, REVIEW_XP * quiet(hero))

    /** A study session that ran to its end. */
    fun sat(hero: Hero, day: Long): Result = daily(hero, "timer", day, 1, TIMER_XP * quiet(hero))

    /** A room for it at home makes learning count twice, wherever it happens. */
    private fun quiet(hero: Hero): Int = if ("study" in rooms(hero)) 2 else 1

    /** An explanation from one friend to the other worked. Both get something, up to three times a day. */
    fun helped(hero: Hero, id: String, day: Long): Result {
        if ("help.$id" in hero.claimed) return Result(hero)
        return daily(hero.copy(claimed = hero.claimed + "help.$id"), "help", day, 3, HELP_XP)
    }

    /** Something was remembered in the middle of something else. */
    fun recalled(hero: Hero): Result = change(hero) { experience(RECALL_XP) }

    /** A right answer in a fight that counts. */
    fun spoken(hero: Hero): Result = change(hero) { experience(ANSWER_XP); deed("say", "") }

    private fun daily(hero: Hero, what: String, day: Long, most: Int, xp: Int): Result {
        val before = if (hero.days["learn.$what"] == day) hero.wins["learn.$what"] ?: 0 else 0
        if (before >= most) return Result(hero)
        return change(hero) {
            here = here.copy(days = here.days + ("learn.$what" to day), wins = here.wins + ("learn.$what" to before + 1))
            experience(xp)
        }
    }

    // ---- Quests

    fun quests(hero: Hero): List<QuestView> = hero.started.map { id ->
        val quest = content.quests.getValue(id)
        val done = hero.done.associateBy { it.step }
        val current = quest.steps.firstOrNull { it.id !in done }?.id
        QuestView(quest, quest.steps.map { StepView(it, done[it.id], it.id == current) })
    }

    /** The steps to show on the way: the story first, then the oldest job. */
    fun next(hero: Hero): List<Step> = quests(hero).sortedByDescending { it.quest.main }.mapNotNull { it.current }.take(2)

    /** What to do, for this hero. */
    fun task(hero: Hero, step: Step): String = step.alone?.takeIf { hero.friend == null } ?: step.task

    internal fun next(hero: Hero, step: String): Boolean = current(hero, step)

    private fun current(hero: Hero, step: String): Boolean {
        val quest = content.steps.getValue(step).first
        return quest.id in hero.started && quest.steps.first { it.id !in hero.doneSteps || it == quest.steps.last() }.id == step && step !in hero.doneSteps
    }

    /** The open decision of the hero, if there is one. */
    fun decision(hero: Hero): Step? = quests(hero).mapNotNull { it.current }.firstOrNull { it.choice != null }

    /** Alone the choice counts at once. A pair has to agree first, see [settle]. */
    fun choose(hero: Hero, step: String, option: String, now: Moment): Result {
        if (step in hero.doneSteps || step in hero.choices) return Result(hero)
        if (hero.friend == null) return change(hero) { decide(step, option) }
        return Result(hero.copy(votes = hero.votes + (step to Vote(option, now.millis))))
    }

    private fun Change.settle(votes: List<FriendVote>, now: Moment) {
        for ((step, mine) in here.votes) {
            // Only a vote that the server has confirmed counts. Otherwise the two devices could see
            // each other's older votes and decide differently.
            if (step in here.doneSteps || !mine.sent) continue
            val theirs = votes.firstOrNull { it.step == step }?.option
            // Someone who does not answer for half a day leaves the choice to the other.
            if (theirs == mine.option || (theirs == null && now.millis - mine.at > PATIENCE)) decide(step, mine.option)
        }
    }

    // ---- The friend

    /** From now on new steps count for both. Everything before stays with the hero. */
    fun pair(hero: Hero, duo: String, friend: String): Hero =
        // Two houses become one, and so do two collections. What grows in the garden stays where it is.
        hero.copy(friend = Bond(duo, friend), done = hero.done.map { it.copy(sent = true) }, marks = hero.marks.map { it.copy(sent = it.step.startsWith(PLANT)) })

    fun part(hero: Hero): Result {
        // What is on its way to other friends stays on its way.
        val (parcels, others) = hero.outbox.partition { it.to == null }
        return change(hero.copy(friend = null, outbox = others)) {
            parcels.forEach { give(it.item, it.count) }
            here.votes.forEach { (step, vote) -> if (step !in here.doneSteps) decide(step, vote.option) }
            here = here.copy(votes = emptyMap())
        }
    }

    fun report(hero: Hero, card: Card = card(hero)) = Report(
        card = card,
        steps = hero.done.filter { it.by == null && !it.sent && content.steps[it.step]?.second?.learned == null }.map { it.step } + hero.marks.filter { it.by == null && !it.sent }.map { it.step },
        votes = hero.votes.filterValues { !it.sent }.mapValues { it.value.option },
        after = hero.friend?.cursor ?: 0,
    )

    /**
     * Takes in what the server answered to [sent]. The hero may have moved on since then.
     * Without a [letter] there is no friendship (any more), with a new one it begins here.
     */
    fun absorb(hero: Hero, sent: Report, letter: Letter?, now: Moment): Result {
        val bond = hero.friend
        if (letter == null) return if (bond == null) Result(hero) else part(hero)
        if (bond?.duo != letter.duo) {
            val free = if (bond == null) Result(hero) else part(hero)
            // The report belonged to the time before, so the steps come with the next one.
            return free.copy(hero = pair(free.hero, letter.duo, letter.friend.name))
        }
        val friend = letter.friend
        val arrived = sent.steps.toSet()
        return change(
            hero.copy(
                friend = Bond(letter.duo, friend.name, maxOf(bond.cursor, letter.steps.maxOfOrNull { it.seq } ?: 0)),
                done = if (arrived.isEmpty()) hero.done else hero.done.map { if (it.by == null && it.step in arrived) it.copy(sent = true) else it },
                marks = if (arrived.isEmpty()) hero.marks else hero.marks.map { if (it.by == null && it.step in arrived) it.copy(sent = true) else it },
                votes = hero.votes.mapValues { (step, v) -> if (sent.votes[step] == v.option) v.copy(sent = true) else v },
            ),
        ) {
            letter.steps.filter { !it.mine && it.seq > bond.cursor }.sortedBy { it.seq }.forEach { s ->
                val quest = s.step.removePrefix(Hero.START)
                when {
                    s.step.startsWith(Hero.START) -> if (quest in content.quests) start(quest, friend.name)
                    content.steps[s.step]?.second?.learned != null -> Unit
                    isMark(s.step) -> mark(this@World, s.step, friend.name)
                    s.step in content.steps -> {
                        start(content.steps.getValue(s.step).first.id, friend.name)
                        // A decision arrives together with the vote behind it.
                        if (content.steps.getValue(s.step).second.choice == null) finish(s.step, friend.name)
                        else letter.votes.firstOrNull { it.step == s.step }?.let { decide(s.step, it.option) }
                    }
                }
            }
            settle(letter.votes, now)
        }
    }

    /** [to] is a friend, or null for the companion. */
    fun send(hero: Hero, item: String, count: Int, note: String, id: String, to: String? = null): Result {
        if (to == null && hero.friend == null || !content.item(item).tradable || count !in 1..hero.count(item)) return Result(hero)
        return change(hero) {
            remove(item, count)
            here = here.copy(outbox = here.outbox + Parcel(id, item, count, note.trim().take(NOTE), to), exchanges = here.exchanges + 1)
            if (GIFT_STEP in content.steps && current(here, GIFT_STEP)) finish(GIFT_STEP, null)
        }
    }

    fun arrived(hero: Hero, id: String): Hero = hero.copy(outbox = hero.outbox.filter { it.id != id })

    /** Gifts from the friend that are still wrapped. A restored or second device finds them again. */
    fun waiting(hero: Hero, gifts: List<Gift>): List<Gift> = gifts.filter { !it.mine && content.find(it.item) != null && "gift.${it.id}" !in hero.claimed }

    fun unwrap(hero: Hero, gift: Gift): Result {
        if ("gift.${gift.id}" in hero.claimed || content.find(gift.item) == null) return Result(hero)
        return change(hero) {
            here = here.copy(claimed = here.claimed + "gift.${gift.id}", exchanges = here.exchanges + 1)
            give(gift.item, gift.count)
        }
    }

    /** Going back past a gift would copy or lose it. */
    fun mayRestore(now: Hero, old: Hero): Boolean = now.exchanges == old.exchanges && now.friend?.duo == old.friend?.duo

    // ---- Conditions

    private fun finished(hero: Hero, id: String): Boolean =
        content.quests[id]?.let { q -> q.steps.all { it.id in hero.doneSteps } } ?: (id in hero.doneSteps)

    fun holds(hero: Hero, need: Need, now: Moment?, being: String? = null): Boolean =
        (need.step == null || current(hero, need.step)) &&
            need.done.all { finished(hero, it) } &&
            need.open.none { finished(hero, it) } &&
            need.fresh.none { it in hero.started } &&
            need.has.all { (item, count) -> hero.count(item) >= count } &&
            need.chosen.all { (step, option) -> hero.choices[step] == option } &&
            need.words.all { it in hero.words } &&
            need.learned.all { it in hero.learned } &&
            (need.time.isEmpty() || (now != null && now.part in need.time)) &&
            (need.friend == null || need.friend == (hero.friend != null)) &&
            need.bonds.all { (who, much) -> bond(hero, who) >= much } &&
            (need.festival == null || now != null && content.festivals.any { it.id == need.festival && it.holds(now.date) }) &&
            (need.room == null || need.room in rooms(hero)) &&
            (!need.ungreeted || (now != null && being != null && hero.days["greet.$being"] != now.day))

    // ---- Activities

    /** Whether the hero may do this now: it was unlocked, and somebody has shown how. */
    fun can(hero: Hero, activity: String): Boolean = activity in hero.unlocked && content.unlocks.first { it.id == activity }.open in hero.doneSteps

    /** Opens what the hero has earned in the meantime. For heroes that come from an older version. */
    fun wake(hero: Hero): Result = change(hero) { catchUp() }

    // ---- Changing a hero

    internal inner class Change(var here: Hero) {
        val news = mutableListOf<News>()

        /** Only set where something can count for a day. */
        var today: Moment? = null

        /** Remembers a reward as paid, and forgets the oldest ones. */
        fun claim(key: String) {
            val fights = here.claimed.filter { it.startsWith("fight.") }
            here = here.copy(claimed = here.claimed - fights.dropLast(KEPT_FIGHTS).toSet() + key)
        }

        /** In percent: the first win of a day pays in full, and every further one less. */
        fun share(id: String, now: Moment): Int {
            val day = "wins.$id"
            val before = if (here.days[day] == now.day) here.wins[id] ?: 0 else 0
            here = here.copy(days = here.days + (day to now.day), wins = here.wins + (id to before + 1))
            return SHARES[minOf(before, SHARES.lastIndex)]
        }

        /** Steps that wait for something the hero has learned already. */
        fun catchUp() {
            while (true) {
                val step = here.started.firstNotNullOfOrNull { q -> content.quests.getValue(q).steps.firstOrNull { it.id !in here.doneSteps }?.takeIf { it.learned != null && it.learned in here.learned } } ?: break
                finish(step.id, null)
            }
            // A story that nobody has to ask for. Its first person says the rest.
            content.quests.values.firstOrNull { it.after != null && it.id !in here.started && finished(here, it.after) }?.let { start(it.id) }
            unlock()
        }

        /** One new thing at a time: the next one waits until the last one was tried. The story never waits. */
        private fun unlock() {
            for (u in content.unlocks) {
                val main = content.quests.getValue(u.quest).main
                if (u.id !in here.unlocked) {
                    if (!holds(here, u.need, null) || !main && content.unlocks.any { it.id in here.unlocked && !content.quests.getValue(it.quest).main && !finished(here, it.quest) }) continue
                    here = here.copy(unlocked = here.unlocked + u.id)
                    news += News.Unlocked(u.id)
                    start(u.quest)
                }
            }
        }

        /** The hero has done something that a quest may wait for. [what] was caught, gathered or made. */
        fun deed(kind: String, what: String) {
            here.started.mapNotNull { q -> content.quests.getValue(q).steps.firstOrNull { it.id !in here.doneSteps } }
                .filter { it.deed == kind || it.deed == "$kind:${what.substringBefore('_')}" }.forEach { finish(it.id, null) }
        }

        fun practise(skill: Skill, work: Int) {
            val before = here.skill(skill)
            here = here.copy(skills = here.skills + (skill to (here.skills[skill] ?: 0) + work))
            if (here.skill(skill) > before) news += News.Better(skill, here.skill(skill))
            along(3)
        }

        /** The animal at the side of the hero takes part, and learns from it. */
        fun along(amount: Int) { here.pet?.let { work(this@World, it, amount) } }

        /** Something small can be repeated all day, but after every fifth time it pays less. Counts under [id]. */
        fun fading(id: String, now: Moment): Int {
            val day = "wins.$id"
            val before = if (here.days[day] == now.day) here.wins[id] ?: 0 else 0
            here = here.copy(days = here.days + (day to now.day), wins = here.wins + (id to before + 1))
            return SHARES[minOf(before / 5, SHARES.lastIndex)]
        }

        fun give(item: String, count: Int) {
            here = here.copy(bag = here.bag + (item to here.count(item) + count))
            news += News.Got(item, count)
        }

        fun remove(item: String, count: Int) {
            val left = here.count(item) - count
            here = here.copy(bag = if (left > 0) here.bag + (item to left) else here.bag - item)
        }

        fun bare(slot: Slot) {
            val item = here.worn[slot] ?: return
            here = here.copy(worn = here.worn - slot, bag = here.bag + (item to here.count(item) + 1))
        }

        fun coins(amount: Int) {
            if (amount == 0) return
            here = here.copy(coins = here.coins + amount)
            news += News.Coins(amount)
        }

        fun experience(amount: Int) {
            if (amount <= 0) return
            val before = here.level
            here = here.copy(xp = here.xp + amount)
            news += News.Experience(amount)
            val after = here.level
            if (after > before) {
                here = here.copy(points = here.points + after - before)
                news += News.Level(after)
                school()
            }
        }

        fun closer(being: String, amount: Int) {
            if (amount <= 0 || being !in content.beings) return
            here = here.copy(bonds = here.bonds + (being to minOf(100, (here.bonds[being] ?: 0) + amount)))
            news += News.Closer(being)
        }

        fun learn(word: String) {
            if (word in here.words) return
            here = here.copy(words = here.words + word)
            news += News.Learned(word)
        }

        fun open(place: String) {
            if (place in here.known) return
            here = here.copy(known = here.known + place)
            news += News.Opened(place)
        }

        fun go(place: String) {
            open(place)
            here = here.copy(place = place)
        }

        fun start(quest: String, by: String? = null) {
            if (quest in here.started) return
            here = here.copy(done = here.done + Done(Hero.START + quest, by, sent = by != null))
            news += News.Started(quest, by)
            content.quests.getValue(quest).gives.forEach { (item, count) -> give(item, count) }
            catchUp()
        }

        fun finish(step: String, by: String?) {
            if (step in here.doneSteps) return
            val (quest, info) = content.steps.getValue(step)
            here = here.copy(done = here.done + Done(step, by, sent = by != null))
            news += News.Stepped(step, by)
            info.clears.forEach { remove(it, here.count(it)) }
            info.gives.forEach { (item, count) -> give(item, count) }
            coins(info.coins)
            experience(info.xp)
            if (finished(here, quest.id)) news += News.Finished(quest.id)
            catchUp()
        }

        fun decide(step: String, option: String) {
            if (step in here.doneSteps) return
            val chosen = content.steps.getValue(step).second.choice?.options?.firstOrNull { it.id == option } ?: return
            here = here.copy(choices = here.choices + (step to option))
            finish(step, null)
            chosen.gives.forEach { (item, count) -> give(item, count) }
        }

        fun apply(e: Effects, being: String) {
            e.start?.let { start(it) }
            e.takes.forEach { (item, count) -> remove(item, count); news += News.Gave(item, count) }
            e.gives.forEach { (item, count) -> give(item, count) }
            e.words.forEach(::learn)
            coins(e.coins)
            experience(e.xp)
            closer(being, e.bond)
            e.step?.let { if (current(here, it)) finish(it, null) }
            e.opens?.let(::open)
            if (e.daily) today?.let { here = here.copy(days = here.days + ("greet.$being" to it.day)) }
        }
    }

    internal inline fun change(hero: Hero, block: Change.() -> Unit): Result = Change(hero).apply(block).let { Result(it.here, it.news) }

    companion object {
        const val REMEDY = "remedy"
        const val GIFT_STEP = "gift.send"
        const val NAME = 16
        const val NOTE = 80
        const val SPACE = 140
        const val STACK = 20
        const val KEPT_FIGHTS = 40
        /** In percent, on every walk. */
        const val ENCOUNTER = 22
        private val SHARES = listOf(100, 50, 35, 25)
        private const val LEAST_WANTED = 40
        private const val SOLD_A_DAY = 6L
        const val PATIENCE = 12 * 3_600_000L
        const val LESSON_XP = 20
        const val CHAPTER_XP = 80
        const val STORY_XP = 30
        /** From this lesson on a player can read signs in a fight. */
        const val FIRST_KANJI = "lesson.g6"
        const val REVIEW_XP = 10
        const val TIMER_XP = 10
        const val HELP_XP = 10
        const val RECALL_XP = 5
        const val ANSWER_XP = 1
        val GREETINGS = listOf("ohayou", "konnichiwa", "konbanwa")
    }
}
