package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.rules.FightEvent
import io.github.abecedapo.tabiji.rules.Outcome
import io.github.abecedapo.tabiji.world.News

/** Every sound of the game. The files have the same names, see tools/sound.py. */
enum class Sound {
    TAP, PAGE, STEPS, RIGHT, WRONG, NEW, LATE, HIT, GRAZE, CRITICAL, SPELL, BLOCK, HURT, STAGGER, HEAL, WIN, LOSE, QUEST, DONE, LEVEL, ITEM, PLOP, ANVIL, PICK;

    val file: String get() = "${name.lowercase()}.wav"
}

/** Plays sounds. A device without a speaker simply stays silent. */
interface Sounds {
    /** [volume] goes from 0 to 1. */
    fun play(sound: Sound, volume: Float)
}

object NoSounds : Sounds { override fun play(sound: Sound, volume: Float) = Unit }

/**
 * What one hears when the game goes from one state to the next. Nothing else in the game knows about sounds, so none can
 * be forgotten or play twice. Usually it is one sound, and never more than two at once.
 */
fun heard(before: GameState, now: GameState): List<Sound> {
    if (before === now) return emptyList()
    val all = mutableListOf<Sound>()
    // Fights: only the most important thing of a round.
    val rounds = now.rounds - before.rounds
    val round = now.lastRound
    if (rounds > 0 && round != null && before.fight != null) {
        val me = now.fightSeat
        val events = round.events
        val ended = events.filterIsInstance<FightEvent.Ended>().firstOrNull()
        events.mapNotNull { e ->
            when (e) {
                is FightEvent.Hit -> if (e.spell) Sound.SPELL else if (e.weak) Sound.GRAZE else if (e.critical) Sound.CRITICAL else Sound.HIT
                is FightEvent.Struck -> if (e.seat == me || now.fight?.fighters?.size == 1) (if (e.half) Sound.BLOCK else Sound.HURT) else null
                is FightEvent.Blocked, is FightEvent.Returned -> Sound.BLOCK
                is FightEvent.Healed -> Sound.HEAL
                is FightEvent.StanceBroken, is FightEvent.Bowed, is FightEvent.Scattered -> Sound.STAGGER
                is FightEvent.Shocked -> Sound.HURT
                else -> null
            }
        }.maxByOrNull { WEIGHT.indexOf(it) }?.let(all::add)
        if (ended != null) all += if (ended.outcome == Outcome.WON) Sound.WIN else Sound.LOSE
    }
    if (now.asking?.teaches == true && before.asking?.turn != now.asking.turn) all += Sound.NEW
    if (now.asking?.late == true && before.asking?.late == false) all += Sound.LATE
    // Lessons, the check and the daily quests.
    val said = now.study.running?.verdict
    if (said != null && before.study.running?.verdict == null) all += if (said.good) Sound.RIGHT else Sound.WRONG
    if (now.check != null && before.check != null && now.check.asked > before.check.asked) all += if (now.check.done) Sound.DONE else Sound.TAP
    val dare = now.dare
    if (dare != null && before.dare?.nth == dare.nth) {
        if (dare.over && !before.dare.over) all += if (dare.lost) Sound.LOSE else Sound.DONE
        else if (dare.slips > before.dare.slips) all += Sound.WRONG
        else if (dare.at > before.dare.at && before.dare.verdict == null) all += Sound.RIGHT
    }
    if (now.ended != null && before.ended == null && now.ended.kind.silent) all += if ((now.ended.standing?.ordinal ?: 9) >= 2) Sound.DONE else Sound.LOSE
    // The world.
    if (now.newsId != before.newsId) now.news.mapNotNull(::told).maxByOrNull { WEIGHT.indexOf(it) }?.let(all::add)
    if (now.gained.size > before.gained.size && rounds == 0) all += Sound.DONE
    if (now.hero != null && before.hero != null && now.hero.place != before.hero.place && now.screen == Screen.WORLD) all += Sound.STEPS
    else if (now.screen != before.screen && rounds == 0 && all.isEmpty()) all += Sound.PAGE
    // Work with the hands.
    if (now.digging != null && before.digging != null && now.digging.shaft != before.digging.shaft) all += Sound.PICK
    if (now.fishing?.line != null && before.fishing != null && before.fishing.line == null) all += Sound.PLOP
    if (now.screen == Screen.WORKSHOP && before.hero?.work != null && now.hero?.work != before.hero.work) all += Sound.ANVIL
    val fought = now.duel?.rounds?.size ?: 0
    if (fought > (before.duel?.rounds?.size ?: 0) && before.duel != null) all += Sound.HIT
    return all.distinct().sortedByDescending { WEIGHT.indexOf(it) }.take(2)
}

private fun told(news: News): Sound? = when (news) {
    is News.Level, is News.Grown, is News.Better -> Sound.LEVEL
    is News.Finished, is News.Unlocked, is News.Tamed, is News.Built -> Sound.DONE
    is News.Started, is News.Stepped, is News.Opened, is News.Schooled -> Sound.QUEST
    is News.Got, is News.Coins, is News.First, is News.Record, is News.Donated -> Sound.ITEM
    else -> null
}

/** What matters more comes later, and drowns out the rest. */
private val WEIGHT = listOf(
    Sound.TAP, Sound.PAGE, Sound.STEPS, Sound.LATE, Sound.GRAZE, Sound.PICK, Sound.PLOP, Sound.ANVIL, Sound.HIT, Sound.BLOCK, Sound.HEAL, Sound.HURT, Sound.CRITICAL, Sound.SPELL, Sound.STAGGER,
    Sound.RIGHT, Sound.WRONG, Sound.NEW, Sound.ITEM, Sound.QUEST, Sound.DONE, Sound.LEVEL, Sound.LOSE, Sound.WIN,
)
