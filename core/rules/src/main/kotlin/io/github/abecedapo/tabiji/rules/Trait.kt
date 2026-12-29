package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/**
 * One thing that a piece of gear does and plain numbers cannot. Things from a workbench only show it in
 * fine quality and better. The first group works in fights, the second one everywhere else.
 */
@Serializable
enum class Trait(val title: String, val text: String) {
    FIRST("First blow", "Your first hit in a fight is always a critical one."),
    SHAKER("Shaker", "Every hit also takes 6 of the enemy's stance."),
    THORNS("Thorns", "A strike against your guard hurts the enemy as well."),
    SECOND("Second wind", "Once in a fight, a blow that would end it leaves you with 1 health."),
    CLEAR("Clear head", "You begin every fight with 2 more focus."),
    BITTER("Good belt", "A remedy also gives 1 focus and frees your arms."),
    RECKLESS("Reckless", "You hit a quarter harder. Everything also hurts you a little more."),

    /** The next four belong to weapons with a name. Nothing else has them. */
    ECHO("Echo", "In every third round your blade hits a second time."),
    PIERCE("Straight through", "Your hits ignore armour, plates and hardened skin."),
    BREATH("Long breath", "A spoken spell costs 3 focus instead of 4."),
    TURN("Turning leaf", "After a guard or a right brace, your next hit lands half again as hard."),

    QUIET("Quiet", "Animals notice your steps later."),
    EAR("Good ear", "Your first tap on a vein costs no light."),
    CALM("Calm line", "Jerks on the line are weaker."),
    GREEN("Green hand", "You find one more piece more often when you gather."),
    ;

    val fights: Boolean get() = this < QUIET
}
