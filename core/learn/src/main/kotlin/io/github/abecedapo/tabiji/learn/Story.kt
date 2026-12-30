package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.Serializable

/** One sentence of a page. [kana] is how it is read aloud. */
@Serializable
data class Line(val jp: String, val kana: String, val en: String)

@Serializable
data class StoryAsk(val ask: String, val right: String, val wrong: List<String>)

/** A page from the book of the road. It uses nothing that was not taught up to the chapter [after]. */
@Serializable
data class Story(val id: String, val after: String, val title: String, val place: String, val lines: List<Line>, val asks: List<StoryAsk>)

/** How a page was read so far. [best] is the best first try in percent. */
@Serializable
data class Reading(val best: Int, val times: Int, val last: Long) {
    val stage: Stage get() = when { best < 100 -> Stage.KNOWN; times < 3 -> Stage.STRONG; else -> Stage.MASTERED }
}

/** Pages that this player can read, with the next unread one first in line. */
fun Teacher.readable(study: Study): List<Story> = lessons.stories.filter { s -> lessons.chapter(s.after).lessons.all { it.id in study.lessons } }
