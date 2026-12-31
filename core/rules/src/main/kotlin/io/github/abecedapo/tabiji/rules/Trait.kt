package io.github.abecedapo.tabiji.rules

import kotlinx.serialization.Serializable

/**
 * One thing that a piece of gear does and plain numbers cannot. Things from a workbench only show it in
 * fine quality and better. The first group works in fights, the second one everywhere else.
 */
@Serializable
enum class Trait(val title: String, val text: String) {
    FIRST("First blow", "Your first hit in a fight is always a critical one."),
    SHAKER("Shaker", "Every right answer also shakes the enemy's balance."),
    THORNS("Thorns", "When you block a strike, the enemy gets hurt as well."),
    SECOND("Second wind", "Once in a fight, a blow that would end it leaves you with 1 health."),
    CLEAR("Clear head", "You begin every fight as if you had 2 right answers in a row."),
    BITTER("Good belt", "A remedy also counts as a right answer and frees your arms."),
    RECKLESS("Reckless", "You hit a quarter harder. Everything also hurts you a little more."),

    /** The next four belong to weapons with a name. Nothing else has them. */
    ECHO("Echo", "With every third right answer in a row your blade hits a second time."),
    PIERCE("Straight through", "Your hits ignore armour, plates and hardened skin."),
    BREATH("Long breath", "Every third right answer in a row is a spell, not only every fourth."),
    TURN("Turning leaf", "After a blow that you block, your next hit lands half again as hard."),

    QUIET("Quiet", "Animals notice your steps later."),
    EAR("Good ear", "Your first tap on a vein costs no light."),
    CALM("Calm line", "Jerks on the line are weaker."),
    GREEN("Green hand", "You find one more piece more often when you gather."),
    ;

    val fights: Boolean get() = this < QUIET
}
