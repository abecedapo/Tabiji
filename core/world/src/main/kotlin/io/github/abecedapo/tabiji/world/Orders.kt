package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Quality
import kotlin.random.Random

/*
 * Mina's list. Every day three people want something, and they pay more than any stall. It is the same list
 * for everybody, so friends can share the work.
 */

const val ORDERS = 3

fun World.canOrder(hero: Hero): Boolean = can(hero, "orders")

/** The orders of this day. */
fun World.orders(now: Moment): List<Order> = content.orders.shuffled(Random(now.day * 7919)).distinctBy { it.by }.take(ORDERS)

fun World.filled(hero: Hero, order: Order, now: Moment): Boolean = hero.days["order.${order.id}"] == now.day

/** What counts for an order, the plain ones first, so that nobody loses a masterpiece by accident. Nothing poor. */
private fun World.fitting(hero: Hero, order: Order): List<String> =
    hero.bag.keys.filter { it.substringBefore('_') == order.item && (content.find(it)?.quality ?: Quality.NORMAL) >= Quality.NORMAL }.sortedBy { content.item(it).value }

/** How many pieces the hero could give. */
fun World.stock(hero: Hero, order: Order): Int = fitting(hero, order).sumOf(hero::count)

fun World.pay(order: Order): Int = content.item(order.item).value * order.count * 125 / 100 + 10

fun World.deliver(hero: Hero, id: String, now: Moment): Result {
    val order = orders(now).firstOrNull { it.id == id } ?: return Result(hero)
    if (!canOrder(hero) || filled(hero, order, now) || stock(hero, order) < order.count) return Result(hero)
    return change(hero) {
        var left = order.count
        for (item in fitting(hero, order)) {
            val n = minOf(left, here.count(item))
            if (n > 0) { remove(item, n); left -= n; news += News.Gave(item, n) }
        }
        here = here.copy(days = here.days + ("order.${order.id}" to now.day))
        coins(pay(order))
        experience(18)
        closer(order.by, 4)
        deed("order", order.item)
    }
}
