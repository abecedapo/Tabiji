package io.github.abecedapo.tabiji.rules

/*
 * Coming close to an animal. It hears the ground, smells the wind and sees what moves. Every step is a
 * trade between distance and quiet, and the end is one shot, or only a long look.
 */

enum class Wind(val title: String, /** What it carries to the animal in one turn. */ val scent: Int) {
    AWAY("The wind blows into your face", 0), SIDE("The wind comes from the side", 7), TOWARDS("The wind is at your back", 22)
}

enum class Ground(val title: String, val noise: Int, val sight: Int) {
    MOSS("Moss", 5, 2), LEAVES("Dry leaves", 20, 2), OPEN("Open ground", 4, 18)
}

/** Senses in percent: the nose, the ears and the eyes. */
data class Beast(val id: String, val nose: Int, val ears: Int, val eyes: Int, val distance: Int)

enum class Move { STEP, WAIT, CIRCLE, SHOOT, LOOK }

enum class Shot { CLEAN, FAIR, POOR, MISSED }

enum class StalkEnd { SHOT, WATCHED, FLED, GONE }

data class Stalk(
    val beast: Beast, val random: Long, val distance: Int, val light: Int,
    val winds: List<Wind>, val grounds: List<Ground>,
    /** How much it has noticed. At 100 it runs. */
    val alert: Int = 0, val turn: Int = 0,
    /** Better aim from the weapon and the skill, and quieter feet, in percent. */
    val aim: Int = 0, val quiet: Int = 0,
    val shot: Shot? = null, val end: StalkEnd? = null,
) {
    val over: Boolean get() = end != null
    val wind: Wind get() = winds[turn % winds.size]
    val later: Wind get() = winds[(turn + 1) % winds.size]
    val ground: Ground get() = grounds[turn % grounds.size]

    /** What a shot from here would be. Nothing is left to chance, so the player can decide. */
    val chance: Shot get() = (104 + aim - 14 * distance - alert / 3).let { if (it >= 72) Shot.CLEAN else if (it >= 50) Shot.FAIR else if (it >= 30) Shot.POOR else Shot.MISSED }

    /** Close enough to see how it breathes. */
    val near: Boolean get() = distance <= 2
}

object Tracking {
    const val LIGHT = 12

    /** [aim] comes from the weapon. Whoever followed the wrong trail first has [lost] some light. */
    fun start(seed: Long, beast: Beast, skill: Int, aim: Int, quiet: Boolean, lost: Int = 0): Stalk {
        val random = SeededRandom(seed)
        val winds = buildList { var w = 1; repeat(LIGHT + 2) { w = (w + random.below(3) - 1).coerceIn(0, 2); add(Wind.entries[w]) } }
        val grounds = List(LIGHT + 2) { Ground.entries[random.below(3)] }
        return Stalk(beast, random.state, beast.distance, LIGHT - lost, winds, grounds, aim = aim + 2 * skill, quiet = (3 * skill + if (quiet) 25 else 0).coerceAtMost(60))
    }

    fun move(s: Stalk, move: Move): Stalk {
        check(!s.over)
        val random = SeededRandom(s.random)
        fun heard(noise: Int) = noise * s.beast.ears / 100 * (100 - s.quiet) / 100
        val scent = s.wind.scent * s.beast.nose / 100
        val jitter = random.between(0, 4)
        val after = when (move) {
            Move.STEP -> s.copy(distance = s.distance - 1, alert = s.alert + heard(s.ground.noise) + s.ground.sight * s.beast.eyes / 100 + scent + jitter)
            Move.WAIT -> s.copy(alert = s.alert - 16 + scent / 2 + jitter)
            // Going round keeps the distance and brings the wind to the right side for the rest of the way.
            Move.CIRCLE -> s.copy(alert = s.alert + heard(6) + jitter, winds = s.winds.map { Wind.entries[maxOf(0, it.ordinal - 1)] })
            Move.SHOOT -> s.copy(shot = s.chance, end = if (s.chance == Shot.MISSED) StalkEnd.FLED else StalkEnd.SHOT)
            Move.LOOK -> if (s.near) s.copy(end = StalkEnd.WATCHED) else s
        }.copy(random = random.state, turn = s.turn + 1)
        val calm = after.copy(alert = after.alert.coerceIn(0, 100))
        return calm.copy(end = calm.end ?: if (calm.alert >= 100 || calm.distance <= 0) StalkEnd.FLED else if (calm.turn >= calm.light) StalkEnd.GONE else null)
    }

    /** Somebody who thinks: goes round when the wind is bad, waits when it looks up. For tests. */
    fun best(s: Stalk): Move = when {
        s.chance == Shot.CLEAN -> Move.SHOOT
        s.turn + 1 >= s.light || s.alert >= 72 -> Move.SHOOT
        s.wind == Wind.TOWARDS || (s.wind == Wind.SIDE && s.later == Wind.TOWARDS) -> Move.CIRCLE
        s.ground == Ground.LEAVES && s.beast.ears >= 100 && s.alert > 20 || s.ground == Ground.OPEN && s.beast.eyes >= 100 && s.alert > 20 || s.alert >= 50 -> Move.WAIT
        else -> Move.STEP
    }
}
