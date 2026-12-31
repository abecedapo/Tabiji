package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Loadout
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Names of materials and drawings, see art/figure. */
@Serializable
data class Look(
    val skin: String = "fair",
    val hair: String = "short",
    val hairColour: String = "umber",
    val outfit: String = "woad",
    /** The second colour: whatever hangs around the neck and sits in the hair. */
    val scarf: String = "madder",
    val eyes: String = "dot",
    val mouth: String = "smile",
    val mark: String = "none",
    val beard: String = "none",
    val band: String = "none",
    val top: String = "tunic",
    val neck: String = "scarf",
    val trousers: String = "soot",
)

@Serializable
enum class Difficulty(val title: String, val note: String, val taken: Int, val xp: Int) {
    GENTLE("Gentle", "Enemies hurt you less", 75, 100),
    NORMAL("Normal", "As designed", 100, 100),
    HARD("Hard", "Enemies hurt you more, fights teach more", 125, 120),
}

/** How much help Japanese text gets. It can change at any time. */
@Serializable
enum class Reading(val title: String, val note: String) {
    NEW("Help me read", "Words have Latin letters below them until you have learned their signs"),
    KANA("No Latin letters", "Every word stands alone, from the first day on"),
}

/** One finished step. [by] is the friend who did it, or null for the hero. */
@Serializable
data class Done(val step: String, val by: String? = null, /** The server already has it, or it is older than the friendship. */ val sent: Boolean = false)

/** One item stack on its way to the friend. It stays here until the server has it. */
@Serializable
data class Parcel(val id: String, val item: String, val count: Int, val note: String = "", /** A friend, or null for the companion. */ val to: String? = null)

@Serializable
data class Vote(val option: String, val at: Long, val sent: Boolean = false)

@Serializable
data class Bond(val duo: String, val name: String, /** Last shared step this hero has seen. */ val cursor: Int = 0)

/** What the hero knows about a kind of fish: how many were caught, and the longest one. */
@Serializable
data class Catch(val count: Int, val best: Int)

@Serializable
data class Sighting(val seen: Int = 0, val clean: Int = 0)

/** An animal of the hero. [learned] holds one ability for each level where it had a choice. */
@Serializable
data class Mate(
    val name: String, val work: Int = 0, val fed: Long = 0, val hungry: Boolean = false, val coat: String? = null, val learned: Map<Int, String> = emptyMap(),
    /** When the keeper trained it last. */
    val trained: Long = 0,
) {
    val level: Int get() = Raising.level(work)
}

/** Something in the kitchen. Its ingredients are used up, so closing the game changes nothing. */
@Serializable
data class Kettle(val dish: String, val makes: String, val best: Quality, val seed: Long, val level: Int, val fires: List<Int> = emptyList())

/** A brew over the fire. The scroll comes from the [seed], so only the deeds are saved. */
@Serializable
data class Cauldron(val recipe: String, val seed: Long, val level: Int, /** The scroll was read out in English. */ val told: Boolean = false, val acts: List<Ladle> = emptyList())

/** What is [left] at a patch since the [day]. */
@Serializable
data class Growth(val left: Int, val day: Long)

/** Something on the workbench. The materials are used up already, and the next chances are decided, so closing the game changes nothing. */
@Serializable
data class Work(val recipe: String, val best: Quality, val stage: Int = 0, val score: Int = 0, val random: Long = 0)

/**
 * One character and everything it did. The whole state is one value, so saving is one write and
 * a closed app can never leave half an action behind.
 */
@Serializable
data class Hero(
    val version: Int = VERSION,
    val name: String,
    val look: Look = Look(),
    val style: Style = Style.BLADE,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val reading: Reading = Reading.NEW,
    val xp: Int = 0,
    val attributes: Map<Attribute, Int> = Attribute.entries.associateWith { BASE },
    val points: Int = 0,
    val coins: Int = 0,
    val bag: Map<String, Int> = emptyMap(),
    val worn: Map<Slot, String> = emptyMap(),
    val meal: String? = null,
    val place: String = "square",
    val known: Set<String> = setOf("square"),
    /** Finished steps in order. A started quest is in here as start.<quest>. */
    val done: List<Done> = emptyList(),
    val choices: Map<String, String> = emptyMap(),
    val votes: Map<String, Vote> = emptyMap(),
    val words: Set<String> = emptySet(),
    val bonds: Map<String, Int> = emptyMap(),
    val seen: Set<String> = emptySet(),
    /** Keys of rewards that were paid. A second claim with the same key pays nothing. */
    val claimed: Set<String> = emptySet(),
    /** Day of the last greeting for a person, of the last search for a place, and so on. */
    val days: Map<String, Long> = emptyMap(),
    /** How often the fight at a place was won on the day in [days]. */
    val wins: Map<String, Int> = emptyMap(),
    val outbox: List<Parcel> = emptyList(),
    /** Gifts sent and received. A restore point from before the last one cannot be loaded. */
    val exchanges: Int = 0,
    val friend: Bond? = null,
    /** Lessons and exams, in the words of the quests. New in version 2. */
    val learned: Set<String> = emptySet(),
    /** Work done in each skill. This and everything below is new in version 3. */
    val skills: Map<Skill, Int> = emptyMap(),
    /** Activities that were opened. */
    val unlocked: Set<String> = emptySet(),
    val catches: Map<String, Catch> = emptyMap(),
    val patches: Map<String, Growth> = emptyMap(),
    /** Every enemy that was met, with the fights won against it. */
    val foes: Map<String, Int> = emptyMap(),
    val work: Work? = null,
    /** When the last meal stops helping. Zero is a meal from an older version, which lasts until the next fight. This and everything below is new in version 4. */
    val mealUntil: Long = 0,
    /** Animals that were seen from close by: how often, and how many clean shots. */
    val beasts: Map<String, Sighting> = emptyMap(),
    /** The deepest run through the old mine that was finished. -1 is none. */
    val depth: Int = -1,
    /** A pot on the fire. */
    val pot: Kettle? = null,
    /** What counts for both friends and is no step of a quest: rooms, plants and gifts to the museum, see House. This and everything below is new in version 5. */
    val marks: List<Done> = emptyList(),
    /** The chest at home. Nobody else can open it. */
    val chest: Map<String, Int> = emptyMap(),
    /** For each bed the plant that was harvested last, by the time it was planted. */
    val reaped: Map<String, Long> = emptyMap(),
    /** What stands on the shelf at home. */
    val shelf: List<String> = emptyList(),
    val pets: Map<String, Mate> = emptyMap(),
    /** The animal that comes along. */
    val pet: String? = null,
    /** What shy animals remember of the last meeting. */
    val shy: Map<String, Int> = emptyMap(),
    /** Something brewed, and when it stops helping. This and everything below is new in version 6. */
    val draught: String? = null,
    val draughtUntil: Long = 0,
    val brew: Cauldron? = null,
    /** Like [depth], for every other way below. */
    val deepest: Map<String, Int> = emptyMap(),
    /** What lies on the table in trades with friends. This and everything below is new in version 7. */
    val deals: List<Deal> = emptyList(),
    /** The last result in each kind of contest. */
    val contests: Map<String, Entry> = emptyMap(),
    /** How often the hero came first, second and third, such as fishing.1. */
    val ribbons: Map<String, Int> = emptyMap(),
    /** Duels won, by the person they were won against. */
    val duels: Map<String, Int> = emptyMap(),
    /** Right answers that counted, by the attribute they help. This and everything below is new in version 8. */
    val practice: Map<Attribute, Int> = emptyMap(),
    /** Points that came from learning, see Schooling. */
    val schooled: Map<Attribute, Int> = emptyMap(),
) {
    val level: Int get() = Levels.of(xp)
    val started: List<String> get() = done.filter { it.step.startsWith(START) }.map { it.step.removePrefix(START) }
    val doneSteps: Set<String> by lazy { done.mapTo(HashSet()) { it.step } }

    fun count(item: String): Int = bag[item] ?: 0

    /** How far down the hero has been in this place. -1 is not at all. */
    fun depthIn(cave: Depths): Int = if (cave.id == "mine") depth else deepest[cave.id] ?: -1

    /** The level of a skill, from 1. */
    fun skill(skill: Skill): Int = Skill.level(skills[skill] ?: 0)

    companion object {
        const val VERSION = 9
        const val BASE = 2
        const val START = "start."
    }
}

/** From level L to the next it takes 100 times L to the power of 1.5. */
object Levels {
    const val MAX = 50
    private val starts: List<Int> = buildList {
        var total = 0
        add(0)
        for (l in 1 until MAX) {
            total += Math.round(100 * Math.pow(l.toDouble(), 1.5)).toInt()
            add(total)
        }
    }

    fun of(xp: Int): Int = starts.indexOfLast { xp >= it } + 1
    fun start(level: Int): Int = starts[level.coerceIn(1, MAX) - 1]

    /** Experience inside the current level, and how much the level needs. */
    fun progress(xp: Int): Pair<Int, Int> {
        val level = of(xp)
        if (level == MAX) return 1 to 1
        return xp - start(level) to start(level + 1) - start(level)
    }
}

/** How a character looks from outside: what others see in the world and in a fight. */
@Serializable
data class Appearance(val look: Look = Look(), val worn: Map<Slot, String> = emptyMap(), val style: Style = Style.BLADE)

/** What a friend may know: no bag, no scores. Lessons are only in here if the player shares them. */
@Serializable
data class Card(
    val name: String,
    val level: Int = 1,
    val place: String = "square",
    val appearance: Appearance = Appearance(),
    val loadout: Loadout = Loadout(),
    /** Finished lessons. In a puzzle they decide what somebody gets to read. */
    val lessons: List<String> = emptyList(),
    /** Signs that sit so well that this player could explain them. */
    val strong: List<String> = emptyList(),
    /** Study days of this week, Monday first. Null when they are private. */
    val week: List<Boolean>? = null,
    /** The animal that travels along: its kind and its coat. */
    val pet: List<String> = emptyList(),
)

val Hero.appearance: Appearance get() = Appearance(look, worn, style)

/** Reads and writes saves. Every older version must stay readable, see SavesTest. */
object Saves {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun write(hero: Hero): String = json.encodeToString(Hero.serializer(), hero)

    /** Null when the text is not a save or comes from a newer game. */
    fun read(text: String): Hero? = runCatching {
        val raw = json.parseToJsonElement(text).jsonObject
        val version = raw.getValue("version").jsonPrimitive.int
        if (version > Hero.VERSION) return null
        json.decodeFromJsonElement(Hero.serializer(), upgrade(raw, version))
    }.getOrNull()

    /** One step for each version, for example: if (version < 2) move a field. Versions 2 to 7 only added fields. */
    private fun upgrade(raw: JsonObject, version: Int): JsonObject = if (version == Hero.VERSION) raw else JsonObject(raw + ("version" to JsonPrimitive(Hero.VERSION)))
}
