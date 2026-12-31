package io.github.abecedapo.tabiji.world

/**
 * How learning makes a hero stronger. Every right answer that counts is practice for one attribute. After enough of it
 * the attribute grows, but learning never gives more than about 40 percent of all growth, so nobody has to learn to keep up.
 */
object Schooling {
    /** Answers a day that still count for one attribute. */
    const val A_DAY = 30

    /** Practice that the [step]-th point needs, all together: 40, 120, 240, 400 and so on. */
    fun need(step: Int): Int = 20 * step * (step + 1)

    fun steps(practice: Int): Int = generateSequence(1) { it + 1 }.takeWhile { need(it) <= practice }.count()

    /** Points from learning that a hero of this level can have. A level gives one point to spend, so two of five come from here. */
    fun room(level: Int): Int = (level - 1) * 2 / 3
}

/** Whether learning has earned more than the level lets through. The rest comes with the next levels. */
fun World.waiting(hero: Hero): Boolean = hero.practice.any { (a, p) -> Schooling.steps(p) > (hero.schooled[a] ?: 0) }

/** Gives points that were earned and that have room, one at a time to whatever was practised most. */
internal fun World.Change.school() {
    while (here.schooled.values.sum() < Schooling.room(here.level)) {
        val a = Attribute.entries.filter { Schooling.steps(here.practice[it] ?: 0) > (here.schooled[it] ?: 0) }.maxByOrNull { here.practice[it] ?: 0 } ?: break
        here = here.copy(schooled = here.schooled + (a to (here.schooled[a] ?: 0) + 1))
        news += News.Schooled(a, (here.attributes[a] ?: Hero.BASE) + here.schooled.getValue(a))
    }
}

/** [amount] right answers that count for [attribute]. What goes beyond the day is still learned, but no longer paid. */
fun World.practised(hero: Hero, attribute: Attribute, amount: Int, day: Long): Result {
    val key = "practice.${attribute.name.lowercase()}"
    val before = if (hero.days[key] == day) hero.wins[key] ?: 0 else 0
    val counts = minOf(amount, Schooling.A_DAY - before)
    if (counts <= 0) return Result(hero)
    return change(hero) {
        here = here.copy(days = here.days + (key to day), wins = here.wins + (key to before + counts), practice = here.practice + (attribute to (here.practice[attribute] ?: 0) + counts))
        school()
    }
}

/** Practice that still counts today for this attribute. */
fun World.practiceLeft(hero: Hero, attribute: Attribute, day: Long): Int =
    "practice.${attribute.name.lowercase()}".let { Schooling.A_DAY - if (hero.days[it] == day) hero.wins[it] ?: 0 else 0 }

/** One of the three tasks of a day is done. [nth] counts from 1, and each is paid once, in whatever order. */
fun World.trained(hero: Hero, day: Long, nth: Int): Result {
    val before = if (hero.days[DAILY_KEY] == day) hero.wins[DAILY_KEY] ?: 0 else 0
    if (nth !in before + 1..TRAINING_TASKS) return Result(hero)
    return change(hero) {
        here = here.copy(days = here.days + (DAILY_KEY to day), wins = here.wins + (DAILY_KEY to nth))
        experience((nth - before) * TRAINING_XP)
        if (nth == TRAINING_TASKS) coins(TRAINING_COINS)
    }
}

/** The goal of a week was reached. [monday] names the week, and nobody can claim it twice. */
fun World.week(hero: Hero, monday: Long): Result {
    val key = "week.$monday"
    if (key in hero.claimed) return Result(hero)
    return change(hero) {
        here = here.copy(claimed = here.claimed.filterNot { it.startsWith("week.") }.toSet() + key)
        experience(WEEK_XP)
        coins(WEEK_COINS)
    }
}

/** How a daily quest went today: true, false, or null for one that is still open. */
fun World.dared(hero: Hero, nth: Int, day: Long): Boolean? = if (hero.days["dare.$nth"] == day) hero.wins["dare.$nth"] == 1 else null

/** One of the five daily quests is over. A lost one is gone until tomorrow. All five together bring something extra. */
fun World.dare(hero: Hero, nth: Int, day: Long, won: Boolean, xp: Int, coins: Int): Result {
    if (nth !in 0 until DARES || dared(hero, nth, day) != null) return Result(hero)
    return change(hero) {
        here = here.copy(days = here.days + ("dare.$nth" to day), wins = here.wins + ("dare.$nth" to if (won) 1 else 0))
        if (won) {
            experience(xp)
            coins(coins)
            if ((0 until DARES).all { dared(here, it, day) == true }) coins(DARE_COINS)
        }
    }
}

/** Somebody had a small job that fits what the player mixes up. Each of them has one a day. */
fun World.errand(hero: Hero, person: String, day: Long, perfect: Boolean): Result {
    val key = "errand.$person"
    if (hero.days[key] == day) return Result(hero)
    return change(hero) {
        here = here.copy(days = here.days + (key to day))
        experience(ERRAND_XP)
        coins(if (perfect) ERRAND_COINS else ERRAND_COINS / 2)
        closer(person, 2)
    }
}

/** Reviews with cards of the player's own, from another app. A few experience points for every ten of them. */
fun World.carded(hero: Hero, day: Long, cards: Int): Result {
    val before = if (hero.days[CARDS_KEY] == day) hero.wins[CARDS_KEY] ?: 0 else 0
    val now = minOf(cards, CARDS_A_DAY)
    if (now <= before) return Result(hero)
    return change(hero) {
        here = here.copy(days = here.days + (CARDS_KEY to day), wins = here.wins + (CARDS_KEY to now))
        experience((now / 10 - before / 10) * CARDS_XP)
    }
}

const val DARES = 5
const val DARE_COINS = 50
private const val DAILY_KEY = "learn.training"
const val TRAINING_TASKS = 3
const val TRAINING_XP = 10
const val TRAINING_COINS = 12
const val WEEK_XP = 60
const val WEEK_COINS = 60
const val ERRAND_XP = 10
const val ERRAND_COINS = 16
private const val CARDS_KEY = "learn.cards"
const val CARDS_A_DAY = 60
const val CARDS_XP = 5
