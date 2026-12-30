package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.PlaceView
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.ContestRun
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DuelRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.HuntRun
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.awake
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.learn.Stance
import io.github.abecedapo.tabiji.learn.Stances
import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Contest
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.rules.Duel
import io.github.abecedapo.tabiji.rules.DuelRound
import io.github.abecedapo.tabiji.rules.LineEnd
import io.github.abecedapo.tabiji.rules.StalkEnd
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.FRIENDS
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Placed
import io.github.abecedapo.tabiji.world.Rival
import io.github.abecedapo.tabiji.world.appearance
import io.github.abecedapo.tabiji.world.canEnter
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.entered
import io.github.abecedapo.tabiji.world.feats
import io.github.abecedapo.tabiji.world.meeting
import io.github.abecedapo.tabiji.world.rivals

private val Discipline.icon: Icon get() = when (this) { Discipline.FISHING -> Icon.HOOK; Discipline.TRACKING -> Icon.PAW; Discipline.WORDS -> Icon.LEARN }
private val Discipline.rules: String
    get() = when (this) {
        Discipline.FISHING -> "Three fish, one after the other, with a borrowed rod. Strong ones count more, and quick hands a little."
        Discipline.TRACKING -> "Two trails. A clean shot counts a lot, and coming so close that you only look counts as much."
        Discipline.WORDS -> "Twelve questions about what you have learned yourself. Right answers in a row count more. Nothing is explained before the end."
    }

private fun place(rank: Int) = when (rank) { 1 -> "First place"; 2 -> "Second place"; 3 -> "Third place"; else -> "Place $rank" }
private fun ribbon(rank: Int) = when (rank) { 1 -> null; 2 -> "silver"; else -> "bronze" }

// ---- Contests

@Composable
fun ContestsScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Contests of the day", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val left = 86_400_000L - state.now.millis.mod(86_400_000L)
    Label("Everybody meets the same fish, the same trails and the same villagers. All things are borrowed, so only what you can do counts. New ones begin in ${if (left > 3_600_000) "${left / 3_600_000} h" else "${left / 60_000 + 1} min"}.", colour = c.quiet)
    Ribbons(hero)
    Columns(Discipline.entries, wide) { ContestPanel(it, state, hero, controller) }
}

/** What was won so far, as pictures with their names. */
@Composable
private fun Ribbons(hero: Hero) {
    val all = (1..3).map { rank -> rank to hero.ribbons.filterKeys { it.endsWith(".$rank") }.values.sum() }
    if (all.all { it.second == 0 }) return
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
        all.forEach { (rank, n) ->
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "${place(rank)}: $n" }, Arrangement.spacedBy(Space.tiny), Alignment.CenterVertically) {
                Picture("ribbon", null, Modifier.size(40.dp), ribbon(rank))
                Column { Label("$n", style = Type.strong); Label(when (rank) { 1 -> "First"; 2 -> "Second"; else -> "Third" }, style = Type.small, colour = LocalColours.current.quiet) }
            }
        }
    }
}

@Composable
private fun ColumnScope.ContestPanel(d: Discipline, state: GameState, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    val day = state.now.contestDay
    val entry = world.entered(hero, d, day)
    val can = world.canEnter(hero, d)
    Panel(special = can && entry == null) {
        Mark(d.icon, d.title, colour = c.text, style = Type.strong)
        if (entry == null) Label(d.rules, style = Type.small, colour = c.quiet)
        when {
            !can -> Mark(Icon.LOCK, when (d) { Discipline.FISHING -> "Umi has to show you first how to fish."; Discipline.TRACKING -> "Ren has to show you first how to read a trail."; Discipline.WORDS -> "Finish one lesson first." })
            entry == null -> {
                if (d != Discipline.WORDS) world.meeting(day, d).let { m -> Label("Today: " + (m.fish.map { world.content.item(it.id).name.lowercase() } + m.quarries.map { it.name.lowercase() }).joinToString(", ") + ".", style = Type.smallStrong) }
                val on = controller.arena.canGoOn(d)
                Action(if (on) "Go on" else "Take part", { controller.arena.open(d) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = d.icon, note = if (on) null else "Once a day")
            }
            else -> { Mark(Icon.CHECK, "${place(entry.rank)} in the village, with ${entry.points} points", colour = c.party, style = Type.smallStrong); Table(controller.arena.table(d, day, from = state), state, world.content) }
        }
    }
}

/** Everybody who took part, best first. */
@Composable
private fun Table(lines: List<Pair<Int, Placed>>, state: GameState, content: Content) = Column(Modifier.fillMaxWidth()) {
    val c = LocalColours.current
    lines.forEachIndexed { i, (rank, who) ->
        if (i > 0) Divide()
        Row(Modifier.fillMaxWidth().padding(vertical = Space.tiny).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
            Label("$rank", Modifier.widthIn(min = 20.dp), Type.strong, if (rank <= 3) c.special else c.quiet, TextAlign.End)
            val friend = who.friend?.let(state.circle::friend)
            when {
                who.being != null -> Portrait(content.beings.getValue(who.being!!), size = 36.dp)
                who.me -> state.hero?.let { Portrait(it.appearance, size = 36.dp, me = true) }
                friend?.card != null -> Portrait(friend.card!!.appearance, size = 36.dp)
                else -> Box(Modifier.size(36.dp).clip(CircleShape).background(c.field), Alignment.Center) { IconMark(Icon.HERO, c.quiet, size = 20.dp) }
            }
            Label(if (who.me) "You" else who.name + if (who.friend != null) ", a friend" else "", Modifier.weight(1f), if (who.me) Type.smallStrong else Type.small)
            Label("${who.points}", style = Type.smallStrong)
        }
    }
}

@Composable
fun ContestScreen(state: GameState, controller: Controller, keys: Boolean) {
    val run = state.contest ?: return
    val hero = state.hero ?: return
    val content = controller.world.content
    val art = LocalArt.current
    val fishing = run.discipline == Discipline.FISHING
    val stalk = run.stalk
    val place = content.place(when (run.discipline) { Discipline.FISHING -> "riverbank"; Discipline.TRACKING -> "slope"; Discipline.WORDS -> "school" })
    val me = remember(art, hero.appearance, fishing) { art.figure(hero.appearance, content, "rod.held.oak".takeIf { fishing }) }
    val line = run.line?.takeIf { !it.over }
    // At the end the best three of the day stand together.
    val best = if (run.over) controller.arena.table(run.discipline, run.meeting.day, run.sum, state).take(3).map { it.second } else emptyList()
    val looks = remember(art, best) { best.map { p -> if (p.me) art.figure(hero.appearance, content) else p.friend?.let { state.circle.friend(it)?.card?.let { card -> art.figure(card.appearance, content) } } } }
    Outside(
        run.discipline.title, controller::back, if (run.over) null else "Try ${minOf(run.attempt + if (run.line?.over == true || stalk?.over == true) 0 else 1, run.discipline.tries)} of ${run.discipline.tries}", place, state,
        scene = if (fishing && !run.over) place.shore ?: place.scene else place.scene,
        actors = { view ->
            when {
                run.over -> best.mapIndexedNotNull { i, p ->
                    val x = view.centre + listOf(0f, -112f, 112f)[i] * minOf(1f, view.visible / 400f)
                    val y = if (i == 0) 418f else 396f
                    p.being?.let(content.beings::getValue)?.let { Actor(it.art, x, y, it.scale, contact = 0.5f, lean = if (it.person) -14f else 0f) } ?: looks[i]?.let { Actor("", x, y, 1.42f, lean = -16f, figure = it) }
                }
                fishing -> Pier(view).let { p -> listOfNotNull(Actor("", p.hero, 374f, 1.42f, contact = 0f, figure = me), float(p.float, 412f, null, line)) }
                else -> stalking(view, run, stalk?.let { it.end != StalkEnd.FLED && it.end != StalkEnd.GONE } == true, me)
            }
        },
        over = { view -> if (fishing && line != null) Pier(view).let { p -> Thread(view, p.hero, 374f, float(p.float, 412f, null, line), line) } },
        side = if (stalk == null || stalk.over || run.over) null else ({ Around(HuntRun(run.trail, stalk, run.right, run.moved), stalk) }),
    ) {
        when {
            run.over -> Result(run, state, controller, keys)
            run.line?.over == true || stalk?.over == true -> Tried(run, controller, keys)
            line != null -> { Watch(line.act, run.pulled); Tension(line); Hands(controller.arena::hand, keys); Lesson() }
            stalk != null -> Closer(stalk, keys, controller.arena::move)
            fishing -> Next(run, controller, keys)
            else -> { Label(run.trail.quarry.name, style = Type.title); Signs(run.trail, keys, controller.arena::sign) }
        }
        if (!run.over && run.points.isNotEmpty()) Label("${run.sum} points so far.", style = Type.small, colour = LocalColours.current.quiet)
    }
}

private fun stalking(view: PlaceView, run: ContestRun, seen: Boolean, me: io.github.abecedapo.tabiji.art.Figure): List<Actor> {
    val left = view.centre - minOf(view.visible / 2 - 90f, 230f)
    val q = run.meeting.quarries[minOf(run.attempt - if (run.stalk?.over == true) 1 else 0, run.meeting.quarries.lastIndex).coerceAtLeast(0)]
    return listOfNotNull(
        Actor("", left, 412f, 1.42f, lean = -16f, figure = me),
        run.stalk?.takeIf { seen }?.let { s -> Actor(q.art, minOf(left + 120f + 62f * s.distance, view.centre + view.visible / 2 - 72f * scaleOf(q.id)), 404f, scaleOf(q.id), contact = 0.7f, fog = (s.distance * 0.07f).coerceIn(0f, 0.45f)) },
    )
}

@Composable
private fun ColumnScope.Next(run: ContestRun, controller: Controller, keys: Boolean) {
    val fish = run.meeting.fish[run.attempt]
    val item = controller.world.content.item(fish.id)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalAlignment = Alignment.CenterVertically) {
        ItemPicture(item, size = 80.dp)
        Column(Modifier.weight(1f)) {
            Label(item.name, style = Type.title)
            Label(when (fish.strength) { in 1..1 -> "It does not weigh much, and it knows that."; 2 -> "It knows what a hook is."; 3 -> "Strong, and in no hurry."; 4 -> "Very strong."; else -> "Hold on." }, colour = LocalColours.current.quiet)
        }
    }
    Action("It bites. Pull the hook", controller.arena::cast, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.HOOK, key = if (keys) "Enter" else null)
    Label("Nobody waits for a bite here. This try begins with the hook, and it counts from then on.", style = Type.small, colour = LocalColours.current.quiet)
}

/** What one try was worth. */
@Composable
private fun ColumnScope.Tried(run: ContestRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val good = run.line?.end == LineEnd.LANDED || run.stalk?.end == StalkEnd.SHOT || run.stalk?.end == StalkEnd.WATCHED
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.tiny)) {
        Label(
            when { run.line != null -> when (run.line.end) { LineEnd.LANDED -> "It is on land"; LineEnd.SNAPPED -> "The line snapped"; else -> "The hook slipped out" }; run.stalk?.end == StalkEnd.SHOT -> "A hit"; run.stalk?.end == StalkEnd.WATCHED -> "It never saw you"; run.stalk?.end == StalkEnd.FLED -> "It is gone"; else -> "The light is gone" },
            style = Type.title, colour = if (good) c.party else c.special,
        )
        Label(if (run.points.last() == 1) "1 point." else "${run.points.last()} points.", style = Type.strong)
    }
    Action("The next one", controller.arena::next, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}

@Composable
private fun ColumnScope.Result(run: ContestRun, state: GameState, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val entry = state.hero?.contests?.get(run.discipline.id)?.takeIf { it.day == run.meeting.day }
    val rank = entry?.rank ?: 5
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.wide), Alignment.CenterVertically) {
        if (rank <= 3) Picture("ribbon", null, Modifier.size(72.dp), ribbon(rank))
        Column(Modifier.weight(1f)) {
            Label(place(rank), style = Type.title, colour = if (rank <= 3) c.party else c.text)
            Label("${if (rank == 5) "" else "In the village, with "}${run.sum} points." + if (run.points.size > 1) " " + run.points.joinToString(" + ") + "." else run.ended?.let { " ${it.good} of ${it.good + it.bad} were right." } ?: "")
        }
    }
    run.news.orEmpty().forEach { Happened(it.line(world.content)) }
    Table(controller.arena.table(run.discipline, run.meeting.day, run.sum, state), state, world.content)
    val mistakes = run.ended?.mistakes.orEmpty()
    if (mistakes.isNotEmpty()) { Heading("Look at these once more"); Panel { mistakes.forEachIndexed { i, m -> if (i > 0) Divide(); Label(m.tell.orEmpty()) } } }
    if (state.circle.friends.isNotEmpty()) Label("Your friends see your points and you see theirs. They cost nobody a prize.", style = Type.small, colour = c.quiet)
    Action("Done", controller::back, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}

// ---- Duels

private class DuelText(val label: String, val icon: Icon, val short: String, val told: String, val beats: String)

private fun Choice.duel(): DuelText = when (this) {
    Choice.ATTACK -> DuelText("Cut", Icon.ATTACK, "Stops a heavy blow", "cut", "a cut")
    Choice.BREAK -> DuelText("Heavy blow", Icon.BREAK, "Goes through a guard", "struck hard", "a heavy blow")
    Choice.GUARD -> DuelText("Guard", Icon.GUARD, "Answers a cut", "guarded", "a guard")
    Choice.POTION -> DuelText("Breathe", Icon.WIND, "Some health, 2 focus", "took a deep breath", "a deep breath")
    else -> DuelText("Word", Icon.TALK, "Always hits, ${Duel.WORD_COST} focus", "struck with a word", "a word")
}

@Composable
fun DuelsScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Duels", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val content = controller.world.content
    Problem(state)
    Sides(
        wide,
        left = {
            Label("Two wooden swords, the same for both. Before every round each of you says in Japanese what you are about to do well. Whoever can read it knows what is coming.", colour = c.quiet)
            Panel {
                Label("Three moves, and each one beats another", style = Type.strong)
                Stances.VERBS.forEach { v ->
                    Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
                        IconMark(v.move.duel().icon, c.text)
                        Label(v.plain, Modifier.widthIn(min = 72.dp), Type.word, c.special)
                        Column(Modifier.weight(1f)) {
                            Label(v.move.duel().label + if (LocalSounds.current(v.plain)) ", ${Kana.romaji(v.plain)}" else "", style = Type.smallStrong)
                            Label("${v.move.duel().short}.", style = Type.small, colour = c.quiet)
                        }
                    }
                }
            }
        },
        right = {
            val all = controller.world.rivals(hero)
            Heading("Who takes you seriously")
            Column {
                all.forEachIndexed { i, (r, ready) ->
                    if (i > 0) Divide()
                    val being = content.beings.getValue(r.being)
                    val won = hero.duels[r.being] ?: 0
                    if (ready) Line({ Portrait(being) }, being.name, if (won > 0) "You have won $won ${if (won == 1) "time" else "times"}. ${r.text}" else r.text, if (won > 0) "Again" else "Duel") { controller.arena.duel(r) }
                    else Row(Modifier.fillMaxWidth().padding(vertical = Space.small), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
                        Portrait(being)
                        Column(Modifier.weight(1f)) { Label(being.name, style = Type.strong, colour = c.quiet); Mark(Icon.LOCK, "Win against ${content.beings.getValue(all[i - 1].first.being).name} first") }
                    }
                }
            }
            if (state.online) {
                val friends = state.circle.friends
                Heading("With friends")
                if (friends.isEmpty()) Label("A duel with a friend works from two devices at the same time.", colour = c.quiet)
                (hero.duels[FRIENDS] ?: 0).let { if (it > 0) Label("You have won $it ${if (it == 1) "duel" else "duels"} against friends.", style = Type.small, colour = c.quiet) }
                friends.sortedByDescending { it.awake }.forEach { f -> Action(if (state.busy) "Connecting" else "Duel with ${f.name}", { controller.duel(f) }, Modifier.fillMaxWidth(), icon = Icon.TWO, enabled = !state.busy, note = if (f.awake) "Playing now" else null) }
            }
        },
    )
}

@Composable
fun DuelScreen(state: GameState, controller: Controller, keys: Boolean) {
    val run = state.duel ?: return
    val hero = state.hero ?: return
    val c = LocalColours.current
    val content = controller.world.content
    val art = LocalArt.current
    val rival = run.rival?.let { content.beings.getValue(it.being) }
    val place = content.place(run.rival?.place ?: "square")
    val other = run.table?.members?.firstOrNull { it.seat != run.seat }?.fighter?.appearance
    val me = remember(art, hero.appearance) { art.figure(hero.appearance, content, "sword.wood", sword = true) }
    val them = remember(art, other) { other?.let { art.figure(it, content, "sword.wood", sword = true) } }
    val down = run.state.over && run.state.won(run.seat) == false
    // Where not everything fits, the words come first, the moves stay in place, and the rest can be scrolled to.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val tight = maxHeight / LocalDensity.current.fontScale < 700.dp && !run.waiting && !run.state.over
    val large = LocalDensity.current.fontScale >= 1.5f
    val stand: @Composable ColumnScope.() -> Unit = { Standing(run); run.rounds.lastOrNull()?.let { Told(it, run, controller.arena.stance(run, it.round, state.study)) } }
    Outside(
        if (run.waiting) "Duel" else run.name, controller::back, if (run.waiting) null else "Round ${minOf(run.state.round, Duel.ROUNDS)} of ${Duel.ROUNDS}", place, state,
        actors = { view ->
            val apart = minOf(view.visible / 2 - 80f, 150f)
            val won = run.state.over && run.state.won(run.seat) == true
            listOfNotNull(
                Actor("", view.centre - apart, 412f, 1.42f, lean = -16f, fog = if (down) 0.5f else 0f, figure = me),
                rival?.let { Actor(it.art, view.centre + apart, 408f, if (it.person) 1.42f else it.scale * 1.1f, contact = if (it.person) 0.5f else 0.8f, lean = if (it.person) 14f else 0f, flip = it.person, fog = if (won) 0.5f else 0f) }
                    ?: them?.let { Actor("", view.centre + apart, 412f, 1.42f, lean = 16f, flip = true, fog = if (won) 0.5f else 0f, figure = it) },
            )
        },
        side = if (run.waiting || tight) null else stand,
        foot = if (tight && !large) ({ Moves(run, controller, keys, notes = false) }) else null,
    ) {
        when (run.table?.trouble) {
            Trouble.GONE -> Mark(Icon.AWAY, "This duel no longer exists on the server.", colour = c.error)
            Trouble.DISAGREEMENT -> Mark(Icon.AWAY, "The two devices disagree. Please report it.", colour = c.error)
            Trouble.RECONNECTING -> Mark(Icon.AWAY, "No connection. Your choice is saved.", colour = c.warning)
            else -> if (!run.state.over && run.table?.members?.any { it.seat != run.seat && it.idleSeconds >= 12 } == true) Mark(Icon.AWAY, "${run.name} is away. Whoever is missing for too long only guards.", colour = c.warning)
        }
        when {
            run.waiting -> {
                Label("Waiting for your friend", style = Type.heading)
                Label("Their game shows that you are here. It begins as soon as they come.", colour = c.quiet)
                Action("Stop waiting", controller::leaveDuel, Modifier.fillMaxWidth())
            }
            run.state.over -> Finished(run, controller, keys)
            else -> { Turn(run, controller.arena.stance(run, study = state.study)); if (!tight || large) Moves(run, controller, keys, notes = !large); if (tight) stand() }
        }
    }
    }
}

/** Both of them, with health and focus. */
@Composable
private fun Standing(run: DuelRun) {
    val c = LocalColours.current
    listOf(run.seat, 1 - run.seat).forEach { seat ->
        val d = run.state.duelists[seat]
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(if (seat == run.seat) "You" else run.name, Modifier.weight(1f), Type.smallStrong)
                Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "Focus ${d.focus} of ${Duel.FOCUS}" }, Arrangement.spacedBy(Space.tiny), Alignment.CenterVertically) {
                    Label("Focus", Modifier.padding(end = Space.tiny), Type.small, c.quiet)
                    repeat(Duel.FOCUS) { i -> Box(Modifier.size(12.dp).clip(CircleShape).background(if (i < d.focus) c.special else c.background).border(1.5.dp, if (i < d.focus) c.special else c.line, CircleShape)) }
                }
            }
            Meter("Health", d.hp, d.maxHp, if (seat == run.seat) c.party else c.enemy)
        }
    }
}

/** What both did in the last round, and what the words before it meant. */
@Composable
private fun Told(round: DuelRound, run: DuelRun, said: Stance) {
    val mine = round.sides[run.seat]
    val theirs = round.sides[1 - run.seat]
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(2.dp)) {
        Happened(LogLine(mine.move.duel().icon, "You ${mine.move.duel().told}" + if (mine.move == mine.lean) ", as you had said" else "", if (mine.dealt > 0) "${mine.dealt}" else if (mine.healed > 0) "+${mine.healed}" else null, if (mine.dealt > 0) Tone.SPECIAL else if (mine.healed > 0) Tone.GOOD else Tone.PLAIN, 3))
        Happened(LogLine(theirs.move.duel().icon, "${run.name} ${theirs.move.duel().told}" + if (theirs.move == theirs.lean) ", as announced" else "", if (theirs.dealt > 0) "\u2212${theirs.dealt}" else if (theirs.healed > 0) "+${theirs.healed}" else null, if (theirs.dealt > 0) Tone.HURT else Tone.PLAIN, 3))
        Happened(LogLine(Icon.TALK, "${said.text}  ${said.meaning}", tone = Tone.SPECIAL))
    }
}

@Composable
private fun Turn(run: DuelRun, said: Stance) {
    val c = LocalColours.current
    val lean = run.state.duelists[run.seat].lean
    Panel(special = true) {
        Label("${run.name} says", style = Type.small, colour = c.quiet)
        Phrase(said.text, if (said.text.length <= 5) Type.bigWord else Type.board, c.special)
        if (LocalSounds.current(said.text)) Label(Kana.romaji(said.text), colour = c.quiet)
    }
    Mark(lean.duel().icon, "You say ${Stances.VERBS.first { it.move == lean }.plain} yourself. ${lean.duel().beats.replaceFirstChar { it.uppercase() }} is half as strong again this round.", colour = c.text)
}

@Composable
private fun Moves(run: DuelRun, controller: Controller, keys: Boolean, notes: Boolean) {
    val c = LocalColours.current
    val lean = run.state.duelists[run.seat].lean
    val can = Duel.choices(run.state, run.seat)
    @Composable fun one(move: Choice, modifier: Modifier, main: Boolean) = move.duel().let { t ->
        val picked = run.moved == move
        Action(
            t.label, { controller.strikeDuel(move) }, modifier, if (main) Emphasis.MAIN else Emphasis.NORMAL, enabled = move in can && (run.moved == null || picked), chosen = picked, icon = if (move == lean) Icon.STAR else t.icon, tall = main, note = t.short.takeIf { notes },
            key = if (keys) "${Duel.MOVES.indexOf(move) + 1}" else null,
        )
    }
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) { Duel.LEANS.forEach { one(it, Modifier.weight(1f).fillMaxHeight(), true) } }
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) { listOf(Choice.POTION, Choice.WORD).forEach { one(it, Modifier.weight(1f).fillMaxHeight(), false) } }
    if (run.table != null) run.table.autoGuardIn?.let { s -> if (run.moved == null) Mark(Icon.AWAY, "You guard by yourself in $s s", colour = c.warning) else Mark(Icon.AWAY, "${run.name} guards in $s s") }
        ?: if (run.moved != null) Label("Waiting for ${run.name}.", style = Type.small, colour = c.quiet) else Unit
}

@Composable
private fun ColumnScope.Finished(run: DuelRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val won = run.state.won(run.seat)
    Label(when (won) { true -> "You have won"; false -> "${run.name} has won"; null -> "Nobody has won" }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.title, when (won) { true -> c.party; false -> c.special; null -> c.text })
    run.rival?.let { r -> if (won != null) Label("\u201C${if (won) r.won else r.lost}\u201D") else Label("Both of you lower the sword at the same time.") }
    run.news.forEach { Happened(it.line(controller.world.content)) }
    if (run.table != null) Label("Result ${run.state.checksum().take(4).uppercase()}, the same for both of you.", style = Type.small, colour = c.quiet)
    if (run.rival != null) Action("Once more", { controller.arena.duel(run.rival) }, Modifier.fillMaxWidth(), if (won == true) Emphasis.NORMAL else Emphasis.MAIN, icon = Icon.AGAIN, key = if (keys) "1" else null)
    Action("Done", controller::leaveDuel, Modifier.fillMaxWidth(), if (run.rival == null || won == true) Emphasis.MAIN else Emphasis.NORMAL, key = if (keys) "Enter" else null)
}

// ---- Milestones

/** A name with three stars, as many of them filled as there are goals behind it. */
@Composable
internal fun FeatLine(name: String, note: String, reached: Int, goals: Int = 3) = Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small), Alignment.CenterVertically) {
    val c = LocalColours.current
    Column(Modifier.weight(1f)) { Label(name, style = Type.smallStrong); Label(note, style = Type.small, colour = c.quiet) }
    repeat(goals) { i -> if (i < reached) Picture("ribbon", null, Modifier.size(28.dp), listOf("bronze", "silver", null)[minOf(i, 2)]) else IconMark(Icon.STAR, c.line, size = 24.dp) }
}

@Composable
fun FeatsScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Milestones", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    var all by rememberSaveable { mutableStateOf(false) }
    val feats = controller.world.feats(hero)
    Label("${feats.sumOf { it.reached }} of ${feats.sumOf { it.feat.goals.size }} reached. They bring nothing but the knowledge of having done it, and your friends can see them on your page.", colour = c.quiet)
    // What is close comes first, what has not begun can wait below.
    val (open, rest) = feats.partition { it.value > 0 }
    Columns(open.sortedByDescending { f -> f.next?.let { f.value * 100 / it } ?: -1 }, wide) { f ->
        Panel {
            FeatLine(f.feat.name, f.feat.text, f.reached, f.feat.goals.size)
            f.next?.let { Meter("So far", f.value, it, c.special) } ?: Mark(Icon.CHECK, "All of it: ${f.value}", colour = c.party)
        }
    }
    if (rest.isNotEmpty()) {
        if (all) rest.forEach { FeatLine(it.feat.name, "${it.feat.text} First goal: ${it.feat.goals.first()}", 0, it.feat.goals.size) }
        else Action("Show ${rest.size} that have not begun", { all = true }, Modifier.fillMaxWidth())
    }
}
