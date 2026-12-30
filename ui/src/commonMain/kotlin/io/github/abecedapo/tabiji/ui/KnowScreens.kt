package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiDeck
import io.github.abecedapo.tabiji.anki.AnkiGrade
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.game.CardDesk
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.NoVoice
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Voice
import io.github.abecedapo.tabiji.game.VoiceState
import io.github.abecedapo.tabiji.game.helps
import io.github.abecedapo.tabiji.game.reviewedCards
import io.github.abecedapo.tabiji.game.spoken
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.BranchView
import io.github.abecedapo.tabiji.learn.Question
import io.github.abecedapo.tabiji.learn.Stage
import io.github.abecedapo.tabiji.learn.Story
import io.github.abecedapo.tabiji.learn.Task
import io.github.abecedapo.tabiji.learn.TaskKind
import io.github.abecedapo.tabiji.learn.Teacher
import io.github.abecedapo.tabiji.learn.Tutor
import io.github.abecedapo.tabiji.learn.overview
import io.github.abecedapo.tabiji.learn.priority
import io.github.abecedapo.tabiji.learn.readable
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Schooling
import io.github.abecedapo.tabiji.world.TRAINING_COINS
import io.github.abecedapo.tabiji.world.TRAINING_TASKS
import io.github.abecedapo.tabiji.world.TRAINING_XP
import io.github.abecedapo.tabiji.world.WEEK_COINS
import io.github.abecedapo.tabiji.world.WEEK_XP
import io.github.abecedapo.tabiji.world.practiceLeft

/** The voice of this device, if it has one that speaks Japanese. */
val LocalVoice = staticCompositionLocalOf<Voice> { NoVoice }

/** A small button that reads something aloud. Without a voice there is no button. */
@Composable
fun Hear(kana: String, modifier: Modifier = Modifier) {
    val voice = LocalVoice.current
    val state by voice.state.collectAsState()
    if (state == VoiceState.READY) IconAction(Icon.SOUND, "Read aloud", { voice.say(spoken(kana)) }, modifier)
}

// ---- Three tasks for today

/** What to do today, chosen by what went wrong and what lies back longest. */
@Composable
fun Training(state: GameState, controller: Controller) {
    val c = LocalColours.current
    val desk = controller.desk
    val plan = state.study.plan?.takeIf { it.day == state.day && it.tasks.isNotEmpty() } ?: return
    val week = desk.tutor.week(state.study, state.day)
    val next = plan.tasks.indices.firstOrNull { it !in plan.done }
    Panel {
        Label(if (next == null) "Done for today" else "Training for today", style = Type.strong)
        Column {
            plan.tasks.forEachIndexed { i, t ->
                if (i > 0) Divide()
                TaskLine(i + 1, t, i in plan.done, state, controller) { desk.startTask(i) }
            }
        }
        if (next == null) Label("Whatever you do now is extra.", style = Type.small, colour = c.quiet)
        else Action((if (plan.done.isEmpty()) "Begin: " else "Next: ") + plan.tasks[next].words(state, controller).first.substringAfter(": "), { desk.startTask(next) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.LEARN)
        Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = "$week of ${Tutor.WEEK} tasks this week" },
            Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
        ) {
            Bar(week, Tutor.WEEK, c.party, Modifier.weight(1f))
            Label(if (week >= Tutor.WEEK) "Week complete" else "$week of ${Tutor.WEEK} this week", style = Type.small, colour = if (week >= Tutor.WEEK) c.party else c.quiet)
        }
        Label(
            if (week >= Tutor.WEEK) "You have been paid for this week. The next one begins on Monday."
            else "$TRAINING_XP experience for each task, $TRAINING_COINS coins for all $TRAINING_TASKS, and $WEEK_XP experience with $WEEK_COINS coins for a week of ${Tutor.WEEK}. Whoever skips a day loses nothing.",
            style = Type.small, colour = c.quiet,
        )
    }
}

@Composable
private fun TaskLine(number: Int, task: Task, done: Boolean, state: GameState, controller: Controller, onStart: () -> Unit) {
    val c = LocalColours.current
    val (title, reason) = task.words(state, controller)
    val why = if (done) "Done" else reason
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.main).clip(Shapes.field).clickable(enabled = !done, role = Role.Button, onClick = onStart)
            .semantics(mergeDescendants = true) { contentDescription = "Task $number, $title. $why" }.padding(vertical = Space.tiny),
        Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = Sizes.icon), Alignment.Center) { if (done) IconMark(Icon.CHECK, c.party) else Label("$number", style = Type.strong, colour = c.quiet) }
        Column(Modifier.weight(1f)) {
            Label(title, style = Type.strong, colour = if (done) c.quiet else c.text)
            Label(why, style = Type.small, colour = c.quiet, maxLines = 2)
        }
        if (!done) IconMark(Icon.NEXT, c.quiet, size = Sizes.smallIcon)
    }
}

/** What a task is called, and why it was chosen. */
private fun Task.words(state: GameState, controller: Controller): Pair<String, String> {
    val teacher = controller.desk.teacher
    val faces = cards.joinToString("  ") { id -> teacher.face(id) }
    return when (kind) {
        TaskKind.REVIEW -> "Repeat what is due" to teacher.due(state.study, state.day).size.let { if (it == 0) "All repeated" else if (it == 1) "One thing that you would forget soon" else "$it things that you would forget soon" }
        TaskKind.STRENGTHEN -> "Freshen up" to faces
        TaskKind.PAIR -> "Tell two apart" to "You mixed these up lately: $faces"
        TaskKind.WEAK -> "What keeps going wrong" to faces
        TaskKind.LESSON -> teacher.lessons.lesson(id).let { "Learn: ${it.title}" to teacher.lessons.chapterOf(id).title }
        TaskKind.STORY -> teacher.lessons.story(id).let { "Read: ${it.title}" to "Page ${teacher.lessons.stories.indexOf(it) + 1} of the book of the road" }
        TaskKind.LISTEN -> "Listen" to "${Teacher.HEARD} things that you know by sight"
        TaskKind.KANJI -> "Kanji" to faces
        TaskKind.WORDS -> "Words" to faces
    }
}

/** How something is called on a screen. A little word is shown alone, without its example. */
fun Teacher.face(id: String): String = lessons.cards[id]?.let { card -> id.removePrefix("g:").takeIf { it in Teacher.LITTLE } ?: card.face } ?: id.removePrefix(Teacher.WORD)

/** The ways to everything beside the lessons. */
@Composable
fun MoreToLearn(state: GameState, controller: Controller, anki: String) {
    val teacher = controller.desk.teacher
    val pages = remember(state.study.lessons) { teacher.readable(state.study) }
    Column {
        Entry("What you know", Icon.CHART, { controller.open(Screen.KNOWN) }, note = "Five branches, and what needs attention")
        Divide()
        Entry(
            "The book of the road", Icon.BOOK, { controller.open(Screen.PAGES) },
            note = if (pages.isEmpty()) "First page after the chapter: ${teacher.lessons.chapter(teacher.lessons.stories.first().after).title}" else pages.count { it.id !in state.study.pages }.let { if (it == 0) "${pages.size} of ${teacher.lessons.stories.size} pages read" else if (it == 1) "One page to read" else "$it pages to read" },
        )
        if (state.voice == VoiceState.READY && remember(state.study.cards.size) { state.study.cards.keys.count { it.startsWith(Teacher.WORD) } >= 4 }) {
            Divide()
            Entry("Listen", Icon.SOUND, controller.desk::startListening, note = "${Teacher.HEARD} questions by ear")
        }
        Divide()
        Entry("Your own cards", Icon.CARDS, { controller.open(Screen.CARDS) }, note = state.study.reviewedCards(state.day).let { if (it > 0) "$it counted today" else "Decks from $anki" })
    }
}

// ---- What one knows

private fun Colours.of(stage: Stage): Color = when (stage) { Stage.LEARNING -> warningMark; Stage.KNOWN -> primary; Stage.STRONG -> party; Stage.MASTERED -> special }

@Composable
fun KnownScreen(state: GameState, controller: Controller, wide: Boolean) = Page("What you know", controller::back, if (wide) 980.dp else TextWidth) {
    val teacher = controller.desk.teacher
    val views = remember(state.study, state.day) { teacher.overview(state.study, state.day) }
    val c = LocalColours.current
    Label("A finished lesson is only the beginning. Things become known after a week, strong after three, and mastered after three months of right answers.", style = Type.small, colour = c.quiet)
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) {
        views.withIndex().groupBy { it.index % 2 }.values.forEach { side -> Column(Modifier.weight(1f), Arrangement.spacedBy(Space.normal)) { side.forEach { BranchPanel(it.value, state, controller) } } }
    } else views.forEach { BranchPanel(it, state, controller) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BranchPanel(view: BranchView, state: GameState, controller: Controller) {
    val c = LocalColours.current
    val teacher = controller.desk.teacher
    val hero = state.hero ?: return
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(view.branch.title, Modifier.weight(1f), Type.strong)
            if (view.all > 0) Label("${view.met} of ${maxOf(view.all, view.met)}", style = Type.small, colour = c.quiet)
        }
        // One bar in four parts. The numbers below say the same without colours.
        Row(Modifier.fillMaxWidth().height(14.dp).clip(Shapes.bar).background(c.line)) {
            Stage.entries.reversed().forEach { s -> view.stages[s]?.takeIf { it > 0 }?.let { Box(Modifier.weight(it.toFloat()).fillMaxHeight().background(c.of(s))) } }
            (view.all - view.met).takeIf { it > 0 }?.let { Box(Modifier.weight(it.toFloat())) }
        }
        if (view.met > 0) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Stage.entries.reversed().forEach { s ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(Shapes.bar).background(c.of(s)))
                    Label("${view.stages[s] ?: 0} ${s.title.lowercase()}", style = Type.small)
                }
            }
        }
        if (view.met == 0) Label(empty(view.branch, state), style = Type.small, colour = c.quiet)
        else Label(
            listOfNotNull(view.accuracy?.let { "$it % of all answers were right" }, view.last?.let { "last time ${ago(state.day - it)}" }, view.due.takeIf { it > 0 }?.let { "$it due" }).joinToString(", ").replaceFirstChar { it.uppercase() } + ".",
            style = Type.small, colour = c.quiet,
        )
        Help(view.branch, hero, state.day, controller)
        val first = remember(state.study, state.day) { teacher.priority(state.study, view.branch, state.day) }.filter { it.memory.shaky || it.memory.due <= state.day + 1 }
        if (first.isNotEmpty() && view.branch != Branch.LISTENING) {
            Divide()
            Label("First in line: " + first.joinToString("  ") { teacher.face(it.id) }, style = Type.smallStrong)
            Action("Train these", { controller.desk.train(first.map { it.id }) }, Modifier.fillMaxWidth())
        }
        if (view.branch == Branch.LISTENING && state.voice == VoiceState.READY && view.all >= 4) Action("Listen", controller.desk::startListening, Modifier.fillMaxWidth(), icon = Icon.SOUND)
        if (view.branch == Branch.LISTENING && state.voice == VoiceState.MISSING) Label(LocalVoice.current.howToAdd, style = Type.small, colour = c.quiet)
    }
}

/** What this branch gives the hero, and how far it is to the next point. */
@Composable
private fun Help(branch: Branch, hero: Hero, day: Long, controller: Controller) {
    val c = LocalColours.current
    val attribute = branch.helps
    val have = hero.schooled[attribute] ?: 0
    val practice = hero.practice[attribute] ?: 0
    val earned = Schooling.steps(practice)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Label(attribute.title + if (have > 0) " +$have" else "", style = Type.smallStrong, colour = c.special)
        val from = if (earned == 0) 0 else Schooling.need(earned)
        Bar(practice - from, Schooling.need(earned + 1) - from, c.special, Modifier.weight(1f))
    }
    Label(
        when {
            earned > have -> "The next point is earned. It comes with one of your next levels."
            controller.world.practiceLeft(hero, attribute, day) <= 0 -> "Enough for today. More answers still teach you, but count again tomorrow."
            else -> "${Schooling.need(earned + 1) - practice} more right answers for the next point."
        },
        style = Type.small, colour = c.quiet,
    )
}

private fun empty(branch: Branch, state: GameState) = when (branch) {
    Branch.VOCABULARY -> "Words come from talks and from the lessons with sentences."
    Branch.KANJI -> "The first eight come in the lessons about a thing and what it is."
    Branch.GRAMMAR -> "Sentences begin after both scripts."
    Branch.READING -> "The first signs are waiting in the first lesson."
    Branch.LISTENING -> if (state.voice == VoiceState.READY) "Once you know a few words by sight, your ears can learn them, too." else "This needs a Japanese voice."
}

private fun ago(days: Long) = when { days <= 0 -> "today"; days == 1L -> "yesterday"; else -> "$days days ago" }

// ---- The book of the road

@Composable
fun PagesScreen(state: GameState, controller: Controller) = Page("The book of the road", controller::back) {
    val c = LocalColours.current
    val teacher = controller.desk.teacher
    val stories = teacher.lessons.stories
    val open = remember(state.study.lessons) { teacher.readable(state.study).map { it.id }.toSet() }
    Label("Somebody walked this road before you and wrote it down. Every page uses only what you have learned by then.", colour = c.quiet)
    Column {
        stories.forEachIndexed { i, s ->
            if (i > 0) Divide()
            val read = state.study.pages[s.id]
            val note = when {
                s.id !in open -> "After the chapter: ${teacher.lessons.chapter(s.after).title}"
                read == null -> "Not read yet"
                else -> "${read.stage.title}, best ${read.best} %, read ${if (read.times == 1) "once" else "${read.times} times"}"
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(Shapes.field).clickable(enabled = s.id in open, role = Role.Button) { controller.desk.startStory(s.id) }
                    .semantics(mergeDescendants = true) { }.padding(vertical = Space.tiny),
                Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
            ) {
                Box(Modifier.widthIn(min = Sizes.icon), Alignment.Center) { if (read != null) IconMark(Icon.CHECK, c.party) else Label("${i + 1}", style = Type.strong, colour = c.quiet) }
                Column(Modifier.weight(1f)) {
                    // A page that is still closed keeps its title to itself.
                    Label(if (s.id in open) s.title else "Page ${i + 1}", style = Type.strong, colour = if (s.id in open) c.text else c.quiet)
                    Label(note, style = Type.small, colour = c.quiet)
                }
                if (s.id in open) IconMark(Icon.NEXT, c.quiet, size = Sizes.smallIcon)
            }
        }
    }
}

/** A page to read. Each line keeps its English to itself until somebody asks. */
@Composable
fun ColumnScope.ReadPage(story: Story, state: GameState) {
    val c = LocalColours.current
    val place = LocalContent.current.place(story.place)
    PlacePicture(place.scene, null, Modifier.fillMaxWidth().height(132.dp).clip(Shapes.button), top = 60f, dim = c.dark, light = state.now.part.light)
    Label("Tap a line to see what it means.", style = Type.small, colour = c.quiet)
    Lines(story)
}

@Composable
fun Lines(story: Story) {
    val c = LocalColours.current
    var shown by rememberSaveable(story.id) { mutableStateOf(emptyList<Int>()) }
    Column {
        story.lines.forEachIndexed { i, l ->
            if (i > 0) Divide()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.weight(1f).heightIn(min = 52.dp).clip(Shapes.field).clickable(role = Role.Button, onClickLabel = if (i in shown) "Hide the meaning" else "Show the meaning") { shown = if (i in shown) shown - i else shown + i }
                        .padding(vertical = Space.small),
                    Arrangement.spacedBy(Space.tiny, Alignment.CenterVertically),
                ) {
                    Phrase(l.jp, Type.word, c.text)
                    if (i in shown) Label(l.en, style = Type.small, colour = c.special)
                }
                Hear(l.kana)
            }
        }
    }
}

// ---- By ear

/** A question that is heard. It is only written down if there is no voice, or once it was answered. */
@Composable
fun ColumnScope.Heard(q: Question, turn: Any, answered: Boolean) {
    val c = LocalColours.current
    val voice = LocalVoice.current
    val state by voice.state.collectAsState()
    val centre = Modifier.align(Alignment.CenterHorizontally)
    if (state == VoiceState.READY) {
        LaunchedEffect(turn) { voice.say(spoken(q.kana)) }
        DisposableEffect(turn) { onDispose { voice.stop() } }
        Label("What did you hear?", centre, colour = c.quiet)
        Box(centre.size(112.dp).clip(Shapes.button).background(c.surface).border(2.dp, c.special, Shapes.button).clickable(role = Role.Button, onClickLabel = "Hear it again") { voice.say(spoken(q.kana)) }.semantics { contentDescription = "Hear it again" }, Alignment.Center) {
            IconMark(Icon.SOUND, c.special, size = 56.dp)
        }
        Row(centre, Arrangement.spacedBy(Space.small)) {
            Action("Again", { voice.say(spoken(q.kana)) }, icon = Icon.AGAIN)
            Action("Slowly", { voice.say(spoken(q.kana), slow = true) }, icon = Icon.AWAY)
        }
    } else Label("There is no Japanese voice on this device, so here it is in writing.", centre, Type.small, c.quiet, TextAlign.Center)
    if (answered || state != VoiceState.READY) Phrase(q.prompt, Type.board, c.special, Modifier.fillMaxWidth(), centred = true)
}

// ---- Cards from another app

@Composable
fun CardsScreen(state: GameState, controller: Controller, platform: Platform) = BoxWithConstraints {
    // On a phone that lies down the card and its answers stand side by side.
    CardsPage(state, controller, platform, low = maxWidth >= 600.dp && maxHeight < 520.dp && state.cards.card != null)
}

@Composable
private fun CardsPage(state: GameState, controller: Controller, platform: Platform, low: Boolean) = Page(if (state.cards.running) state.cards.card?.deck?.name?.substringAfterLast("::") ?: "Your own cards" else "Your own cards", { if (state.cards.running) controller.cards.stop() else controller.back() }, if (low) 980.dp else TextWidth) {
    val c = LocalColours.current
    val anki = platform.anki
    val table = state.cards
    LaunchedEffect(Unit) { if (!table.running) controller.cards.look(anki) }
    table.problem?.let { Label(it, colour = c.error) }
    if (table.running) return@Page Turning(state, controller, anki.appName, low, platform.showsKeys)
    when (table.access) {
        null -> Label(if (table.problem == null) "Looking for ${anki.appName}." else "")
        AnkiAccess.NOT_FOUND -> {
            Label(anki.howToConnect)
            Label("Everything in this game works without it. If you already learn with Anki, your own decks can count here as well.", style = Type.small, colour = c.quiet)
        }
        AnkiAccess.NEEDS_PERMISSION -> {
            Label("If you allow it, cards that are due in ${anki.appName} can be reviewed here, and they make you stronger.")
            Label("Your answers go back to ${anki.appName}, which keeps its schedule. This game never creates, changes or deletes a card or a deck. The words on your cards stay on this device. Only the names of the decks you choose and the numbers of the cards that counted are kept with your progress.", style = Type.small, colour = c.quiet)
            Action("Allow access", { platform.requestAnki { controller.cards.look(anki) } }, Modifier.fillMaxWidth(), Emphasis.MAIN)
        }
        AnkiAccess.READY -> Decks(state, controller, anki.appName)
    }
    if (table.access != null || table.problem != null) Action(if (table.working) "Looking" else "Look again", { controller.cards.look(anki) }, Modifier.fillMaxWidth(), enabled = !table.working, icon = Icon.AGAIN)
}

@Composable
private fun Decks(state: GameState, controller: Controller, app: String) {
    val c = LocalColours.current
    val table = state.cards
    val decks = table.decks ?: return
    val chosen = state.study.decks.chosen.associateBy { it.id }
    val active = decks.filter { chosen[it.id]?.active == true }
    if (table.outside > 0) {
        Mark(Icon.CHECK, if (table.outside == 1) "One review that you did in $app counted here, too." else "${table.outside} reviews that you did in $app counted here, too.", colour = c.party, style = Type.smallStrong)
        table.earned.forEach { Happened(it.line(controller.world.content)) }
    }
    if (active.isNotEmpty()) {
        val due = active.sumOf { it.due }
        val new = minOf(active.sumOf { it.new }, (state.study.decks.fresh - state.study.fresh.on(state.day).size).coerceAtLeast(0))
        Action(
            "Turn cards over", controller.cards::begin, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = due + new > 0 && !table.working, icon = Icon.CARDS,
            note = if (due + new == 0) "Nothing is waiting" else listOfNotNull(due.takeIf { it > 0 }?.let { "$it due" }, new.takeIf { it > 0 }?.let { "$it new" }).joinToString(", "),
        )
        val today = state.study.reviewedCards(state.day)
        if (today > 0) Label("$today of ${CardDesk.MOST} cards counted today. A card counts once a day.", style = Type.small, colour = c.quiet)
    } else Label("Choose the decks that you want to use here.", colour = c.quiet)
    Heading("Your decks")
    if (decks.isEmpty()) Label("$app has no decks yet.", colour = c.quiet)
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) { decks.forEach { DeckPanel(it, state, controller) } }
    Heading("How they count")
    Label("New cards a day in this game", style = Type.smallStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) { listOf(0, 5, 15, 30).forEach { n -> Pick("$n", state.study.decks.fresh == n, { controller.cards.fresh(n) }, Modifier.weight(1f)) } }
    Label("The limits of your decks in $app always apply as well.", style = Type.small, colour = c.quiet)
    Label("Reviews that you do in $app", style = Type.smallStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Pick("Count here, too", state.study.decks.outside, { controller.cards.outside(true) }, Modifier.weight(1f))
        Pick("Do not count", !state.study.decks.outside, { controller.cards.outside(false) }, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeckPanel(deck: AnkiDeck, state: GameState, controller: Controller) {
    val c = LocalColours.current
    val choice = state.study.decks.chosen.firstOrNull { it.id == deck.id }
    val on = choice?.active == true
    Panel(special = on) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.main).clickable(role = Role.Checkbox) { controller.cards.toggle(deck) }
                .semantics(mergeDescendants = true) { contentDescription = "${deck.name}, ${deck.due} due, ${deck.new} new, " + if (on) "used here" else "not used" },
            Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(Sizes.icon).clip(Shapes.bar).border(2.dp, if (on) c.special else c.line, Shapes.bar), Alignment.Center) { if (on) IconMark(Icon.CHECK, c.special, size = Sizes.smallIcon) }
            Column(Modifier.weight(1f)) {
                Label(deck.name.replace("::", ", "), style = Type.strong)
                Label("${deck.due} due, ${deck.new} new", style = Type.small, colour = c.quiet)
            }
        }
        if (on) {
            Label("It teaches", style = Type.small, colour = c.quiet)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
                (Branch.entries - Branch.LISTENING).forEach { b -> Pick(b.title, choice?.branch == b, { controller.cards.teaches(deck.id, b) }, Modifier.widthIn(min = 92.dp), note = b.helps.title) }
            }
        }
    }
}

/** One card after the other, with the four answers of Anki. */
@Composable
private fun ColumnScope.Turning(state: GameState, controller: Controller, app: String, low: Boolean, keys: Boolean) {
    val c = LocalColours.current
    val table = state.cards
    val pulled = table.card
    if (table.finished) {
        Label("Nothing is waiting any more", style = Type.title, colour = c.party)
        Label(if (table.answered == 1) "One answer went to $app." else "${table.answered} answers went to $app.")
        val said = listOfNotNull(
            table.counted.takeIf { it > 0 }?.let { if (it == 1) "One card counted." else "$it cards counted." },
            table.quick.takeIf { it > 0 }?.let { "$it came in less than a second. $app has them, but they do not count here." },
        )
        if (said.isNotEmpty()) Label(said.joinToString(" "), colour = c.quiet)
        table.earned.filter { it !is News.Experience }.forEach { Happened(it.line(controller.world.content)) }
        table.earned.filterIsInstance<News.Experience>().sumOf { it.amount }.takeIf { it > 0 }?.let { Happened(News.Experience(it).line(controller.world.content)) }
        return Action("Back to your decks", controller.cards::stop, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
    }
    if (pulled == null) return Label("Fetching cards from $app.", colour = c.quiet)
    val card = pulled.card
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(if (card.new) "A new card" else "${table.queue.size} here in this round", Modifier.weight(1f), Type.small, c.quiet)
        Label("${state.study.reviewedCards(state.day)} counted today", style = Type.small, colour = c.quiet)
    }
    val face: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.fillMaxWidth().heightIn(min = 220.dp).clip(Shapes.button).background(c.surface).border(1.5.dp, c.line, Shapes.button).padding(Space.wide),
            Arrangement.spacedBy(Space.wide, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Label(card.front.ifEmpty { "This side has no words." }, Modifier.fillMaxWidth(), if (card.front.length <= 8) Type.bigWord else if (card.front.length <= 40) Type.board else Type.body, c.special, TextAlign.Center)
            if (table.open) {
                Divide()
                Label(card.back.ifEmpty { "This side has no words." }, Modifier.fillMaxWidth(), if (card.back.length <= 60) Type.heading else Type.body, align = TextAlign.Center)
            }
        }
    }
    val answers: @Composable () -> Unit = {
        if (!table.open) Action("Show the answer", controller.cards::reveal, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
        else AnkiGrade.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                row.forEach { g -> Action(g.title, { controller.cards.answer(g) }, Modifier.weight(1f), if (g == AnkiGrade.GOOD) Emphasis.MAIN else Emphasis.NORMAL, enabled = !table.working, note = card.next.getOrNull(g.value - 1), key = if (keys) "${g.value}" else null) }
            }
        }
    }
    if (low) Row(horizontalArrangement = Arrangement.spacedBy(Space.section)) { face(Modifier.weight(1f)); Column(Modifier.weight(1f), Arrangement.spacedBy(Space.normal)) { answers() } }
    else { face(Modifier); answers() }
    Label("Pictures and sounds of a card stay in $app.", style = Type.small, colour = c.quiet)
}
