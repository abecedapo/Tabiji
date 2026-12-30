package io.github.abecedapo.tabiji.world

import io.github.abecedapo.tabiji.rules.Ladle
import io.github.abecedapo.tabiji.rules.Quality
import io.github.abecedapo.tabiji.rules.Skill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A save from any released version must open in every later one. Add a file for each version, never change an old one. */
class SavesTest {
    private val content = Content.load()

    /** Every field differs from its default, so a renamed or lost one is noticed. */
    private val full = Hero(
        name = "Žan", look = Look("tan", "curly", "soot", "pine", "amber"), style = Style.BOW, difficulty = Difficulty.HARD, reading = Reading.KANA, xp = 420,
        attributes = Attribute.entries.associateWith { it.ordinal + 2 }, points = 2, coins = 77, bag = mapOf("remedy" to 3, "charm.broken" to 1), worn = mapOf(Slot.WEAPON to "bow.hunting", Slot.TRINKET_2 to "ring.sun"),
        meal = "berries", place = "clearing", known = setOf("square", "clearing"), done = listOf(Done("start.boar", sent = true), Done("boar.elder", "Marcel", true), Done("boar.smith")),
        choices = mapOf("boar.choice" to "clasp"), votes = mapOf("boar.choice" to Vote("clasp", 5, true)), words = setOf("hai"), bonds = mapOf("haru" to 13), seen = setOf("mina.first"),
        claimed = setOf("gift.a"), days = mapOf("search.trail" to 9), wins = mapOf("boar" to 2), outbox = listOf(Parcel("p", "berries", 2, "za boj"), Parcel("q", "oak", 1, to = "ana")), exchanges = 4, friend = Bond("duo", "Marcel", 6),
        learned = setOf("lesson.h1"),
        skills = mapOf(Skill.FISHING to 55), unlocked = setOf("fishing"), catches = mapOf("fish.funa" to Catch(3, 24)), patches = mapOf("edge.sage" to Growth(1, 9)), foes = mapOf("boar" to 2),
        work = Work("rod.oak", Quality.FINE, 1, 2, 12345L),
        mealUntil = 77, beasts = mapOf("hare" to Sighting(3, 1)), depth = 2, pot = Kettle("stew", "stew.fish", Quality.MASTER, 99L, 3, listOf(0, 2)),
        marks = listOf(Done("room.garden", sent = true), Done("plant.1.480000.leek", "Marcel", true), Done("gave.coal")), chest = mapOf("rice" to 9), reaped = mapOf("0" to 479_000L), shelf = listOf("daruma"),
        pets = mapOf("cat" to Mate("Muri", 240, 55, true, "black", mapOf(5 to "cat.claw"), 44)), pet = "cat", shy = mapOf("fox" to 12),
        draught = "draught.wind", draughtUntil = 78, brew = Cauldron("draught.clear", 41L, 2, true, listOf(Ladle.STIR, Ladle.WAIT)), deepest = mapOf("halls" to 1),
        deals = listOf(Deal("d", "ana", "Ana", true, "oak", 4, COINS, 30, true)), contests = mapOf("fishing" to Entry(20_450, 180, 2, true)), ribbons = mapOf("fishing.2" to 1), duels = mapOf("gen" to 2),
        practice = mapOf(Attribute.AGILITY to 130), schooled = mapOf(Attribute.AGILITY to 2),
    )

    @Test
    fun `write the save of this version once`() { File("src/test/resources/saves/version-${Hero.VERSION}.json").let { if (!it.exists()) it.writeText(Saves.write(full)) } }

    @Test
    fun `nothing gets lost in a save`() = assertEquals(full, Saves.read(Saves.write(full)))

    @Test
    fun `saves of every released version still open`() {
        val files = File("src/test/resources/saves").listFiles().orEmpty().sortedBy { it.name }
        assertEquals("one file for each version", Hero.VERSION, files.size)
        files.forEach { file ->
            val hero = Saves.read(file.readText())
            assertNotNull("${file.name} no longer opens", hero)
            assertEquals("Žan", hero!!.name)
            assertEquals(420, hero.xp)
            assertEquals(3, hero.count("remedy"))
            assertTrue(World(content).quests(hero).isNotEmpty())
        }
        val seventh = full.copy(practice = emptyMap(), schooled = emptyMap())
        val sixth = seventh.copy(outbox = full.outbox.take(1), deals = emptyList(), contests = emptyMap(), ribbons = emptyMap(), duels = emptyMap())
        val fifth = sixth.copy(draught = null, draughtUntil = 0, brew = null, deepest = emptyMap())
        val fourth = fifth.copy(marks = emptyList(), chest = emptyMap(), reaped = emptyMap(), shelf = emptyList(), pets = emptyMap(), pet = null, shy = emptyMap())
        val third = fourth.copy(mealUntil = 0, beasts = emptyMap(), depth = -1, pot = null)
        val second = third.copy(skills = emptyMap(), unlocked = emptySet(), catches = emptyMap(), patches = emptyMap(), foes = emptyMap(), work = null)
        assertEquals("version 1 is read completely", second.copy(learned = emptySet()), Saves.read(files[0].readText()))
        assertEquals("version 2 is read completely", second, Saves.read(files[1].readText()))
        assertEquals("version 3 is read completely", third, Saves.read(files[2].readText()))
        assertEquals("version 4 is read completely", fourth, Saves.read(files[3].readText()))
        assertEquals("version 5 is read completely", fifth, Saves.read(files[4].readText()))
        assertEquals("version 6 is read completely", sixth, Saves.read(files[5].readText()))
        assertEquals("version 7 is read completely", seventh, Saves.read(files[6].readText()))
        assertEquals("version 8 is read completely", full, Saves.read(files[7].readText()))
    }

    @Test
    fun `damaged and newer saves are refused, not guessed`() {
        assertNull(Saves.read(""))
        assertNull(Saves.read("{\"version\":1"))
        assertNull(Saves.read("{\"version\":999,\"name\":\"Žan\"}"))
    }
}
