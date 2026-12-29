package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.rules.Patience
import io.github.abecedapo.tabiji.rules.Taming
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.add
import io.github.abecedapo.tabiji.world.bathe
import io.github.abecedapo.tabiji.world.BEDS
import io.github.abecedapo.tabiji.world.befriend
import io.github.abecedapo.tabiji.world.donate
import io.github.abecedapo.tabiji.world.dye
import io.github.abecedapo.tabiji.world.feed
import io.github.abecedapo.tabiji.world.fetch
import io.github.abecedapo.tabiji.world.harvest
import io.github.abecedapo.tabiji.world.lead
import io.github.abecedapo.tabiji.world.lure
import io.github.abecedapo.tabiji.world.plant
import io.github.abecedapo.tabiji.world.rename
import io.github.abecedapo.tabiji.world.show
import io.github.abecedapo.tabiji.world.shy
import io.github.abecedapo.tabiji.world.stow
import io.github.abecedapo.tabiji.world.teach
import io.github.abecedapo.tabiji.world.train
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A meeting with a shy animal. Whoever leaves in the middle of it has lost a bit of food. */
data class TameRun(val pet: String, val taming: Taming? = null, /** What the player did last. */ val did: Patience? = null, val news: List<News> = emptyList())

/** The house, the museum and the animals. What is shared travels to the friend at once. */
class HomeDesk internal constructor(
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    private val random: Random,
    private val tellFriend: () -> Unit,
    private val become: (Result, Boolean) -> Unit,
) {
    private val now: GameState get() = state.value

    private inline fun act(change: (io.github.abecedapo.tabiji.world.Hero) -> Result) { now.hero?.let { become(change(it), true) } }
    private inline fun shared(change: (io.github.abecedapo.tabiji.world.Hero) -> Result) { act(change); tellFriend() }

    // ---- The house

    fun add(room: String) = shared { world.add(it, room) }
    fun plant(bed: Int, crop: String) = shared { world.plant(it, bed, crop, now.now) }
    fun harvest() = act { h -> (0 until BEDS).fold(Result(h)) { r, i -> world.harvest(r.hero, i, now.now).let { Result(it.hero, r.news + it.news) } } }
    fun stow(item: String, count: Int) = act { world.stow(it, item, count) }
    fun fetch(item: String, count: Int) = act { world.fetch(it, item, count) }
    fun show(item: String) = act { world.show(it, item) }
    fun bathe() = act { world.bathe(it, now.now) }
    fun donate(item: String) = shared { world.donate(it, item) }

    // ---- Animals

    fun feed(pet: String, food: String) = act { world.feed(it, pet, food, now.now) }
    fun train(pet: String) = act { world.train(it, pet, now.now) }
    fun lead(pet: String?) = act { Result(world.lead(it, pet, now.now)) }
    fun rename(pet: String, name: String) = act { Result(world.rename(it, pet, name)) }
    fun dye(pet: String, coat: String?) = act { Result(world.dye(it, pet, coat)) }
    fun teach(pet: String, level: Int, ability: String) = act { Result(world.teach(it, pet, level, ability)) }

    /** Somebody shy stands at this place. */
    fun approach() {
        val pet = now.hero?.let { world.shy(it, now.now) } ?: return
        state.update { it.copy(screen = Screen.TAMING, taming = TameRun(pet.id)) }
    }

    fun lure(food: String) {
        val hero = now.hero ?: return
        val run = now.taming?.takeIf { it.taming == null } ?: return
        val (result, taming) = world.lure(hero, run.pet, food, now.now, random) ?: return
        become(result, false)
        state.update { it.copy(taming = run.copy(taming = taming)) }
    }

    fun patience(p: Patience) {
        val hero = now.hero ?: return
        val run = now.taming ?: return
        val taming = run.taming?.takeIf { !it.over }?.answer(p) ?: return
        val result = if (taming.over) world.befriend(hero, run.pet, taming, now.now) else null
        if (result != null) become(result, false)
        state.update { it.copy(taming = run.copy(taming = taming, did = p, news = result?.news.orEmpty())) }
    }
}
