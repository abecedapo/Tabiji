package io.github.abecedapo.tabiji.game

import kotlinx.coroutines.flow.StateFlow

enum class UpdateState {
    /** This version of the game cannot replace itself, for example on a phone. */
    UNAVAILABLE,
    UNKNOWN, LOOKING, LOADING,

    /** This is the newest one. */
    CURRENT,

    /** The new version is there and begins with the next start. */
    READY,

    /** There is a new version, but it has to be fetched by hand. */
    BY_HAND,
    FAILED,
}

data class Update(val state: UpdateState, /** The new version. */ val version: String = "")

/** Looks for new versions of the game. */
interface Updates {
    val state: StateFlow<Update>
    fun look()
    fun restartNow()
}
