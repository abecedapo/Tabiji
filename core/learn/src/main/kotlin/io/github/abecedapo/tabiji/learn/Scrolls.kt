package io.github.abecedapo.tabiji.learn

import io.github.abecedapo.tabiji.rules.Hue
import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Verse

/** A line on the scroll beside the kettle. */
data class Written(val kana: String, val meaning: String)

/**
 * The scroll of the temple. Every line is an if and a deed, and both are said in another way each time,
 * so whoever brews a lot has read all of them. What the lines mean is decided in core/rules/Brewing.
 */
object Scrolls {
    fun write(verse: Verse): Written {
        val must = verse.form % 3 == 2
        val (deed, english) = deed(verse.act, must)
        val hue = verse.hue
        if (hue == null) {
            val how = verse.form / 3 % 3
            val start = listOf("しずかなら、", "しずかに なったら、", "しずかだったら、")[how]
            return Written("$start まず $deed", "If it ${listOf("is quiet", "gets quiet", "is quiet")[how]}, first of all $english.")
        }
        val stem = COLOURS.getValue(hue)
        val how = verse.form / 3 % 4
        val start = listOf("${stem}く なったら、", "${stem}ければ、", "${stem}かったら、", "${stem}い ときは、")[how]
        return Written("$start $deed", "${if (how == 3) "When" else "If"} it ${if (how == 0) "turns" else "is"} ${hue.title}, $english.")
    }

    private fun deed(act: Ladle, must: Boolean): Pair<String, String> = when (act) {
        Ladle.SALT -> (if (must) "しおを いれなければ ならない。" else "しおを いれる。") to if (must) "you have to add salt" else "add salt"
        Ladle.STIR -> (if (must) "まぜなければ ならない。" else "まぜる。") to if (must) "you have to stir" else "stir"
        Ladle.WATER -> (if (must) "みずを いれなければ ならない。" else "みずを いれる。") to if (must) "you have to add water" else "add water"
        Ladle.FIRE -> (if (must) "ひを つけなければ ならない。" else "ひを つける。") to if (must) "you have to light the fire" else "light the fire"
        Ladle.WAIT -> (if (must) "またなければ ならない。" else "まつ。") to if (must) "you have to wait" else "wait"
    }

    private val COLOURS = mapOf(Hue.RED to "あか", Hue.BLUE to "あお", Hue.WHITE to "しろ", Hue.BLACK to "くろ")
}
