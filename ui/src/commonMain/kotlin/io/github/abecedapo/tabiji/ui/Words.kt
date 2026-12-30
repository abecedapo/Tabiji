package io.github.abecedapo.tabiji.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.world.Content
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Word

private val Kana = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff]+")

/** Text in which Japanese words have their own colour, so they can be found again below. */
@Composable
fun Speech(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.body) {
    val c = LocalColours.current
    val shown = buildAnnotatedString {
        var at = 0
        Kana.findAll(text).forEach { m ->
            append(text.substring(at, m.range.first))
            withStyle(SpanStyle(color = c.special, fontWeight = FontWeight.ExtraBold, localeList = LocaleList("ja"))) { append(whole(m.value)) }
            at = m.range.last + 1
        }
        append(text.substring(at))
    }
    BasicText(shown, modifier, style.copy(color = c.text))
}

/** Joins the signs of a word, so that a line never ends in the middle of it. Longer than a line can be stays as it is. */
private fun whole(word: String): String = if (word.length in 2..12) word.toList().joinToString("\u2060") else word

/** Several words in a line. A line only breaks between them. */
fun row(words: List<String>, gap: String = "  "): String = words.joinToString(gap) { whole(it) }

/** Japanese that only breaks between words, because a word in two pieces is hard to read for a beginner. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Phrase(text: String, style: TextStyle, colour: Color, modifier: Modifier = Modifier, centred: Boolean = false) {
    val parts = text.replace("。", "。 ").split(' ').filter { it.isNotEmpty() }
    if (parts.size == 1) return Label(text, modifier, style, colour, if (centred) TextAlign.Center else TextAlign.Start)
    FlowRow(modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(Space.small, if (centred) Alignment.CenterHorizontally else Alignment.Start)) { parts.forEach { Label(it, style = style, colour = colour) } }
}

/** Whether Latin letters belong below a word: help is on, and its signs have not been learned yet. */
val LocalSounds = compositionLocalOf<(String) -> Boolean> { { true } }

/** A word to look at first and to look up second. The meaning stays closed until it is asked for. */
@Composable
fun WordChip(word: Word, modifier: Modifier = Modifier, open: Boolean = false, onOpen: () -> Unit = {}) {
    val c = LocalColours.current
    var shown by remember(word.id) { mutableStateOf(open) }
    Column(
        modifier.heightIn(min = Sizes.other).clip(Shapes.field).background(c.surface).border(1.5.dp, c.line, Shapes.field)
            .clickable(role = Role.Button, onClickLabel = if (shown) "Hide the meaning" else "Show the meaning") { shown = !shown; if (shown) onOpen() }
            .padding(horizontal = Space.normal, vertical = Space.tiny),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Label(word.kana, style = Type.word, colour = c.special)
        if (shown || LocalSounds.current(word.kana)) Label(word.romaji, style = Type.small, colour = c.quiet)
        if (shown) Label(word.meaning, style = Type.smallStrong)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordRow(words: List<Word>, modifier: Modifier = Modifier, open: Boolean = false, onOpen: (Word) -> Unit = {}) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.small), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        words.forEach { w -> WordChip(w, open = open) { onOpen(w) } }
    }

/** One line about something that happened. */
fun News.line(content: Content): LogLine = when (this) {
    is News.Got -> LogLine(Icon.BAG, content.item(item).name, "+$count", Tone.GOOD)
    is News.Gave -> LogLine(Icon.BAG, content.item(item).name, "\u2212$count")
    is News.Coins -> LogLine(Icon.COIN, "Coins", if (amount > 0) "+$amount" else "\u2212${-amount}", Tone.GOOD)
    is News.Experience -> LogLine(Icon.STAR, "Experience", "+$amount", Tone.GOOD)
    is News.Level -> LogLine(Icon.STAR, "Level $level. One attribute point to spend", tone = Tone.SPECIAL, weight = 3)
    is News.Started -> LogLine(Icon.FLAG, content.quests.getValue(quest).title, if (by == null) "New" else "From $by", Tone.SPECIAL, 3)
    is News.Stepped -> LogLine(Icon.CHECK, (if (by == null) "" else "$by: ") + content.steps.getValue(step).second.told, weight = 2)
    is News.Finished -> LogLine(Icon.FLAG, "${content.quests.getValue(quest).title}: finished", tone = Tone.SPECIAL, weight = 3)
    is News.Opened -> LogLine(Icon.MAP, "${content.place(place).name} is on your map", tone = Tone.SPECIAL, weight = 2)
    is News.Learned -> content.words.getValue(word).let { LogLine(Icon.TALK, "${it.kana}  ${it.meaning}", "New word") }
    is News.Closer -> LogLine(Icon.HEART, "${content.beings.getValue(being).name} likes you more", tone = Tone.GOOD)
    is News.Said -> LogLine(Icon.TALK, text)
    is News.Unlocked -> content.unlocks.first { it.id == activity }.let { LogLine(Icon.STAR, "${if (it.skill == null) "New activity unlocked" else "New in a fight"}: ${it.title}. ${it.text}", tone = Tone.SPECIAL, weight = 5) }
    is News.Better -> LogLine(Icon.STAR, "${skill.title} is now level $level", tone = Tone.SPECIAL, weight = 3)
    is News.Schooled -> LogLine(Icon.STAR, "${attribute.title} is now $value, because of what you learned", tone = Tone.SPECIAL, weight = 4)
    is News.First -> LogLine(Icon.BOOK, "${content.item(fish).name}: new in your fish book", tone = Tone.SPECIAL, weight = 3)
    is News.Built -> LogLine(Icon.HOUSE, content.rooms.getValue(room).name + if (by == null) " is ready" else ": $by has built it", tone = Tone.SPECIAL, weight = 3)
    is News.Donated -> LogLine(Icon.CASE, content.item(item).name + if (by == null) " is in the museum now" else ": $by gave it to the museum", tone = Tone.GOOD, weight = 2)
    is News.Tamed -> LogLine(Icon.PAW, "${content.pets.getValue(pet).name} comes with you", tone = Tone.SPECIAL, weight = 4)
    is News.Grown -> LogLine(Icon.PAW, "${content.pets.getValue(pet).name} is now level $level" + if (level in Raising.CHOICES) " and can learn something" else "", tone = Tone.SPECIAL, weight = 3)
    is News.Record -> LogLine(Icon.STAR, "${content.item(fish).name}: your longest, $size cm", tone = Tone.SPECIAL, weight = 3)
}
