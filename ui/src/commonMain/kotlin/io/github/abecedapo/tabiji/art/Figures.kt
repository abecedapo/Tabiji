package io.github.abecedapo.tabiji.art

import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Slot

/** What a player can choose from when creating a character: materials and hair drawings. */
object Looks {
    val skins = listOf("fair" to "Fair", "tan" to "Tan", "chestnut" to "Chestnut", "umber" to "Dark brown")
    val hairs = listOf("short" to "Short", "cropped" to "Cropped", "curly" to "Curly", "bob" to "Bob", "tied" to "Tied back", "bun" to "Bun", "long" to "Long")
    val hairColours = listOf("soot" to "Black", "umber" to "Brown", "rust" to "Auburn", "ember" to "Red", "wheat" to "Blond", "snow" to "White", "rose" to "Pink", "teal" to "Teal")
    val outfits = listOf("woad" to "Blue", "pine" to "Green", "plum" to "Plum", "madder" to "Red", "slate" to "Grey", "teal" to "Teal", "moss" to "Moss", "leather" to "Brown")
    val scarves = listOf("madder" to "Red", "amber" to "Yellow", "woad" to "Blue", "snow" to "White", "ember" to "Orange", "pine" to "Green", "plum" to "Plum", "rose" to "Pink")
}

/** Where a weapon sits, by the way it is held. The numbers belong to the arms in art/figure. */
private enum class Pose(val far: String, val hand: String, val near: String, val hold: Hold) {
    BLADE("arm.far.blade", "hand.blade", "arm.near.grip", Hold(82f, 76f, 24f, 0.92f)),
    BOW("arm.far.bow", "hand.bow", "arm.near.bow", Hold(103f, 63f, 0f, 1.2f, flip = true)),
    STAFF("arm.far.staff", "hand.staff", "arm.near.rest", Hold(91f, 71f, 0f, 1.28f)),
    /** Nothing in the hands. */
    EMPTY("arm.far.blade", "hand.blade", "arm.near.rest", Hold(0f, 0f, 0f, 1f)),
}

private val Torsos = mapOf("gambeson" to "torso.padded", "jerkin.leather" to "torso.leather", "vest.scale" to "torso.scale", "mail.chain" to "torso.mail", "coat.deer" to "torso.coat", "haori.plum" to "torso.haori", "cuirass.samurai" to "torso.cuirass")
private val Hats = mapOf("hat.straw" to "hat.straw.worn", "hood.ranger" to "hood.worn", "cap.scale" to "cap.scale.worn", "helm.kettle" to "helm.kettle.worn", "mask.clay" to "mask.clay.worn", "hat.sedge" to "hat.sedge.worn", "helm.kabuto" to "helm.kabuto.worn", "crown.regent" to "crown.regent.worn")
private val Shoes = mapOf("geta.tengu" to "legs.geta", "sandals.straw" to "legs.sandals")
private val Shield = Hold(54f, 80f, 0f, 0.72f)

/** Where the hands hold a rod, and where its tip is then, in the frame of a figure. */
private val Rod = Hold(80f, 78f, 0f, 1f)
val RodTip = 80f + 130f to 78f - 54f

/** Dresses a character: look and equipment become layers. Unknown things from a newer game are left out. */
fun ArtLibrary.figure(who: Appearance, content: Content, /** A rod in the hands instead of the weapon. */ rod: String? = null, /** What is in the hands is held like a sword, and not like a rod. */ sword: Boolean = false): Figure {
    val look = who.look
    fun worn(slot: Slot): Item? = who.worn[slot]?.let(content::find)
    val weapon = worn(Slot.WEAPON)?.takeIf { has(it.art) && rod == null }
    val pose = when {
        rod != null -> Pose.BLADE
        weapon == null -> Pose.EMPTY
        weapon.art.startsWith("bow") -> Pose.BOW
        weapon.art.startsWith("staff") -> Pose.STAFF
        else -> Pose.BLADE
    }
    val shield = worn(Slot.SHIELD).takeIf { rod == null }
    val hat = worn(Slot.HEAD)?.let { Hats[it.art] }
    val skin = look.skin.takeIf(::hasMaterial) ?: "fair"
    val colours = mapOf(
        "skin" to skin, "hair" to look.hairColour, "outfit" to look.outfit, "scarf" to look.scarf,
        "hand" to when (worn(Slot.HANDS)?.art) { null -> skin; "bracers.hide" -> if (worn(Slot.HANDS)?.variant == "copper") "clay" else "hide"; "gloves.oni" -> "madder"; else -> "leather" },
    ).filterValues(::hasMaterial)
    val hair = if (has("hair.${look.hair}")) look.hair else "short"
    return Figure(
        buildList {
            fun layer(id: String, variant: String? = null) = add(Layered(id, colours, variant?.takeIf { it in variantsOf(id) }))
            layer("scarf.back")
            if (hat != "hood.worn" && has("hair.$hair.back")) layer("hair.$hair.back")
            layer(worn(Slot.FEET)?.let { Shoes[it.art] ?: "legs.boots" } ?: "legs.shoes")
            layer(pose.far)
            layer(worn(Slot.BODY)?.let { Torsos[it.art] } ?: "torso.tunic", worn(Slot.BODY)?.variant)
            if (weapon != null) add(Layered(weapon.art, variant = weapon.variant, hold = pose.hold))
            if (rod != null) add(Layered(rod, hold = if (sword) Pose.BLADE.hold else Rod))
            layer(pose.hand)
            layer(if (shield != null) "arm.near.shield" else pose.near)
            if (shield != null) add(Layered(shield.art, variant = shield.variant, hold = Shield))
            layer("head")
            layer("scarf")
            if (hat != "hood.worn") layer("hair.$hair")
            if (hat != null) layer(hat)
        },
    )
}
