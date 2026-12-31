package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.Ended
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Page
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Quiz
import io.github.abecedapo.tabiji.learn.QuizKind
import io.github.abecedapo.tabiji.learn.Standing
import io.github.abecedapo.tabiji.learn.Story
import io.github.abecedapo.tabiji.learn.Teaches
import io.github.abecedapo.tabiji.learn.Verdict
import kotlinx.coroutines.delay

/** One page of a lesson, review or exam. What can be pressed is always at the bottom, near the thumb. */
@Composable
fun LessonScreen(state: GameState, controller: Controller, keys: Boolean) {
    val quiz = state.study.running ?: return
    val c = LocalColours.current
    val desk = controller.desk
    val asked = (quiz.page as? Page.Asked)?.question
    // A right answer goes on by itself, a wrong one waits until the explanation was read.
    LaunchedEffect(quiz.pages.size, quiz.verdict) {
        if (quiz.verdict?.good == true) {
            delay(PAUSE)
            if (controller.state.value.study.running == quiz) desk.next()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), Alignment.TopCenter) {
        // On a phone that lies down the question and its answers stand side by side.
        val low = maxWidth >= 600.dp && maxHeight < 520.dp
        Column(Modifier.widthIn(max = if (low && asked != null) 980.dp else TextWidth).fillMaxSize()) {
            TopLine(quiz.title, controller::back) { if (state.timer != null) Mark(Icon.AWAY, left(state)) }
            val done = (quiz.questions - quiz.left).coerceAtLeast(0)
            Row(Modifier.padding(horizontal = Space.wide), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
                Bar(done, quiz.questions, c.primary, Modifier.weight(1f))
                Label(if (quiz.kind == QuizKind.EXAM) "Question ${minOf(done + 1, quiz.questions)} of ${quiz.questions}" else if (quiz.left == 1) "1 left" else "${quiz.left} left", style = Type.small, colour = c.quiet)
            }
            val content: @Composable (Modifier) -> Unit = { modifier ->
                BoxWithConstraints(modifier) {
                    val room = maxHeight
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = room).padding(Space.wide),
                        Arrangement.spacedBy(Space.normal, Alignment.CenterVertically),
                    ) {
                        when (val page = quiz.page) {
                            is Page.Say -> Say(page, state, controller)
                            is Page.Show -> Show(page, state, controller)
                            is Page.Read -> ReadPage(desk.teacher.lessons.story(page.story), state)
                            is Page.Asked -> if (page.question.ask == Ask.HEAR) Heard(page.question, quiz.pages.size, quiz.verdict != null) else {
                                Prompt(page.question)
                                if (page.question.ask == Ask.TOLD) Again(desk.teacher.lessons.story(quiz.id), quiz.pages.size)
                            }
                            null -> Unit
                        }
                    }
                }
            }
            val answers: @Composable ColumnScope.() -> Unit = {
                if (asked == null) Action("Go on", desk::next, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
                else Answers(asked, quiz, state, controller, keys)
            }
            if (low && asked != null) Row(Modifier.weight(1f)) {
                content(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = Space.wide, bottom = Space.wide, top = Space.small), Arrangement.spacedBy(Space.small, Alignment.CenterVertically), content = answers)
            } else {
                content(Modifier.weight(1f))
                Column(Modifier.padding(horizontal = Space.wide).padding(bottom = Space.wide), Arrangement.spacedBy(Space.small), content = answers)
            }
        }
    }
}

private const val PAUSE = 700L

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Say(page: Page.Say, state: GameState, controller: Controller) {
    val shiro = controller.world.content.beings.getValue("shiro")
    val lessons = controller.desk.teacher.lessons
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Portrait(shiro, size = 52.dp)
        Label(shiro.name, style = Type.heading)
    }
    Speech(page.text)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        page.signs.forEach { sign ->
            val c = LocalColours.current
            Column(
                Modifier.widthIn(min = 56.dp).clip(Shapes.field).background(c.surface).border(1.5.dp, c.line, Shapes.field).padding(horizontal = Space.normal, vertical = Space.tiny),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(sign, style = Type.word, colour = c.special)
                Label(Kana.romaji(sign), style = Type.small, colour = c.quiet)
                // Words of a sentence lesson are new, so their meaning belongs to them.
                if (state.study.running?.id?.let { id -> lessons.lessons.any { it.id == id } && lessons.teaches(id) == Teaches.SENTENCES } == true) lessons.words[sign]?.let { Label(it.meaning, style = Type.smallStrong) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Show(page: Page.Show, state: GameState, controller: Controller) {
    val c = LocalColours.current
    val card = controller.desk.teacher.lessons.card(page.card)
    val forms = if (card.rule) card.samples.map { it.kana } else card.all
    Column(Modifier.align(Alignment.CenterHorizontally).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally) {
        Label(card.face, style = if (card.face.length == 1) Type.sign else Type.bigWord, colour = c.special)
        Label(card.sound, style = Type.title)
        Hear(if (card.rule || card.written) card.tasks.firstOrNull { it.ask == Ask.SOUND }?.kana ?: card.face else card.face)
        if (forms.size > 1) Label(forms.drop(1).joinToString("   ") { "$it ${Kana.romaji(it)}" }, colour = c.quiet, align = TextAlign.Center)
    }
    Panel { Hints(card, state, controller) }
}

@Composable
fun ColumnScope.Prompt(q: Question) {
    val c = LocalColours.current
    val centre = Modifier.align(Alignment.CenterHorizontally)
    Label(
        when (q.ask) {
            Ask.SOUND -> "How does it sound?"
            Ask.TYPE -> "Type how it sounds"
            Ask.SIGN -> if (q.kana.length > 1 && q.meaning != null) "How is it written?" else "Which sign is it?"
            Ask.BUILD -> if (q.tell != null) "Put the sentence together" else "Put the word together"
            Ask.MEANING -> "What does it mean?"
            Ask.WORD -> "What is it in Japanese?"
            Ask.GAP -> "What belongs in the gap?"
            Ask.HEAR -> "What did you hear?"
            Ask.TOLD -> "What does the page say?"
        },
        centre, colour = c.quiet,
    )
    val japanese = q.ask in listOf(Ask.SOUND, Ask.TYPE, Ask.MEANING, Ask.GAP)
    if (japanese && ' ' in q.prompt) Phrase(q.prompt, Type.board, c.special, Modifier.fillMaxWidth(), centred = true)
    else Label(
        q.prompt, centre,
        if (japanese) (if (q.prompt.length <= 2) Type.sign else if (q.prompt.length <= 9) Type.bigWord else Type.board) else if (q.prompt.length <= 20) Type.title else Type.heading,
        if (japanese) c.special else c.text, TextAlign.Center,
    )
    // A sentence with a gap stays without sounds, because they would spell the answer.
    if (q.ask == Ask.MEANING && LocalSounds.current(q.kana)) Label(sound(q.kana), centre, colour = c.quiet)
    // A meaning beside a sound is no answer, but it turns the exercise into a word.
    if (q.meaning != null && (q.ask == Ask.BUILD || q.ask == Ask.SIGN || q.ask == Ask.GAP)) Label(q.meaning.orEmpty(), centre, Type.strong, align = TextAlign.Center)
}

/** The page once more, for whoever wants to look something up. */
@Composable
private fun Again(story: Story, turn: Int) {
    var open by remember(turn) { mutableStateOf(false) }
    Action(if (open) "Put the page away" else "Look at the page again", { open = !open }, Modifier.fillMaxWidth(), icon = Icon.BOOK)
    if (open) Lines(story)
}

/** Words of the world are spelled there, because two greetings do not sound the way they are written. */
@Composable
private fun sound(kana: String): String = LocalContent.current.words.values.firstOrNull { it.kana == kana }?.romaji ?: if (Kana.spells(kana)) Kana.romaji(kana) else ""

@Composable
private fun Answers(q: Question, quiz: Quiz, state: GameState, controller: Controller, keys: Boolean) {
    val desk = controller.desk
    val verdict = quiz.verdict
    if (verdict != null && !verdict.good) {
        Wrong(q, verdict, state, controller)
        return Action("Go on", desk::next, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    }
    when (q.ask) {
        Ask.TYPE -> Typed(q, quiz, verdict, desk::answer)
        Ask.BUILD -> Built(q, quiz.pages.size, verdict != null, desk.teacher.tiles(q), desk::answer)
        else -> Options(q, verdict != null, keys, onAnswer = desk::answer)
    }
}

/** Answers to choose from, long ones below each other unless [pairs] says that two have to share a line. The right one is marked once the question is [done]. */
@Composable
fun Options(q: Question, done: Boolean, keys: Boolean, pairs: Boolean = false, onAnswer: (String) -> Unit) {
    val japanese = q.ask == Ask.SIGN || q.ask == Ask.WORD || q.ask == Ask.GAP
    // How a kanji sounds is written in kana.
    val kana = !japanese && q.options.all { o -> o.all { Kana.isHiragana(it) } }
    // Latin letters help with signs that are new. They stand below all answers or none, or they would give the right one away.
    val sounds = LocalSounds.current
    val help = (q.ask == Ask.WORD || q.ask == Ask.GAP || kana) && q.options.any(sounds)
    val single = !pairs && (q.ask == Ask.MEANING || q.ask == Ask.HEAR || q.ask == Ask.TOLD || q.options.any { it.length > if (japanese) 7 else 12 })
    q.options.withIndex().chunked(if (single) 1 else if (pairs && q.options.size == 3) 3 else 2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
            row.forEach { (i, option) ->
                Action(
                    if (!japanese && !kana) option else if (help) sound(option) else "",
                    { onAnswer(option) }, Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp),
                    enabled = !done, chosen = done && option == q.right, word = option.takeIf { japanese || kana }, key = if (keys) "${i + 1}" else null, read = true,
                )
            }
            if (row.size == 1 && q.options.size > 1 && !single) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Wrong(q: Question, verdict: Verdict, state: GameState, controller: Controller) {
    val c = LocalColours.current
    Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, special = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
            IconMark(Icon.AGAIN, c.warning)
            Label("Not quite", style = Type.strong)
        }
        verdict.tell?.let { Label(it) }
        val card = controller.desk.teacher.lessons.cards[q.card]
        if (card != null && (state.study.notes[q.card] != null || state.friend.letter?.friend?.strong.orEmpty().contains(q.card))) {
            Divide()
            Hints(card, state, controller, own = true)
        }
    }
}

@Composable
private fun Typed(q: Question, quiz: Quiz, verdict: Verdict?, onAnswer: (String) -> Unit) {
    var text by remember(quiz.pages.size) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(quiz.pages.size) { runCatching { focus.requestFocus() } }
    Field(
        text, { text = it.take(24) }, "In Latin letters", Modifier.focusRequester(focus), Type.heading, TextAlign.Center,
        KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    ) { onAnswer(text) }
    Action(if (verdict != null) q.right else "Check", { onAnswer(text) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = text.isNotBlank() && verdict == null, chosen = verdict != null)
}

/** Tiles that are put in order. [turn] names the question, so that a new one begins empty. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Built(q: Question, turn: Any, done: Boolean, length: Int, onAnswer: (String) -> Unit) {
    val c = LocalColours.current
    var used by remember(turn) { mutableStateOf(emptyList<Int>()) }
    val sentence = q.tell != null
    val word = used.joinToString("") { q.options[it] }
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(Shapes.button).background(c.surface).border(1.5.dp, if (done) c.party else c.line, Shapes.button).padding(Space.small), Alignment.Center) {
        if (used.isEmpty()) Label(if (sentence) "Choose the words in order" else "Choose the signs in order", colour = c.quiet)
        else Label(if (sentence) used.joinToString(" ") { q.options[it] } else word, style = if (sentence) Type.board else Type.bigWord, colour = c.special, align = TextAlign.Center, maxLines = if (sentence) 3 else 1)
    }
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally), Arrangement.spacedBy(Space.small)) {
        q.options.forEachIndexed { i, tile ->
            Action("", { used = used + i }, Modifier.widthIn(min = 60.dp), enabled = i !in used && !done && used.size < length + 1, word = tile, read = true)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("Take back", { used = used.dropLast(1) }, Modifier.weight(1f).heightIn(min = Sizes.main), enabled = used.isNotEmpty() && !done)
        Action("Check", { onAnswer(word) }, Modifier.weight(1f), Emphasis.MAIN, enabled = used.isNotEmpty() && !done)
    }
}

// ---- The end of a run

/** What the last run brought, and where to go from here. */
@Composable
fun ResultScreen(state: GameState, controller: Controller) = Page(state.ended?.title.orEmpty(), controller::back) {
    val ended = state.ended ?: return@Page
    val c = LocalColours.current
    val desk = controller.desk
    val lessons = desk.teacher.lessons
    val content = LocalContent.current
    Label(headline(ended), style = Type.title, colour = if (ended.standing == Standing.NEW || ended.standing == Standing.PARTIAL) c.special else c.party)
    Label(
        if (ended.kind == QuizKind.EXAM) "${ended.score} %. ${ended.good} of ${ended.good + ended.bad} answers were right."
        else if (ended.bad == 0) "Every answer was right." else "${ended.good} right answers, ${ended.bad} mistakes. All of them are right now.",
    )
    state.earned.forEach { Happened(it.line(content)) }
    if (ended.standing == Standing.PARTIAL || ended.standing == Standing.NEW) Label("Still open: " + ended.open.map(lessons::lesson).joinToString { it.title } + if (ended.standing == Standing.PARTIAL) ". Only this will be asked next time." else ".")
    val missed = ended.missed.mapNotNull { lessons.cards[it] }
    if (ended.mistakes.isNotEmpty()) {
        Heading("Look at these once more")
        Panel { ended.mistakes.forEachIndexed { i, m -> if (i > 0) Divide(); Label(m.tell.orEmpty()) } }
    } else if (missed.isNotEmpty()) Label("Look at these once more tomorrow: " + row(missed.map { it.face }))
    val today = remember(state.study, state.day) { desk.teacher.today(state.study, state.day) }
    val next = today.next
    val open = ended.standing == Standing.PARTIAL
    if (ended.kind == QuizKind.REVIEW && today.due > 0) Action("Go on with ${today.due} more", desk::startReview, Modifier.fillMaxWidth(), icon = Icon.AGAIN)
    if (next != null && !open && ended.standing != Standing.NEW) Action("Next: ${lessons.chapterOf(next.id).title}, ${next.title}", { desk.startLesson(next.id) }, Modifier.fillMaxWidth(), icon = Icon.LEARN)
    Action("Done", controller::back, Modifier.fillMaxWidth(), Emphasis.MAIN)
}

private fun headline(ended: Ended) = when (ended.standing) {
    null -> when (ended.kind) {
        QuizKind.LESSON -> "Lesson finished"
        QuizKind.REVIEW -> "All repeated"
        QuizKind.STORY -> "Page read"
        QuizKind.LISTENING -> "Well heard"
        else -> "Well trained"
    }
    Standing.MASTERED -> "Mastered"
    Standing.COMPLETED -> "Passed"
    Standing.PARTIAL -> "Partly passed"
    Standing.NEW -> "Not yet"
}
