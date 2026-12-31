package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.learn.Ask
import io.github.abecedapo.tabiji.learn.DareKind
import io.github.abecedapo.tabiji.learn.DareLevel
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.world.DARE_COINS
import io.github.abecedapo.tabiji.world.dared
import kotlinx.coroutines.delay

/** A moment to look, then the time runs. In its last third it is [late], and [warning] says what that means. */
@Composable
fun Clock(turn: Any, seconds: Int, late: Boolean, warning: String?, onLate: () -> Unit, onEnd: () -> Unit) {
    val c = LocalColours.current
    var left by remember(turn) { mutableFloatStateOf(1f) }
    LaunchedEffect(turn) {
        delay(LOOK)
        val steps = seconds * 1000 / TICK
        for (i in steps - 1 downTo 0) {
            delay(TICK.toLong())
            left = i / steps.toFloat()
            if (i == steps / 3) onLate()
        }
        onEnd()
    }
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { }, Arrangement.spacedBy(Space.tiny)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 12.dp).clip(Shapes.bar).background(c.line)) { Box(Modifier.fillMaxWidth(left).heightIn(min = 12.dp).background(if (late) c.warning else c.party)) }
        if (late && warning != null) Label(warning, style = Type.small, colour = c.warning)
    }
}

private const val LOOK = 700L
private const val TICK = 50

/** The answer counts as soon as it is right, so nobody loses time with a button. */
@Composable
fun Typing(turn: Any, q: Question, timed: Boolean, onAnswer: (String) -> Unit) {
    var text by remember(turn) { mutableStateOf("") }
    var wrong by remember(turn) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(turn) { runCatching { focus.requestFocus() } }
    Field(
        text, { text = it.take(24); wrong = false; if (q.accepts(text)) onAnswer(text) }, if (wrong) "Not that. Try again." else "In Latin letters", Modifier.focusRequester(focus), Type.heading, TextAlign.Center,
        KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    ) { if (text.isNotBlank()) { if (timed) { wrong = true; text = "" } else onAnswer(text) } }
    if (!timed) Action("Check", { onAnswer(text) }, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = text.isNotBlank())
}

/** Five small quests a day. One of them is open, with its three levels. */
@Composable
fun DaresScreen(state: GameState, controller: Controller) = Page("Daily quests", controller::back) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val desk = controller.desk
    val today = remember(state.day) { desk.dares.of(state.day) }
    val results = today.indices.map { controller.world.dared(hero, it, state.day) }
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    if (!desk.dares.open(state.study)) {
        Label("They are waiting until you know your first six signs. One or two training fights are enough for that.")
        return@Page Action("Training fight", controller::practise, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.ATTACK)
    }
    Label("Each of them can be tried once a day. All five together bring $DARE_COINS coins more.", colour = c.quiet)
    today.forEachIndexed { i, kind ->
        val open = chosen == i && results[i] == null
        Panel(special = open) {
            if (results[i] != null) Mark(if (results[i] == true) Icon.CHECK else Icon.FALLEN, kind.title + if (results[i] == true) "" else ", gone until tomorrow", Modifier.padding(Space.small), if (results[i] == true) c.party else c.quiet, Type.strong)
            else Entry(kind.title, kind.icon, { chosen = if (open) -1 else i }, Modifier.padding(horizontal = Space.small), note = kind.text)
            if (open) Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                DareLevel.entries.forEach { l -> Action(l.title, { desk.startDare(i, l) }, Modifier.weight(1f), Emphasis.MAIN, note = "${l.xp} XP, ${l.coins} coins") }
            }
        }
    }
}

private val DareKind.icon: Icon
    get() = when (this) { DareKind.SCRAMBLE -> Icon.WIND; DareKind.TRIVIA -> Icon.TALK; DareKind.MEMORY -> Icon.EYE; DareKind.TYPING -> Icon.LEARN; DareKind.SENTENCE -> Icon.BOOK }

/** One daily quest. How far it is, how many mistakes are left, and one question. */
@Composable
fun DareScreen(state: GameState, controller: Controller, keys: Boolean) {
    val run = state.dare ?: return
    val c = LocalColours.current
    val desk = controller.desk
    if (run.over) return Page(run.kind.title, controller::back) {
        val content = LocalContent.current
        Label(if (run.lost) "Not today" else "Well done", style = Type.title, colour = if (run.lost) c.enemy else c.party)
        Label(if (run.lost) "This one is gone until tomorrow. The others are still there." else if (run.slips == 0) "Not one mistake." else if (run.slips == 1) "Only one mistake." else "${run.slips} mistakes, and that was allowed.")
        run.news.forEach { Happened(it.line(content)) }
        Action("Go on", desk::leaveDare, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    }
    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().imePadding()) {
        TopLine(run.kind.title, controller::back) { Mark(Icon.HEART, (run.level.spare - run.slips).coerceAtLeast(0).let { if (it == 0) "No mistake left" else if (it == 1) "1 mistake left" else "$it mistakes left" }, colour = if (run.slips >= run.level.spare) c.warning else c.quiet) }
        Bar(run.at, run.questions.size, c.primary, Modifier.padding(horizontal = Space.page).fillMaxWidth())
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.page), Arrangement.spacedBy(Space.wide, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            val q = run.now.question
            val turn = "${run.at}.${run.slips}"
            val seconds = run.now.seconds
            when {
                run.verdict != null -> {
                    Mark(Icon.AGAIN, if (run.verdict.given.isEmpty()) "Too late" else "Not quite", colour = c.warning, style = Type.strong)
                    Phrase(if (q.ask == Ask.MEANING || q.ask == Ask.SOUND || q.ask == Ask.TYPE || q.ask == Ask.GAP) q.prompt else q.right, Type.bigWord, c.special, Modifier.fillMaxWidth(), centred = true)
                    if (q.prompt != q.right) Label(if (q.ask == Ask.MEANING || q.ask == Ask.SOUND || q.ask == Ask.TYPE || q.ask == Ask.GAP) q.right else q.prompt, style = Type.heading, align = TextAlign.Center)
                    run.verdict.tell?.let { Label(it, colour = c.quiet, align = TextAlign.Center) }
                    Action("Go on", desk::nextDare, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
                }
                run.kind == DareKind.MEMORY && run.shown -> {
                    LaunchedEffect(turn) { delay(LOOK + (seconds ?: 4) * 1000L); desk.hideRow() }
                    Label("Remember this row", colour = c.quiet)
                    Label(q.prompt.toList().joinToString(" "), style = Type.title.copy(fontSize = Type.bigWord.fontSize * 1.4f, lineHeight = Type.bigWord.lineHeight * 1.4f), colour = c.special, align = TextAlign.Center)
                }
                else -> {
                    if (seconds != null && run.kind != DareKind.MEMORY) Clock(turn, seconds, late = false, warning = null, onLate = {}) { desk.answerDare(null) }
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small)) { if (run.kind == DareKind.MEMORY) Label("Put the row back together", Modifier.fillMaxWidth(), colour = c.quiet, align = TextAlign.Center) else Prompt(q) }
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small)) {
                        when (q.ask) {
                            Ask.TYPE -> Typing(turn, q, seconds != null, desk::answerDare)
                            Ask.BUILD -> Built(q, turn, false, run.now.tiles, desk::answerDare)
                            else -> Options(q, false, keys, true, desk::answerDare)
                        }
                    }
                }
            }
        }
    }
}
