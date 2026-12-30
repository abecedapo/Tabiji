package io.github.abecedapo.tabiji.anki

/** An Anki in memory. A card that was answered with Again comes back in the same session, all others are gone for today. */
class FakeAnki(vararg decks: Pair<String, List<AnkiCard>>) : AnkiSource {
    override val appName = "AnkiDroid"
    override val howToConnect = "AnkiDroid is not installed on this phone."
    var state = AnkiAccess.READY
    var broken = false
    private val names = decks.map { it.first }
    private val waiting = decks.associate { (name, cards) -> name to cards.toMutableList() }
    private val seen = decks.associate { it.first to mutableSetOf<Long>() }
    val answers = mutableListOf<Triple<Long, AnkiGrade, Long>>()

    private fun work() { if (broken) throw java.io.IOException("The collection is open somewhere else") }

    override fun access() = state
    override fun report(): AnkiReport { work(); return AnkiReport(names.mapIndexed { i, n -> waiting.getValue(n).let { c -> AnkiDeck(i + 1L, n, 0, c.count { !it.new }, c.count { it.new }) } }, seen.values.sumOf { it.size }) }
    override fun cards(deck: AnkiDeck, limit: Int): List<AnkiCard> { work(); return waiting.getValue(deck.name).take(limit) }
    override fun reviewed(deck: AnkiDeck): Set<Long> { work(); return seen.getValue(deck.name).toSet() }

    override fun answer(card: AnkiCard, grade: AnkiGrade, millis: Long): Boolean {
        work()
        val deck = names.firstOrNull { n -> waiting.getValue(n).any { it.note == card.note && it.ord == card.ord } } ?: return false
        val list = waiting.getValue(deck)
        list.removeAll { it.note == card.note && it.ord == card.ord }
        if (grade == AnkiGrade.AGAIN) list += card.copy(new = false)
        seen.getValue(deck) += card.note
        answers += Triple(card.note, grade, millis)
        return true
    }

    /** Somebody reviews in Anki itself. */
    fun outside(deck: String, count: Int) = repeat(count) { waiting.getValue(deck).removeFirst().let { seen.getValue(deck) += it.note } }

    companion object {
        fun card(note: Long, front: String, back: String, new: Boolean = false) = AnkiCard(note, 0, front, back, listOf("<10m", "2d", "5d", "12d"), new)
    }
}
