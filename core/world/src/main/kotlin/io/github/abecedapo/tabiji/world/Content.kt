package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Beast
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Mood
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Rock
import io.github.abecedapo.tabiji.rules.Role
import io.github.abecedapo.tabiji.rules.Stir
import io.github.abecedapo.tabiji.rules.Temper
import io.github.abecedapo.tabiji.rules.Trait
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/*
 * Everything the world consists of, read from the files in resources/world.
 * A new item, person or quest is a new entry there and needs no code. ContentTest checks every link.
 */

@Serializable
enum class Kind { EQUIPMENT, REMEDY, MEAL, FIND, QUEST, FISH, BAIT, TOOL, /** Bought cheap in one place and wanted in another. */ GOODS, /** For the shelf at home. */ KEEPSAKE, /** Brewed, and drunk beside a meal. */ DRAUGHT }

@Serializable
enum class Rarity { COMMON, UNCOMMON, RARE, EPIC, /** A thing with a name and a rule of its own. */ LEGENDARY }

@Serializable
enum class Slot(val title: String) {
    WEAPON("Weapon"), SHIELD("Off hand"), HEAD("Head"), BODY("Body"), HANDS("Hands"), FEET("Feet"), TRINKET("Trinket"), TRINKET_2("Second trinket")
}

/** Which attribute a weapon draws on. */
@Serializable
enum class Attribute(val title: String, val effect: String) {
    STRENGTH("Strength", "Harder hits with blades"),
    DEFENSE("Defense", "Less damage taken"),
    AGILITY("Agility", "More critical hits, harder hits with bows"),
    INTELLIGENCE("Intelligence", "Harder hits with staffs"),
    WISDOM("Wisdom", "Remedies restore more"),
    CHARISMA("Charisma", "Better prices"),
    PERCEPTION("Perception", "More and better finds when you search"),
    LUCK("Luck", "Rare finds more often"),
}

/** What an item adds. Only what is not zero is shown to the player. */
@Serializable
data class Bonus(
    val attack: Int = 0,
    val defense: Int = 0,
    val critical: Int = 0,
    val breaking: Int = 0,
    val healing: Int = 0,
    val health: Int = 0,
    val potions: Int = 0,
    val perception: Int = 0,
    /** Focus at the beginning of a fight, for the Japanese skills. */
    val focus: Int = 0,
    /** Levels of a skill that this lends. */
    val fishing: Int = 0, val gathering: Int = 0, val mining: Int = 0, val tracking: Int = 0,
) {
    operator fun plus(o: Bonus) = Bonus(
        attack + o.attack, defense + o.defense, critical + o.critical, breaking + o.breaking,
        healing + o.healing, health + o.health, potions + o.potions, perception + o.perception, focus + o.focus,
        fishing + o.fishing, gathering + o.gathering, mining + o.mining, tracking + o.tracking,
    )

    /** What a hungry animal still does. */
    fun half() = Bonus(attack / 2, defense / 2, critical / 2, breaking / 2, healing / 2, health / 2, potions / 2, perception / 2, focus / 2, fishing / 2, gathering / 2, mining / 2, tracking / 2)

    /** Quality changes everything a thing does, and never to nothing. */
    fun at(quality: Quality): Bonus {
        fun part(v: Int) = if (v == 0) 0 else maxOf(1, (v * quality.percent + 50) / 100)
        return Bonus(part(attack), part(defense), part(critical), part(breaking), part(healing), part(health), potions, part(perception), focus, part(fishing), part(gathering), part(mining), part(tracking))
    }

    /** Name and amount of everything this changes, for lists and comparisons. */
    fun lines(): List<Pair<String, Int>> = listOf(
        "Attack" to attack, "Defense" to defense, "Critical %" to critical, "Off balance %" to breaking,
        "Remedy strength" to healing, "Health" to health, "Remedies per fight" to potions, "Perception" to perception, "Head start" to focus,
        "Fishing" to fishing, "Gathering" to gathering, "Mining" to mining, "Tracking" to tracking,
    ).filter { it.second != 0 }
}

@Serializable
data class Item(
    val id: String,
    val name: String,
    val art: String,
    val variant: String? = null,
    val kind: Kind,
    val slot: Slot? = null,
    /** The attribute behind a weapon, and whether it needs both hands. */
    val by: Attribute? = null,
    val twoHanded: Boolean = false,
    val rarity: Rarity = Rarity.COMMON,
    val value: Int = 0,
    val text: String,
    /** What it is good for. Never empty, so nothing in the bag is junk. */
    val use: String,
    val bonus: Bonus = Bonus(),
    /** What a fish gives when it is cleaned. */
    val parts: Map<String, Int> = emptyMap(),
    /** How good this is as a rod, from 1. */
    val rod: Int = 0,
    /** How good this is as a pick, from 1. */
    val pick: Int = 0,
    val trait: Trait? = null,
    /** Its trait only shows in fine quality and better. */
    val wakes: Boolean = false,
    /** Only for things from a workbench. It is not in the file but part of the id, see [Content.find]. */
    @Transient val quality: Quality? = null,
) {
    val tradable: Boolean get() = kind != Kind.QUEST

    /** The trait, if this piece is good enough to show it. */
    val awake: Trait? get() = trait?.takeIf { !wakes || (quality ?: Quality.NORMAL) >= Quality.FINE }
}

@Serializable
data class Word(val id: String, val kana: String, val romaji: String, val meaning: String)

@Serializable
enum class DayPart(val title: String, val greeting: String) {
    MORNING("Morning", "ohayou"), DAY("Day", "konnichiwa"), EVENING("Evening", "konbanwa"), NIGHT("Night", "konbanwa")
}

/** A condition. Everything that is named must hold. */
@Serializable
data class Need(
    /** This is the current step of a quest. */
    val step: String? = null,
    /** All of these steps or quests are finished. */
    val done: List<String> = emptyList(),
    /** None of these steps or quests is finished. */
    val open: List<String> = emptyList(),
    /** None of these quests was ever started. */
    val fresh: List<String> = emptyList(),
    val has: Map<String, Int> = emptyMap(),
    val chosen: Map<String, String> = emptyMap(),
    /** The hero knows these words. */
    val words: List<String> = emptyList(),
    val time: List<DayPart> = emptyList(),
    /** The hero has a friend in the game, or has none. */
    val friend: Boolean? = null,
    /** Not greeted yet this day. */
    val ungreeted: Boolean = false,
    /** Lessons and exams this hero has behind them, such as lesson.h1 or chapter.hiragana. */
    val learned: List<String> = emptyList(),
    /** At least this close to these people. */
    val bonds: Map<String, Int> = emptyMap(),
    /** Only while this festival lasts. */
    val festival: String? = null,
    /** This room is ready at home. */
    val room: String? = null,
)

/** What happens after a reply. */
@Serializable
data class Effects(
    val start: String? = null,
    val step: String? = null,
    val gives: Map<String, Int> = emptyMap(),
    val takes: Map<String, Int> = emptyMap(),
    val coins: Int = 0,
    val xp: Int = 0,
    val bond: Int = 0,
    val words: List<String> = emptyList(),
    val opens: String? = null,
    /** Enough for today, see [Need.ungreeted]. */
    val daily: Boolean = false,
)

@Serializable
data class Reply(
    val text: String? = null,
    /** The reply is this word, shown in Japanese only. */
    val word: String? = null,
    val to: String? = null,
    val need: Need = Need(),
    val effects: Effects = Effects(),
    /** Opens the stall of this person. */
    val shop: Boolean = false,
    /** Opens the page with the lessons. */
    val study: Boolean = false,
)

@Serializable
data class Talk(
    val id: String,
    /** Others are only reached through a reply. */
    val entry: Boolean = true,
    /** Never starts again once it was finished. */
    val once: Boolean = false,
    /** Asks for the greeting that fits the time of day. The replies come from the clock. */
    val greeting: Boolean = false,
    /** Knowing the right word is the task, so the answers do not say what they mean. */
    val test: Boolean = false,
    val need: Need = Need(),
    val say: String,
    /** Words that this talk teaches or uses. Their meaning can be opened. */
    val words: List<String> = emptyList(),
    val replies: List<Reply> = emptyList(),
)

/** A person to talk to, or a thing to look at. Both work the same way. */
@Serializable
data class Being(
    val id: String,
    val name: String,
    val role: String,
    val art: String,
    val person: Boolean = true,
    val place: String,
    /** Position in the picture of the place. Left out for a thing that the picture already shows. */
    val x: Float? = null,
    val flip: Boolean = false,
    val scale: Float = 1.42f,
    val need: Need = Need(),
    val sells: List<String> = emptyList(),
    /** What this stall pays for some kinds of things, in percent of the usual price. */
    val wants: Map<Kind, Int> = emptyMap(),
    /** Somebody met on the way. These are the regions where that can happen. */
    val road: List<String> = emptyList(),
    val talks: List<Talk>,
)

@Serializable
data class Find(val item: String, val weight: Int, val time: List<DayPart> = emptyList(), val rare: Boolean = false)

@Serializable
data class Hidden(val place: String, val time: DayPart, val text: String)

@Serializable
data class Foe(
    val id: String, val name: String, val step: String, val xp: Int, val loot: String, val art: String,
    /** Where it stands before the first fight. */
    val x: Float,
    val story: String,
    val variant: String? = null,
    /** Its name in Japanese. */
    val word: String,
    /** The rules it fights by, see Breed. */
    val breed: String = id,
    /** How many pieces the first win of a day brings. */
    val pieces: Int = 1,
    val won: String,
    /** What the book of enemies says after one win, and after three. */
    val notes: List<String>,
) {
    /** With its article: the Stone Boar, the old one. */
    val called: String get() = if (name.startsWith("The ")) name.replaceFirstChar { it.lowercase() } else "the $name"

    /** The name in the middle of a sentence and in the history of a fight. */
    val short: String get() = if (name.startsWith("The ")) name else name.substringAfterLast(' ').replaceFirstChar { it.uppercase() }
}

/** A reading puzzle at a place. Its rules are in core/learn, here is only what it means for the world. */
@Serializable
data class Puzzle(
    val id: String,
    val name: String,
    /** The chapter whose words are on the signs. */
    val script: String,
    val step: String,
    val scene: String,
    /** What is happening, before the first sign. */
    val text: String,
    /** What the player looks for, before the word. */
    val ask: String,
    /** What a wrong sign leads to. */
    val slip: String,
    val won: String,
    val xp: Int,
    /** Only without a single mistake. */
    val coins: Int,
)

/** A spot to fish from. */
@Serializable
data class Spot(val id: String, val name: String, val text: String)

/** Something that looks almost like the plant one wants. [right] and [wrong] are what the eye sees, [tell] is how to know them apart. */
@Serializable
data class Twin(val right: String, val wrong: String, val word: String, val tell: String)

/** A patch where something grows. */
@Serializable
data class Patch(
    val id: String, val item: String,
    /** What one sees from the path, before one knows what it is. */
    val hint: String,
    val time: List<DayPart> = emptyList(),
    /** Nothing comes off without this tool. */
    val tool: String? = null,
    val twin: Twin? = null,
)

/** One very strong fish that everyone can try, alone or with a friend. See core/rules/Haul. */
@Serializable
data class Master(
    val id: String, val scene: String, val name: String, val word: String, val step: String, val xp: Int, val art: String, val strength: Int, val rhythm: String,
    val text: String, val won: String, val lost: String, val gives: Map<String, Int>,
    /** Whose line it is, for whoever stands at the water. */
    val ready: String = "Umi's strongest line is ready, and it does not matter how good your own rod is.",
) {
    val temper: Temper get() = Temper(strength, rhythm, 0)
}

/** How a fish lives. Its id is that of the item. */
@Serializable
data class Fish(
    val id: String, val word: String, val spots: List<String>, val time: List<DayPart> = emptyList(),
    /** What it likes. Crumbs are always at hand and are written as crumbs. */
    val bait: List<String>,
    val weight: Int, val strength: Int, val rhythm: String, val nibbles: Int = 2,
    /** The level of the skill from which on it takes the hook. */
    val skill: Int = 1,
    /** From and to, in centimetres. */
    val size: List<Int>,
    /** What the fish book says once it was caught, and where to look before that. */
    val about: String, val clue: String,
) {
    val temper: Temper get() = Temper(strength, rhythm, nibbles)
}

/** A way into the rock. */
@Serializable
data class Vein(
    val id: String, val name: String, val text: String, val rock: Rock,
    /** What lies in it: the item or null for bare rock, its weight, and the depth from which it appears. */
    val lodes: List<Seam>, /** The level of the skill it asks for. */ val skill: Int = 1,
)

@Serializable
data class Seam(val item: String? = null, val weight: Int, val from: Int = 1)

/** An animal of the forest. The senses are in percent of an ordinary one. */
@Serializable
data class Quarry(
    val id: String, val name: String, val word: String, val art: String, val time: List<DayPart> = emptyList(), val weight: Int,
    val nose: Int, val ears: Int, val eyes: Int, val distance: Int, val skill: Int = 1,
    /** What a clean shot brings. A worse one spoils some of it. */
    val gives: Map<String, Int>,
    /** The sign that is fresh and the one that is not, and how to tell. */
    val fresh: String, val old: String, val tell: String,
    val about: String, val clue: String,
) {
    val beast: Beast get() = Beast(id, nose, ears, eyes, distance)
}

/** The main thing in a pot. It decides what the dish turns into. */
@Serializable
data class Main(val item: String, val count: Int, val makes: String)

@Serializable
data class Dish(
    val id: String, val name: String, val needs: Map<String, Int>, val choose: List<Main>,
    /** The heat that it wants, and what happens to the pot. */
    val low: Int, val high: Int, val stirs: List<Stir>, val hard: Int = 1, val count: Int = 1, val tip: String,
)

/** What somebody in the village wants. The best price, but only once a day. */
@Serializable
data class Order(val id: String, val by: String, val item: String, val count: Int, val text: String)

/** Texts for the ways below the ground. Their rules are in core/rules/Delve. */
@Serializable
data class TrapText(val id: String, val name: String, val sign: String, val ways: List<String>, val good: String, val bad: String)

/** One of the ways below, with its two routes: a short one that is walked once, and a long one that goes deeper each time. */
@Serializable
data class Depths(
    val id: String, val name: String, val place: String, val scene: String, val hall: String, val camp: String,
    val traps: List<TrapText>, val foes: List<Foe>,
    /** The ids of the routes in the rules, what people call them, and the steps that open them. */
    val short: String, val long: String, val shortName: String, val longName: String, val gallery: String, val deep: String,
    /** What stands on the screen at the camp, behind the short route, behind the long one, and for whoever fell. */
    val rest: String, val through: String, val cleared: String, val carried: String,
    /** Drawings of a way on, of a door with a sentence, and of what lies about. */
    val door: String, val lock: String, val rubble: String, val ore: String,
    /** The name, the drawing and perhaps the variant of each kind of find, and what one sees while one digs: a title, then the first look, more of it, and the best. */
    val finds: Map<Loot, List<String>>, val dig: List<String>,
    /** What each kind of find is worth down there, by weight. Deeper down the last one of a list comes up more often. */
    val loot: Map<Loot, Map<String, Int>>, val trophies: Map<Int, String>,
) {
    fun leads(route: String): Boolean = route.substringBefore('.').let { it == short || it == long }
}

/** A material that can be chosen, and the best quality it allows. */
@Serializable
data class Material(val item: String, val count: Int, val best: Quality)

@Serializable
data class Recipe(
    val id: String,
    /** What is made. Gear exists in four qualities, everything else in different amounts. */
    val makes: String, val count: Int = 1,
    val needs: Map<String, Int>, val choose: List<Material> = emptyList(),
    /** The level of the skill at which it stops being difficult. */
    val hard: Int = 1,
    /** Names of the three stages. */
    val stages: List<String>,
    val at: Station = Station.BENCH,
    /** Some things can only be made by somebody who knows something first, and then [clue] says where to ask. */
    val need: Need = Need(), val clue: String? = null,
)

/** Where things are made. Each place has its own tools. */
@Serializable
enum class Station(val title: String, val unlock: String) { BENCH("Kiku's bench", "workshop"), FORGE("Tetsu's forge", "mining"), KETTLE("Sui's kettle", "brewing"), ANVIL("Homura's anvil", "anvil") }

/** Something new to do. It opens with what was learned, and one person explains it in one short quest. */
@Serializable
data class Unlock(
    val id: String, val title: String, val text: String, val need: Need,
    /** Begins together with it, and the step after which it can be used. */
    val quest: String, val open: String,
    /** Something new in a fight, and nothing to go to. */
    val skill: Choice? = null,
)

/** A place looks different once [step] is done. */
@Serializable
data class Later(val step: String, val text: String)

@Serializable
data class Path(
    val to: String, val need: Need = Need(), val hidden: Boolean = false,
    /** Side doors: any one of these opens the way as well, for somebody who does not want to take an exam. */
    val also: List<Need> = emptyList(),
)

@Serializable
data class Place(
    val id: String,
    val name: String,
    val region: String,
    val word: String? = null,
    val scene: String,
    /** The part of the picture that a narrow screen shows. */
    val middle: Float = 640f,
    /** Where the players stand. */
    val stand: Float = 520f,
    val text: String,
    val later: Later? = null,
    /** Position on the map, 0 to 100. */
    val map: List<Float>,
    val paths: List<Path> = emptyList(),
    val finds: List<Find> = emptyList(),
    val hidden: Hidden? = null,
    val foe: Foe? = null,
    val puzzle: Puzzle? = null,
    val spots: List<Spot> = emptyList(),
    /** The same place as one sees it with a rod in the hand. */
    val shore: String? = null,
    val master: Master? = null,
    val patches: List<Patch> = emptyList(),
    val station: Station? = null,
    val kitchen: Boolean = false,
    /** Where one can brew. */
    val kettle: Boolean = false,
    val veins: List<Vein> = emptyList(),
    /** Animals that leave their tracks here. */
    val beasts: List<String> = emptyList(),
    /** A way below the ground begins here, see [Depths]. */
    val mine: Boolean = false,
    /** Which sheet of the map it is on. */
    val chart: String = "river",
    /** Where the house of the hero stands. */
    val home: Boolean = false,
    /** Where things can be given to the museum. */
    val museum: Boolean = false,
    /** Shown on the map, but not open in this version. */
    val closed: String? = null,
)

@Serializable
data class Step(
    val id: String,
    /** What to do, for the list of tasks. */
    val task: String,
    /** The same for somebody who travels alone, if it differs. */
    val alone: String? = null,
    /** What happened, once it is done. */
    val told: String,
    val place: String? = null,
    val xp: Int = 0,
    val coins: Int = 0,
    val gives: Map<String, Int> = emptyMap(),
    /** Disappears from both bags when either player finishes the step. */
    val clears: List<String> = emptyList(),
    val choice: Choices? = null,
    /** Finished by learning this. Everyone does it for themselves, so a friend cannot take it away. */
    val learned: String? = null,
    /** Finished by doing this, alone or with what, such as make:rod.oak. ContentTest lists the kinds. */
    val deed: String? = null,
)

/** A decision that a pair makes together. */
@Serializable
data class Choices(val question: String, val options: List<Option>)

@Serializable
data class Option(val id: String, val text: String, val note: String, val gives: Map<String, Int> = emptyMap())

@Serializable
data class Quest(
    val id: String,
    val title: String,
    val main: Boolean = false,
    val giver: String,
    val intro: String,
    val gives: Map<String, Int> = emptyMap(),
    /** Begins by itself as soon as this quest is finished. */
    val after: String? = null,
    val steps: List<Step>,
)

/** Something an animal learns: one of two at each of the levels in Raising. */
@Serializable
data class Ability(val id: String, val name: String, val text: String, val bonus: Bonus = Bonus(), val trait: Trait? = null)

/** An animal that can come along. How it is won over is in core/rules/Taming. */
@Serializable
data class Pet(
    val id: String, val name: String, val word: String, val art: String, val role: Role,
    /** Where and when it shows itself, and what has to be true before that. */
    val place: String, val time: List<DayPart> = emptyList(), val need: Need = Need(),
    val likes: List<String>, val eats: List<String>,
    /** Three signs for each mood. The player has to read them. */
    val signs: Map<Mood, List<String>>,
    val about: String, val clue: String,
    /** What it does now and then, by temper. */
    val lines: List<String>, val temper: String,
    /** The other colours of its coat. Only for the eye. */
    val coats: List<String> = emptyList(),
    /** Two abilities for each of the three levels. */
    val learns: List<List<Ability>>,
)

/** A part of the house. It is built once, and a friend has it too. */
@Serializable
data class Room(val id: String, val name: String, val text: String, val use: String, val coins: Int, val needs: Map<String, Int>, val after: String? = null)

/** Something that grows in the garden. [hours] are real ones. */
@Serializable
data class Crop(val item: String, val hours: Int, val gives: Int, val text: String)

/** A part of the museum: things that belong together, and what the keeper says to a full case. */
@Serializable
data class Hall(val id: String, val name: String, val items: List<String>, val text: String, val gives: Map<String, Int> = emptyMap(), val coins: Int = 0)

/** Days of the real calendar, as month and day. [until] may lie in the next year. */
@Serializable
data class Festival(val id: String, val name: String, val word: String, val from: String, val until: String, val text: String) {
    fun holds(date: LocalDate): Boolean {
        val today = "%02d-%02d".format(date.monthValue, date.dayOfMonth)
        return if (from <= until) today in from..until else today >= from || today <= until
    }
}

@Serializable
data class StyleInfo(val id: Style, val name: String, val text: String, val weapon: String, val raises: List<Attribute>)

@Serializable
enum class Style {
    @SerialName("blade") BLADE,
    @SerialName("bow") BOW,
    @SerialName("staff") STAFF,
    @SerialName("wanderer") WANDERER,
}

class Content(
    val items: Map<String, Item>,
    val words: Map<String, Word>,
    val places: Map<String, Place>,
    val beings: Map<String, Being>,
    val quests: Map<String, Quest>,
    val styles: List<StyleInfo>,
    val fish: Map<String, Fish>,
    val recipes: Map<String, Recipe>,
    val unlocks: List<Unlock>,
    val quarries: Map<String, Quarry>,
    val dishes: Map<String, Dish>,
    val orders: List<Order>,
    val caves: List<Depths>,
    val pets: Map<String, Pet>,
    val rooms: Map<String, Room>,
    val crops: Map<String, Crop>,
    val halls: List<Hall>,
    val festivals: List<Festival>,
    val villagers: List<Villager>,
    val rivals: List<Rival>,
    val feats: List<Feat>,
) {
    val home: Place? = places.values.firstOrNull { it.home }
    /** Everything that belongs into the museum. */
    val wanted: Set<String> = halls.flatMap { it.items }.toSet()
    val abilities: Map<String, Ability> = pets.values.flatMap { it.learns.flatten() }.associateBy { it.id }

    /** The first one begins together with the hero. */
    val story: List<Quest> = quests.values.filter { it.main }
    val puzzles: Map<String, Pair<Place, Puzzle>> = places.values.mapNotNull { p -> p.puzzle?.let { it.id to (p to it) } }.toMap()
    val masters: Map<String, Pair<Place, Master>> = places.values.mapNotNull { p -> p.master?.let { it.id to (p to it) } }.toMap()
    val foes: Map<String, Pair<Place, Foe>> = places.values.mapNotNull { p -> p.foe?.let { it.id to (p to it) } }.toMap()
    /** Stands wherever somebody wants to train. */
    val straw = Foe(
        id = STRAW, name = "Straw boar", step = "", xp = 0, loot = "", art = "boar", x = 762f, variant = "straw", word = "inoshishi", breed = "boar",
        story = "Old straw, two broom handles, and tusks that somebody carved with a lot of love. It is here for training.",
        won = "The straw boar falls over. Somebody will stand it up again.", notes = emptyList(),
    )

    /** The final exam of a chapter. */
    val examiner = Foe(
        id = EXAM, name = "Paper wolf", step = "", xp = 0, loot = "", art = "wolf", x = 762f, variant = "paper", word = "ookami", breed = "exam",
        story = "Shiro has folded it out of every exam that somebody failed. It has read all of them.",
        won = "The wolf unfolds, page by page, and lies still. On the last page stands your name.", notes = emptyList(),
    )

    /** Everything that can be fought, in the open and below. */
    val enemies: Map<String, Foe> = foes.mapValues { it.value.second } + caves.flatMap { it.foes }.associateBy { it.id }
    val veins: Map<String, Pair<Place, Vein>> = places.values.flatMap { p -> p.veins.map { it.id to (p to it) } }.toMap()
    val traps: Map<String, TrapText> = caves.flatMap { it.traps }.associateBy { it.id }
    /** The way below that [route] belongs to. */
    fun cave(route: String): Depths = caves.first { it.leads(route) }
    val steps: Map<String, Pair<Quest, Step>> = quests.values.flatMap { q -> q.steps.map { it.id to (q to it) } }.toMap()

    val patches: Map<String, Pair<Place, Patch>> = places.values.flatMap { p -> p.patches.map { it.id to (p to it) } }.toMap()
    val spots: Map<String, Pair<Place, Spot>> = places.values.flatMap { p -> p.spots.map { it.id to (p to it) } }.toMap()
    private val made = ConcurrentHashMap<String, Item>()

    /** Null for an item that this version does not know. A quality other than normal follows the id after a line, such as vest.scale_fine. */
    fun find(id: String): Item? {
        items[id]?.let { return it }
        val base = items[id.substringBefore('_')] ?: return null
        val quality = Quality.entries.firstOrNull { it.name.lowercase() == id.substringAfter('_', "") } ?: return null
        return made.getOrPut(id) {
            base.copy(
                id = id, name = if (base.rarity == Rarity.LEGENDARY || base.kind == Kind.DRAUGHT) "${base.name}, ${quality.title.lowercase()}" else "${quality.title} ${base.name.replaceFirstChar { it.lowercase() }}", quality = quality,
                value = maxOf(1, base.value * quality.percent / 100), bonus = base.bonus.at(quality), rod = if (base.rod == 0) 0 else maxOf(1, base.rod + quality.ordinal - 1), pick = if (base.pick == 0) 0 else maxOf(1, base.pick + quality.ordinal - 1),
            )
        }
    }

    fun item(id: String): Item = find(id) ?: error("No item called $id")

    /** The id of [item] in this quality. */
    fun made(item: String, quality: Quality): String = if (quality == Quality.NORMAL) item else "${item}_${quality.name.lowercase()}"
    fun place(id: String): Place = places[id] ?: error("No place called $id")
    fun beingsAt(place: String): List<Being> = beings.values.filter { it.place == place && it.road.isEmpty() }

    companion object {
        const val STRAW = "straw"
        const val EXAM = "exam"
        private val json = Json { ignoreUnknownKeys = false }

        private inline fun <reified T> read(name: String): List<T> {
            val text = Content::class.java.getResourceAsStream("/world/$name.json")?.use { it.readBytes().decodeToString() } ?: error("Missing file $name.json")
            return json.decodeFromString<List<T>>(text)
        }

        fun load(): Content = Content(
            items = read<Item>("items").associateByUnique { it.id },
            words = read<Word>("words").associateByUnique { it.id },
            places = read<Place>("places").associateByUnique { it.id },
            beings = read<Being>("beings").associateByUnique { it.id },
            quests = read<Quest>("quests").associateByUnique { it.id },
            styles = read<StyleInfo>("styles"),
            fish = read<Fish>("fish").associateByUnique { it.id },
            recipes = read<Recipe>("recipes").associateByUnique { it.id },
            unlocks = read<Unlock>("unlocks"),
            quarries = read<Quarry>("beasts").associateByUnique { it.id },
            dishes = read<Dish>("dishes").associateByUnique { it.id },
            orders = read<Order>("orders"),
            caves = read<Depths>("mine"),
            pets = read<Pet>("pets").associateByUnique { it.id },
            rooms = read<Room>("rooms").associateByUnique { it.id },
            crops = read<Crop>("crops").associateByUnique { it.item },
            halls = read<Hall>("museum"),
            festivals = read<Festival>("festivals"),
            villagers = read<Villager>("villagers"),
            rivals = read<Rival>("rivals"),
            feats = read<Feat>("feats"),
        )

        private fun <T> List<T>.associateByUnique(key: (T) -> String): Map<String, T> =
            associateBy(key).also { map -> require(map.size == size) { "An id appears twice: ${groupBy(key).filterValues { it.size > 1 }.keys}" } }
    }
}
