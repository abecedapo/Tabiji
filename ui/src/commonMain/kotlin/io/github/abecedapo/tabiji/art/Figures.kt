package io.github.abecedapo.tabiji.art

import io.github.abecedapo.tabiji.world.Appearance
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Item
import io.github.abecedapo.tabiji.world.Look
import io.github.abecedapo.tabiji.world.Slot
import kotlin.random.Random

/** One part of a look: what can be chosen, and how it is read and changed. Colours are materials, everything else is a drawing. */
class LookPart(val title: String, val colour: Boolean, val options: List<Pair<String, String>>, val get: (Look) -> String, val set: (Look, String) -> Look)

/** What a player can choose from, at the beginning and at any time later. */
object Looks {
    private val cloth = listOf("woad" to "Blue", "sky" to "Light blue", "teal" to "Teal", "pine" to "Green", "moss" to "Moss", "sage" to "Sage", "wheat" to "Straw", "amber" to "Yellow", "ember" to "Orange", "madder" to "Red", "rose" to "Pink", "plum" to "Plum", "leather" to "Brown", "linen" to "Linen", "snow" to "White", "ash" to "Light grey", "slate" to "Grey", "soot" to "Black")
    private val none = "none" to "None"

    val skin = LookPart("Skin", true, listOf("pale" to "Pale", "fair" to "Fair", "honey" to "Honey", "tan" to "Tan", "chestnut" to "Chestnut", "umber" to "Dark brown", "deep" to "Deep brown"), { it.skin }, { l, v -> l.copy(skin = v) })
    val eyes = LookPart("Eyes", false, listOf("dot" to "Plain", "round" to "Wide", "happy" to "Happy", "calm" to "Calm", "stern" to "Stern", "lashes" to "Lashes", "brows" to "Strong brows"), { it.eyes }, { l, v -> l.copy(eyes = v) })
    val mouth = LookPart("Mouth", false, listOf("smile" to "Smile", "grin" to "Grin", "straight" to "Straight", "smirk" to "Smirk", "oh" to "Surprised", "pout" to "Pout"), { it.mouth }, { l, v -> l.copy(mouth = v) })
    val mark = LookPart("Face", false, listOf(none, "freckles" to "Freckles", "blush" to "Red cheeks", "scar" to "Scar", "paint" to "War paint", "plaster" to "Plaster", "glasses" to "Glasses", "patch" to "Eye patch"), { it.mark }, { l, v -> l.copy(mark = v) })
    val beard = LookPart("Beard", false, listOf(none, "moustache" to "Moustache", "goatee" to "Goatee", "short" to "Short", "full" to "Full"), { it.beard }, { l, v -> l.copy(beard = v) })
    val hair = LookPart(
        "Hair", false, listOf("short" to "Short", "cropped" to "Cropped", "undercut" to "Undercut", "swept" to "Swept", "spiky" to "Spiky", "curly" to "Curly", "afro" to "Afro", "bob" to "Bob", "fringe" to "Fringe", "wavy" to "Wavy", "long" to "Long", "tied" to "Tied back", "braid" to "Braid", "twin" to "Two tails", "bun" to "Bun", "topknot" to "Topknot", "bald" to "Bald"),
        { it.hair }, { l, v -> l.copy(hair = v) },
    )
    val hairColour = LookPart("Hair colour", true, listOf("soot" to "Black", "umber" to "Brown", "oak" to "Light brown", "rust" to "Auburn", "ember" to "Red", "wheat" to "Blond", "ash" to "Grey", "snow" to "White", "rose" to "Pink", "madder" to "Crimson", "plum" to "Violet", "woad" to "Blue", "sky" to "Light blue", "teal" to "Teal", "moss" to "Green"), { it.hairColour }, { l, v -> l.copy(hairColour = v) })
    val band = LookPart("On the head", false, listOf(none, "headband" to "Headband", "ribbon" to "Ribbon", "flower" to "Flower", "feather" to "Feather", "ears" to "Fox ears", "goggles" to "Goggles"), { it.band }, { l, v -> l.copy(band = v) })
    val top = LookPart("Clothes", false, listOf("tunic" to "Tunic", "hem" to "Tunic with a border", "wrap" to "Wrapped jacket", "vest" to "Shirt and vest", "robe" to "Long robe"), { it.top }, { l, v -> l.copy(top = v) })
    val outfit = LookPart("Colour of the clothes", true, cloth, { it.outfit }, { l, v -> l.copy(outfit = v) })
    val trousers = LookPart("Trousers", true, cloth, { it.trousers }, { l, v -> l.copy(trousers = v) })
    val neck = LookPart("Around the neck", false, listOf(none, "scarf" to "Scarf", "cape" to "Cape", "beads" to "Beads"), { it.neck }, { l, v -> l.copy(neck = v) })
    val scarf = LookPart("Second colour", true, cloth, { it.scarf }, { l, v -> l.copy(scarf = v) })

    /** One page of choices at a time. */
    val pages: List<Pair<String, List<LookPart>>> = listOf(
        "Hair" to listOf(hair, hairColour), "Face" to listOf(skin, eyes, mouth), "Details" to listOf(mark, beard, band), "Clothes" to listOf(top, outfit, trousers), "Extras" to listOf(neck, scarf),
    )
    val all: List<LookPart> = pages.flatMap { it.second }

    /** Every part by chance, but beards and marks stay rare enough to be something special. */
    fun random(random: Random): Look = all.fold(Look()) { look, part ->
        val rare = part == beard || part == mark || part == band
        if (rare && random.nextInt(3) > 0) part.set(look, "none") else part.set(look, part.options.random(random).first)
    }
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

/** Dresses a character: look and equipment become layers. Armour covers the clothes. Unknown things from a newer game are left out. */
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
        "skin" to skin, "hair" to look.hairColour, "outfit" to look.outfit, "scarf" to look.scarf, "trousers" to look.trousers,
        "hand" to when (worn(Slot.HANDS)?.art) { null -> skin; "bracers.hide" -> if (worn(Slot.HANDS)?.variant == "copper") "clay" else "hide"; "gloves.oni" -> "madder"; else -> "leather" },
    ).filterValues(::hasMaterial)
    val hair = if (look.hair == "bald") null else if (has("hair.${look.hair}")) look.hair else "short"
    val body = worn(Slot.BODY)?.let { Torsos[it.art] }
    // A vest leaves the sleeves of the shirt.
    val sleeves = if (body == null && look.top == "vest") colours + ("outfit" to "linen") else colours
    return Figure(
        buildList {
            fun layer(id: String, variant: String? = null, dyed: Map<String, String> = colours) { if (has(id)) add(Layered(id, dyed, variant?.takeIf { it in variantsOf(id) })) }
            if (look.neck == "scarf") layer("scarf.back") else if (look.neck == "cape") layer("cape.back")
            if (hat != "hood.worn" && hair != null) layer("hair.$hair.back")
            layer(worn(Slot.FEET)?.let { Shoes[it.art] ?: "legs.boots" } ?: "legs.shoes")
            layer(pose.far, dyed = sleeves)
            layer(body ?: "torso.${look.top}".takeIf(::has) ?: "torso.tunic", worn(Slot.BODY)?.variant)
            if (weapon != null) add(Layered(weapon.art, variant = weapon.variant, hold = pose.hold))
            if (rod != null) add(Layered(rod, hold = if (sword) Pose.BLADE.hold else Rod))
            layer(pose.hand, dyed = sleeves)
            layer(if (shield != null) "arm.near.shield" else pose.near, dyed = sleeves)
            if (shield != null) add(Layered(shield.art, variant = shield.variant, hold = Shield))
            layer("head")
            layer("eyes.${look.eyes}".takeIf(::has) ?: "eyes.dot")
            layer("beard.${look.beard}")
            layer("mouth.${look.mouth}".takeIf(::has) ?: "mouth.smile")
            layer("mark.${look.mark}")
            when (look.neck) { "scarf" -> layer("scarf"); "cape" -> layer("cape"); "beads" -> layer("beads") }
            if (hat != "hood.worn" && hair != null) layer("hair.$hair")
            if (hat == null) layer("band.${look.band}")
            if (hat != null) layer(hat)
        },
    )
}
