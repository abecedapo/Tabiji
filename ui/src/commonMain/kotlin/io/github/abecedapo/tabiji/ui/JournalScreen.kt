package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Discipline
import io.github.abecedapo.tabiji.world.QuestView
import io.github.abecedapo.tabiji.world.beside
import io.github.abecedapo.tabiji.world.canEnter
import io.github.abecedapo.tabiji.world.canOrder
import io.github.abecedapo.tabiji.world.contestDay
import io.github.abecedapo.tabiji.world.entered
import io.github.abecedapo.tabiji.world.feats
import io.github.abecedapo.tabiji.world.rivals

/** What there is to do, what happened so far, and every Japanese word met on the way. */
@Composable
fun JournalScreen(state: GameState, controller: Controller) = Page("Journal", null) {
    val hero = state.hero ?: return@Page
    val c = LocalColours.current
    val world = controller.world
    val (done, open) = world.quests(hero).partition { it.finished }
    world.decision(hero)?.let { DecisionPanel(it, state, controller) }
    if (open.isEmpty()) Label("Nothing to do right now. Look at the notice board, or ask around.", colour = c.quiet)
    open.sortedByDescending { it.quest.main }.forEach { QuestPanel(it, state, controller, true) }

    val jobs = remember(state.study, state.day, hero.days) { controller.desk.errands(state) }
    if (jobs.isNotEmpty()) Panel {
        Label("Small jobs that fit you today", style = Type.strong)
        jobs.forEach { Mark(Icon.LEARN, "${it.title}, ${world.content.place(it.place).name}", colour = c.special) }
        Label("They are about what you find hard right now, and gone tomorrow.", style = Type.small, colour = c.quiet)
    }

    Heading("Books, lists and contests")
    Column {
        if (hero.unlocked.isNotEmpty() || hero.foes.isNotEmpty()) Entry("Book of creatures", Icon.BOOK, { controller.open(Screen.BOOK) }, note = "${hero.catches.size} fish, ${hero.beasts.size} animals, ${hero.foes.size} enemies so far")
        if (world.canOrder(hero)) Entry("Mina's list", Icon.LIST, { controller.open(Screen.ORDERS) }, note = "What people want today, and what they pay")
        if (world.can(hero, "pets") || hero.pets.isNotEmpty()) Entry("Your animals", Icon.PAW, { controller.open(Screen.PETS) }, note = world.beside(hero)?.second?.let { it.name + if (it.hungry) " is with you, and hungry" else " is with you" } ?: if (hero.pets.isEmpty()) "Nobody travels with you yet" else "All of them are at home")
        val day = state.now.contestDay
        val left = Discipline.entries.filter { world.canEnter(hero, it) && world.entered(hero, it, day) == null }
        if (Discipline.entries.any { world.canEnter(hero, it) }) Entry("Contests of the day", Icon.CUP, { controller.open(Screen.CONTESTS) }, note = when (left.size) { 0 -> "You took part in everything today"; 1 -> "One is still open: ${left[0].title.lowercase()}"; else -> "${left.size} are still open today" })
        world.rivals(hero).takeIf { it.isNotEmpty() }?.let { all -> Entry("Duels", Icon.ATTACK, { controller.open(Screen.DUELS) }, note = all.firstOrNull { (r, ready) -> ready && (hero.duels[r.being] ?: 0) == 0 }?.let { "${world.content.beings.getValue(it.first.being).name} is waiting for you" } ?: "Everybody you know has lost to you once") }
        Entry("Milestones", Icon.STAR, { controller.open(Screen.FEATS) }, note = world.feats(hero).let { all -> "${all.sumOf { it.reached }} of ${all.sumOf { it.feat.goals.size }} reached" })
    }

    Heading("Words")
    if (hero.words.isEmpty()) Label("Words you meet in talks are kept here.", colour = c.quiet)
    else {
        Label("Do you still know them? Tap a word to check.", style = Type.small, colour = c.quiet)
        WordRow(hero.words.mapNotNull { world.content.words[it] })
    }
    if (done.isNotEmpty()) {
        Heading("Finished")
        done.forEach { QuestPanel(it, state, controller, false) }
    }
}

@Composable
private fun QuestPanel(view: QuestView, state: GameState, controller: Controller, start: Boolean) {
    val c = LocalColours.current
    var open by rememberSaveable(view.quest.id, start) { mutableStateOf(start && view.quest.main) }
    var whole by rememberSaveable(view.quest.id) { mutableStateOf(false) }
    val past = view.steps.filter { it.done != null }
    Panel {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.other).clickable(role = Role.Button, onClickLabel = if (open) "Show less" else "Show what happened") { open = !open },
            Arrangement.spacedBy(Space.small), Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Label(view.quest.title, style = Type.strong)
                Label(if (view.quest.main) "Story" else "For ${controller.world.content.beings.getValue(view.quest.giver).name}", style = Type.small, colour = c.quiet)
            }
            if (!view.finished) Label("${past.size} of ${view.steps.size}", style = Type.small, colour = c.quiet)
            IconMark(if (open) Icon.CLOSE else Icon.OPEN, c.quiet, size = Sizes.smallIcon)
        }
        view.current?.let { step ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                IconMark(Icon.FLAG, c.special, size = Sizes.smallIcon)
                Label(state.hero?.let { controller.world.task(it, step) } ?: step.task, style = Type.smallStrong, colour = c.special)
            }
        }
        if (open) Column(Modifier.padding(top = Space.tiny), Arrangement.spacedBy(Space.small)) {
            if (past.isEmpty()) Label(view.quest.intro, style = Type.small)
            // The last steps are enough to know where one is.
            if (!whole && past.size > LAST + 1) Action("Show the ${past.size - LAST} steps before", { whole = true }, Modifier.fillMaxWidth())
            (if (whole || past.size <= LAST + 1) past else past.takeLast(LAST)).forEach { s ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    IconMark(Icon.CHECK, c.party, size = Sizes.smallIcon)
                    Column {
                        Label(s.step.choice?.options?.firstOrNull { it.id == state.hero?.choices?.get(s.step.id) }?.let { "You chose: ${it.text}." } ?: s.step.told, style = Type.small)
                        s.done?.by?.let { Label("Done by $it", style = Type.small, colour = c.quiet) }
                    }
                }
            }
        }
    }
}

/** So many steps of a task are shown before somebody asks for all of them. */
private const val LAST = 3
