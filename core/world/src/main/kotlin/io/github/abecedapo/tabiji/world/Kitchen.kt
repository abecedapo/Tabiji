package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.Fire
import io.github.abecedapo.tabiji.rules.Pot
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import kotlin.random.Random

/*
 * Cooking. The main ingredient decides what a dish does, the heat decides how well. Its rules are in
 * core/rules/Cooking. Only the choices are saved, and the pot is built from them again.
 */

fun World.canCook(hero: Hero): Boolean = (content.place(hero.place).kitchen || has(hero, "hearth")) && can(hero, "cooking")

fun World.enough(hero: Hero, dish: Dish, main: Main): Boolean =
    dish.needs.all { (item, count) -> hero.count(item) >= count + if (main.item == item) main.count else 0 } && main in dish.choose && hero.count(main.item) >= main.count

/** Puts everything into the pot. */
fun World.put(hero: Hero, id: String, main: Main, random: Random): Result {
    val dish = content.dishes[id] ?: return Result(hero)
    if (!canCook(hero) || hero.pot != null || !enough(hero, dish, main)) return Result(hero)
    return change(hero) {
        dish.needs.forEach { (item, count) -> remove(item, count) }
        remove(main.item, main.count)
        here = here.copy(pot = Kettle(id, main.makes, Quality.MASTER, random.nextLong(), here.skill(Skill.COOKING)))
    }
}

/** How the pot stands right now. */
fun World.pot(kettle: Kettle): Pot {
    val dish = content.dishes.getValue(kettle.dish)
    return kettle.fires.fold(Cooking.light(kettle.seed, dish.low, dish.high, dish.stirs, kettle.level, dish.hard)) { p, f -> Cooking.turn(p, Fire.entries[f]) }
}

/** What came of one turn. [made] is the finished dish. */
data class Cooked(val result: Result, val pot: Pot?, val made: String? = null, val count: Int = 0)

fun World.cook(hero: Hero, fire: Fire, now: Moment): Cooked {
    val kettle = hero.pot ?: return Cooked(Result(hero), null)
    val on = kettle.copy(fires = kettle.fires + fire.ordinal)
    val pot = pot(on)
    if (!pot.over) return Cooked(Result(hero.copy(pot = on)), pot)
    val dish = content.dishes.getValue(kettle.dish)
    val quality = Cooking.quality(pot, kettle.best)
    val made = content.made(kettle.makes, quality)
    return Cooked(
        change(hero) {
            here = here.copy(pot = null)
            give(made, dish.count)
            practise(Skill.COOKING, 12 + 3 * dish.hard + 4 * quality.ordinal)
            val first = "cooked.${kettle.makes}" !in here.seen
            here = here.copy(seen = here.seen + "cooked.${kettle.makes}")
            experience(if (first) 20 else (5 + 2 * dish.hard) * fading("cook", now) / 100)
            deed("cook", kettle.makes)
        },
        pot, made, dish.count,
    )
}
