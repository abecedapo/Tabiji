package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.Light
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.PlacePicture
import io.github.abecedapo.tabiji.art.PlaceView
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.Sheet
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.world.Being
import io.github.abecedapo.tabiji.world.DayPart
import io.github.abecedapo.tabiji.world.DARES
import io.github.abecedapo.tabiji.world.Depths
import io.github.abecedapo.tabiji.world.dared
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Place
import io.github.abecedapo.tabiji.world.Rarity
import io.github.abecedapo.tabiji.world.Station
import io.github.abecedapo.tabiji.world.Step
import io.github.abecedapo.tabiji.world.about
import io.github.abecedapo.tabiji.world.appearance
import io.github.abecedapo.tabiji.world.atHome
import io.github.abecedapo.tabiji.world.awaits
import io.github.abecedapo.tabiji.world.beds
import io.github.abecedapo.tabiji.world.beside
import io.github.abecedapo.tabiji.world.canBrew
import io.github.abecedapo.tabiji.world.canBuild
import io.github.abecedapo.tabiji.world.canCook
import io.github.abecedapo.tabiji.world.canFish
import io.github.abecedapo.tabiji.world.canGather
import io.github.abecedapo.tabiji.world.canOrder
import io.github.abecedapo.tabiji.world.canTrack
import io.github.abecedapo.tabiji.world.filled
import io.github.abecedapo.tabiji.world.growing
import io.github.abecedapo.tabiji.world.master
import io.github.abecedapo.tabiji.world.offers
import io.github.abecedapo.tabiji.world.orders
import io.github.abecedapo.tabiji.world.pick
import io.github.abecedapo.tabiji.world.rested
import io.github.abecedapo.tabiji.world.runs
import io.github.abecedapo.tabiji.world.shy
import io.github.abecedapo.tabiji.world.station
import io.github.abecedapo.tabiji.world.trailsLeft

val DayPart.light: Light
    get() = when (this) {
        DayPart.MORNING -> Light.MORNING
        DayPart.DAY -> Light.DAY
        DayPart.EVENING -> Light.EVENING
        DayPart.NIGHT -> Light.NIGHT
    }

private const val PEOPLE = 1.42f

/**
 * Every corner has one job: the name of the place on the left, the map and the current task on the right, below them who is
 * here and what can be done, and at the bottom where it goes on. Everything else is one tap away.
 */
@Composable
fun WorldScreen(state: GameState, controller: Controller, platform: Platform, wide: Boolean) {
    val hero = state.hero ?: return
    val place = controller.world.content.places[hero.place] ?: return
    val talking = state.talk != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val picture = if (wide) maxHeight * 0.42f else minOf(maxHeight * if (talking) 0.26f else 0.34f, maxWidth * 0.7f)
        val top: @Composable () -> Unit = {
            if (picture >= 90.dp) Box(Modifier.fillMaxWidth().height(picture)) {
                Stage(state, controller, place, Modifier.fillMaxSize())
                if (!talking) Corners(state, hero, place, controller, Modifier.align(Alignment.TopCenter), wide)
            } else if (!talking) Corners(state, hero, place, controller, Modifier, wide)
        }
        if (wide) Column {
            top()
            Column(Modifier.weight(1f).widthIn(max = 1080.dp).fillMaxWidth().align(Alignment.CenterHorizontally)) {
                Row(Modifier.weight(1f).padding(horizontal = Space.section), Arrangement.spacedBy(Space.section)) {
                    val column = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = Space.wide)
                    Column(column, Arrangement.spacedBy(Space.wide)) { if (talking) Spoken(state, controller) else { Urgent(state, hero, controller); People(state, hero, controller) } }
                    Column(column, Arrangement.spacedBy(Space.wide)) { if (talking) Replies(state, controller, platform.showsKeys) else Doings(state, hero, place, controller) }
                }
                if (!talking) Paths(hero, controller)
            }
        } else Column {
            top()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.page, vertical = Space.wide), Arrangement.spacedBy(Space.wide)) {
                if (talking) { Spoken(state, controller); Replies(state, controller, platform.showsKeys) }
                else { Urgent(state, hero, controller); People(state, hero, controller); Doings(state, hero, place, controller) }
            }
            if (!talking) Paths(hero, controller)
        }
        when (state.sheet.takeIf { !talking }) {
            Sheet.PLACE -> AboutPlace(state, hero, place, controller)
            Sheet.TASKS -> Tasks(state, hero, place, controller)
            Sheet.WAYS -> ClosedWays(hero, controller)
            null -> Unit
        }
    }
}

/** A field that lies on the picture. */
@Composable
private fun Modifier.plate(edge: Color = LocalColours.current.line) = clip(Shapes.field).background(LocalColours.current.surface).border(1.5.dp, edge, Shapes.field)

@Composable
private fun Corners(state: GameState, hero: Hero, place: Place, controller: Controller, modifier: Modifier, wide: Boolean) {
    val c = LocalColours.current
    val world = controller.world
    val steps = world.next(hero)
    Row(modifier.fillMaxWidth().padding(Space.normal), Arrangement.spacedBy(Space.normal, Alignment.End), Alignment.Top) {
        Column(
            Modifier.heightIn(min = Sizes.other).plate().clickable(role = Role.Button, onClickLabel = "About this place") { controller.sheet(Sheet.PLACE) }.padding(horizontal = Space.normal, vertical = Space.tiny),
            Arrangement.Center,
        ) {
            Label(place.name, style = Type.strong)
            place.word?.let { Label(world.content.words.getValue(it).kana, style = Type.smallStrong, colour = c.special) }
        }
        Box(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Space.small)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                if (hero.friend != null || state.friend.code != null || state.friendWaits(world) || state.circle.friends.isNotEmpty()) Box(Modifier.plate()) { FriendMark(state, controller) }
                Box(Modifier.plate()) { IconAction(Icon.MAP, "Map", { controller.open(Screen.MAP) }) }
            }
            steps.firstOrNull()?.let { step ->
                // One task, and only its first sentence. The sheet behind it says everything.
                val task = world.task(hero, step).substringBefore(". ")
                Row(
                    Modifier.widthIn(max = if (wide) 300.dp else 190.dp).heightIn(min = Sizes.other).plate(c.special)
                        .clickable(role = Role.Button, onClickLabel = "All tasks") { controller.sheet(Sheet.TASKS) }.padding(horizontal = Space.small, vertical = Space.tiny),
                    Arrangement.spacedBy(Space.small), Alignment.CenterVertically,
                ) {
                    IconMark(if (step.learned != null) Icon.LEARN else Icon.FLAG, c.special, size = Sizes.smallIcon)
                    Label(task, Modifier.weight(1f, fill = false), Type.smallStrong, maxLines = 3)
                    if (steps.size > 1) Label("+${steps.size - 1}", style = Type.small, colour = c.quiet)
                }
            }
        }
    }
}

// ---- What the corners open

@Composable
private fun BoxScope.AboutPlace(state: GameState, hero: Hero, place: Place, controller: Controller) = SheetPage(place.name, { controller.sheet(null) }) {
    val c = LocalColours.current
    val world = controller.world
    Row(horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
        Mark(Icon.MAP, place.region)
        Mark(Icon.AWAY, state.now.part.title)
    }
    Label(place.later?.takeIf { it.step in hero.doneSteps }?.text ?: place.text)
    place.word?.let { id -> WordRow(listOf(world.content.words.getValue(id))) { controller.learn(it.id) } }
    world.festival(state.now)?.let { f -> Mark(Icon.STAR, if (place.id == "school") f.text else "${f.name}, at the schoolhouse", colour = c.special) }
}

@Composable
private fun BoxScope.Tasks(state: GameState, hero: Hero, place: Place, controller: Controller) = SheetPage("What to do", { controller.sheet(null) }) {
    val c = LocalColours.current
    val world = controller.world
    world.next(hero).forEach { step ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
            IconMark(if (step.learned != null) Icon.LEARN else Icon.FLAG, c.special, size = 20.dp)
            Column(Modifier.weight(1f)) {
                Label(world.content.steps.getValue(step.id).first.title, style = Type.small, colour = c.quiet)
                Label(world.task(hero, step), style = Type.strong)
                if (step.place == place.id) Label("Here", style = Type.small, colour = c.quiet)
            }
        }
        if (step.learned != null) if (controller.waitingExam(state.study) != null) FinalExam(state, controller) else Action("Training fight", controller::practise, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.ATTACK, note = "Every fight teaches you more of it")
    }
    world.festival(state.now)?.let { f -> Mark(Icon.STAR, "${f.name}, at the schoolhouse", colour = c.special) }
    Action("Open the journal", { controller.open(Screen.JOURNAL) }, Modifier.fillMaxWidth(), icon = Icon.JOURNAL)
}

@Composable
private fun BoxScope.ClosedWays(hero: Hero, controller: Controller) = SheetPage("Not open yet", { controller.sheet(null) }) {
    controller.world.paths(hero).filter { !it.open }.forEach { Shut(it.place.name, it.place.closed ?: "Follow your tasks first") }
}

@Composable
private fun Stage(state: GameState, controller: Controller, place: Place, modifier: Modifier) {
    val hero = state.hero ?: return
    val art = LocalArt.current
    val content = controller.world.content
    // Somebody from the road stands here only as long as the talk lasts.
    val met = state.talk?.let { content.beings[it.being] }?.takeIf { it.road.isNotEmpty() }
    val beings = if (met != null) listOf(met) else controller.world.beings(hero, state.now).filter { it.x != null }
    val beside = controller.world.beside(hero)
    // Whoever stands at the edge of the picture is visited there while they talk.
    val with = state.talk?.let { content.beings[it.being] }?.x?.takeIf { it > place.middle + 210f }
    val stand = if (with != null) with - 190f else place.stand
    val shy = controller.world.shy(hero, state.now)?.takeIf { met == null && controller.world.awaits(hero, it, state.now) }
    val me = remember(art, hero.appearance) { art.figure(hero.appearance, content) }
    val friend = state.friend.letter?.friend?.takeIf { state.friendHere }
    val theirs = remember(art, friend?.appearance) { friend?.let { art.figure(it.appearance, content) } }
    val foe = controller.world.foe(hero)?.takeIf { it.step !in hero.doneSteps && met == null }
    val who = (beings.map { it.name } + listOfNotNull(foe?.name, friend?.name, beside?.second?.name)).joinToString(", ")
    PlacePicture(
        place.scene, "${place.name}, ${state.now.part.title.lowercase()}.${if (who.isEmpty()) "" else " Here: $who."}", modifier,
        // A little to the left when two stand there, so nobody is cut off on a phone.
        top = 40f, middle = (if (with != null) with - 60f else place.middle) - if (theirs != null) 40f else 0f, dim = LocalColours.current.dark, light = state.now.part.light,
        actors = {
            beings.filter { with == null || it.x!! < stand - 90f || it.x!! > stand + 90f }.map { b -> Actor(b.art, b.x ?: 0f, if (b.person) 402f else 396f, b.scale, contact = if (b.person) 0.5f else 0.8f, lean = if (b.person) -14f else 0f, flip = b.flip) } +
                listOfNotNull(foe?.let { Actor(it.art, it.x, 408f, 1.38f, contact = 0.86f, variant = it.variant) }) +
                listOfNotNull(theirs?.let { Actor("", stand - 116f, 382f, PEOPLE, lean = -16f, figure = it) }) +
                listOfNotNull(shy?.let { Actor(it.art, 850f, 398f, 1.0f, contact = 0.8f) }, beside?.let { (p, m) -> Actor(p.art, stand + 84f, 420f, 1.0f, contact = 0.8f, variant = m.coat) }) +
                Actor("", stand, 412f, PEOPLE, lean = -16f, figure = me)
        },
    ) { view -> beings.forEach { Spot(it, view) { controller.approach(it.id) } } }
}

/** People and things in the picture can be tapped. The list below says the same for everyone who cannot see it. */
@Composable
private fun BoxScope.Spot(being: Being, view: PlaceView, onClick: () -> Unit) {
    val height = (if (being.person) 124f else 90f) * being.scale
    val width = if (being.person) 90f * being.scale else 90f * being.scale
    Box(
        Modifier.offset(view.x((being.x ?: 0f) - width / 2), view.y(404f - height).coerceAtLeast(0.dp)).size((width * view.scale).dp, (height * view.scale).dp)
            .pointerInput(being.id) { detectTapGestures { onClick() } },
    )
}

/** What cannot wait: somebody calls, or a decision is open. */
@Composable
private fun Urgent(state: GameState, hero: Hero, controller: Controller) {
    state.friend.letter?.callsTo?.let { FriendCalls(state, controller) }
    if (state.canContinue && state.table == null) Action("Continue what you began together", controller::resume, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.TWO)
    controller.world.decision(hero)?.let { DecisionPanel(it, state, controller) }
}

/** Who and what is here. */
@Composable
private fun People(state: GameState, hero: Hero, controller: Controller) {
    val world = controller.world
    val jobs = remember(state.study, state.day, hero.days, hero.place) { controller.desk.errands(state).filter { it.place == hero.place } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        world.beings(hero, state.now).forEach { b -> Line({ Portrait(b) }, b.name, b.role, if (b.person) "Talk" else "Look") { controller.approach(b.id) } }
        jobs.forEach { job -> Line({ Portrait(world.content.beings.getValue(job.person)) }, job.title, "A small job, about two minutes", "Help out") { controller.desk.startErrand(job) } }
        world.shy(hero, state.now)?.let { p ->
            if (world.awaits(hero, p, state.now)) Line({ PetPicture(p, null) }, "Somebody is watching you", "${world.content.kindOf(p)}, ${world.content.words.getValue(p.word).kana}", "Wait", onClick = controller.home::approach)
            else Mark(Icon.PAW, "Somebody was here, and wants its peace now", Modifier.padding(vertical = Space.normal))
        }
    }
}

/** Something that can be done here again and again. */
private class Doing(val text: String, val icon: Icon, val note: String? = null, val enabled: Boolean = true, val onClick: () -> Unit)

/** What can be done here: what a task asks for first, and the everyday things as small fields below. */
@Composable
private fun Doings(state: GameState, hero: Hero, place: Place, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    if (world.atHome(hero)) {
        val ripe = world.beds(hero).count { it?.ready(state.now) == true }
        Action("Go inside", { controller.open(Screen.HOUSE) }, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.HOUSE, note = if (ripe > 0) "Something in the garden is ripe" else "Rooms, garden and chest")
    }
    if (place.museum && world.can(hero, "museum")) world.offers(hero).size.let { n ->
        Action("Walk through the rooms", { controller.open(Screen.MUSEUM) }, Modifier.fillMaxWidth(), if (n > 0) Emphasis.MAIN else Emphasis.NORMAL, icon = Icon.CASE, note = if (n == 0) null else if (n == 1) "You carry something that is missing here" else "You carry $n things that are missing here")
    }
    if (hero.pets.isNotEmpty() && (place.id == "grove" || world.atHome(hero))) Action("Your animals", { controller.open(Screen.PETS) }, Modifier.fillMaxWidth(), icon = Icon.PAW, note = if (place.id == "grove") "Hana gives lessons" else null)
    val fight: @Composable () -> Unit = {
        world.foe(hero)?.let { foe ->
            val first = foe.step !in hero.doneSteps
            Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                AloneOrTogether(
                    state, strong = first, one = if (first) "Face ${foe.called}" else "Practise with ${foe.called}", icon = Icon.ATTACK, onOne = controller::fightAlone, two = "Fight together", onTwo = controller::fightTogether,
                )
                CallFriends(foe.id, state, controller)
            }
        }
    }
    val signs: @Composable () -> Unit = {
        world.puzzle(hero)?.let { puzzle ->
            val reads = controller.canRead(puzzle)
            // Once it is solved, one line is enough.
            if (puzzle.step in hero.doneSteps) Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                AloneOrTogether(state, "Once more: ${puzzle.name.replaceFirstChar { it.lowercase() }}", Icon.EYE, controller::solveAlone, "Read together: ${puzzle.name.replaceFirstChar { it.lowercase() }}", controller::solveTogether, alone = reads, strong = false)
            } else Panel(special = true) {
                Label(puzzle.name, style = Type.strong)
                Label(puzzle.text, style = Type.small, colour = c.quiet)
                if (!reads && hero.friend == null) Action(if (puzzle.script in listOf("hiragana", "katakana")) "Learn the first signs in a fight" else "Learn such sentences in a fight", controller::practise, Modifier.fillMaxWidth(), Emphasis.MAIN, icon = Icon.LEARN)
                else AloneOrTogether(state, "Read the signs", Icon.BOAT, controller::solveAlone, "Solve it together", controller::solveTogether, alone = reads)
            }
        }
    }
    val catch: @Composable () -> Unit = {
        world.master(hero)?.let { master ->
            if (master.step in hero.doneSteps) Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                AloneOrTogether(state, "Once more: ${master.name.replaceFirstChar { it.lowercase() }}", Icon.HOOK, controller::haulAlone, "Hold the line together", controller::haulTogether, strong = false)
            } else Panel(special = true) {
                Label(master.name, style = Type.strong)
                Label(master.ready, style = Type.small, colour = c.quiet)
                AloneOrTogether(state, "Try the strong line", Icon.HOOK, controller::haulAlone, "Try it together", controller::haulTogether)
            }
        }
    }
    val runs = world.runs(hero)
    val cave = runs.firstOrNull()?.let(world.content::cave)
    val mine: @Composable () -> Unit = { if (cave != null) MinePanel(state, hero, cave, runs, controller) }
    val below = cave?.let { listOf(it.gallery, it.deep) }?.firstOrNull { it !in hero.doneSteps }
    // What a task asks for comes first.
    listOf(below to mine, world.foe(hero)?.step to fight, world.puzzle(hero)?.step to signs, world.master(hero)?.step to catch)
        .sortedByDescending { (step, _) -> step != null && step !in hero.doneSteps }.forEach { (_, block) -> block() }
    FinalExam(state, controller)
    val every = buildList {
        val teacher = controller.desk.teacher
        add(Doing("Training fight", Icon.ATTACK, teacher.due(state.study, state.day).size.let { if (it > 0) "$it to repeat" else teacher.today(state.study, state.day).next?.title?.let { l -> "Next: $l" } }, onClick = controller::practise))
        (0 until DARES).count { world.dared(hero, it, state.day) == null }.let { n -> add(Doing("Daily quests", Icon.STAR, if (n == 0) "All done today" else "$n open", onClick = { controller.open(Screen.DARES) })) }
        if (world.canFish(hero)) add(Doing("Fish", Icon.HOOK, onClick = controller.field::openFishing))
        if (world.canBuild(hero)) add(Doing(when (world.station(hero)) { Station.FORGE -> "Forge"; Station.ANVIL -> "Anvil"; else -> "Workbench" }, Icon.HAMMER, if (hero.work != null) "Not finished yet" else null, onClick = controller.field::openBench))
        if (world.canCook(hero)) add(Doing("Cook", Icon.POT, if (hero.pot != null) "Your pot waits" else null, onClick = controller.field::openKitchen))
        if (world.canBrew(hero)) add(Doing("Brew", Icon.POTION, if (hero.brew != null) "Your kettle waits" else null, onClick = controller.field::openKettle))
        if (place.veins.isNotEmpty() && world.can(hero, "mining")) add(Doing("Dig", Icon.PICK, if (world.pick(hero) == null) "You need a pick" else if (place.veins.none { world.rested(hero, it.id, state.now) }) "The dust settles" else null, onClick = controller.field::openVeins))
        if (world.canTrack(hero)) {
            val left = world.trailsLeft(hero, state.now)
            val here = world.about(hero, state.now.part).isNotEmpty()
            add(Doing("Follow a trail", Icon.PAW, if (left <= 0) "In ${quarterLeft(state)} min" else if (!here) "Nobody is about" else null, left > 0 && here, controller.field::openHunt))
        }
        if (world.canOrder(hero) && world.beings(hero, state.now).any { it.id == "mina" }) add(Doing("Mina's list", Icon.LIST, world.orders(state.now).count { !world.filled(hero, it, state.now) }.let { if (it == 0) "All done today" else "$it open" }) { controller.open(Screen.ORDERS) })
        // Whoever has learned to gather finds on a walk what a search brings as well.
        if (world.canGather(hero)) {
            val open = world.canSearch(hero, state.now) || world.growing(hero, state.now).isNotEmpty()
            add(Doing("Gather", Icon.LEAF, if (open) null else "Growing back", open, controller.field::openGathering))
        } else if (place.finds.isNotEmpty()) {
            val open = world.canSearch(hero, state.now)
            add(Doing("Search", Icon.SEARCH, if (open) null else "In ${60 - (state.now.millis / 60_000).mod(60L)} min", open, controller::search))
        }
    }
    if (every.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        every.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                pair.forEach { d -> Action(d.text, d.onClick, Modifier.weight(1f), enabled = d.enabled, icon = d.icon, note = d.note) }
                if (pair.size == 1 && every.size > 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/** Where it goes on, always at the bottom. The way to the current task carries its flag. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Paths(hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    val lead = remember(hero) { world.next(hero).firstNotNullOfOrNull { it.place }?.let { world.towards(hero, it) } }
    val (open, shut) = world.paths(hero).partition { it.open }
    Column {
        Divide()
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Space.page, vertical = Space.normal), Arrangement.spacedBy(Space.small, Alignment.CenterHorizontally), Arrangement.spacedBy(Space.small),
        ) {
            open.forEach { p -> Way(p.place.name, if (p.place.id == lead) Icon.FLAG else Icon.WALK, p.place.id == lead) { controller.travel(p.place.id) } }
            if (shut.isNotEmpty()) Way("${shut.size} closed", Icon.LOCK, false, c.quiet) { controller.sheet(Sheet.WAYS) }
        }
    }
}

@Composable
private fun Way(name: String, icon: Icon, lead: Boolean, ink: Color = LocalColours.current.text, onClick: () -> Unit) {
    val c = LocalColours.current
    Row(
        Modifier.heightIn(min = Sizes.other).clip(Shapes.button).background(c.surface).border(1.5.dp, if (lead) c.special else c.line, Shapes.button)
            .clickable(role = Role.Button, onClickLabel = if (lead) "Go there, for your task" else null, onClick = onClick).padding(horizontal = Space.normal),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        IconMark(icon, if (lead) c.special else c.quiet, size = Sizes.smallIcon)
        Label(name, style = Type.strong, colour = ink)
    }
}

/** The way into one of the places below: how deep, and with whom. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinePanel(state: GameState, hero: Hero, d: Depths, runs: List<String>, controller: Controller) {
    val c = LocalColours.current
    val been = hero.depthIn(d)
    // The deepest way that was finished, and the next one only when it is asked for.
    var chosen by rememberSaveable { mutableStateOf(runs.lastOrNull { Delve.depth(it) <= maxOf(0, been) } ?: runs.first()) }
    val run = chosen.takeIf { it in runs } ?: runs.first()
    val depth = Delve.depth(run)
    Panel(special = d.gallery !in hero.doneSteps || d.deep !in hero.doneSteps) {
        Label(d.name, style = Type.strong)
        Label("Several chambers, one after another. Your health and your remedies have to last for all of them, and you can turn back with everything you found.", style = Type.small, colour = c.quiet)
        if (runs.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            runs.forEach { id -> Pick(runName(id, controller.world.content), id == run, { chosen = id }) }
        }
        if (depth > 0) Label((if (depth == 1) "One rule makes the way harder" else "$depth rules make the way harder") + ", and you read ${if (depth == 1) "it" else "them"} before you go in. The chests hold more." + if (depth > been) " You have not been this deep yet." else "", style = Type.small, colour = c.quiet)
        AloneOrTogether(state, if (run == d.short) "Go into ${d.shortName.replaceFirstChar { it.lowercase() }}" else "Go down", Icon.CAVE, { controller.delveAlone(run) }, "Go down together", { controller.delveTogether(run) }, strong = d.deep !in hero.doneSteps)
        CallFriends(run, state, controller)
    }
}

/** A way that is not open. It says why. */
@Composable
private fun Shut(name: String, why: String) = Row(Modifier.fillMaxWidth().heightIn(min = Sizes.main), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
    val c = LocalColours.current
    IconMark(Icon.LOCK, c.quiet)
    Column(Modifier.weight(1f)) {
        Label(name, style = Type.strong, colour = c.quiet)
        Label(why, style = Type.small, colour = c.quiet)
    }
}

/** A person or thing with what happens on a tap. */
@Composable
fun Line(picture: @Composable () -> Unit, name: String, note: String, does: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalColours.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(Shapes.field).clickable(role = Role.Button, onClickLabel = does, onClick = onClick),
        Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f)) {
            Label(name, style = Type.strong)
            Label(note, style = Type.small, colour = c.quiet)
        }
        IconMark(Icon.NEXT, c.quiet, size = 20.dp)
    }
}

/** The friends, as soon as there are any. A dot says that something waits there. */
@Composable
private fun FriendMark(state: GameState, controller: Controller) = Box {
    val c = LocalColours.current
    val waiting = state.friendWaits(controller.world)
    IconAction(Icon.TWO, if (waiting) "Friends, something is waiting" else "Friends", { controller.open(Screen.FRIENDS) })
    if (waiting) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(10.dp).clip(CircleShape).background(c.special).border(1.5.dp, c.background, CircleShape))
}

/**
 * Everything can be done alone. Together is offered with a friend, and comes first only while they are playing.
 */
@Composable
private fun AloneOrTogether(state: GameState, one: String, icon: Icon, onOne: () -> Unit, two: String, onTwo: () -> Unit, alone: Boolean = true, /** A task leads here. */ strong: Boolean = true) {
    val here = state.friendAwake
    val single: @Composable () -> Unit = { if (alone) Action(one, onOne, Modifier.fillMaxWidth(), if (here || !strong) Emphasis.NORMAL else Emphasis.MAIN, icon = icon) }
    if (state.hero?.friend == null) return single()
    if (!here) single()
    Action(
        if (state.busy) "Connecting" else two, onTwo, Modifier.fillMaxWidth(), if (strong && (here || !alone)) Emphasis.MAIN else Emphasis.NORMAL, enabled = !state.busy, icon = Icon.TWO,
        note = if (here) null else "${state.hero.friend?.name} is not playing right now",
    )
    if (here) single()
    Problem(state)
}

/** A party of up to four. Only shown to somebody who has friends in the game. */
@Composable
private fun CallFriends(foe: String, state: GameState, controller: Controller) {
    if (state.circle.friends.none { !it.companion } && state.circle.friends.size < 2) return
    Action("Call your friends", { controller.circle.prepare(foe) }, Modifier.fillMaxWidth(), icon = Icon.TWO, note = "Up to four of you")
}

@Composable
fun FriendCalls(state: GameState, controller: Controller) {
    val friend = state.friend.letter?.friend ?: return
    val call = state.friend.letter.callsTo ?: return
    val content = controller.world.content
    val puzzle = content.puzzles[call]
    val master = content.masters[call]
    val mine = call.substringBefore('.') in Delve.ROUTES
    Panel(special = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
            Portrait(friend.appearance)
            Label("${friend.name} is waiting for you: ${puzzle?.second?.name ?: master?.second?.name?.replaceFirstChar { it.lowercase() } ?: content.foes[call]?.second?.called ?: "${content.cave(call).name.replaceFirstChar { it.lowercase() }}, ${runName(call, content).replaceFirstChar { it.lowercase() }}"}.", Modifier.weight(1f), Type.strong)
        }
        Action(if (state.busy) "Connecting" else if (puzzle != null) "Go and solve it together" else if (master != null) "Go and hold the line together" else if (mine) "Go down together" else "Go and fight together", controller::answerCall, Modifier.fillMaxWidth(), Emphasis.MAIN, enabled = !state.busy, icon = Icon.TWO)
        Problem(state)
    }
}

/** A choice that changes the story. A pair sees what the other one thinks and has to agree. */
@Composable
fun DecisionPanel(step: Step, state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val choice = step.choice ?: return
    val c = LocalColours.current
    val mine = hero.votes[step.id]?.option
    val theirs = state.friend.letter?.votes?.firstOrNull { it.step == step.id }?.option
    val friend = hero.friend?.name
    Panel(special = true) {
        Label(choice.question, style = Type.strong)
        if (friend != null) Label(
            when {
                mine == null && theirs == null -> "You decide this together with $friend."
                mine == null -> "$friend has chosen already. You both have to agree."
                theirs == null -> "Waiting for $friend. After half a day your choice counts."
                theirs != mine -> "You want different things. Talk about it, each of you can still change."
                else -> "You agree."
            },
            style = Type.small, colour = c.quiet,
        )
        choice.options.forEach { o ->
            Column(
                Modifier.fillMaxWidth().clip(Shapes.field).background(if (mine == o.id) c.primary else c.background).border(1.5.dp, if (mine == o.id) c.primary else c.line, Shapes.field)
                    .clickable(role = Role.Button) { controller.decide(step.id, o.id) }.padding(Space.normal),
                Arrangement.spacedBy(2.dp),
            ) {
                val ink = if (mine == o.id) c.onPrimary else c.text
                Label(o.text, style = Type.strong, colour = ink)
                Label(o.note, style = Type.small, colour = if (mine == o.id) ink else c.quiet)
                if (friend != null && theirs == o.id) Label("$friend chose this", style = Type.smallStrong, colour = if (mine == o.id) ink else c.special)
            }
        }
    }
}

// ---- Talking

@Composable
private fun Spoken(state: GameState, controller: Controller) {
    val hero = state.hero ?: return
    val at = state.talk ?: return
    val c = LocalColours.current
    val view = controller.world.view(hero, at, state.now)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.normal)) {
        Portrait(view.being, size = 52.dp)
        Column(Modifier.weight(1f)) {
            Label(view.being.name, style = Type.heading)
            Label(view.being.role, style = Type.small, colour = c.quiet)
        }
        IconAction(Icon.FALLEN, "Leave", controller::leaveTalk)
    }
    view.before?.let { Speech(it, style = Type.strong) }
    Speech(view.say)
    if (view.words.isNotEmpty()) {
        WordRow(view.words) { controller.learn(it.id) }
        if (hero.words.size < 4) Label("Tap a word to see what it means.", style = Type.small, colour = c.quiet)
    }
}

@Composable
private fun Replies(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val at = state.talk ?: return
    val view = controller.world.view(hero, at, state.now)
    val sounds = LocalSounds.current
    Column(Modifier.padding(top = Space.small), Arrangement.spacedBy(Space.small)) {
        view.replies.forEachIndexed { i, r ->
            Action(
                r.text ?: r.word?.takeIf { sounds(it.kana) }?.romaji.orEmpty(), { controller.answer(r.index) }, Modifier.fillMaxWidth(),
                word = r.word?.kana, key = if (keys) "${i + 1}" else null, note = r.meaning,
            )
        }
    }
}
