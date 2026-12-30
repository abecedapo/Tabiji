package io.github.abecedapo.tabiji.world

import kotlinx.serialization.Serializable

/*
 * Everything that happens between friends who do not travel together: trades, milestones and what a profile shows.
 * A friend is somebody one knows. The companion is the one friend with whom house and story are shared.
 */

enum class TradeState { OPEN, DONE, DECLINED, WITHDRAWN }

/** A trade as the server knows it. [mine] means that this player proposed it. */
data class Trade(val id: String, val with: String, val name: String, val mine: Boolean, val item: String, val count: Int, val wants: String, val wanted: Int, val state: TradeState)

/**
 * This player's side of a trade. What was put on the table lies here until the server has decided, so it is never
 * in two bags at once, and never in none.
 */
@Serializable
data class Deal(val id: String, val with: String, val name: String, val mine: Boolean, val item: String, val count: Int, val wants: String, val wanted: Int, /** The server knows about it. */ val sent: Boolean = false) {
    /** What this player put down, and what they get for it. */
    val down: Pair<String, Int> get() = if (mine) item to count else wants to wanted
    val back: Pair<String, Int> get() = if (mine) wants to wanted else item to count
}

/** In trades coins are a thing like any other. */
const val COINS = "coins"
const val MOST_TRADED = 999
const val MOST_DEALS = 10

fun World.known(item: String): Boolean = item == COINS || content.find(item) != null

/** How many of this could be put on the table. */
fun World.spare(hero: Hero, item: String): Int = if (item == COINS) hero.coins else if (content.find(item)?.tradable == true) hero.count(item) else 0

private fun World.Change.move(item: String, count: Int) = if (item == COINS) coins(count) else if (count > 0) give(item, count) else remove(item, -count)

/** Puts something on the table for a friend. */
fun World.offer(hero: Hero, id: String, with: String, name: String, item: String, count: Int, wants: String, wanted: Int): Result {
    val fine = count in 1..minOf(MOST_TRADED, spare(hero, item)) && wanted in 1..MOST_TRADED && item != wants && (wants == COINS || content.find(wants)?.tradable == true)
    if (!fine || hero.deals.size >= MOST_DEALS || hero.deals.any { it.id == id }) return Result(hero)
    return change(hero) {
        move(item, -count)
        here = here.copy(deals = here.deals + Deal(id, with, name, true, item, count, wants, wanted), exchanges = here.exchanges + 1)
    }.copy(news = emptyList())
}

/** Agrees to the trade of a friend. It counts once the server says so as well. */
fun World.agree(hero: Hero, trade: Trade): Result {
    if (trade.mine || trade.state != TradeState.OPEN || spare(hero, trade.wants) < trade.wanted || hero.deals.any { it.id == trade.id } || "trade.${trade.id}" in hero.claimed || !known(trade.item)) return Result(hero)
    return change(hero) {
        move(trade.wants, -trade.wanted)
        here = here.copy(deals = here.deals + Deal(trade.id, trade.with, trade.name, false, trade.item, trade.count, trade.wants, trade.wanted), exchanges = here.exchanges + 1)
    }.copy(news = emptyList())
}

/** The server has heard of these. */
fun World.dealt(hero: Hero, ids: Collection<String>): Hero = if (ids.isEmpty()) hero else hero.copy(deals = hero.deals.map { if (it.id in ids) it.copy(sent = true) else it })

/** Pays out what the server has decided. Whatever did not happen comes back. */
fun World.settleTrades(hero: Hero, trades: List<Trade>): Result {
    val ready = hero.deals.mapNotNull { d -> trades.firstOrNull { it.id == d.id }?.takeIf { it.state != TradeState.OPEN }?.let { d to (it.state == TradeState.DONE) } }
    if (ready.isEmpty()) return Result(hero)
    return change(hero) {
        ready.forEach { (d, done) ->
            here = here.copy(deals = here.deals - d, exchanges = here.exchanges + 1, claimed = here.claimed + "trade.${d.id}")
            (if (done) d.back else d.down).let { (item, count) -> move(item, count) }
        }
    }
}

/** A trade that the server will never know, for example because the friendship is over. */
fun World.takeBack(hero: Hero, id: String): Result {
    val d = hero.deals.firstOrNull { it.id == id } ?: return Result(hero)
    return change(hero) {
        here = here.copy(deals = here.deals - d, exchanges = here.exchanges + 1)
        d.down.let { (item, count) -> move(item, count) }
    }
}

/** A gift that could not be delivered. */
fun World.returned(hero: Hero, id: String): Result {
    val p = hero.outbox.firstOrNull { it.id == id } ?: return Result(hero)
    return change(hero) {
        here = here.copy(outbox = here.outbox - p, exchanges = here.exchanges + 1)
        give(p.item, p.count)
    }
}

// ---- Milestones

@Serializable
data class Feat(val id: String, val name: String, val text: String, val measure: String, val goals: List<Int>, /** Only shown to others by somebody who shares what they learn. */ val learning: Boolean = false)

/** [reached] of the three goals. */
data class FeatView(val feat: Feat, val value: Int, val reached: Int) {
    val next: Int? get() = feat.goals.getOrNull(reached)
}

/** Everything that can be counted about a hero. Nothing of it is saved, because all of it follows from the save. */
fun World.measures(hero: Hero): Map<String, Int> = mapOf(
    "places" to hero.known.size,
    "quests" to hero.started.count { q -> content.quests.getValue(q).steps.all { it.id in hero.doneSteps } },
    "level" to hero.level,
    "bonds" to hero.bonds.count { it.value >= 30 },
    "fish" to hero.catches.size,
    "wins" to hero.foes.values.sum(),
    "foes" to hero.foes.count { it.value > 0 },
    "depth" to maxOf(0, hero.depth, hero.deepest.values.maxOrNull() ?: 0),
    "craft" to (hero.skills.keys.maxOfOrNull(hero::skill) ?: 1),
    "beasts" to hero.beasts.values.sumOf { it.seen },
    "pets" to hero.pets.size,
    "rooms" to rooms(hero).size,
    "museum" to given(hero).size,
    "lessons" to hero.learned.count { it.startsWith("lesson.") },
    "chapters" to hero.learned.count { it.startsWith("chapter.") },
    "words" to hero.words.size,
    "firsts" to hero.ribbons.filterKeys { it.endsWith(".1") }.values.sum(),
    "ribbons" to hero.ribbons.values.sum(),
    "duels" to content.rivals.count { (hero.duels[it.being] ?: 0) > 0 },
    "friendduels" to (hero.duels[FRIENDS] ?: 0),
)

fun World.feats(hero: Hero): List<FeatView> = measures(hero).let { m -> content.feats.map { f -> m.getValue(f.measure).let { v -> FeatView(f, v, f.goals.count { v >= it }) } } }

/** What a profile shows besides the figure. Everything in here may be seen by friends, so nothing private belongs here. */
@Serializable
data class Sheet(
    val region: String = "", val numbers: Map<String, Int> = emptyMap(), /** Milestones by their id, with the goals that were reached. */ val feats: Map<String, Int> = emptyMap(),
    val rooms: List<String> = emptyList(), val shelf: List<String> = emptyList(), /** Kind, name, level and coat. */ val pets: List<List<String>> = emptyList(), val beds: List<String> = emptyList(),
)

/** [learning] is false for somebody who keeps to themselves what they learn. */
fun World.sheet(hero: Hero, learning: Boolean): Sheet {
    val hidden = if (learning) emptySet() else content.feats.filter { it.learning }.mapTo(HashSet()) { it.measure }
    return Sheet(
        region = content.place(hero.place).region,
        numbers = measures(hero).filterKeys { it !in hidden },
        feats = feats(hero).filter { it.reached > 0 && it.feat.measure !in hidden }.associate { it.feat.id to it.reached },
        rooms = rooms(hero).toList(), shelf = hero.shelf,
        pets = hero.pets.map { (id, m) -> listOf(id, m.name, "${m.level}", m.coat.orEmpty()) },
        beds = beds(hero).mapNotNull { it?.crop?.item },
    )
}
