package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.art.FigurePicture
import io.github.abecedapo.tabiji.art.LocalArt
import io.github.abecedapo.tabiji.art.figure
import io.github.abecedapo.tabiji.game.Controller
import io.github.abecedapo.tabiji.game.GameState
import io.github.abecedapo.tabiji.game.Screen
import io.github.abecedapo.tabiji.rules.Skill
import io.github.abecedapo.tabiji.world.Attribute
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.Levels
import io.github.abecedapo.tabiji.world.Slot
import io.github.abecedapo.tabiji.world.appearance

/** The hero, and one page about them at a time. */
@Composable
fun HeroScreen(state: GameState, controller: Controller, wide: Boolean) = Page("Hero", null, if (wide) 960.dp else TextWidth, { IconAction(Icon.MORE, "Settings", { controller.open(Screen.MORE) }) }) {
    val hero = state.hero ?: return@Page
    val pages = listOf("Attributes", "Gear", "In a fight") + if (Skill.entries.any { Teaches.getValue(it).first in hero.unlocked || it in hero.skills }) listOf("Skills") else emptyList()
    var page by rememberSaveable { mutableIntStateOf(0) }
    val choices: @Composable ColumnScope.() -> Unit = {
        Tabs(pages, page.coerceIn(pages.indices)) { page = it }
        when (page) { 0 -> Attributes(hero, controller); 1 -> Worn(hero, controller); 2 -> Strength(hero, controller); else -> Skills(hero) }
    }
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.weight(0.75f), Arrangement.spacedBy(Space.wide)) { Person(hero, controller, 300) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.wide), content = choices)
    } else {
        Person(hero, controller, 150)
        choices()
    }
}

@Composable
private fun ColumnScope.Person(hero: Hero, controller: Controller, tall: Int) {
    val c = LocalColours.current
    val art = LocalArt.current
    val content = controller.world.content
    val figure = remember(art, hero.appearance) { art.figure(hero.appearance, content) }
    val picture: @Composable (Modifier) -> Unit = { FigurePicture(figure, "${hero.name} with everything they wear", it.height(tall.dp).clip(Shapes.button).background(c.field).padding(Space.small)) }
    val facts: @Composable () -> Unit = {
        Label(hero.name, style = Type.heading)
        Label("Level ${hero.level}, ${content.styles.first { it.id == hero.style }.name.lowercase()}", colour = c.quiet)
        Mark(Icon.COIN, "${hero.coins} coins")
    }
    if (tall > 200) {
        picture(Modifier.fillMaxWidth())
        Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) { facts() }
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.wide)) {
        picture(Modifier.width((tall * 0.92f).dp))
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.tiny)) { facts() }
    }
    val (have, need) = Levels.progress(hero.xp)
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        Row {
            Label("Experience", Modifier.weight(1f), Type.small, c.quiet)
            Label("$have of $need to level ${hero.level + 1}", style = Type.small)
        }
        Bar(have, need, c.special, Modifier.fillMaxWidth())
    }
    Action("Change your looks", { controller.open(Screen.RESTYLE) }, Modifier.fillMaxWidth(), icon = Icon.HERO)
}

@Composable
private fun Attributes(hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val spend = hero.points > 0
    if (spend) Label(if (hero.points == 1) "You can raise one of them." else "You can raise them ${hero.points} times.", style = Type.smallStrong, colour = c.special)
    Column {
        Attribute.entries.forEachIndexed { i, a ->
            if (i > 0) Divide()
            Row(Modifier.fillMaxWidth().heightIn(min = if (spend) 52.dp else 44.dp), Arrangement.spacedBy(Space.normal), Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = Space.tiny)) {
                    Label(a.title, style = Type.smallStrong)
                    Label(a.effect, style = Type.small, colour = c.quiet)
                    hero.schooled[a]?.takeIf { it > 0 }?.let { Label("$it of it from learning", style = Type.small, colour = c.special) }
                }
                Label("${controller.world.attribute(hero, a)}", style = Type.heading)
                if (spend) IconAction(Icon.PLUS, "Raise ${a.title}", { controller.raise(a) }, on = true)
            }
        }
    }
}

private val Teaches = mapOf(Skill.FISHING to ("fishing" to "Calmer hands, and fish that ignore beginners"), Skill.GATHERING to ("gathering" to "More often one piece extra"), Skill.CRAFTING to ("workshop" to "Bold work succeeds more often"),
    Skill.MINING to ("mining" to "The lamp lasts longer, and deeper veins open"), Skill.COOKING to ("cooking" to "The right heat is easier to hit"), Skill.TRACKING to ("tracking" to "Quieter feet and a better aim"),
    Skill.BREWING to ("brewing" to "Your hand makes up for one mistake"))

/** What the hands have learned. A skill grows only through its own work. */
@Composable
private fun Skills(hero: Hero) {
    val c = LocalColours.current
    val shown = Skill.entries.filter { Teaches.getValue(it).first in hero.unlocked || it in hero.skills }
    if (shown.isEmpty()) return
    shown.forEach { s ->
        val (have, need) = Skill.progress(hero.skills[s] ?: 0)
        Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            Row { Label(s.title, Modifier.weight(1f), Type.smallStrong); Label("Level ${hero.skill(s)}", style = Type.smallStrong) }
            Bar(have, need, c.party, Modifier.fillMaxWidth())
            Label(Teaches.getValue(s).second, style = Type.small, colour = c.quiet)
        }
    }
}

@Composable
private fun Worn(hero: Hero, controller: Controller) {
    val c = LocalColours.current
    Column {
        Slot.entries.forEachIndexed { i, slot ->
            val item = hero.worn[slot]?.let { controller.world.content.find(it) }
            if (i > 0) Divide()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(Shapes.field).clickable(enabled = item == null, role = Role.Button, onClickLabel = "Open the bag") { controller.open(Screen.BAG) },
                Arrangement.spacedBy(Space.normal), Alignment.CenterVertically,
            ) {
                if (item != null) ItemPicture(item, size = 48.dp) else Box(Modifier.size(48.dp).clip(Shapes.field).background(c.line))
                Column(Modifier.weight(1f)) {
                    Label(item?.name ?: "Nothing", style = if (item != null) Type.strong else Type.body, colour = if (item != null) c.text else c.quiet)
                    item?.awake?.let { Mark(Icon.STAR, it.title, colour = c.special) }
                    Label(slot.title + (item?.bonus?.lines()?.joinToString("") { (name, n) -> ", $name ${if (n > 0) "+" else ""}$n" } ?: ""), style = Type.small, colour = c.quiet)
                }
                if (item != null) Action("Take off", { controller.takeOff(slot) }, Modifier.height(Sizes.other))
            }
        }
    }
}

/** The numbers a fight uses, so nobody has to add them up. */
@Composable
private fun Strength(hero: Hero, controller: Controller) {
    val c = LocalColours.current
    val l = controller.world.loadout(hero)
    Column(verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
        listOf(
            "Health" to "${l.health}", "Attack" to "${l.attack}", "Defense" to "${l.defense}", "Critical hits" to "${l.critical}%",
            "Off balance" to "${l.breaking}%", "Remedies you can drink" to "${l.potions}", "A remedy restores" to "${l.healing}",
        ).forEach { (name, value) ->
            Row {
                Label(name, Modifier.weight(1f))
                Label(value, style = Type.strong)
            }
        }
        hero.meal?.let { Label("${controller.world.content.item(it).name} eaten. It helps " + (if (hero.mealUntil > 0) "for an hour, or until the next fight." else "in the next fight."), style = Type.small, colour = c.special) }
        hero.draught?.let { Label("You drank ${controller.world.content.item(it).name.replaceFirstChar { l -> l.lowercase() }}. It helps for an hour, or until the next fight.", style = Type.small, colour = c.special) }
    }
    val traits = controller.world.traits(hero)
    if (traits.isNotEmpty()) {
        Heading("What your things can do")
        traits.forEach { t -> Column { Label(t.title, style = Type.smallStrong, colour = c.special); Label(t.text, style = Type.small, colour = c.quiet) } }
    }
    if (l.skills.isNotEmpty()) {
        Heading("Japanese in a fight")
        l.skills.forEach { s -> s.text(0).let { t -> Column { Label(t.label, style = Type.smallStrong, colour = c.special); Label("${t.help}.", style = Type.small, colour = c.quiet) } } }
    }
}
