package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.learn.Chapter
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.LearnCard
import io.github.abecedapo.tabiji.learn.Lesson
import io.github.abecedapo.tabiji.learn.Standing
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.learn.TaskKind
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Teaches
import io.github.abecedapo.tabiji.learn.Today
import io.github.abecedapo.tabiji.world.Help
import io.github.abecedapo.tabiji.world.Unlock

/** What is worth doing today, and everything that can be learned. */
@Composable
fun LearnScreen(state: GameState, controller: Controller, wide: Boolean, anki: String) {
    val teacher = controller.desk.teacher
    val today = remember(state.study, state.day) { teacher.today(state.study, state.day) }
    val chart: @Composable () -> Unit = { IconAction(Icon.CHART, "All signs", { controller.open(Screen.CHART) }) }
    if (wide) Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 1080.dp).fillMaxSize().padding(horizontal = Space.section)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) { Label("Learn", Modifier.weight(1f), Type.heading); chart() }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
                val column = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = Space.section)
                Column(column, Arrangement.spacedBy(Space.normal)) { Now(state, controller, today); MoreToLearn(state, controller, anki); Trouble(state, controller, today); TimerPanel(state, controller); Settings(state, controller) }
                Column(column, Arrangement.spacedBy(Space.normal)) { Chapters(state, controller, today) }
            }
        }
    } else Page("Learn", null, end = chart) {
        Now(state, controller, today)
        MoreToLearn(state, controller, anki)
        Chapters(state, controller, today)
        Trouble(state, controller, today)
        TimerPanel(state, controller)
        Settings(state, controller)
    }
}

// ---- Today

@Composable
private fun Now(state: GameState, controller: Controller, today: Today) {
    val c = LocalColours.current
    val desk = controller.desk
    val friend = state.hero?.friend?.name
    state.friend.letter?.helps.orEmpty().filter { !it.mine && it.text == null }.take(3).forEach { Asked(it, friend ?: "Your friend", state, controller) }
    val running = state.study.running
    val plan = state.study.plan?.takeIf { it.day == state.day }
    val waiting = plan?.tasks?.filterIndexed { i, _ -> i !in plan.done }.orEmpty()
    if (running != null) Panel(special = true) {
        Label(running.title, style = Type.strong)
        Label(if (running.left == 1) "One question left" else "${running.left} questions left", style = Type.small, colour = c.quiet)
        Action("Go on", desk::goOn, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.LEARN)
    }
    Training(state, controller)
    // Whatever is one of the tasks has its place up there already.
    val due = today.due > 0 && waiting.none { it.kind == TaskKind.REVIEW }
    val next = today.next?.takeIf { l -> waiting.none { it.kind == TaskKind.LESSON && it.id == l.id } }
    if (running == null && (due || next != null)) Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        if (due) Action("Review", desk::startReview, Modifier.fillMaxWidth(), if (waiting.isEmpty()) Emphasis.MAIN else Emphasis.NORMAL, icon = Icon.AGAIN, note = (if (today.due == 1) "One thing" else "${today.due} things") + ", ${minutes(minOf(today.due, Teacher.REVIEW)).replaceFirstChar { it.lowercase() }}")
        next?.let { l -> Action("Learn: ${l.title}", { desk.startLesson(l.id) }, Modifier.fillMaxWidth(), if (waiting.isEmpty() && !due) Emphasis.MAIN else Emphasis.NORMAL, icon = Icon.LEARN, note = signs(l, controller.desk.teacher)) }
    }
    if (today.next == null && desk.teacher.lessons.chapters.all { desk.teacher.passed(state.study, it.id) }) Label("You have finished every lesson of this version. From here on it is about mastery.", style = Type.small, colour = c.quiet)
    Week("You", controller.desk.teacher.week(state.study, state.day), today = ((state.day + 3).mod(7L)).toInt())
    state.friend.letter?.friend?.let { f -> f.week?.let { Week(f.name, it, null) } }
}

private fun minutes(questions: Int) = "About ${maxOf(1, (questions * 7 + 59) / 60)} min"

/** The new signs of a lesson, as many as fit on a line. */
private fun signs(lesson: Lesson, teacher: Teacher): String =
    lesson.cards.map(teacher.lessons::card).joinToString(" ") { it.face }.let { if (it.length > 24) it.take(24).substringBeforeLast(' ') + " …" else it }.let { row(it.split(' '), " ") }

private val DayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** The days of this week. Five are a full week, so two are always free. */
@Composable
private fun Week(name: String, days: List<Boolean>, today: Int?) {
    val c = LocalColours.current
    val done = days.count { it }
    Column(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "$name: $done study days this week" + if (done == 0) "" else ", ${DayNames.filterIndexed { i, _ -> days[i] }.joinToString()}" },
        Arrangement.spacedBy(Space.tiny),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(name, Modifier.weight(1f), Type.smallStrong)
            Label(if (done >= 5) "A full week" else "$done of 5 days", style = Type.small, colour = if (done >= 5) c.party else c.quiet)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.tiny)) {
            days.forEachIndexed { i, on ->
                Box(
                    Modifier.weight(1f).heightIn(min = 32.dp).clip(Shapes.field).background(if (on) c.primary else Color.Transparent)
                        .border(if (i == today) 2.5.dp else 1.5.dp, if (on || i == today) c.primary else c.line, Shapes.field),
                    Alignment.Center,
                ) { Label(DayNames[i].take(1), style = if (i == today) Type.smallStrong else Type.small, colour = if (on) c.onPrimary else c.quiet) }
            }
        }
    }
}

/** The friend does not know how to remember a sign. Explaining it is the best practice there is. */
@Composable
private fun Asked(help: Help, friend: String, state: GameState, controller: Controller) = Panel(special = true) {
    val c = LocalColours.current
    val card = controller.desk.teacher.lessons.cards[help.card] ?: return@Panel
    var text by rememberSaveable(help.id) { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
        Label(card.face, style = Type.bigWord, colour = c.special)
        Column(Modifier.weight(1f)) {
            Label("$friend mixes this up. How do you remember it?", style = Type.strong)
            Label("It is ${card.sound}. If your explanation helps, both of you get something.", style = Type.small, colour = c.quiet)
        }
    }
    Field(text, { text = it.take(Teacher.NOTE) }, "Your explanation", keyboard = KeyboardOptions(imeAction = ImeAction.Send)) { if (text.isNotBlank()) controller.explain(help, text) }
    Action(if (state.busy) "Sending" else "Send", { controller.explain(help, text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && !state.busy)
    Problem(state)
}

// ---- Chapters

@Composable
private fun Chapters(state: GameState, controller: Controller, today: Today) {
    val chapters = controller.desk.teacher.lessons.chapters
    val current = today.next?.let { controller.desk.teacher.lessons.chapterOf(it.id).id } ?: chapters.firstOrNull { !controller.desk.teacher.passed(state.study, it.id) }?.id
    val (done, open) = chapters.partition { controller.desk.teacher.passed(state.study, it.id) }
    open.forEach { ChapterPanel(it, state, controller, it.id == current) }
    if (done.size <= 2) return done.forEach { ChapterPanel(it, state, controller, false) }
    var all by rememberSaveable { mutableStateOf(false) }
    Action(if (all) "Hide the finished chapters" else "${done.size} finished chapters", { all = !all }, Modifier.fillMaxWidth(), icon = if (all) Icon.CLOSE else Icon.CHECK)
    if (all) done.forEach { ChapterPanel(it, state, controller, false) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChapterPanel(chapter: Chapter, state: GameState, controller: Controller, start: Boolean) = Panel {
    val c = LocalColours.current
    val desk = controller.desk
    val study = state.study
    var open by rememberSaveable(chapter.id, start) { mutableStateOf(start) }
    var chosen by rememberSaveable(chapter.id) { mutableStateOf<String?>(null) }
    val exam = study.exams[chapter.id]
    val standing = desk.teacher.standing(study, chapter.id)
    val done = chapter.lessons.count { it.id in study.lessons }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Hide the lessons" else "Show the lessons") { open = !open },
        Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
    ) {
        // A chapter of sentences is known by the first kanji that it teaches.
        val signs = chapter.lessons.flatMap { it.cards }
        SignField(if (chapter.kind == Teaches.SENTENCES) signs.first { it.length == 1 && desk.teacher.lessons.card(it).written } else signs.first(), done > 0, Modifier.size(56.dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.Center) {
                Label(chapter.title, Modifier.padding(end = Space.small), Type.strong)
                Label(standing(standing, exam?.score ?: 0, done, chapter.lessons.size), style = Type.small, colour = if (standing >= Standing.COMPLETED) c.party else c.quiet)
            }
            Bar(done, chapter.lessons.size, c.party, Modifier.fillMaxWidth())
        }
        IconMark(if (open) Icon.CLOSE else Icon.OPEN, c.quiet, size = Sizes.smallIcon)
    }
    if (!open) return@Panel
    Label(chapter.about, style = Type.small, colour = c.quiet)
    opens(chapter, controller).filter { it.id !in state.hero?.unlocked.orEmpty() }.takeIf { it.isNotEmpty() }?.let { list ->
        Mark(Icon.STAR, "It opens something new to do: ${list.joinToString { it.title.lowercase() }}", colour = c.special)
    }
    Column {
        chapter.lessons.forEachIndexed { i, l ->
            if (i > 0) Divide()
            LessonLine(i + 1, l, l.id in study.lessons, chosen == l.id, controller) { chosen = if (chosen == l.id) null else l.id }
        }
    }
    val openLessons = exam?.open.orEmpty().takeIf { standing == Standing.PARTIAL }.orEmpty()
    Action(
        if (openLessons.isNotEmpty()) "Finish the exam" else if (standing >= Standing.COMPLETED) "Take the exam again" else "Take the exam", { desk.startExam(chapter.id) }, Modifier.fillMaxWidth(), icon = Icon.FLAG,
        note = when {
            openLessons.isNotEmpty() -> "Only what was open: " + chapter.lessons.filter { it.id in openLessons }.joinToString { it.title }
            standing == Standing.MASTERED -> null
            standing == Standing.COMPLETED -> "${desk.teacher.lessons.mastered} % and more is mastery"
            done < chapter.lessons.size -> "20 questions. You may take it right now, without the lessons"
            else -> "20 questions, ${desk.teacher.lessons.completed} % to pass"
        },
    )
}

/** What waits for something in this chapter, directly or through a step of a quest. */
private fun opens(chapter: Chapter, controller: Controller): List<Unlock> {
    val content = controller.world.content
    val here = chapter.lessons.map { "lesson.${it.id}" }.toSet() + "chapter.${chapter.id}"
    return content.unlocks.filter { u -> (u.need.learned + u.need.done.mapNotNull { content.steps[it]?.second?.learned }).any { it in here } }
}

private fun standing(standing: Standing, score: Int, done: Int, all: Int) = when (standing) {
    Standing.NEW -> "$done of $all lessons"
    Standing.PARTIAL -> "Partly passed"
    Standing.COMPLETED -> "Completed, $score %"
    Standing.MASTERED -> "Mastered, $score %"
}

@Composable
private fun LessonLine(number: Int, lesson: Lesson, done: Boolean, open: Boolean, controller: Controller, onOpen: () -> Unit) {
    val c = LocalColours.current
    Column(Modifier.padding(bottom = if (open) Space.normal else 0.dp), Arrangement.spacedBy(Space.small)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.main).clip(Shapes.field).clickable(role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = "Lesson $number, ${lesson.title}" + if (done) ", done" else "" },
            Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
        ) {
            Box(Modifier.widthIn(min = Sizes.icon), Alignment.Center) { if (done) IconMark(Icon.CHECK, c.party) else Label("$number", style = Type.strong, colour = c.quiet) }
            Column(Modifier.weight(1f)) {
                Label(lesson.title, style = Type.strong)
                Label(signs(lesson, controller.desk.teacher), style = Type.small, colour = c.quiet, maxLines = 1)
            }
            IconMark(if (open) Icon.CLOSE else Icon.OPEN, c.quiet, size = Sizes.smallIcon)
        }
        if (open) Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            Action(if (done) "Learn it again" else "Learn", { controller.desk.startLesson(lesson.id) }, Modifier.weight(1f))
            Action("Only practise", { controller.desk.startLesson(lesson.id, skip = true) }, Modifier.weight(1f))
        }
    }
}

// ---- What is hard

@Composable
private fun Trouble(state: GameState, controller: Controller, today: Today) {
    val c = LocalColours.current
    val mixed = today.mixed
    if (mixed == null && today.weak.isEmpty()) return
    Panel {
        if (mixed != null) {
            Label("You mix up ${controller.desk.teacher.face(mixed.a)} and ${controller.desk.teacher.face(mixed.b)}", style = Type.strong)
            Label(mixed.tell, style = Type.small, colour = c.quiet)
            Action("Train these two", { controller.desk.train(listOf(mixed.a, mixed.b)) }, Modifier.fillMaxWidth())
        }
        if (mixed != null && today.weak.isNotEmpty()) Divide()
        if (today.weak.isNotEmpty()) {
            val cards = today.weak.map(controller.desk.teacher.lessons::card)
            Label("Hard for you: " + row(cards.map { it.face }), style = Type.strong)
            Action("Train them", { controller.desk.train(today.weak) }, Modifier.fillMaxWidth())
        }
    }
}

// ---- The timer

@Composable
private fun TimerPanel(state: GameState, controller: Controller) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    val c = LocalColours.current
    val friend = state.hero?.friend?.name
    val timer = state.timer
    if (timer == null) {
        Label(if (friend != null && state.friend.connected) "Study at the same time as $friend" else "Set some time aside", style = Type.strong)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            listOf(15, 25).forEach { m -> Action("$m minutes", { controller.startTimer(m) }, Modifier.weight(1f), icon = Icon.AWAY, enabled = !state.busy) }
        }
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Mark(Icon.AWAY, left(state) + if (timer.shared && friend != null) ", together with $friend" else "", Modifier.weight(1f), c.special, Type.strong)
        Action("Stop", controller::stopTimer, enabled = !state.busy)
    }
}

/** How long the timer still runs. Minutes are enough, a running second hand only disturbs. */
fun left(state: GameState): String = state.timer?.let { t ->
    val minutes = ((t.endsAt - state.now.millis + 59_999) / 60_000).coerceIn(1, t.minutes.toLong())
    "$minutes min left"
}.orEmpty()

@Composable
private fun Settings(state: GameState, controller: Controller) = Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
    val c = LocalColours.current
    Heading("How you learn")
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Pick("Choose answers", !state.study.typing, { controller.desk.typing(false) }, Modifier.weight(1f))
        Pick("Type them too", state.study.typing, { controller.desk.typing(true) }, Modifier.weight(1f))
    }
    val friend = state.hero?.friend?.name ?: return@Column
    Label("$friend sees your study days, lessons and strong signs. Mistakes and scores stay with you.", style = Type.small, colour = c.quiet)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Pick("Show them", state.study.shares, { controller.desk.shares(true) }, Modifier.weight(1f))
        Pick("Keep private", !state.study.shares, { controller.desk.shares(false) }, Modifier.weight(1f))
    }
}

// ---- All signs

/** A sign on its field. */
@Composable
fun SignField(sign: String, known: Boolean, modifier: Modifier = Modifier) {
    val c = LocalColours.current
    Box(modifier.clip(Shapes.field).background(if (known) c.primary else c.surface).border(1.5.dp, if (known) c.primary else c.line, Shapes.field), Alignment.Center) {
        Label(sign, style = Type.word, colour = if (known) c.onPrimary else c.text, maxLines = 1)
    }
}

private val Rows = listOf("あいうえお", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの", "はひふへほ", "まみむめも", "や ゆ よ", "らりるれろ", "わ   を", "ん    ")

private fun hard(study: Study, card: String) = study.cards[card]?.shaky == true

/** The table of all signs, and everything about the one that was chosen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartScreen(state: GameState, controller: Controller, wide: Boolean) = Page("All signs", controller::back, width = if (wide) 1080.dp else TextWidth) {
    val lessons = controller.desk.teacher.lessons
    var script by rememberSaveable { mutableStateOf(lessons.chapters.first().id) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val chapter = lessons.chapter(script)
    val table: @Composable ColumnScope.() -> Unit = {
        // Twenty chapters have no room beside each other, so the list opens only when somebody wants another one.
        var picking by rememberSaveable { mutableStateOf(false) }
        Action(chapter.title, { picking = !picking }, Modifier.fillMaxWidth(), icon = if (picking) Icon.CLOSE else Icon.OPEN, note = if (picking) "Choose another one below" else "Show another chapter")
        if (picking) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            lessons.chapters.forEach { ch -> Pick(ch.title, script == ch.id, { script = ch.id; chosen = null; picking = false }) }
        }
        if (chapter.kind == Teaches.SCRIPT) Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.tiny)) {
                    row.map { if (it == ' ') null else if (script == "katakana") (it.code + 0x60).toChar().toString() else it.toString() }.forEach { sign ->
                        if (sign == null) Box(Modifier.weight(1f)) else ChartCell(sign, Kana.romaji(sign), sign, state.study, chosen, Modifier.weight(1f)) { chosen = it }
                    }
                }
            }
        }
        chapter.lessons.drop(if (chapter.kind == Teaches.SCRIPT) 5 else 0).forEach { l ->
            Label(l.title, Modifier.padding(top = Space.small), Type.smallStrong, LocalColours.current.quiet)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.tiny), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                l.cards.map(lessons::card).forEach { card ->
                    ChartCell(card.face, card.sound, card.id, state.study, chosen, Modifier.widthIn(min = 66.dp)) { chosen = it }
                }
            }
        }
        val c = LocalColours.current
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(Shapes.bar).background(c.primary))
                Label("Learned", style = Type.small, colour = c.quiet)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(Shapes.bar).background(c.primary)) { Unsure(Modifier.align(Alignment.TopEnd).padding(2.dp)) }
                Label("Went wrong last time", style = Type.small, colour = c.quiet)
            }
        }
    }
    val detail: @Composable () -> Unit = { chosen?.let { SignPanel(lessons.card(it), state, controller) } }
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
        Column(Modifier.weight(1.1f), Arrangement.spacedBy(Space.normal), content = table)
        Column(Modifier.weight(1f)) { if (chosen == null) Label("Choose a sign to see how to remember it.", colour = LocalColours.current.quiet) else detail() }
    } else {
        // Above the table, so it can be seen without scrolling to its end.
        detail()
        table()
    }
}

/** A mark in the corner. It has an edge, so it can be told apart from the field without its colour. */
@Composable
private fun Unsure(modifier: Modifier) = Box(modifier.size(9.dp).clip(CircleShape).background(LocalColours.current.warningMark).border(1.dp, LocalColours.current.onPrimary, CircleShape))

@Composable
private fun ChartCell(sign: String, sound: String, card: String, study: Study, chosen: String?, modifier: Modifier, onChoose: (String?) -> Unit) {
    val c = LocalColours.current
    val known = card in study.cards
    val ink = if (known) c.onPrimary else c.text
    val scale = LocalDensity.current.fontScale
    val hard = hard(study, card)
    Box(
        modifier.heightIn(min = 52.dp).clip(Shapes.field).background(if (known) c.primary else c.surface)
            .border(if (chosen == card) 3.dp else 1.5.dp, if (chosen == card) c.special else if (known) c.primary else c.line, Shapes.field)
            .clickable(role = Role.Button) { onChoose(if (chosen == card) null else card) }
            .semantics(mergeDescendants = true) { contentDescription = "$sign, $sound" + (if (known) ", learned" else "") + if (hard) ", not sure yet" else "" }.padding(horizontal = 2.dp, vertical = 2.dp),
        Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = if (sign.length > 2) Space.tiny else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(sign, style = Type.word, colour = ink, maxLines = 1)
            if (scale < 1.6f) Label(sound, style = Type.small, colour = if (known) ink else c.quiet, maxLines = 1)
        }
        if (hard) Unsure(Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

/** One sign with every help there is: the own words, those of the friend, and those of the teacher. */
@Composable
private fun SignPanel(card: LearnCard, state: GameState, controller: Controller) = Panel(special = true) {
    val c = LocalColours.current
    val study = state.study
    val memory = study.cards[card.id]
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalAlignment = Alignment.CenterVertically) {
        val forms = if (card.rule || card.written) listOf(card.face) else card.all
        Label(forms.first(), style = if (forms.first().length == 1) Type.sign else Type.bigWord, colour = c.special)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) {
            Label(if (forms.size == 1) card.sound else forms.joinToString("  ") { Kana.romaji(it) }, style = Type.heading)
            if (forms.size > 1) Label(forms.joinToString("  "), style = Type.word)
            if (memory != null) Label("${memory.right} right, ${memory.wrong} wrong so far. ${back(memory.due - state.day)}", style = Type.small, colour = c.quiet)
        }
    }
    Hints(card, state, controller)
    var writing by remember(card.id) { mutableStateOf(false) }
    val own = study.notes[card.id]
    var text by rememberSaveable(card.id) { mutableStateOf(own?.takeIf { it.by == null }?.text.orEmpty()) }
    if (!writing) Action(if (own?.by == null && own != null) "Change your words" else "Write your own words for it", { writing = true }, Modifier.fillMaxWidth())
    else {
        Field(text, { text = it.take(Teacher.NOTE) }, "What does it look like to you?") { controller.desk.write(card.id, text); writing = false }
        Action("Keep it", { controller.desk.write(card.id, text); writing = false }, Modifier.fillMaxWidth(), Emphasis.MAIN)
    }
}

private fun back(days: Long) = when {
    days <= 0 -> "It is due today."
    days == 1L -> "It comes back tomorrow."
    else -> "It comes back in $days days."
}

/** How to remember a sign, and whom to ask. */
@Composable
fun Hints(card: LearnCard, state: GameState, controller: Controller, /** Leaves out the words of the teacher, because they were said already. */ own: Boolean = false) {
    val c = LocalColours.current
    state.study.notes[card.id]?.let { n ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            IconMark(Icon.TALK, c.special, size = Sizes.smallIcon)
            Column {
                Label(n.text, style = Type.strong)
                Label(n.by?.let { "$it told you this" } ?: "Your own words", style = Type.small, colour = c.quiet)
            }
        }
    }
    if (!own) Label(card.hint)
    val friend = state.friend.letter?.friend ?: return
    val asked = state.friend.letter.helps.any { it.mine && it.card == card.id && it.text == null }
    when {
        asked -> Mark(Icon.AWAY, "You asked ${friend.name}. The answer appears here")
        card.id in friend.strong && state.study.notes[card.id]?.by == null -> {
            Action(if (state.busy) "Asking" else "Ask ${friend.name} how to remember it", { controller.askFriend(card.id) }, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Icon.TWO)
            Problem(state)
        }
    }
}
