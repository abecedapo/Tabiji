package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Breed
import io.github.abecedapo.tabiji.rules.Cooking
import io.github.abecedapo.tabiji.rules.Delve
import io.github.abecedapo.tabiji.rules.Loot
import io.github.abecedapo.tabiji.rules.Mood
import io.github.abecedapo.tabiji.rules.Raising
import io.github.abecedapo.tabiji.rules.Taming
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Broken links, junk items, untaught Japanese and missing pictures never reach a player. */
class ContentTest {
    private val content = Content.load()
    private val problems = mutableListOf<String>()

    private fun check(fine: Boolean, say: () -> String) { if (!fine) problems += say() }
    private fun done() = assertEquals("", problems.joinToString("\n"))

    private val talks = content.beings.values.flatMap { b -> b.talks.map { b to it } }
    private val stepsAndQuests = content.steps.keys + content.quests.keys

    private fun need(where: String, n: Need) {
        n.step?.let { check(it in content.steps) { "$where: no step $it" } }
        (n.done + n.open).forEach { check(it in stepsAndQuests) { "$where: no step or quest $it" } }
        n.fresh.forEach { check(it in content.quests) { "$where: no quest $it" } }
        n.has.keys.forEach { check(it in content.items) { "$where: no item $it" } }
        n.words.forEach { check(it in content.words) { "$where: no word $it" } }
        n.bonds.keys.forEach { check(it in content.beings) { "$where: nobody called $it" } }
        n.festival?.let { f -> check(content.festivals.any { it.id == f }) { "$where: no festival $f" } }
        n.room?.let { check(it in content.rooms) { "$where: no room $it" } }
        n.chosen.forEach { (step, option) -> check(content.steps[step]?.second?.choice?.options?.any { it.id == option } == true) { "$where: no option $option" } }
    }

    @Test
    fun `every link leads somewhere`() {
        for ((b, t) in talks) {
            check(t.id.startsWith("${b.id}.")) { "${t.id} belongs to ${b.id}" }
            need(t.id, t.need)
            t.words.forEach { check(it in content.words) { "${t.id}: no word $it" } }
            check(t.greeting != t.replies.isNotEmpty()) { "${t.id}: a talk needs replies, a greeting has none" }
            for (r in t.replies) {
                need(t.id, r.need)
                check((r.text == null) != (r.word == null)) { "${t.id}: a reply is either text or a word" }
                r.word?.let { check(it in content.words) { "${t.id}: no word $it" } }
                r.to?.let { to -> check(b.talks.any { it.id == to }) { "${t.id}: no talk $to" } }
                r.effects.start?.let { check(it in content.quests) { "${t.id}: no quest $it" } }
                r.effects.step?.let { check(it in content.steps) { "${t.id}: no step $it" } }
                r.effects.opens?.let { check(it in content.places) { "${t.id}: no place $it" } }
                (r.effects.gives.keys + r.effects.takes.keys).forEach { check(it in content.items) { "${t.id}: no item $it" } }
                if (r.shop) check(b.sells.isNotEmpty()) { "${t.id}: ${b.id} sells nothing" }
            }
        }
        assertEquals("talk ids are unique", talks.size, talks.map { it.second.id }.toSet().size)
        for (b in content.beings.values) {
            check(b.place in content.places) { "${b.id}: no place ${b.place}" }
            need(b.id, b.need)
            b.sells.forEach { check(it in content.items) { "${b.id} sells $it, which does not exist" } }
            check(b.talks.last().need == Need() && b.talks.last().entry && !b.talks.last().once || b.need != Need() || b.talks.any { it.need == Need() && it.entry && !it.once }) { "${b.id} can fall silent" }
        }
        for (p in content.places.values) {
            p.paths.forEach { path -> (path.also + path.need).forEach { need(p.id, it) }; check(content.places[path.to]?.paths?.any { it.to == p.id } == true) { "${p.id} to ${path.to} has no way back" } }
            p.finds.forEach { check(it.item in content.items) { "${p.id}: no item ${it.item}" } }
            p.word?.let { check(it in content.words) { "${p.id}: no word $it" } }
            p.later?.let { check(it.step in content.steps) { "${p.id}: no step ${it.step}" } }
            p.hidden?.let { h -> check(p.paths.any { it.to == h.place && it.hidden }) { "${p.id}: ${h.place} is not hidden here" } }
            p.puzzle?.let { check(it.step in content.steps && content.steps[it.step]?.second?.place == p.id) { "${p.id}: the puzzle has a broken link" } }
            p.foe?.let { check(it.step in content.steps && it.loot in content.items) { "${p.id}: the fight has a broken link" } }
        }
        for (q in content.quests.values) {
            check(q.after == null || q.after in content.quests) { "${q.id}: no quest ${q.after}" }
            check(q.giver in content.beings) { "${q.id}: nobody called ${q.giver}" }
            q.gives.keys.forEach { check(it in content.items) { "${q.id}: no item $it" } }
            for (s in q.steps) {
                check(s.id.startsWith("${q.id}.")) { "${s.id} belongs to ${q.id}" }
                s.place?.let { check(it in content.places) { "${s.id}: no place $it" } }
                (s.gives.keys + s.clears + s.choice?.options.orEmpty().flatMap { it.gives.keys }).forEach { check(it in content.items) { "${s.id}: no item $it" } }
                val used = talks.any { (_, t) -> t.replies.any { it.effects.step == s.id } } || content.places.values.any { it.foe?.step == s.id } || s.choice != null || s.id == World.GIFT_STEP || s.learned != null || s.deed != null || content.masters.values.any { it.second.step == s.id } || content.puzzles.values.any { it.second.step == s.id }
                check(used) { "${s.id} can never be finished" }
                s.deed?.let { d -> check(d.substringBefore(':') in listOf("catch", "gather", "make", "forge", "dig", "cook", "track", "delve", "say", "order", "room", "plant", "harvest", "give", "tame", "feed", "trade", "brew", "name")) { "${s.id}: unknown deed $d" } }
            }
        }
        assertEquals("the story in order", listOf("boar", "letters", "wheel", "hill", "empty", "lantern", "fire"), content.story.map { it.id })
        for (f in content.fish.values) {
            check(content.items[f.id]?.kind == Kind.FISH) { "${f.id} is no item" }
            check(f.word in content.words) { "${f.id}: no word ${f.word}" }
            f.spots.forEach { check(it in content.spots) { "${f.id}: no spot $it" } }
            f.bait.forEach { check(it == CRUMBS || content.items[it] != null) { "${f.id}: no bait $it" } }
            check(f.size.size == 2 && f.size[0] < f.size[1] && f.strength in 1..5 && f.temper.acts.isNotEmpty()) { "${f.id}: impossible fish" }
            check(f.about.length <= 130 && f.clue.length <= 80) { "${f.id}: long text" }
        }
        content.items.values.filter { it.kind == Kind.FISH }.forEach { check(it.id in content.fish) { "${it.id} swims nowhere" } }
        content.spots.keys.forEach { s -> check(content.fish.values.count { s in it.spots } >= 1) { "nothing swims at $s" } }
        for ((p, patch) in content.patches.values) {
            check(patch.item in content.items) { "${patch.id}: no item ${patch.item}" }
            patch.tool?.let { check(content.items[it]?.kind == Kind.TOOL) { "${patch.id}: no tool $it" } }
            patch.twin?.let { check(it.word in content.words && it.tell.length <= 160) { "${patch.id}: the twin has a broken link" } }
            check(p.patches.any { it.tool == null && it.time.isEmpty() }) { "${p.id}: nothing to gather for a beginner" }
        }
        for ((_, m) in content.masters.values) check(m.word in content.words && m.step in content.steps && m.gives.keys.all { it in content.items } && m.text.length <= 230 && maxOf(m.won.length, m.lost.length) <= 120) { "${m.id}: broken link or long text" }
        for (r in content.recipes.values) {
            check(r.makes in content.items && r.stages.size == 3 && r.stages.all { it.length <= 8 }) { "${r.id}: broken recipe" }
            (r.needs.keys + r.choose.map { it.item }).forEach { check(it in content.items) { "${r.id}: no item $it" } }
            check(r.choose.size != 1) { "${r.id}: one material is no choice" }
        }
        for ((p, v) in content.veins.values) {
            check(v.lodes.all { it.item == null || it.item in content.items } && v.lodes.any { it.from == 1 }) { "${v.id}: broken vein" }
            check(p.veins.any { it.skill == 1 }) { "${p.id}: nothing to dig for a beginner" }
        }
        for (q in content.quarries.values) {
            check(q.word in content.words && q.gives.keys.all { it in content.items } && content.places.values.any { q.id in it.beasts }) { "${q.id}: broken link" }
            check(maxOf(q.fresh.length, q.old.length) <= 90 && q.tell.length <= 130 && q.about.length <= 150 && q.clue.length <= 80) { "${q.id}: long text" }
        }
        for (p in content.places.values.filter { it.beasts.isNotEmpty() }) for (part in DayPart.entries) check(p.beasts.map(content.quarries::getValue).any { it.skill == 1 && (it.time.isEmpty() || part in it.time) }) { "${p.id}: no animal at $part" }
        for (d in content.dishes.values) {
            check((d.needs.keys + d.choose.map { it.item }).all { it in content.items } && d.choose.size >= 2 && d.stirs.size == Cooking.TURNS && d.low < d.high && d.tip.length <= 120) { "${d.id}: broken dish" }
            d.choose.forEach { check(content.items[it.makes]?.kind == Kind.MEAL) { "${it.makes} is no meal" } }
        }
        check(content.orders.map { it.id }.distinct().size == content.orders.size && content.orders.map { it.by }.distinct().size >= ORDERS) { "orders are not unique" }
        content.orders.forEach { check(it.by in content.beings && it.item in content.items && it.text.length <= 80) { "${it.id}: broken order" } }
        assertEquals("every way below has its texts", Delve.ROUTES.keys, content.caves.flatMap { listOf(it.short, it.long) }.toSet())
        for (cave in content.caves) {
            val warren = Delve.route(cave.long).warren
            check(cave.gallery in content.steps && cave.deep in content.steps && content.places[cave.place]?.mine == true && cave.traps.map { it.id }.toSet() == warren.traps.map { it.name }.toSet() && cave.foes.map { it.breed }.toSet() == (warren.enemies + warren.boss.id).toSet()) { "${cave.id} is incomplete" }
            check(warren == Delve.route(cave.short).warren && cave.loot.keys == Loot.entries.toSet() && cave.loot.values.all { t -> t.isNotEmpty() && t.keys.all { it in content.items } } && cave.trophies.values.all { it in content.items }) { "${cave.id}: broken finds" }
            check(listOf(cave.rest, cave.through, cave.cleared, cave.carried).all { it.length <= 190 }) { "${cave.id}: long text" }
        }
        content.traps.values.forEach { check(it.ways.size == 3 && it.ways.all { w -> w.length <= 36 } && it.sign.length <= 160 && maxOf(it.good.length, it.bad.length) <= 90) { "${it.id}: broken trap" } }
        for (p in content.pets.values) {
            need(p.id, p.need)
            check(p.word in content.words && p.place in content.places && (p.likes + p.eats).all { it in content.items } && p.likes.none { it in p.eats }) { "${p.id}: broken link" }
            check(p.signs.keys == Mood.entries.toSet() && p.signs.values.all { it.size == Taming.TEXTS && it.all { s -> s.length <= 100 } }) { "${p.id}: signs are missing or long" }
            check(p.learns.size == Raising.CHOICES.size && p.learns.all { it.size == 2 } && p.learns.flatten().all { (it.bonus != Bonus()) != (it.trait != null) && it.text.length <= 90 && it.name.length <= 22 }) { "${p.id}: broken abilities" }
            check(p.lines.size == 3 && p.lines.all { "{pet}" in it } && p.about.length <= 130 && p.clue.length <= 90) { "${p.id}: long text" }
        }
        assertEquals("ability ids are unique", content.pets.values.sumOf { p -> p.learns.sumOf { it.size } }, content.abilities.size)
        for (r in content.rooms.values) check(r.needs.keys.all { it in content.items } && (r.after == null || r.after in content.rooms) && r.use.length <= 90 && r.text.length <= 100 && Regex("room\\.[a-z]+").matches("room.${r.id}")) { "${r.id}: broken room" }
        for (c in content.crops.values) check(c.item in content.items && c.hours in 1..48 && c.gives > 1 && Regex("[a-z0-9._-]{1,60}").matches("plant.3.999999.${c.item}")) { "${c.item}: broken crop" }
        for (h in content.halls) check(h.items.all { content.items[it]?.tradable == true } && h.gives.keys.all { it in content.items } && h.items.all { Regex("[a-z0-9._-]{1,60}").matches("gave.$it") }) { "${h.id}: broken room of the museum" }
        assertEquals("a thing lies in one room only", content.halls.sumOf { it.items.size }, content.wanted.size)
        for (f in content.festivals) check(f.word in content.words && listOf(f.from, f.until).all { Regex("\\d\\d-\\d\\d").matches(it) } && content.beings.values.any { it.need.festival == f.id }) { "${f.id}: broken festival" }
        check(content.places.values.count { it.home } == 1 && content.places.values.count { it.museum } == 1 && CURATOR in content.beings && HOME_STEP in content.steps && MUSEUM_STEP in content.steps && content.items[BATH]?.kind == Kind.MEAL) { "house or museum are missing" }
        for (b in content.beings.values) check(b.road.all { r -> content.places.values.any { it.region == r } } && b.wants.values.all { it in 50..150 }) { "${b.id}: broken road or prices" }
        for (u in content.unlocks) {
            need(u.id, u.need)
            check(u.quest in content.quests && content.steps[u.open]?.first?.id == u.quest) { "${u.id}: broken link" }
        }
        for (f in content.enemies.values) check(f.word in content.words && f.breed in Breed.all && f.notes.size == 2 && f.notes.all { it.length <= 110 }) { "${f.id}: incomplete" }
        content.steps.values.filter { it.second.learned != null }.forEach { (_, s) -> check(s.gives.isEmpty() && s.xp == 0) { "${s.id}: the lesson itself is the reward" } }
        content.styles.forEach { s -> check(content.items[s.weapon]?.slot == Slot.WEAPON) { "${s.id} has no weapon" }; check(s.raises.size == 2) { "${s.id} raises two attributes" } }
        assertEquals(Style.entries, content.styles.map { it.id })
        done()
    }

    @Test
    fun `every item can be found and is good for something`() {
        val sources = talks.flatMap { (b, t) -> b.sells + t.replies.flatMap { it.effects.gives.keys } } +
            content.places.values.flatMap { p -> p.finds.map { it.item } + listOfNotNull(p.foe?.loot) } +
            content.quests.values.flatMap { q -> q.gives.keys + q.steps.flatMap { s -> s.gives.keys + s.choice?.options.orEmpty().flatMap { it.gives.keys } } } +
            content.styles.map { it.weapon } + content.patches.values.map { it.second.item } + content.recipes.values.map { it.makes } + content.fish.keys +
            content.items.values.flatMap { it.parts.keys } + listOf("charm.hook", "charm.koi", BATH) + content.masters.values.flatMap { it.second.gives.keys } + content.halls.flatMap { it.gives.keys } + content.veins.values.flatMap { (_, v) -> v.lodes.mapNotNull { it.item } } + content.quarries.values.flatMap { it.gives.keys } + content.dishes.values.flatMap { d -> d.choose.map { it.makes } } + content.caves.flatMap { c -> c.trophies.values + c.loot.values.flatMap { it.keys } } + "clay"
        // Whatever is found or caught goes into something, and is not only sold.
        val wanted = content.wanted + content.rooms.values.flatMap { it.needs.keys } + content.recipes.values.flatMap { r -> r.needs.keys + r.choose.map { it.item } } + talks.flatMap { it.second.replies }.flatMap { it.effects.takes.keys } + content.fish.values.flatMap { it.bait } + content.dishes.values.flatMap { d -> d.needs.keys + d.choose.map { it.item } }
        content.items.values.filter { it.kind == Kind.FIND || it.kind == Kind.FISH && it.parts.isEmpty() }.forEach { check(it.id in wanted) { "${it.id} is only good for selling" } }
        for (i in content.items.values) {
            check(i.use.isNotBlank() && i.text.isNotBlank()) { "${i.id} has no use" }
            check(i.id in sources) { "${i.id} cannot be found anywhere" }
            check((i.kind == Kind.EQUIPMENT) == (i.slot != null)) { "${i.id}: equipment needs a slot" }
            check((i.slot == Slot.WEAPON) == (i.by != null)) { "${i.id}: a weapon needs its attribute" }
            check(i.kind == Kind.QUEST || i.value > 0) { "${i.id} is worth nothing" }
            check(!i.wakes || i.trait != null && content.recipes.values.any { it.makes == i.id }) { "${i.id}: a trait that never wakes" }
            check(i.trait?.fights != false || i.kind == Kind.TOOL || i.slot != null) { "${i.id}: a trait without a place" }
            check(i.kind != Kind.EQUIPMENT || i.bonus != Bonus()) { "${i.id} does nothing when worn" }
        }
        done()
    }

    private val kana = Regex("[\\u3040-\\u30ff\\u3400-\\u9fffー]+")

    @Test
    fun `japanese is taught before it is used`() {
        val taught = talks.flatMap { it.second.words }.toSet() + content.places.values.mapNotNull { it.word } + content.fish.values.map { it.word } + content.enemies.values.map { it.word } + content.pets.values.map { it.word } + content.festivals.map { it.word } + content.quarries.values.map { it.word } + content.patches.values.mapNotNull { it.second.twin?.word } + content.masters.values.map { it.second.word }
        content.words.keys.forEach { check(it in taught) { "$it is never taught" } }
        for ((_, t) in talks) {
            // Inside a talk every Japanese word is explained, or it is one of Gen's three calls in a test.
            val here = t.words.map { content.words.getValue(it).kana } + if (t.id.startsWith("gen.test")) listOf("ひだり", "みぎ", "うえ") else emptyList()
            kana.findAll(t.say).forEach { m -> check(m.value in here || m.value in LITTLE) { "${t.id}: ${m.value} is not explained" } }
            t.replies.mapNotNull { it.word }.forEach { check(it in t.words) { "${t.id}: the reply $it is not explained" } }
        }
        // じゃない is the one thing that the note about the salamander is about.
        val books = content.fish.values.flatMap { listOf(it.about, it.clue) } + content.enemies.values.flatMap { listOf(it.name, it.story, it.won) + it.notes }.map { it.replace("じゃない", "") } + content.quarries.values.flatMap { listOf(it.name, it.fresh, it.old, it.tell, it.about, it.clue) } + content.dishes.values.flatMap { listOf(it.name, it.tip) } + content.orders.map { it.text } + content.traps.values.flatMap { listOf(it.name, it.sign, it.good, it.bad) + it.ways } + content.veins.values.flatMap { listOf(it.second.name, it.second.text) }.map { it.replace("じゃない", "") } + content.unlocks.map { it.text }
        val valley = content.pets.values.flatMap { p -> listOf(p.name, p.about, p.clue, p.temper) + p.lines + p.signs.values.flatten() + p.learns.flatten().flatMap { listOf(it.name, it.text) } } + content.rooms.values.flatMap { listOf(it.name, it.text, it.use) } +
            content.crops.values.map { it.text } + content.halls.flatMap { listOf(it.name, it.text) } + content.festivals.flatMap { listOf(it.name, it.text) }
        val other = books + valley + content.items.values.flatMap { listOf(it.name, it.text, it.use) } + content.places.values.flatMap { listOfNotNull(it.name, it.text, it.later?.text) } +
            content.quests.values.flatMap { q -> listOf(q.title, q.intro) + q.steps.flatMap { listOf(it.task, it.told) } }
        other.forEach { check(!kana.containsMatchIn(it)) { "Japanese outside a talk: $it" } }
        content.words.values.forEach { w ->
            check(w.kana.all { it in '\u3041'..'\u3096' } || w.kana.all { it in '\u30a1'..'\u30fa' || it == 'ー' }) { "${w.id}: no kanji in this chapter" }
            check(w.romaji.isNotBlank() && w.meaning.isNotBlank()) { "${w.id} is incomplete" }
        }
        done()
    }

    @Test
    fun `pictures exist`() {
        val art = Json.parseToJsonElement(File(System.getProperty("art")).readText()).jsonObject
        val drawings = art.getValue("drawings").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }.toSet()
        val variants = art.getValue("variants").jsonObject.mapValues { it.value.jsonObject.keys }
        val scenes = art.getValue("scenes").jsonObject.keys
        content.items.values.forEach { i ->
            check(i.art in drawings) { "${i.id}: no drawing ${i.art}" }
            i.variant?.let { check(it in variants[i.art].orEmpty()) { "${i.id}: no variant $it of ${i.art}" } }
        }
        content.caves.flatMap { listOf(it.scene, it.hall, it.camp) }.forEach { check(it in scenes) { "no scene $it" } }
        content.caves.flatMap { it.finds.values }.forEach { f -> check(f[1] in drawings && (f.size < 3 || f[2] in variants[f[1]].orEmpty())) { "no drawing for ${f[0]}" } }
        content.caves.flatMap { listOf(it.door, it.lock, it.rubble, it.ore) }.forEach { check(it in drawings) { "no drawing $it" } }
        content.pets.values.forEach { p -> check(p.art in drawings && p.coats.all { it in variants[p.art].orEmpty() }) { "${p.id}: no drawing ${p.art}, or a coat is missing" } }
        content.quarries.values.forEach { check(it.art in drawings) { "${it.id}: no drawing ${it.art}" } }
        content.caves.flatMap { it.foes }.forEach { check(it.art in drawings && (it.variant == null || it.variant in variants[it.art].orEmpty())) { "${it.id}: no drawing ${it.art}" } }
        content.beings.values.forEach { check(it.art in drawings) { "${it.id}: no drawing ${it.art}" } }
        content.places.values.forEach { p -> check(p.spots.isEmpty() == (p.shore == null) && (p.shore == null || p.shore in scenes) && (p.master == null || p.master!!.scene in scenes)) { "${p.id}: no view from the water" } }
        content.places.values.forEach { check(it.scene in scenes) { "${it.id}: no scene ${it.scene}" }; it.foe?.let { f -> check(f.art in drawings && (f.variant == null || f.variant in variants[f.art].orEmpty())) { "${f.id}: no drawing ${f.art}" } }; it.puzzle?.let { q -> check(q.scene in scenes) { "${q.id}: no scene ${q.scene}" } } }
        done()
    }

    @Test
    fun `texts are short enough for a phone`() {
        talks.forEach { (_, t) -> check(t.say.length <= 260) { "${t.id} is ${t.say.length} letters long" } }
        talks.flatMap { it.second.replies }.mapNotNull { it.text }.forEach { check(it.length <= 40) { "long reply: $it" } }
        content.items.values.forEach { check(it.name.length <= 22 && it.text.length <= 90) { "${it.id} is too long" } }
        content.places.values.mapNotNull { it.puzzle }.forEach { check(it.text.length <= 160 && it.slip.length <= 90 && it.won.length <= 90) { "${it.id} is too long" } }
        content.steps.values.forEach { (_, s) -> check(maxOf(s.task.length, s.alone?.length ?: 0) <= 80) { "${s.id}: a long task" } }
        assertTrue(content.places.values.all { it.name.length <= 18 })
        done()
    }

    private companion object {
        /** Little words that Iwa talks about, and the end of a verb. */
        val LITTLE = listOf("は", "も", "が", "あ", "ない")
    }

    @Test
    fun `everybody who contests or spars exists, and every milestone can be measured`() {
        val rules = World(content)
        val hero = rules.create("Ana", Look(), Style.BLADE, Difficulty.NORMAL, Reading.NEW).hero
        content.villagers.forEach { v ->
            assertTrue(v.being, content.beings.getValue(v.being).person && v.place in content.places && v.skills.isNotEmpty() && v.skills.values.all { it in 5..95 })
        }
        // Even somebody who has only seen the village meets four of them in every contest.
        for (d in io.github.abecedapo.tabiji.rules.Discipline.entries) assertTrue("$d", content.villagers.count { d in it.skills && it.place in hero.known } >= 4)
        content.rivals.forEach { r ->
            assertTrue(r.being, r.being in content.beings && r.place in content.places && r.habits.size == 4 && r.reads in 0..80)
            r.gives.keys.forEach { content.item(it) }
            listOf(r.text, r.won, r.lost).forEach { assertTrue(it, it.length in 10..110) }
        }
        assertEquals("nobody is there twice", content.rivals.size, content.rivals.map { it.being }.toSet().size)
        assertEquals("they get harder", content.rivals.map { it.reads }, content.rivals.map { it.reads }.sorted())
        val measures = rules.measures(hero).keys
        content.feats.forEach { f -> assertTrue(f.id, f.measure in measures && f.goals.size == 3 && f.goals == f.goals.sorted().distinct()) }
    }
}
