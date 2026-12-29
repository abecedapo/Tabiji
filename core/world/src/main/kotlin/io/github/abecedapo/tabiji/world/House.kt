package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Skill

/*
 * The house in Sakura Valley, its garden, and the museum down the street. Two friends have one house and one
 * collection. Whatever one of them does there travels to the other as a mark, over the same list as the steps of
 * a quest: room.ID, plant.BED.HOUR.CROP and gave.ITEM. An older version does not know them and leaves them alone.
 */

const val BEDS = 4
const val SHELF = 6
const val CHEST = 120

internal const val ROOM = "room."
internal const val PLANT = "plant."
internal const val GAVE = "gave."
private const val HOUR = 3_600_000L

fun isMark(step: String): Boolean = step.startsWith(ROOM) || step.startsWith(PLANT) || step.startsWith(GAVE)

/** What stands in a bed. [planted] is the hour in which it was put there. */
data class Bed(val index: Int, val crop: Crop, val planted: Long, val by: String?) {
    val ripe: Long get() = (planted + crop.hours) * HOUR
    fun ready(now: Moment): Boolean = now.millis >= ripe
}

fun World.rooms(hero: Hero): Set<String> = hero.marks.mapNotNullTo(LinkedHashSet()) { m -> m.step.takeIf { it.startsWith(ROOM) }?.removePrefix(ROOM)?.takeIf { it in content.rooms } }

/** Everything in the museum, from both friends. */
fun World.given(hero: Hero): Set<String> = hero.marks.mapNotNullTo(LinkedHashSet()) { m -> m.step.takeIf { it.startsWith(GAVE) }?.removePrefix(GAVE)?.takeIf { it in content.wanted } }

/** The house belongs to the hero. */
fun World.lives(hero: Hero): Boolean = HOME_STEP in hero.doneSteps

fun World.atHome(hero: Hero): Boolean = content.place(hero.place).home && lives(hero)

internal fun World.has(hero: Hero, room: String): Boolean = atHome(hero) && room in rooms(hero)

// ---- Rooms

/** Rooms that can be built next, and those that are there. */
fun World.plans(hero: Hero): List<Room> = rooms(hero).let { have -> content.rooms.values.filter { it.id in have || it.after == null || it.after in have } }

fun World.canAdd(hero: Hero, room: Room): Boolean =
    atHome(hero) && room.id !in rooms(hero) && room in plans(hero) && hero.coins >= room.coins && room.needs.all { (item, count) -> hero.count(item) >= count }

fun World.add(hero: Hero, id: String): Result {
    val room = content.rooms[id] ?: return Result(hero)
    if (!canAdd(hero, room)) return Result(hero)
    return change(hero) {
        coins(-room.coins)
        room.needs.forEach { (item, count) -> remove(item, count) }
        here = here.copy(marks = here.marks + Done(ROOM + id))
        news += News.Built(id, null)
        experience(ROOM_XP)
        deed("room", id)
    }
}

// ---- The chest

fun World.stow(hero: Hero, id: String, count: Int): Result {
    if (!atHome(hero) || content.item(id).kind == Kind.QUEST || count !in 1..hero.count(id)) return Result(hero)
    if (id !in hero.chest && hero.chest.size >= CHEST) return Result(hero, listOf(News.Said("The chest is full.")))
    return change(hero) { remove(id, count); here = here.copy(chest = here.chest + (id to (here.chest[id] ?: 0) + count)) }
}

fun World.fetch(hero: Hero, id: String, count: Int): Result {
    val there = hero.chest[id] ?: 0
    if (!atHome(hero) || count !in 1..there) return Result(hero)
    if (hero.count(id) == 0 && space(hero) <= 0) return Result(hero, listOf(News.Said("Your bag is full.")))
    return Result(hero.copy(chest = if (there == count) hero.chest - id else hero.chest + (id to there - count), bag = hero.bag + (id to hero.count(id) + count)))
}

// ---- The shelf

fun World.canShow(hero: Hero): Boolean = has(hero, "shelf")

/** Puts a keepsake on the shelf, or takes it back into the bag. Each one is good for the heart, but only once. */
fun World.show(hero: Hero, id: String): Result {
    if (!canShow(hero)) return Result(hero)
    if (id in hero.shelf) return change(hero) { here = here.copy(shelf = here.shelf - id, bag = here.bag + (id to here.count(id) + 1)) }
    if (content.item(id).kind != Kind.KEEPSAKE || hero.count(id) == 0 || hero.shelf.size >= SHELF) return Result(hero)
    return change(hero) { remove(id, 1); here = here.copy(shelf = here.shelf + id) }
}

// ---- The bath

fun World.canBathe(hero: Hero, now: Moment): Boolean = has(hero, "bath") && hero.days["bath"] != now.day

/** Works like a meal, once a day. */
fun World.bathe(hero: Hero, now: Moment): Result = if (!canBathe(hero, now)) Result(hero) else change(hero) {
    here = here.copy(meal = BATH, mealUntil = now.millis + Moment.DAY, days = here.days + ("bath" to now.day))
    news += News.Said("The water is as hot as it should be. It lasts for an hour, or until your next fight.")
}

// ---- The garden

fun World.canGarden(hero: Hero): Boolean = has(hero, "garden")

/** The newest plant in each bed that this hero has not harvested yet. */
fun World.beds(hero: Hero): List<Bed?> = planted(hero).let { all -> List(BEDS) { i -> all[i]?.takeIf { hero.reaped["$i"] != it.planted } } }

private fun World.bed(m: Done): Bed? {
    val (bed, hour, crop) = m.step.removePrefix(PLANT).split('.', limit = 3).takeIf { m.step.startsWith(PLANT) && it.size == 3 } ?: return null
    val index = bed.toIntOrNull()?.takeIf { it in 0 until BEDS } ?: return null
    return Bed(index, content.crops[crop] ?: return null, hour.toLongOrNull() ?: return null, m.by)
}

/** Two plants of the same hour in one bed: both devices have to see the same one. */
private val newer = compareBy<Bed> { it.planted }.thenBy { it.crop.item }

private fun World.planted(hero: Hero): Map<Int, Bed> = hero.marks.mapNotNull { bed(it) }.groupBy { it.index }.mapValues { it.value.maxWith(newer) }

/** One piece is the seed. */
fun World.plant(hero: Hero, index: Int, item: String, now: Moment): Result {
    val crop = content.crops[item] ?: return Result(hero)
    if (!canGarden(hero) || index !in 0 until BEDS || beds(hero)[index] != null || hero.count(item) == 0) return Result(hero)
    val hour = now.millis / HOUR
    // The same bed twice within one hour would be the same mark.
    if ((planted(hero)[index]?.planted ?: 0) >= hour) return Result(hero)
    return change(hero) {
        remove(item, 1)
        here = here.copy(marks = here.marks.filter { m -> bed(m)?.index != index } + Done("$PLANT$index.$hour.$item"))
        deed("plant", item)
    }
}

/** Both friends harvest their own share. */
fun World.harvest(hero: Hero, index: Int, now: Moment): Result {
    val bed = beds(hero).getOrNull(index) ?: return Result(hero)
    if (!canGarden(hero) || !bed.ready(now)) return Result(hero)
    return change(hero) { reap(this, bed); experience(HARVEST_XP); practise(Skill.GATHERING, 4); deed("harvest", bed.crop.item) }
}

private fun reap(change: World.Change, bed: Bed) = with(change) {
    here = here.copy(reaped = here.reaped + ("${bed.index}" to bed.planted))
    give(bed.crop.item, bed.crop.gives)
}

// ---- The museum

/** Things in the bag that the museum does not have yet. The plainest piece of each. */
fun World.offers(hero: Hero): List<String> {
    if (!content.place(hero.place).museum || MUSEUM_STEP !in hero.doneSteps) return emptyList()
    val there = given(hero)
    return hero.bag.keys.filter { base(it) in content.wanted && base(it) !in there }.sortedBy { content.item(it).value }.distinctBy(::base)
}

private fun base(id: String) = id.substringBefore('_')

fun World.donate(hero: Hero, id: String): Result {
    if (id !in offers(hero)) return Result(hero)
    return change(hero) {
        remove(id, 1)
        here = here.copy(marks = here.marks + Done(GAVE + base(id)))
        news += News.Donated(base(id), null)
        experience(GIFT_XP + GIFT_XP * content.item(id).rarity.ordinal)
        closer(CURATOR, 2)
        deed("give", id)
        halls(this@donate)
    }
}

/** A case is full, no matter who brought the last piece. Each friend gets the thanks once. */
private fun World.Change.halls(world: World) {
    val there = world.given(here)
    for (hall in world.content.halls) {
        if ("hall.${hall.id}" in here.claimed || !there.containsAll(hall.items)) continue
        here = here.copy(claimed = here.claimed + "hall.${hall.id}")
        news += News.Said(hall.text)
        hall.gives.forEach { (item, count) -> give(item, count) }
        coins(hall.coins)
        experience(HALL_XP)
    }
}

// ---- What the friend did

/** Takes in a mark that came from the friend. */
internal fun World.Change.mark(world: World, step: String, by: String) {
    if (here.marks.any { it.step == step }) return
    val mark = Done(step, by, sent = true)
    val id = step.substringAfter('.')
    when {
        step.startsWith(ROOM) -> if (id in world.content.rooms) { here = here.copy(marks = here.marks + mark); news += News.Built(id, by) }
        step.startsWith(GAVE) -> if (id in world.content.wanted) { here = here.copy(marks = here.marks + mark); news += News.Donated(id, by); halls(world) }
        else -> {
            val new = world.bed(mark) ?: return
            val old = world.beds(here)[new.index]
            if (old != null && newer.compare(old, new) > 0) return
            // The friend has cleared the bed, so the share of this hero lies in a basket.
            if (old != null && new.planted >= old.planted + old.crop.hours) reap(this, old)
            here = here.copy(marks = here.marks.filter { m -> world.bed(m)?.index != new.index || m.by == null && !m.sent } + mark)
        }
    }
}

const val HOME_STEP = "empty.key"
const val MUSEUM_STEP = "paper.aya"
const val CURATOR = "aya"
const val BATH = "bath"
private const val ROOM_XP = 40
private const val HARVEST_XP = 8
private const val GIFT_XP = 10
private const val HALL_XP = 100
