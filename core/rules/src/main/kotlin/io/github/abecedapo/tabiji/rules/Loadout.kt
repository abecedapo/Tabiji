package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/**
 * What a character brings into a fight. The defaults are the standard fighter of a practice fight.
 * Everything is a whole number, and [safe] keeps a damaged save from breaking the rules.
 */
@Serializable
data class Loadout(
    val health: Int = 60,
    val attack: Int = 20,
    val defense: Int = 20,
    /** Chance of a critical hit in percent. */
    val critical: Int = 10,
    /** Strength of breaking the stance in percent. */
    val breaking: Int = 100,
    /** How much health one potion restores. */
    val healing: Int = 28,
    val potions: Int = 2,
    /** Damage taken in percent. This is where the chosen difficulty works, for each player alone. */
    val taken: Int = 100,
    val traits: Set<Trait> = emptySet(),
    /** What this fighter has learned: see [Fight]. */
    val skills: Set<Choice> = emptySet(),
    /** So many right answers in a row a fight begins with, plus one, before traits. */
    val focus: Int = 1,
    /** This fighter can read some kanji, so some blows carry a sign. */
    val signs: Boolean = false,
) {
    /** Every so many right answers in a row are a spell, for somebody who has learned it. */
    val spell: Int get() = if (Choice.SPELL !in skills) 0 else if (Trait.BREATH in traits) 3 else 4

    val safe: Loadout
        get() = copy(
            health = health.coerceIn(1, 999), attack = attack.coerceIn(1, 999), defense = defense.coerceIn(0, 999), critical = critical.coerceIn(0, 75),
            breaking = breaking.coerceIn(10, 400), healing = healing.coerceIn(1, 999), potions = potions.coerceIn(0, 5), taken = taken.coerceIn(50, 200), focus = focus.coerceIn(0, 4),
        )
}
