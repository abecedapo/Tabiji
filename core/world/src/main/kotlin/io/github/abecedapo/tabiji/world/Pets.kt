package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Role
import io.github.abecedapo.tabiji.rules.Taming
import io.github.abecedapo.tabiji.rules.Trait
import kotlin.random.Random

/*
 * Animals. They show themselves at certain places and hours, and somebody who reads their signs can win one over,
 * see core/rules/Taming. One travels along and helps, the others wait at home. A hungry one helps half as
 * much. None ever leaves.
 */

/** An animal is hungry after a real day on the road. At home somebody looks after it. */
const val HUNGER = 24 * 3_600_000L
const val TRAINING = 40

fun World.canTame(hero: Hero): Boolean = can(hero, "pets")

/** How many animals the hero has room for. */
fun World.stalls(hero: Hero): Int = if ("yard" in rooms(hero)) content.pets.size else 1

/** Somebody who shows itself here right now. */
fun World.shy(hero: Hero, now: Moment): Pet? = if (!canTame(hero)) null else
    content.pets.values.firstOrNull { it.place == hero.place && it.id !in hero.pets && (it.time.isEmpty() || now.part in it.time) && holds(hero, it.need, now) }

/** It comes once a day. After that it wants its peace. */
fun World.awaits(hero: Hero, pet: Pet, now: Moment): Boolean = hero.days["pet.${pet.id}"] != now.day

/** What the hero could offer it, its favourites first. */
fun World.treats(hero: Hero, pet: Pet): List<String> = hero.bag.keys.filter { val b = it.substringBefore('_'); b in pet.likes || b in pet.eats }.sortedBy { it.substringBefore('_') !in pet.likes }

/** Puts the food down. It is gone, whatever comes of it. */
fun World.lure(hero: Hero, id: String, food: String, now: Moment, random: Random): Pair<Result, Taming>? {
    val pet = shy(hero, now)?.takeIf { it.id == id && awaits(hero, it, now) } ?: return null
    if (food !in treats(hero, pet) || hero.pets.size >= stalls(hero)) return null
    return change(hero) {
        remove(food, 1)
        here = here.copy(days = here.days + ("pet.$id" to now.day))
    } to Taming.start(random.nextLong(), hero.shy[id] ?: 0, food.substringBefore('_') in pet.likes)
}

/** The end of a meeting. Whoever was not quite right is remembered kindly anyway. */
fun World.befriend(hero: Hero, id: String, taming: Taming, now: Moment): Result {
    val pet = content.pets[id] ?: return Result(hero)
    if (!taming.over || id in hero.pets) return Result(hero)
    return change(hero) {
        learn(pet.word)
        if (!taming.won) {
            here = here.copy(shy = here.shy + (id to maxOf(taming.memory, here.shy[id] ?: 0)))
            experience(8)
        } else {
            here = here.copy(shy = here.shy - id, pets = here.pets + (id to Mate(pet.name, fed = now.millis)), pet = here.pet ?: id)
            news += News.Tamed(id)
            experience(60)
            deed("tame", id)
        }
    }
}

fun World.rename(hero: Hero, id: String, name: String): Hero = hero.pets[id]?.let { p -> name.trim().take(World.NAME).takeIf { it.isNotEmpty() }?.let { hero.copy(pets = hero.pets + (id to p.copy(name = it))) } } ?: hero

fun World.dye(hero: Hero, id: String, coat: String?): Hero = hero.pets[id]?.takeIf { coat == null || coat in content.pets.getValue(id).coats }?.let { hero.copy(pets = hero.pets + (id to it.copy(coat = coat))) } ?: hero

/** Takes this animal along, or leaves all of them at home. They change places at home and with Hana. */
fun World.lead(hero: Hero, id: String?, now: Moment): Hero = if (id != null && id !in hero.pets) hero else
    // While it was at home somebody looked after it.
    hero.copy(pet = id, pets = if (id == null || id == hero.pet) hero.pets else hero.pets + (id to hero.pets.getValue(id).copy(fed = now.millis, hungry = false)))

/** Good food makes it stronger, but only once a day. */
fun World.feed(hero: Hero, id: String, food: String, now: Moment): Result {
    val pet = content.pets[id] ?: return Result(hero)
    val mine = hero.pets[id] ?: return Result(hero)
    if (food !in treats(hero, pet)) return Result(hero)
    val today = hero.days["fed.$id"] == now.day
    return change(hero) {
        remove(food, 1)
        here = here.copy(pets = here.pets + (id to mine.copy(fed = now.millis, hungry = false)), days = here.days + ("fed.$id" to now.day))
        if (!today) work(this@feed, id, if (food.substringBefore('_') in pet.likes) 16 else 8)
        deed("feed", id)
    }
}

/** Hana's lesson for one animal, once a day. */
fun World.canTrain(hero: Hero, id: String, now: Moment): Boolean = hero.pets[id]?.let { it.level < Raising.MAX && Moment(it.trained).day != now.day } == true && hero.coins >= TRAINING

fun World.train(hero: Hero, id: String, now: Moment): Result = if (!canTrain(hero, id, now)) Result(hero) else change(hero) {
    coins(-TRAINING)
    here = here.copy(pets = here.pets + (id to here.pets.getValue(id).copy(trained = now.millis)))
    work(this@train, id, 24)
}

/** Levels at which it still has to choose what it learns. */
fun World.open(hero: Hero, id: String): List<Int> = hero.pets[id]?.let { p -> Raising.CHOICES.filter { it <= p.level && it !in p.learned } }.orEmpty()

fun World.teach(hero: Hero, id: String, level: Int, ability: String): Hero {
    val pet = content.pets[id] ?: return hero
    if (level !in open(hero, id) || pet.learns[Raising.CHOICES.indexOf(level)].none { it.id == ability }) return hero
    return hero.copy(pets = hero.pets + (id to hero.pets.getValue(id).let { it.copy(learned = it.learned + (level to ability)) }))
}

/** What an animal adds by itself at this level, without its abilities. */
fun talent(role: Role, level: Int): Bonus = when (role) {
    Role.TRACKER -> Bonus(tracking = 1 + level / 7, perception = 1 + level / 10)
    Role.GUARD -> Bonus(defense = 2 + level / 3, health = 4 + level / 2)
    Role.GATHERER -> Bonus(gathering = 1 + level / 7, healing = 1 + level / 4)
    Role.FINDER -> Bonus(critical = 2 + level / 5, perception = 1 + level / 10)
    Role.FISHER -> Bonus(fishing = 1 + level / 7, health = 2 + level / 3)
}

/** Everything the animal at the side of the hero adds. */
fun World.petBonus(hero: Hero): Bonus {
    val (pet, mine) = beside(hero) ?: return Bonus()
    val all = mine.learned.values.mapNotNull { content.abilities[it]?.bonus }.fold(talent(pet.role, mine.level)) { a, b -> a + b }
    return if (mine.hungry) all.half() else all
}

fun World.petTraits(hero: Hero): Set<Trait> = beside(hero)?.second?.takeIf { !it.hungry }?.learned?.values?.mapNotNullTo(LinkedHashSet()) { content.abilities[it]?.trait }.orEmpty()

fun World.beside(hero: Hero): Pair<Pet, Mate>? = hero.pet?.let { id -> content.pets[id]?.let { p -> hero.pets[id]?.let { p to it } } }

/** Whether the animal helps with a search today. */
internal fun World.sniffs(hero: Hero): Int = beside(hero)?.takeIf { !it.second.hungry }?.let { (p, _) -> when (p.role) { Role.FINDER -> 100; Role.GATHERER -> 50; else -> 0 } } ?: 0

internal fun starve(hero: Hero, now: Moment): Hero {
    val pet = hero.pets[hero.pet ?: return hero] ?: return hero
    return if (pet.hungry || now.millis - pet.fed < HUNGER) hero else hero.copy(pets = hero.pets + (hero.pet to pet.copy(hungry = true)))
}

internal fun World.Change.work(world: World, id: String, amount: Int) {
    val before = here.pets[id] ?: return
    val after = before.copy(work = minOf(Raising.start(Raising.MAX), before.work + amount))
    here = here.copy(pets = here.pets + (id to after))
    if (after.level > before.level) news += News.Grown(id, after.level)
}
