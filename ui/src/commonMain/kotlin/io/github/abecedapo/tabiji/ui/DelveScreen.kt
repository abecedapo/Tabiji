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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.DelveRun
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.learn.Kana
import io.github.abecedapo.tabiji.rules.Chamber
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.DelveEnd
import io.github.abecedapo.tabiji.rules.DelveEvent
import io.github.abecedapo.tabiji.rules.DelveTurn
import io.github.abecedapo.tabiji.rules.Delver
import io.github.abecedapo.tabiji.rules.Door
import io.github.abecedapo.tabiji.rules.Lock
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.rules.Stone
import io.github.abecedapo.tabiji.rules.Trap
import io.github.abecedapo.tabiji.rules.Twist
import io.github.abecedapo.tabiji.session.Trouble
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Depths
import io.github.abecedapo.tabiji.world.Word

/*
 * The ways below: the old mine and the sunken halls. In a fight the ordinary fight screen takes over, everything else happens here:
 * doors, a lock that is opened by reading, traps, chests, ore and a camp.
 */

private const val PEOPLE = 1.42f

/** What a run is called: the short way, the long one, or the long one with a number of extra rules. */
fun runName(id: String, content: Content): String = content.cave(id).let { when { id == it.short -> it.shortName; Delve.depth(id) == 0 -> it.longName; else -> "Depth ${Delve.depth(id)}" } }

@Composable
fun DelveScreen(state: GameState, controller: Controller, keys: Boolean, fight: FightActions) {
    val run = state.delve ?: return
    val content = controller.world.content
    if (!run.state.over && run.leaving) return Leaving(run, controller)
    if (!run.entered) return Rules(run, controller, keys)
    state.fightView(content)?.let { return FightScreen(it, fight) }
    val s = run.state
    val cave = content.cave(run.id)
    val place = content.place(cave.place)
    val art = LocalArt.current
    val looks = run.looks(state.hero)
    val figures = remember(art, looks) { looks.toSortedMap().values.map { art.figure(it, content) } }
    val names = run.table?.members?.associate { it.seat to it.name }.orEmpty()
    val here = s.here?.chamber
    Outside(
        cave.name, controller::leaveDelve, if (s.over) null else "Chamber ${s.at + 1} of ${s.route.length}", place, state,
        scene = if (s.over) place.scene else if (here == Chamber.CAMP) cave.camp else cave.scene,
        actors = { view ->
            val left = view.centre - minOf(view.visible / 2 - 70f, 210f)
            figures.mapIndexed { i, f -> Actor("", left + (if (figures.size > 2) 70f else 92f) * i, if (figures.size > 2 && i % 2 == 1) 384f else 412f, PEOPLE, lean = -16f, figure = f) } + (if (s.over) emptyList() else things(cave, s.here, s.doors)).map { a -> a.copy(x = view.centre + minOf(view.visible / 2 - 96f, 170f) + a.x * if (view.visible > 640f) 1.35f else 1f) }
        },
        side = if (s.over) null else ({
            Links(run)
            run.turns.lastOrNull()?.let { Happenings(it, run, names, content) }
            Crew(run, names)
            if (s.twists.isNotEmpty()) Label("Rules of this way: " + s.twists.joinToString(", ") { it.title.lowercase() } + ".", style = Type.small, colour = LocalColours.current.quiet)
        }),
    ) {
        when {
            s.over -> { run.turns.lastOrNull()?.let { Happenings(it, run, names, content) }; Out(state, run, controller, keys) }
            s.doors.isNotEmpty() -> Doors(run, names, controller, keys)
            here == Chamber.LOCK -> LockRoom(run, s.lock!!, names, controller, keys)
            here == Chamber.TRAP -> TrapRoom(run, controller, keys)
            here == Chamber.HOARD -> Hoard(run, controller, keys)
            here == Chamber.VEIN -> VeinRoom(run, names, controller, keys)
            here == Chamber.CAMP -> Camp(run, names, controller, keys)
        }
    }
}

/** How the friend and the connection are doing. */
@Composable
private fun Links(run: DelveRun) {
    val s = run.state
    run.table?.let { t ->
            val away = t.members.filter { it.seat != run.seat && it.idleSeconds >= 12 }.map { it.name }
            when {
                t.trouble == Trouble.GONE -> Mark(Icon.AWAY, "This way no longer exists on the server.", colour = LocalColours.current.error)
                t.trouble == Trouble.DISAGREEMENT -> Mark(Icon.AWAY, "The two devices disagree. Please report it.", colour = LocalColours.current.error)
                t.trouble == Trouble.RECONNECTING -> Mark(Icon.AWAY, "No connection. Your choice is saved.", colour = LocalColours.current.warning)
                !s.over && t.autoGuardIn != null && run.seat in t.waitingFor -> Mark(Icon.AWAY, "In ${t.autoGuardIn} s you take the careful way by yourself.", colour = LocalColours.current.warning)
                !s.over && away.isNotEmpty() -> Mark(Icon.AWAY, "${away.joinToString(" and ")} ${if (away.size == 1) "is away and takes" else "are away and take"} the careful way for now.", colour = LocalColours.current.warning)
            }
        }
}

/** What stands in a chamber, around the place where an enemy would stand. */
private fun things(cave: Depths, here: Door?, doors: List<Door>): List<Actor> = when (here?.chamber) {
    null -> if (doors.size == 1) listOf(Actor(cave.door, 0f, 404f, 1.15f, contact = 0.6f)) else listOf(Actor(cave.door, -84f, 398f, 0.92f, contact = 0.6f), Actor(cave.door, 62f, 404f, 1.0f, contact = 0.6f))
    Chamber.LOCK -> listOf(Actor(cave.lock, 0f, 404f, 1.6f, contact = 0.8f))
    Chamber.TRAP -> listOf(Actor(cave.rubble, 58f, 400f, 1.4f, contact = 0.7f), Actor("rock-b", -46f, 412f, 1.2f, variant = "slate", contact = 0.9f))
    Chamber.HOARD -> listOf(Actor("chest", 40f, 402f, 1.35f, contact = 0.9f), Actor("crate", -60f, 412f, 0.85f, contact = 0.9f))
    Chamber.VEIN -> listOf(Actor("rock-b", 30f, 404f, 2.1f, variant = "slate", contact = 0.9f), Actor(cave.ore, -74f, 414f, 0.8f, contact = 0.9f))
    else -> emptyList()
}

private val DelveRun.all: String get() = if (state.party.size > 2) "all" else "both"

// ---- Before, and on the way out

@Composable
private fun Rules(run: DelveRun, controller: Controller, keys: Boolean) = Page(runName(run.id, controller.world.content), controller::leaveDelve) {
    Label("This way has its own rules today", style = Type.title)
    run.state.twists.forEach { t -> Panel { Mark(icon(t), t.title, colour = LocalColours.current.special, style = Type.strong); Label(t.text) } }
    if (run.state.depth > 0) Label("Everything below is ${9 * run.state.depth} % stronger, and the chests hold more.", colour = LocalColours.current.quiet)
    Action("Go in", controller::enterDelve, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.CAVE, key = if (keys) "Enter" else null)
}

private fun icon(t: Twist) = when (t) { Twist.HARDY -> Icon.CLAW; Twist.THIRST -> Icon.POTION; Twist.COLD -> Icon.FIRE; Twist.LOOSE -> Icon.STONE; Twist.DARK -> Icon.LAMP }

@Composable
private fun Leaving(run: DelveRun, controller: Controller) = Page("Turn back?", controller::stayInDelve) {
    val friend = run.table?.members?.filter { it.seat != run.seat }?.map { it.name }?.takeIf { it.isNotEmpty() }?.joinToString(" and ")
    val many = (run.table?.members?.size ?: 0) > 2
    Label(
        when {
            friend != null -> "$friend ${if (many) "go" else "goes"} on without you, and you take the careful way in the meantime. As long as ${if (many) "they are" else "$friend is"} down there, you can come back. You are paid when the way is over."
            run.state.fight != null -> "In the middle of a fight you can only run. Half of what you found stays below."
            else -> "You keep everything you found. The way begins again next time."
        },
    )
    if (friend == null) Bag(run)
    Action("Stay", controller::stayInDelve, Modifier.fillMaxWidth(), Emphasis.MAIN)
    Action(if (friend == null && run.state.fight != null) "Run" else "Turn back", controller::leaveDelve, Modifier.fillMaxWidth(), icon = Icon.ABOVE)
}

// ---- Who is here and what they carry

/** One of a kind of find, for example: a piece of ore. */
private fun piece(cave: Depths, loot: Loot): String = "a piece of ${cave.finds.getValue(loot).first().lowercase()}"

/** Everyone with their health and remedies, because both have to last for the whole way. */
@Composable
private fun Crew(run: DelveRun, names: Map<Int, String>) {
    val c = LocalColours.current
    val looks = run.looks(null)
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        run.state.party.sortedByDescending { it.seat == run.seat }.forEach { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalAlignment = Alignment.CenterVertically) {
                if (run.table != null) looks[p.seat]?.let { Portrait(it, size = 40.dp, me = p.seat == run.seat) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    if (run.table != null) Label(if (p.seat == run.seat) "You" else names[p.seat] ?: "Friend", style = Type.smallStrong)
                    Meter("Health", p.hp, p.loadout.health, if (p.hp * 3 <= p.loadout.health) c.enemy else c.party)
                }
                Mark(Icon.POTION, "${p.potions}", Modifier.semantics(mergeDescendants = true) { contentDescription = "${p.potions} remedies" }, colour = c.text)
            }
        }
    }
    Bag(run)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bag(run: DelveRun) {
    val c = LocalColours.current
    val cave = LocalContent.current.cave(run.id)
    val mine = run.state.loot.filter { it.seat == run.seat }.groupingBy { it.loot }.eachCount()
    if (mine.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Loot.entries.filter { it in mine }.forEach { l ->
            Row(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.tiny), Alignment.CenterVertically) {
                val look = cave.finds.getValue(l)
                Picture(look[1], null, Modifier.size(32.dp).clip(Shapes.field).background(c.field).border(1.5.dp, c.line, Shapes.field).padding(4.dp), look.getOrNull(2))
                Label("${look[0]} ${mine[l]}", style = Type.small)
            }
        }
    }
}

// ---- What the last turn brought

@Composable
private fun ColumnScope.Happenings(turn: DelveTurn, run: DelveRun, names: Map<Int, String>, content: Content) {
    val c = LocalColours.current
    val lines = buildList {
        fun me(seat: Int) = seat == run.seat
        fun who(seat: Int) = if (me(seat)) "You" else names[seat] ?: "Your friend"
        turn.fight?.state?.takeIf { it.over }?.let { f ->
            val foe = content.enemies.getValue(f.breed.id)
            add(LogLine(if (f.outcome == Outcome.WON) Icon.CHECK else Icon.FALLEN, if (f.outcome == Outcome.WON) foe.won else if (f.outcome == Outcome.LOST) "${foe.name} won." else "It lost interest and left, and took its treasure along.", tone = if (f.outcome == Outcome.WON) Tone.GOOD else Tone.PLAIN, weight = 3))
        }
        turn.events.forEach { e ->
            when (e) {
                is DelveEvent.Opened -> turn.before.lock?.let { l ->
                    add(LogLine(if (e.good) Icon.CHECK else Icon.AGAIN, if (e.good) "The right stone. The door swings open without a sound." else "The wrong stone. The door opens, and what lay behind it is crushed.", tone = if (e.good) Tone.GOOD else Tone.HURT, weight = 3))
                    add(LogLine(Icon.TALK, "${l.clue}  ${l.meaning}", tone = Tone.SPECIAL))
                }
                is DelveEvent.Passed -> {
                    val trap = turn.before.here?.what?.let(content.traps::get)
                    if (me(e.seat) && trap != null) add(LogLine(if (e.good) Icon.CHECK else Icon.CLAW, if (e.good) trap.good else trap.bad, tone = if (e.good) Tone.GOOD else Tone.HURT, weight = 3))
                    else add(LogLine(if (e.good) Icon.CHECK else Icon.CLAW, "${who(e.seat)} ${if (e.good) "came through well" else "took the wrong way"}"))
                }
                is DelveEvent.Took -> Unit
                is DelveEvent.Hurt -> add(LogLine(Icon.CLAW, if (turn.before.here?.chamber == Chamber.HOARD) "The chest had teeth. It bit ${if (me(e.seat)) "you" else who(e.seat)}" else if (turn.before.here?.chamber == Chamber.VEIN) "The rock came down on ${if (me(e.seat)) "you" else who(e.seat)}" else if (me(e.seat)) "That hurt" else "${who(e.seat)} got hurt", "\u2212${e.amount}", Tone.HURT, 3))
                is DelveEvent.Rested -> add(LogLine(Icon.HEART, "${who(e.seat)} rested", "+${e.amount}", Tone.GOOD))
                is DelveEvent.Sharpened -> add(LogLine(Icon.HAMMER, "${who(e.seat)} sharpened ${if (me(e.seat)) "your" else "a"} blade", "+15 %", Tone.GOOD))
                is DelveEvent.Stood -> add(LogLine(Icon.HERO, "${who(e.seat)} ${if (me(e.seat)) "get" else "gets"} up again", tone = Tone.SPECIAL, weight = 3))
                is DelveEvent.Entered, is DelveEvent.Ended -> Unit
            }
        }
    }
    val found = turn.events.filterIsInstance<DelveEvent.Took>().filter { it.seat == run.seat }.groupingBy { it.loot }.eachCount().map { (l, n) -> LogLine(Icon.BAG, content.cave(run.id).finds.getValue(l).first(), "+$n", Tone.GOOD) }
    if (lines.isEmpty() && found.isEmpty()) return
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Space.tiny)) { (lines + found).forEach { Happened(it) } }
    if (!run.state.over) Divide()
}

// ---- The chambers

/** Several ways to choose from, one below the other. The chosen one stays marked while a friend still thinks. */
@Composable
private fun Ways(run: DelveRun, controller: Controller, keys: Boolean, ways: List<Way>) = ways.forEach { w ->
    val key = "${w.move}"
    Action(
        w.text, { controller.delve(key) }, Modifier.fillMaxWidth().heightIn(min = Sizes.main), if (w.main) Emphasis.MAIN else Emphasis.NORMAL, enabled = w.open && (run.moved == null || run.moved == key), chosen = run.moved == key,
        icon = w.icon, note = w.note, key = if (keys) "${w.move + 1}" else null,
    )
}

private class Way(val move: Int, val text: String, val icon: Icon? = null, val note: String? = null, val main: Boolean = false, val open: Boolean = true)

@Composable
private fun ColumnScope.Waits(run: DelveRun, names: Map<Int, String>) {
    val left = run.table?.waitingFor?.filter { it != run.seat }.orEmpty()
    if (run.moved != null && left.isNotEmpty()) Label("Waiting for ${left.joinToString(" and ") { names[it] ?: "your friend" }}.", colour = LocalColours.current.quiet)
}

@Composable
private fun ColumnScope.Doors(run: DelveRun, names: Map<Int, String>, controller: Controller, keys: Boolean) {
    val s = run.state
    val content = controller.world.content
    val cave = content.cave(run.id)
    val ore = "some " + cave.finds.getValue(Loot.ORE).first().lowercase()
    Label(if (s.doors.size > 1) "Two ways lead on" else "One way leads on", style = Type.heading)
    if (run.table != null && s.doors.size > 1) Label(if (s.leader == run.seat) "If you want different doors, yours counts this time." else "If you want different doors, the one that ${names[s.leader]} wants counts this time.", style = Type.small, colour = LocalColours.current.quiet)
    Ways(
        run, controller, keys,
        s.doors.mapIndexed { i, d ->
            when (d.chamber) {
                Chamber.FIGHT -> Way(i, "Something moves", Icon.ATTACK, "${content.enemies.getValue(d.what).name}, on top of a small heap: ${ore}")
                Chamber.LOCK -> Way(i, "A stone door", Icon.LOCK, "Whoever can read it finds a chest behind it")
                Chamber.TRAP -> Way(i, content.traps.getValue(d.what).name, Icon.EYE, "Look closely before you walk. On the other side there is ${ore}")
                Chamber.HOARD -> Way(i, "An old store", Icon.BAG, "Two chests, and one of them may bite")
                Chamber.VEIN -> Way(i, cave.dig[0], Icon.PICK, "Dig for as long as you dare")
                Chamber.CAMP, Chamber.BOSS -> Way(i, "On")
            }.let { Way(it.move, it.text, it.icon, it.note, main = true) }
        } + Way(Delve.LEAVE, "Turn back", Icon.ABOVE, if (run.table == null) "With everything you found" else "Only if ${run.all} of you want it"),
    )
    Waits(run, names)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.LockRoom(run: DelveRun, lock: Lock, names: Map<Int, String>, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val reads = run.table == null || lock.reader == run.seat
    val opens = run.table == null || lock.hands == run.seat
    val lessons = controller.desk.teacher.lessons
    Label("A stone door with three keys", style = Type.heading)
    if (reads) Panel(special = true) {
        Label("Above it, somebody carved:", style = Type.small, colour = c.quiet)
        Phrase(lock.clue, Type.board, c.special)
        if (LocalSounds.current(lock.clue)) Label(Kana.romaji(lock.clue), colour = c.quiet)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            lock.words.forEach { w -> lessons.words[w]?.let { WordChip(Word(w, w, Kana.romaji(w), it.meaning)) } }
        }
        if (!opens) Mark(Icon.EYE, "Only you see it. ${names[lock.hands] ?: "Your friend"} stands at the stones and needs to know which one.", colour = c.text)
    }
    if (opens) {
        if (!reads) Mark(Icon.TALK, "Ask ${names[lock.reader] ?: "your friend"} what is carved above the door.", colour = c.special, style = Type.strong)
        Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) { lock.stones.forEachIndexed { i, s -> StoneTile(s, i, run, controller, keys, Modifier.weight(1f).fillMaxHeight()) } }
        Label("Press the stone that is the key. A wrong one crushes the chest behind the door.", style = Type.small, colour = c.quiet)
    } else Label("${names[lock.hands] ?: "Your friend"} is looking at the stones.", colour = c.quiet)
}

/** A stone with its picture. The words below say the same, so nobody needs to see the colour. */
@Composable
private fun StoneTile(stone: Stone, i: Int, run: DelveRun, controller: Controller, keys: Boolean, modifier: Modifier) {
    val c = LocalColours.current
    val chosen = run.moved == "$i"
    val name = listOfNotNull(if (stone.large) "big" else null, stone.colour.takeIf { it != "grey" }, stone.thing).joinToString(" ")
    Column(
        modifier.clip(Shapes.button).background(if (chosen) c.primary else c.surface).border(if (chosen) 2.5.dp else 1.5.dp, if (chosen) c.primary else c.line, Shapes.button)
            .clickable(enabled = run.moved == null, role = Role.Button) { controller.delve("$i") }.semantics(mergeDescendants = true) { contentDescription = "Stone ${i + 1}: $name" }.padding(Space.small),
        Arrangement.spacedBy(Space.tiny), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(88.dp).clip(Shapes.field).background(Paint.stone).border(1.5.dp, Paint.ink, Shapes.field), Alignment.Center) {
            GlyphMark(Glyph.valueOf(stone.thing.uppercase()), Paint.of(stone.colour), if (stone.large) 80.dp else 50.dp)
        }
        Label(name.replaceFirstChar { it.uppercase() }, style = Type.smallStrong, colour = if (chosen) c.onPrimary else c.text, align = TextAlign.Center)
        if (keys) Label("${i + 1}", style = Type.small, colour = if (chosen) c.onPrimary else c.quiet)
    }
}

@Composable
private fun ColumnScope.TrapRoom(run: DelveRun, controller: Controller, keys: Boolean) {
    val trap = controller.world.content.traps.getValue(run.state.here!!.what)
    Label(trap.name, style = Type.heading)
    Label(trap.sign)
    Ways(run, controller, keys, trap.ways.mapIndexed { i, w -> Way(i, w, main = true) })
    if (run.table != null) Label("Each of you walks alone, so talk before you go.", style = Type.small, colour = LocalColours.current.quiet)
}

@Composable
private fun ColumnScope.Hoard(run: DelveRun, controller: Controller, keys: Boolean) {
    val cave = controller.world.content.cave(run.id)
    val gem = piece(cave, Loot.GEM)
    Label("An old store", style = Type.heading)
    Label("A small box, and a heavy chest with scratches around the lock. Two of five chests down here have teeth.")
    Ways(
        run, controller, keys,
        listOf(Way(0, "Take the small box", Icon.BAG, "Some ${cave.finds.getValue(Loot.ORE).first().lowercase()}, and no surprises"), Way(1, "Open the heavy chest", Icon.LOCK, "${gem.replaceFirstChar { it.uppercase() }} and more, or a bite that costs a fifth of your health"), Way(2, "Touch nothing", Icon.WALK)),
    )
}

@Composable
private fun ColumnScope.VeinRoom(run: DelveRun, names: Map<Int, String>, controller: Controller, keys: Boolean) {
    val s = run.state
    val c = LocalColours.current
    val risk = (8 + 16 * s.digs) * if (Twist.LOOSE in s.twists) 2 else 1
    val cave = controller.world.content.cave(run.id)
    Label(cave.dig[0], style = Type.heading)
    if (run.seat !in s.digging) return Label("You stepped back. ${names[s.digging.first()] ?: "Your friend"} still digs.", colour = c.quiet)
    Label(cave.dig[minOf(s.digs, 2) + 1])
    Label("The next blow brings the rock down in $risk of 100 cases. That costs 14 % of your health.", style = Type.small, colour = if (risk >= 40) c.enemy else c.quiet)
    Ways(run, controller, keys, listOf(Way(0, "Dig", Icon.PICK, piece(cave, if (s.digs >= 2) Loot.GEM else Loot.ORE).replaceFirstChar { it.uppercase() }, main = true), Way(1, "Stop here", Icon.WALK)))
    Waits(run, names)
}

@Composable
private fun ColumnScope.Camp(run: DelveRun, names: Map<Int, String>, controller: Controller, keys: Boolean) {
    val s = run.state
    val rest = if (Twist.COLD in s.twists) 20 else 40
    Label("A place to rest", style = Type.heading)
    Label(controller.world.content.cave(run.id).rest)
    Ways(
        run, controller, keys,
        listOfNotNull(
            Way(0, "Rest", Icon.HEART, "Gives back $rest % of your health", main = true), Way(1, "Sharpen your blade", Icon.HAMMER, "You hit 15 % harder from now on"),
            if (s.party.size > 1) Way(2, "Share your food", Icon.TWO, "Gives back ${rest / 2} % to everyone") else null,
            Way(Delve.LEAVE, "Turn back", Icon.ABOVE, if (run.table == null) "With everything you found" else "Only if ${run.all} of you want it"),
        ),
    )
    Waits(run, names)
}

// ---- The end

@Composable
private fun ColumnScope.Out(state: GameState, run: DelveRun, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val content = controller.world.content
    val end = run.state.end!!
    val cave = content.cave(run.id)
    Label(when (end) { DelveEnd.CLEARED -> "Through"; DelveEnd.LEFT -> "Back in the light"; DelveEnd.FELL -> "Carried out" }, style = Type.title, colour = if (end == DelveEnd.FELL) c.special else c.party)
    Label(
        when (end) {
            DelveEnd.CLEARED -> if (run.id == cave.short) cave.through else cave.cleared
            DelveEnd.LEFT -> "You turned back in time, with everything you found."
            DelveEnd.FELL -> cave.carried
        },
    )
    state.spoils.forEach { Happened(it.line(content)) }
    // Whoever fell should know what to do about it, and not only that it was too much.
    if (end == DelveEnd.FELL) run.me.loadout.let { l ->
        val tips = listOfNotNull(
            "You had no remedies with you. Every stall sells some, and Nao shows you what they are made of.".takeIf { l.potions == 0 },
            (if (cave.id == "mine") "Your armour lets a lot through. The bench at the mill and the forge make better one." else "Your armour lets a lot through. Old bronze from the sea floor makes the best one.").takeIf { l.defense < if (cave.id == "mine") 45 else 100 },
            (if (cave.id == "mine") "Your weapon is light for this. Iron or boarstone hits much harder." else "Your weapon is light for this. Work iron or horn in fine quality, and look for its trait.").takeIf { l.attack < if (cave.id == "mine") 30 else 52 },
            "Every enemy down here has a weakness. The book of creatures tells you after one win, and after three.",
            if ("brewing" in state.hero?.unlocked.orEmpty()) "A meal and a draught help until the first fight is over, and that is where they count." else "A meal from Fumi's kitchen lasts until the first fight, and that is where it counts.",
        ).take(2)
        Panel { Label("What helps", style = Type.smallStrong); tips.forEach { Mark(Icon.EYE, it, colour = c.text) } }
    }
    if (run.table != null) Label("Result ${run.state.checksum().take(4).uppercase()}, the same for ${run.all} of you.", style = Type.small, colour = c.quiet)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        Action("Back", controller::leaveFight, Modifier.weight(1f), if (run.table != null) Emphasis.MAIN else Emphasis.NORMAL, key = if (keys) "Enter" else null)
        if (run.table == null) Action("Once more", { controller.delveAlone(run.id) }, Modifier.weight(1f), Emphasis.MAIN)
    }
}
