package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.Actor
import io.github.abecedapo.tabiji.art.Picture
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.game.TameRun
import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Taming
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Mate
import io.github.abecedapo.tabiji.world.Pet
import io.github.abecedapo.tabiji.world.TRAINING
import io.github.abecedapo.tabiji.world.awaits
import io.github.abecedapo.tabiji.world.canTrain
import io.github.abecedapo.tabiji.world.open
import io.github.abecedapo.tabiji.world.stalls
import io.github.abecedapo.tabiji.world.talent
import io.github.abecedapo.tabiji.world.treats

/** What kind of animal it is, without what the word says about itself. */
fun Content.kindOf(pet: Pet): String = words.getValue(pet.word).meaning.substringBefore(',')

/** An animal in a round field, in its own coat. */
@Composable
fun PetPicture(pet: Pet, mate: Mate?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val c = LocalColours.current
    Picture(pet.art, null, modifier.size(size).clip(CircleShape).background(c.field).border(1.5.dp, c.line, CircleShape).padding(size / 6), mate?.coat)
}

@Composable
fun PetsScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Your animals", controller::back, if (wide) 1000.dp else TextWidth) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    val room = world.stalls(hero)
    if (hero.pets.isEmpty()) Label("None yet. Animals come to whoever has time and something to eat.", colour = c.quiet)
    else Label("One of them travels with you and helps. " + if (hero.pets.size >= room && room < content.pets.size) "For more than one you need a veranda at the plum house." else "The others wait at home, and somebody looks after them.", style = Type.small, colour = c.quiet)
    val mine = hero.pets.keys.mapNotNull(content.pets::get).sortedByDescending { it.id == hero.pet }
    Columns(mine, wide) { MatePanel(it, hero.pets.getValue(it.id), state, hero, controller) }
    val more = content.pets.values.filter { it.id !in hero.pets && world.holds(hero, it.need, state.now) }
    if (more.isNotEmpty() && world.can(hero, "pets")) {
        Heading("Who is still out there")
        Columns(more, wide) { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(c.field).border(1.5.dp, c.line, CircleShape), Alignment.Center) { IconMark(Icon.PAW, c.quiet) }
                Column(Modifier.weight(1f)) {
                    Label("${content.kindOf(p)}, ${content.words.getValue(p.word).kana}", style = Type.strong)
                    Label(p.clue, style = Type.small, colour = c.quiet)
                    Label("${p.role.title}: ${p.role.text.replaceFirstChar { it.lowercase() }}", style = Type.small, colour = c.quiet)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatePanel(pet: Pet, mate: Mate, state: GameState, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    val content = world.content
    val along = hero.pet == pet.id
    var open by rememberSaveable(pet.id) { mutableStateOf<String?>(null) }
    fun toggle(what: String) { open = if (open == what) null else what }
    Panel(special = along) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.normal), verticalAlignment = Alignment.CenterVertically) {
            PetPicture(pet, mate, size = 76.dp)
            Column(Modifier.weight(1f)) {
                Label(mate.name, style = Type.heading)
                Label("${pet.role.title}, level ${mate.level}", style = Type.small, colour = c.quiet)
                if (along) Mark(Icon.PAW, if (mate.hungry) "With you, but hungry" else "With you", colour = if (mate.hungry) c.warning else c.party, style = Type.smallStrong)
                else Label("At home", style = Type.small, colour = c.quiet)
            }
        }
        val (have, need) = Raising.progress(mate.work)
        Bar(have, need, c.party, Modifier.fillMaxWidth())
        val gives = mate.learned.values.mapNotNull { content.abilities[it]?.bonus }.fold(talent(pet.role, mate.level)) { a, b -> a + b }
        Label(gives.lines().joinToString(", ") { (name, n) -> "$name +$n" } + if (mate.hungry) ". Hungry, so only half of it" else "", style = Type.smallStrong)
        Label(pet.about, style = Type.small, colour = c.quiet)
        mate.learned.toSortedMap().values.mapNotNull(content.abilities::get).forEach { a -> Mark(Icon.STAR, "${a.name}. ${a.text}", colour = c.special) }
        world.open(hero, pet.id).firstOrNull()?.let { level ->
            Label("Level $level: ${mate.name} can learn one of these", style = Type.strong, colour = c.special)
            pet.learns[Raising.CHOICES.indexOf(level)].forEach { a -> Pick(a.name, false, { controller.home.teach(pet.id, level, a.id) }, Modifier.fillMaxWidth(), note = a.text + a.bonus.lines().joinToString("") { (name, n) -> " $name +$n." }) }
        }
        val next = Raising.CHOICES.firstOrNull { it > mate.level }
        if (world.open(hero, pet.id).isEmpty() && next != null) Label("It learns something new at level $next.", style = Type.small, colour = c.quiet)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
            Action(if (along) "Leave at home" else "Take along", { controller.home.lead(if (along) null else pet.id) }, icon = if (along) Icon.HOUSE else Icon.WALK)
            Action("Feed", { toggle("food") }, chosen = open == "food", icon = Icon.HEART)
            Action("Name and coat", { toggle("name") }, chosen = open == "name", icon = Icon.PICTURE)
        }
        if (hero.place == "grove") world.canTrain(hero, pet.id, state.now).let { can ->
            Action("Hana's lesson for $TRAINING coins", { controller.home.train(pet.id) }, Modifier.fillMaxWidth(), enabled = can, icon = Icon.LEARN,
                note = if (can) "Once a day" else if (mate.level >= Raising.MAX) "There is nothing left to teach" else if (hero.coins < TRAINING) "You need ${TRAINING - hero.coins} more coins" else "It has learned enough for today")
        }
        if (open == "food") {
            val treats = world.treats(hero, pet)
            if (treats.isEmpty()) Label("You have nothing that ${mate.name} eats. It likes ${pet.likes.joinToString(" and ") { content.item(it).name.lowercase() }} best.", style = Type.small, colour = c.quiet)
            else Label(if (hero.days["fed.${pet.id}"] == state.now.day) "It has eaten well today. More does no harm, but it does not make it stronger." else "The first meal of the day makes it stronger, and its favourite even more.", style = Type.small, colour = c.quiet)
            Things(treats.map { content.item(it) to hero.count(it) }, "Feed it", 56.dp, { if (it.id.substringBefore('_') in pet.likes) "Favourite" else null }) { controller.home.feed(pet.id, it.id) }
        }
        if (open == "name") {
            var name by rememberSaveable(pet.id) { mutableStateOf(mate.name) }
            Field(name, { name = it.take(16) }, "Its name", Modifier.fillMaxWidth(), onDone = { controller.home.rename(pet.id, name) })
            if (name.trim() != mate.name && name.isNotBlank()) Action("Call it ${name.trim()}", { controller.home.rename(pet.id, name) }, Modifier.fillMaxWidth(), icon = Icon.CHECK)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                (listOf<String?>(null) + pet.coats).forEach { coat ->
                    val on = coat == mate.coat
                    Column(Modifier.clip(Shapes.field).border(if (on) 2.5.dp else 1.5.dp, if (on) c.primary else c.line, Shapes.field), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(76.dp), Alignment.Center) {
                            Picture(pet.art, null, Modifier.size(56.dp), coat)
                            Box(Modifier.size(76.dp).selectable(on, role = Role.RadioButton) { controller.home.dye(pet.id, coat) }.semantics { contentDescription = if (coat == null) "Its own coat" else "The $coat coat" })
                        }
                    }
                }
            }
        }
    }
}

// ---- Winning one over

private fun Patience.icon() = when (this) { Patience.STILL -> Icon.EYE; Patience.OFFER -> Icon.HEART; Patience.AWAY -> Icon.AWAY }
private fun Patience.title() = when (this) { Patience.STILL -> "Keep still"; Patience.OFFER -> "Hold it out"; Patience.AWAY -> "Look away" }

@Composable
fun TamingScreen(state: GameState, controller: Controller, keys: Boolean) {
    val hero = state.hero ?: return
    val run = state.taming ?: return
    val world = controller.world
    val pet = world.content.pets.getValue(run.pet)
    val place = world.content.place(hero.place)
    val me = figureOf(hero)
    val t = run.taming
    // It comes closer, step by step, or it does not.
    val x = 850f - (t?.trust ?: 10) * 2.3f
    Outside(
        world.content.kindOf(pet), { controller.open(Screen.WORLD) }, t?.let { "${minOf(it.turn + 1, Taming.TURNS)} of ${Taming.TURNS}" }, place, state,
        actors = {
            listOfNotNull(
                Actor("", place.stand, 412f, 1.42f, lean = -16f, figure = me),
                if (t?.over == true && !t.won) null else Actor(pet.art, x, 416f, 1.1f, contact = 0.8f),
            )
        },
        side = if (t == null) null else ({ Trust(pet, run, t) }),
    ) { if (t == null) Bait(pet, state, hero, controller) else if (t.over) Parted(pet, run, t, controller, keys) else Answers(t, controller, keys) }
}

@Composable
private fun ColumnScope.Bait(pet: Pet, state: GameState, hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val world = controller.world
    Label(pet.about)
    Label("Put something down, and then look only at the animal. It shows you what it thinks.", style = Type.small, colour = c.quiet)
    if (hero.pets.size >= world.stalls(hero)) return Label("You have no room for another animal yet. The plum house could get a veranda.", style = Type.strong)
    if (!world.awaits(hero, pet, state.now)) return Label("It has had enough of people for now. Come back in ${60 - (state.now.millis / 60_000).mod(60L)} min.", style = Type.strong)
    val treats = world.treats(hero, pet)
    if (treats.isEmpty()) Label("You have nothing that it would eat. It would like ${pet.likes.joinToString(" or ") { world.content.item(it).name.lowercase() }}.", style = Type.strong)
    else Label("What do you put down?", style = Type.strong)
    Things(treats.map { world.content.item(it) to hero.count(it) }, "Put it down", 64.dp, { if (it.id.substringBefore('_') in pet.likes) "Favourite" else null }) { controller.home.lure(it.id) }
    if (pet.id in hero.shy) Mark(Icon.HEART, "It remembers you", colour = c.party)
}

@Composable
private fun Trust(pet: Pet, run: TameRun, t: Taming) {
    val c = LocalColours.current
    run.did?.let { did ->
        Label(
            when {
                t.last == true -> when (did) { Patience.STILL -> "You did not even blink. It noticed."; Patience.OFFER -> "It took a bite, and then another one."; Patience.AWAY -> "You looked at the clouds. It breathed out." }
                did == Patience.OFFER -> "Your hand moved too soon. It stepped back."
                did == Patience.STILL -> "You kept still, but that was not what it wanted."
                else -> "You looked away, and it felt forgotten."
            },
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Type.strong, if (t.last == true) c.party else c.enemy,
        )
    }
    Meter("Trust", t.trust, 100, c.party, Modifier.fillMaxWidth())
    // The sign is what has to be read, so it is larger than everything else.
    t.mood?.let { mood -> Label(pet.signs.getValue(mood)[t.signs[t.turn]], style = if (LocalDensity.current.fontScale < 1.25f) Type.heading else Type.strong) }
}

@Composable
private fun Answers(t: Taming, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Space.small)) {
        Patience.entries.forEachIndexed { i, p ->
            Action(p.title(), { controller.home.patience(p) }, Modifier.weight(1f).fillMaxHeight(), Emphasis.MAIN, tall = true, icon = p.icon(), key = if (keys) "${i + 1}" else null)
        }
    }
    Label("Curious: keep still. Hungry: hold out the food. Afraid: look away and be boring.", style = Type.small, colour = c.quiet)
}

@Composable
private fun ColumnScope.Parted(pet: Pet, run: TameRun, t: Taming, controller: Controller, keys: Boolean) {
    val c = LocalColours.current
    val content = controller.world.content
    if (t.won) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.small), Alignment.CenterHorizontally) {
            PetPicture(pet, null, size = 104.dp)
            Label("${pet.name} comes with you", style = Type.title, align = TextAlign.Center)
            Label("${pet.temper}. ${pet.role.title}: ${pet.role.text.replaceFirstChar { it.lowercase() }}.", align = TextAlign.Center)
        }
    } else {
        Label(if (t.trust <= 0) "It is gone. Only a leaf still moves." else "It thinks about it for a long time. Then it goes its own way, for today.", style = Type.strong)
        Label("It remembers that you were patient. Next time it comes a little closer.", style = Type.small, colour = c.quiet)
    }
    run.news.filter { it !is io.github.abecedapo.tabiji.world.News.Tamed }.forEach { Happened(it.line(content)) }
    if (t.won) Action("Look after ${pet.name}", { controller.open(Screen.WORLD); controller.open(Screen.PETS) }, Modifier.fillMaxWidth(), icon = Icon.PAW)
    Action("Done", { controller.open(Screen.WORLD) }, Modifier.fillMaxWidth(), Emphasis.MAIN, key = if (keys) "Enter" else null)
}
