package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Bench
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.SeededRandom
import io.github.abecedapo.tabiji.rules.Skill
import kotlin.random.Random

/*
 * Making things. The material sets the best quality that is possible, three stages of steady or bold
 * work decide how close it gets. Unfinished work is part of the save.
 */

/** What came of one stage. [good] is null when the hand was steady. */
data class Worked(val result: Result, val good: Boolean?, /** The finished thing, after the last stage. */ val made: String? = null, val count: Int = 0)

/** The bench or the forge at this place. At home there is one as soon as it was built. */
fun World.station(hero: Hero): Station? = content.place(hero.place).station ?: Station.BENCH.takeIf { has(hero, "bench") }

fun World.canBuild(hero: Hero): Boolean = station(hero)?.let { can(hero, it.unlock) } == true

/** Whether the hero knows enough to make this at all. */
fun World.knows(hero: Hero, recipe: Recipe): Boolean = holds(hero, recipe.need, null)

/** Whether everything for [recipe] is in the bag, with this choice of material. */
fun World.enough(hero: Hero, recipe: Recipe, material: Material?): Boolean =
    recipe.needs.all { (item, count) -> hero.count(item) >= count + if (material?.item == item) material.count else 0 } && (recipe.choose.isEmpty() || (material in recipe.choose && hero.count(material!!.item) >= material.count))

/** Lays the material on the bench. From here on it is used up. */
fun World.lay(hero: Hero, id: String, material: Material?, random: Random): Result {
    val recipe = content.recipes[id] ?: return Result(hero)
    if (!canBuild(hero) || recipe.at != station(hero) || hero.work != null || !knows(hero, recipe) || !enough(hero, recipe, material)) return Result(hero)
    return change(hero) {
        recipe.needs.forEach { (item, count) -> remove(item, count) }
        material?.let { remove(it.item, it.count) }
        here = here.copy(work = Work(id, material?.best ?: Quality.MASTER, score = Bench.head(here.skill(Skill.CRAFTING), recipe.hard), random = random.nextLong()))
    }
}

/** Chance in percent that a bold hand succeeds at the current work. */
fun World.boldness(hero: Hero): Int = hero.work?.let { Bench.chance(hero.skill(Skill.CRAFTING), content.recipes.getValue(it.recipe).hard) } ?: 0

/** What would come out if the work ended with [score] points now. */
fun World.outcome(work: Work, score: Int): Quality = Bench.quality(score, work.best)

/** Pieces of something that has no quality of its own. Better work wastes less. */
fun amount(count: Int, quality: Quality): Int = maxOf(1, count + quality.ordinal - 1)

fun World.work(hero: Hero, bold: Boolean, now: Moment): Worked {
    val work = hero.work ?: return Worked(Result(hero), null)
    val recipe = content.recipes.getValue(work.recipe)
    val random = SeededRandom(work.random)
    // The chance is drawn for a steady hand too, so nobody can look ahead by choosing differently.
    val lucky = random.below(100) < boldness(hero)
    val score = work.score + if (!bold) 1 else if (lucky) 2 else 0
    val good = if (bold) lucky else null
    if (work.stage + 1 < Bench.STAGES) return Worked(Result(hero.copy(work = work.copy(stage = work.stage + 1, score = score, random = random.state))), good)
    val quality = Bench.quality(score, work.best)
    val base = content.item(recipe.makes)
    val gear = base.kind == Kind.EQUIPMENT || base.rod > 0 || base.pick > 0
    val made = if (gear) content.made(recipe.makes, quality) else recipe.makes
    val count = if (gear) 1 else amount(recipe.count, quality)
    return Worked(
        change(hero) {
            here = here.copy(work = null)
            give(made, count)
            practise(Skill.CRAFTING, 14 + 4 * recipe.hard + 4 * quality.ordinal)
            val first = "made.${recipe.id}" !in here.seen
            here = here.copy(seen = here.seen + "made.${recipe.id}")
            experience(if (first) 20 else (4 + recipe.hard) * fading("make", now) / 100)
            deed("make", recipe.makes)
            if (recipe.at == Station.FORGE) deed("forge", recipe.makes)
            if (base.rarity == Rarity.LEGENDARY) deed("name", recipe.makes)
        },
        good, made, count,
    )
}
