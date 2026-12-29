package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Brew
import io.github.abecedapo.tabiji.rules.Brewing
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import kotlin.random.Random

/*
 * Brewing. The scroll beside the kettle is written anew for each brew, and its rules are in
 * core/rules/Brewing. Only the deeds are saved, everything else follows from the seed.
 */

fun World.canBrew(hero: Hero): Boolean = (content.place(hero.place).kettle || has(hero, "kettle")) && can(hero, "brewing")

/** Everything that can come out of a kettle. */
fun World.brews(): List<Recipe> = content.recipes.values.filter { it.at == Station.KETTLE }

/** Puts everything into the water. From here on it is used up. */
fun World.steep(hero: Hero, id: String, random: Random): Result {
    val recipe = content.recipes[id]?.takeIf { it.at == Station.KETTLE } ?: return Result(hero)
    if (!canBrew(hero) || hero.brew != null || !knows(hero, recipe) || !enough(hero, recipe, null)) return Result(hero)
    return change(hero) {
        recipe.needs.forEach { (item, count) -> remove(item, count) }
        here = here.copy(brew = Cauldron(id, random.nextLong(), here.skill(Skill.BREWING)))
    }
}

/** How the brew stands right now. */
fun World.brew(cauldron: Cauldron): Brew = Brewing.open(cauldron.seed).copy(acts = cauldron.acts)

/** Has the scroll read out. After that it cannot become a master brew any more. */
fun World.tell(hero: Hero): Hero = hero.brew?.let { hero.copy(brew = it.copy(told = true)) } ?: hero

/** What came of one deed. [made] is what was filled into bottles at the end. */
data class Brewed(val result: Result, val brew: Brew?, val made: String? = null, val count: Int = 0)

fun World.ladle(hero: Hero, act: Ladle, now: Moment): Brewed {
    val cauldron = hero.brew ?: return Brewed(Result(hero), null)
    val on = cauldron.copy(acts = cauldron.acts + act)
    val brew = brew(on)
    if (!brew.over) return Brewed(Result(hero.copy(brew = on)), brew)
    val recipe = content.recipes.getValue(cauldron.recipe)
    val quality = Brewing.quality(brew, cauldron.level, recipe.hard, cauldron.told)
    val graded = content.item(recipe.makes).kind == Kind.DRAUGHT
    val made = if (graded) content.made(recipe.makes, quality) else recipe.makes
    val count = if (graded) recipe.count else amount(recipe.count, quality)
    return Brewed(
        change(hero) {
            here = here.copy(brew = null)
            give(made, count)
            practise(Skill.BREWING, 14 + 4 * recipe.hard + 4 * quality.ordinal)
            val first = "brewed.${recipe.id}" !in here.seen
            here = here.copy(seen = here.seen + "brewed.${recipe.id}")
            experience(if (first) 24 else (7 + 2 * recipe.hard) * fading("brew", now) / 100)
            deed("brew", recipe.makes)
        },
        brew, made, count,
    )
}
