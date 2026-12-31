package io.github.abecedapo.tabiji.rules

/** Somebody who knows so many percent of what is asked. The strength of every enemy is set with the help of them. */
class Learner(private val knows: Int) {
    fun act(s: FightState, seat: Int, random: SeededRandom): Deed {
        val me = s.fighters[seat]
        val roll = random.below(100)
        return when {
            s.yours -> if (me.canDrink && me.hp * 5 < me.maxHp * 2) Deed.DRINK else if (roll < knows) Deed.HIT else Deed.MISS
            // Against the clock a little less goes well than without it.
            roll < knows * 9 / 10 -> Deed.BLOCK
            roll < knows * 9 / 10 + 12 -> Deed.GRAZE
            else -> Deed.OPEN
        }
    }

    fun play(start: FightState): FightState {
        val random = SeededRandom(start.seed * 31 + knows)
        var s = start
        while (!s.over) s = Fight.resolve(s, s.activeSeats.associateWith { act(s, it, random) }).state
        return s
    }
}
