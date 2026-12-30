package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.anki.AnkiAccess
import io.github.abecedapo.tabiji.anki.AnkiCard
import io.github.abecedapo.tabiji.anki.AnkiDeck
import io.github.abecedapo.tabiji.anki.AnkiGrade
import io.github.abecedapo.tabiji.anki.AnkiSource
import io.github.abecedapo.tabiji.learn.Branch
import io.github.abecedapo.tabiji.learn.DeckChoice
import io.github.abecedapo.tabiji.learn.Decks
import io.github.abecedapo.tabiji.learn.Study
import io.github.abecedapo.tabiji.world.CARDS_A_DAY
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.carded
import io.github.abecedapo.tabiji.world.practised
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A card and the deck it came from. */
data class Drawn(val deck: DeckChoice, val card: AnkiCard)

/** The player's own cards. They live in Anki, and this is only the table on which they are turned over. */
data class CardTable(
    val access: AnkiAccess? = null,
    val decks: List<AnkiDeck>? = null,
    val working: Boolean = false,
    val problem: String? = null,
    /** Cards are being turned over. */
    val running: Boolean = false,
    val queue: List<Drawn> = emptyList(),
    /** The answer is visible. */
    val open: Boolean = false,
    val shownAt: Long = 0,
    /** Answers since the start of this run, how many of them counted, and how many came too fast for that. */
    val answered: Int = 0,
    val counted: Int = 0,
    val quick: Int = 0,
    /** Reviews that were done in the other app and have just been counted. */
    val outside: Int = 0,
    val earned: List<News> = emptyList(),
) {
    val card: Drawn? get() = queue.firstOrNull()
    val finished: Boolean get() = running && !working && queue.isEmpty()
}

/**
 * Cards from the player's own decks. Anki keeps the schedule: this asks what is due, shows it and hands the answer back.
 * A reward hangs on a note and a day, so the same review is never paid twice, wherever it was done.
 */
class CardDesk internal constructor(
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    private val desk: StudyDesk,
    private val scope: CoroutineScope,
    private val away: CoroutineDispatcher,
    private val clock: () -> Long,
    private val become: (Result, Boolean) -> Unit,
) {
    private var source: AnkiSource? = null
    private val now: GameState get() = state.value
    private val table: CardTable get() = now.cards
    private val decks: Decks get() = now.study.decks

    private fun table(change: (CardTable) -> CardTable) = state.update { it.copy(cards = change(it.cards)) }

    // ---- Decks

    /** Looks for Anki and its decks, and counts what was reviewed over there. */
    fun look(source: AnkiSource) {
        this.source = source
        work {
            val access = source.access()
            val report = if (access == AnkiAccess.READY) source.report() else null
            val done = if (report != null && decks.outside) chosen(report.decks).map { (choice, deck) -> choice to source.reviewed(deck) } else emptyList();
            {
                table { it.copy(access = access, decks = report?.decks) }
                outside(done)
            }
        }
    }

    private fun chosen(all: List<AnkiDeck>): List<Pair<DeckChoice, AnkiDeck>> = decks.chosen.filter { it.active }.mapNotNull { c -> (all.firstOrNull { it.id == c.id } ?: all.firstOrNull { it.name == c.name })?.let { c to it } }

    /** Uses a deck or puts it aside. What it teaches is guessed from its name, and can be changed. */
    fun toggle(deck: AnkiDeck) {
        val old = decks.chosen.firstOrNull { it.id == deck.id }
        settle(if (old != null) decks.copy(chosen = decks.chosen.map { if (it.id == deck.id) it.copy(active = !it.active, name = deck.name) else it }) else decks.copy(chosen = decks.chosen + DeckChoice(deck.id, deck.name, guess(deck.name))))
    }

    fun teaches(deck: Long, branch: Branch) = settle(decks.copy(chosen = decks.chosen.map { if (it.id == deck) it.copy(branch = branch) else it }))
    fun fresh(count: Int) = settle(decks.copy(fresh = count.coerceIn(0, 100)))
    fun outside(on: Boolean) = settle(decks.copy(outside = on))

    private fun settle(new: Decks) = desk.keep(now.study.copy(decks = new.copy(at = clock())))

    private fun guess(name: String): Branch = name.lowercase().let { n ->
        when {
            listOf("kanji", "漢字", "rtk", "heisig", "radical").any { it in n } -> Branch.KANJI
            listOf("grammar", "文法", "bunpo", "bunpou").any { it in n } -> Branch.GRAMMAR
            listOf("reading", "sentence", "読", "kana").any { it in n } -> Branch.READING
            else -> Branch.VOCABULARY
        }
    }

    // ---- Turning cards over

    fun begin() {
        table { it.copy(running = true, queue = emptyList(), open = false, answered = 0, counted = 0, quick = 0, outside = 0, earned = emptyList(), problem = null) }
        fill()
    }

    /** Back to the decks. Everything answered so far is in Anki already. */
    fun stop() {
        table { it.copy(running = false, queue = emptyList(), open = false) }
        source?.let(::look)
    }

    private fun fill() {
        val anki = source ?: return
        val day = now.day
        work {
            val report = anki.report()
            var next = emptyList<Drawn>()
            for ((choice, deck) in chosen(report.decks)) {
                val seen = now.study.fresh.on(day)
                var room = decks.fresh - seen.size
                // New cards only up to the limit of this game. The limit of the deck was applied by Anki already.
                next = anki.cards(deck, BATCH).filter { c -> !c.new || c.key in seen || room-- > 0 }.map { Drawn(choice, it) }
                if (next.isNotEmpty()) break
            };
            {
                table { it.copy(queue = next, open = false, decks = report.decks) }
                shown()
            }
        }
    }

    /** The clock of a card starts when it is on the screen. */
    private fun shown() {
        val card = table.card?.card ?: return
        if (card.new) desk.keep(now.study.let { it.copy(fresh = it.fresh.with(now.day, listOf(card.key))) })
        table { it.copy(shownAt = clock()) }
    }

    fun reveal() = table { it.copy(open = true) }

    fun answer(grade: AnkiGrade) {
        val pulled = table.card ?: return
        val anki = source ?: return
        if (!table.open || table.working) return
        val millis = clock() - table.shownAt
        work {
            val taken = anki.answer(pulled.card, grade, millis);
            {
                if (taken) count(pulled, millis)
                table { it.copy(queue = it.queue.drop(1), open = false, answered = it.answered + if (taken) 1 else 0, problem = if (taken) null else "${anki.appName} no longer knows this card. It was left out.") }
                if (table.queue.isEmpty()) fill() else shown()
            }
        }
    }

    // ---- Rewards

    /** Whoever answers in less than a second has not read the card. Anki gets the answer all the same. */
    private fun count(pulled: Drawn, millis: Long) {
        val note = "${pulled.card.note}"
        val seen = now.study.carded.on(now.day)
        if (note in seen) return
        if (millis < READ) {
            desk.keep(now.study.let { it.copy(carded = it.carded.with(now.day, listOf(note + QUICK))) })
            return table { it.copy(quick = it.quick + 1) }
        }
        pay(pulled.deck.branch, listOf(note))
        table { it.copy(counted = it.counted + 1) }
    }

    private fun outside(done: List<Pair<DeckChoice, Set<Long>>>) {
        var sum = 0
        for ((choice, notes) in done) {
            val seen = now.study.carded.on(now.day)
            val new = notes.map { "$it" }.filter { it !in seen && it + QUICK !in seen }
            if (new.isNotEmpty()) pay(choice.branch, new)
            sum += new.size
        }
        if (sum > 0) table { it.copy(outside = sum) }
    }

    private fun pay(branch: Branch, notes: List<String>) {
        val day = now.day
        desk.keep(now.study.let { it.copy(carded = it.carded.with(day, notes)) })
        val hero = now.hero ?: return
        val grown = world.practised(hero, branch.helps, notes.size, day)
        val paid = world.carded(grown.hero, day, now.study.reviewedCards(day))
        become(paid.copy(news = grown.news + paid.news), false)
        table { it.copy(earned = it.earned + grown.news + paid.news) }
    }

    // ---- Talking to the other app

    /** Runs [ask] away from the screen, and what it returns back on it. One thing at a time. */
    private fun work(ask: suspend () -> () -> Unit) {
        if (table.working) return
        table { it.copy(working = true, problem = null) }
        scope.launch {
            val then = try {
                withContext(away) { ask() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val app = source?.appName ?: "Anki"
                { table { it.copy(running = false, queue = emptyList(), problem = "$app did not answer: ${e.message ?: "no reason given"}. Open $app once, then try again.") } }
            }
            table { it.copy(working = false) }
            then()
        }
    }

    companion object {
        private const val BATCH = 20
        private const val READ = 1000L

        /** Behind the number of a note that was answered too fast. It is not paid, and not counted from outside either. */
        internal const val QUICK = "!"
        const val MOST = CARDS_A_DAY
    }
}

private val AnkiCard.key: String get() = "$note:$ord"

/** Cards of the player's own decks that counted on this day. */
fun Study.reviewedCards(day: Long): Int = carded.on(day).count { !it.endsWith(CardDesk.QUICK) }
