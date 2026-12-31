package io.github.abecedapo.tabiji.learn

import kotlinx.serialization.Serializable

@Serializable
enum class TaskKind { REVIEW, STRENGTHEN, PAIR, WEAK, LESSON, STORY, LISTEN, KANJI, WORDS }

/** One of the three things for today. [cards] are what it is about, [id] is a lesson or a page. */
@Serializable
data class Task(val kind: TaskKind, val cards: List<String> = emptyList(), val id: String = "")

/** Chosen once a day, so it does not change under the hands of the player. */
@Serializable
data class Plan(val day: Long, val tasks: List<Task> = emptyList(), val done: Set<Int> = emptySet())

/** Somebody in the world has a small job that fits what the player finds hard. */
data class Errand(val person: String, val place: String, val title: String, val text: String, val cards: List<String>)

/**
 * Looks at what went wrong and what lies back longest, and picks what to do next. Nothing of it is ever required:
 * whoever skips a day, or all of them, loses nothing.
 */
class Tutor(private val teacher: Teacher) {
    private val lessons = teacher.lessons

    /** The plan of [day]. A task that needs a voice is replaced on a device that has none. */
    fun plan(study: Study, day: Long, voice: Boolean): Plan {
        val now = study.plan?.takeIf { it.day == day } ?: Plan(day)
        val tasks = now.tasks.toMutableList()
        if (!voice) tasks.forEachIndexed { i, t -> if (t.kind == TaskKind.LISTEN && i !in now.done) (practice(study, day, false) + strengthen(study, day)).firstOrNull { it != null && it !in tasks }?.let { tasks[i] = it } }
        val wishes = sequence {
            yield(if (teacher.due(study, day).isNotEmpty()) Task(TaskKind.REVIEW) else strengthen(study, day))
            yield(focus(study))
            yieldAll(practice(study, day, voice))
            yield(next(study))
            yield(strengthen(study, day))
        }.filterNotNull()
        for (t in wishes) {
            if (tasks.size >= COUNT) break
            if (tasks.none { it.kind == t.kind || it.kind == TaskKind.REVIEW && t.kind == TaskKind.STRENGTHEN }) tasks += t
        }
        return now.copy(tasks = tasks)
    }

    /** What gets mixed up comes before what is weak, and that before anything new. */
    private fun focus(study: Study): Task? {
        teacher.mixed(study)?.let { return Task(TaskKind.PAIR, listOf(it.a, it.b)) }
        teacher.weak(study).takeIf { it.size >= 3 }?.let { return Task(TaskKind.WEAK, it.take(5)) }
        return next(study)
    }

    private fun next(study: Study): Task? = teacher.today(study, 0).next?.let { Task(TaskKind.LESSON, id = it.id) }

    private fun strengthen(study: Study, day: Long): Task? =
        study.cards.filterKeys { it in lessons.cards }.entries.sortedBy { Fsrs.recall(it.value, day) }.map { it.key }.take(5).takeIf { it.size >= 3 }?.let { Task(TaskKind.STRENGTHEN, it) }

    /** Reading, listening, words and kanji, first the one that lies back longest or goes worst. */
    private fun practice(study: Study, day: Long, voice: Boolean): List<Task?> {
        val views = teacher.overview(study, day).associateBy { it.branch }
        fun need(b: Branch): Long = views.getValue(b).let { v -> (day - (v.last ?: (day - 10))).coerceIn(0, 30) * 3 + (100 - (v.accuracy ?: 70)) }
        val story = teacher.readable(study).let { all -> all.firstOrNull { it.id !in study.pages } ?: all.filter { day - study.pages.getValue(it.id).last >= AGAIN }.minByOrNull { study.pages.getValue(it.id).last } }
        // Not the same thing two days in a row.
        val last = study.plan?.takeIf { it.day < day }?.tasks.orEmpty().map { it.kind }
        fun some(b: Branch) = teacher.priority(study, b, day, 5).map { it.id }.takeIf { it.size >= 3 }
        return listOfNotNull(
            story?.let { Branch.READING to Task(TaskKind.STORY, id = it.id) },
            if (voice && study.cards.keys.count(teacher::audible) >= ENOUGH) Branch.LISTENING to Task(TaskKind.LISTEN) else null,
            some(Branch.VOCABULARY)?.let { Branch.VOCABULARY to Task(TaskKind.WORDS, it) },
            some(Branch.KANJI)?.let { Branch.KANJI to Task(TaskKind.KANJI, it) },
        ).sortedByDescending { (b, t) -> need(b) + (if (t.kind == TaskKind.STORY && t.id !in study.pages) 40 else 0) - if (t.kind in last) 30 else 0 }.map { it.second }
    }

    /** Whether a run that has just ended was one of today's tasks. Its way there does not matter. */
    fun did(study: Study, kind: QuizKind, id: String, day: Long): Study {
        val plan = study.plan?.takeIf { it.day == day } ?: return study
        val hits = plan.tasks.indices.filter { i ->
            val t = plan.tasks[i]
            when (t.kind) {
                TaskKind.REVIEW -> kind == QuizKind.REVIEW
                TaskKind.LESSON -> kind == QuizKind.LESSON && id == t.id || kind == QuizKind.EXAM && t.id in study.lessons && lessons.chapterOf(t.id).id == id
                TaskKind.STORY -> kind == QuizKind.STORY && id == t.id
                TaskKind.LISTEN -> kind == QuizKind.LISTENING
                TaskKind.PAIR, TaskKind.WEAK -> kind == QuizKind.DRILL && (id == run(i) || id.startsWith(ERRAND))
                TaskKind.STRENGTHEN, TaskKind.KANJI, TaskKind.WORDS -> kind == QuizKind.DRILL && id == run(i)
            }
        }
        return done(study, plan, hits, day)
    }

    /** The same after a fight, which repeats what is due and finishes lessons on its way. */
    fun fought(study: Study, day: Long): Study {
        val plan = study.plan?.takeIf { it.day == day } ?: return study
        return done(study, plan, plan.tasks.indices.filter { i -> plan.tasks[i].let { it.kind == TaskKind.REVIEW && teacher.due(study, day).isEmpty() || it.kind == TaskKind.LESSON && it.id in study.lessons } }, day)
    }

    private fun done(study: Study, plan: Plan, hits: List<Int>, day: Long): Study {
        if (hits.all { it in plan.done }) return study
        val done = plan.done + hits
        return study.copy(plan = plan.copy(done = done), trained = (study.trained + (day to done.size)).filterKeys { it > day - KEPT })
    }

    /** The name of a drill that belongs to the task at this place. */
    fun run(index: Int) = "task.$index"

    /** Tasks done in the week of [day]. */
    fun week(study: Study, day: Long): Int = teacher.monday(day).let { m -> (m..m + 6).sumOf { study.trained[it] ?: 0 } }

    /** Jobs in the world for what the player mixes up or finds hard. One is always at school, the other one moves. */
    fun errands(study: Study, day: Long): List<Errand> {
        val pair = teacher.mixed(study)
        val cards = pair?.let { listOf(it.a, it.b) } ?: teacher.weak(study).takeIf { it.size >= 3 }?.take(4) ?: return emptyList()
        val faces = cards.map { name(it) }.let { if (it.size == 2) "${it[0]} and ${it[1]}" else it.dropLast(1).joinToString() + " and " + it.last() }
        return listOf(
            Errand("shiro", "school", "A word with Shiro", "Shiro has looked over your shoulder. $faces, he says. Sit down for two minutes, and they will never fool you again.", cards),
            JOBS[day.mod(JOBS.size)].let { it.copy(text = it.text.replace("{it}", faces), cards = cards) },
        )
    }

    private fun name(id: String) = id.removePrefix("g:").takeIf { it in Teacher.LITTLE } ?: lessons.card(id).face

    companion object {
        const val COUNT = 3
        /** Tasks for a full week. Three a day would be 21, so there is room for three free days. */
        const val WEEK = 12
        const val ERRAND = "errand."
        private const val AGAIN = 7
        private const val ENOUGH = 8
        private const val KEPT = 15
        private val JOBS = listOf(
            Errand("mina", "market", "A list with holes", "Water ran over Mina's shopping list. Everywhere where {it} should be, there is a blue spot. She needs somebody who knows what stood there.", emptyList()),
            Errand("umi", "riverbank", "The washed out sign", "The river took half of the letters on Umi's sign. Only {it} are missing, and the first boat comes at noon.", emptyList()),
            Errand("fumi", "inn", "Grandmother's recipe", "Fumi has found her grandmother's recipe, and a mouse has found it before her. {it} are gone. Without them it is either soup or glue.", emptyList()),
        )
    }
}
