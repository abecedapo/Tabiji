package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.Serializable

/** What one can get better at. Each of them helps one attribute of the hero. */
@Serializable
enum class Branch(val title: String) { VOCABULARY("Words"), KANJI("Kanji"), GRAMMAR("Grammar"), READING("Reading"), LISTENING("Listening") }

/**
 * How well something sits. Finishing a lesson only means that it was taught: everything begins at [LEARNING].
 * Mastery takes months of right answers, and nobody gets it as a present.
 */
enum class Stage(val title: String) { LEARNING("Learning"), KNOWN("Known"), STRONG("Strong"), MASTERED("Mastered") }

val Memory.stage: Stage
    get() = when {
        shaky || stability < WEEK -> Stage.LEARNING
        stability < Teacher.STRONG -> Stage.KNOWN
        stability < SEASON || right < 6 -> Stage.STRONG
        else -> Stage.MASTERED
    }

private const val WEEK = 7.0
private const val SEASON = 90.0

/** One branch at a glance. [all] is how much this version teaches. */
data class BranchView(val branch: Branch, val all: Int, val stages: Map<Stage, Int>, val right: Int, val wrong: Int, val last: Long?, val due: Int) {
    val met: Int get() = stages.values.sum()

    /** In percent, or null before the first answer. */
    val accuracy: Int? get() = (right + wrong).takeIf { it > 0 }?.let { right * 100 / it }
}

/** One thing inside a branch, for the list of what needs attention. */
data class Item(val id: String, val face: String, val sound: String, val memory: Memory)

fun Teacher.branch(card: String, ask: Ask? = null): Branch = when {
    ask == Ask.HEAR -> Branch.LISTENING
    card.startsWith(STORY) -> Branch.READING
    card !in lessons.cards -> Branch.VOCABULARY
    lessons.lessonOf(card).let { lessons.teaches(it.id) } == Teaches.SCRIPT -> Branch.READING
    card.length == 1 -> Branch.KANJI
    else -> Branch.GRAMMAR
}

fun Teacher.overview(study: Study, day: Long): List<BranchView> {
    val own = study.cards.filterKeys { it in lessons.cards || it.startsWith(Teacher.WORD) }.entries.groupBy { branch(it.key) }
    val all = lessons.cards.keys.groupingBy { branch(it) }.eachCount()
    return Branch.entries.map { b ->
        val list = if (b == Branch.LISTENING) study.ears.values.toList() else own[b].orEmpty().map { it.value }
        val pages = if (b == Branch.READING) study.pages.values.map { it.stage } else emptyList()
        BranchView(
            b,
            when (b) {
                Branch.VOCABULARY -> (lessons.chapters.filter { it.kind == Teaches.SENTENCES }.flatMap { c -> c.lessons.flatMap { it.words } } + study.words.keys).distinct().size
                Branch.LISTENING -> maxOf(study.cards.keys.count(::audible), study.ears.size)
                Branch.READING -> (all[b] ?: 0) + lessons.stories.size
                else -> all[b] ?: 0
            },
            (list.map { it.stage } + pages).groupingBy { it }.eachCount(),
            list.sumOf { it.right }, list.sumOf { it.wrong },
            (list.map { it.last } + if (b == Branch.READING) study.pages.values.map { it.last } else emptyList()).maxOrNull(),
            list.count { it.due <= day },
        )
    }
}

/** What needs attention first: whatever is most likely to be gone, and what went wrong the last time. */
fun Teacher.priority(study: Study, branch: Branch, day: Long, count: Int = 6): List<Item> {
    val from = if (branch == Branch.LISTENING) study.ears else study.cards.filterKeys { (it in lessons.cards || it.startsWith(Teacher.WORD)) && branch(it) == branch }
    return from.entries.sortedWith(compareByDescending<Map.Entry<String, Memory>> { it.value.shaky }.thenBy { Fsrs.recall(it.value, day) }.thenBy { it.key }).take(count).map { item(it.key, it.value) }
}

private fun Teacher.item(id: String, memory: Memory): Item =
    lessons.cards[id]?.let { Item(id, it.face, it.sound, memory) } ?: id.removePrefix(Teacher.WORD).let { Item(id, it, meaning(it), memory) }

/** Whether this can be asked by ear: a word, or a topic with whole sentences. */
fun Teacher.audible(id: String): Boolean =
    if (id.startsWith(Teacher.WORD)) id.removePrefix(Teacher.WORD) in lessons.words
    else lessons.cards[id]?.tasks.orEmpty().any { it.ask == Ask.MEANING && ' ' in it.kana }

const val STORY = "s:"
