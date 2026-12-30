package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import java.io.IOException

/** A guest account. The secret never leaves the phone except to prove who is asking. */
data class Identity(val playerId: String, val secret: String)

data class SessionInfo(
    val sessionId: String,
    val code: String,
    val seed: Long,
    val size: Int,
    val seat: Int,
    val foe: String = "boar",
    /** The host has not started yet. */
    val gathering: Boolean = false,
)

/** [fighter] is what the player brought along. Without it, the player is a standard fighter. */
data class Member(val seat: Int, val name: String, val idleSeconds: Int, val fighter: Card? = null)

/** One line of the numbered list that both phones replay. Numbers run 1, 2, 3 without gaps. */
data class ActionRow(val seq: Int, val round: Int, val seat: Int, val move: String, val automatic: Boolean)

data class CheckRow(val round: Int, val seat: Int, val checksum: String)

data class Snapshot(
    val playing: Boolean,
    val members: List<Member>,
    val actions: List<ActionRow>,
    val checks: List<CheckRow>,
    /** Newest round with at least one choice, and how long ago its first choice arrived. */
    val openRound: Int,
    val openRoundSeconds: Int,
    /** How many take part. A party that still gathers may begin with fewer than it called. */
    val size: Int = members.size,
    val seat: Int = 0,
)

/** The server understood the request and said no. Trying again will not help. */
class SessionException(val reason: Reason) : Exception(reason.name) {
    enum class Reason { CODE_NOT_FOUND, SESSION_FULL, OTHER_VERSION, NOT_ALLOWED, TOO_MANY, OWN_CODE, ALREADY_PAIRED, NO_FRIEND, BAD_NAME, NAME_TAKEN, TOO_SOON, UNKNOWN }
}

/**
 * Every call blocks, and may fail with [IOException] when the connection drops. A failed call may
 * still have reached the server, so all of them are safe to repeat.
 */
interface SessionTransport {
    @Throws(IOException::class, SessionException::class)
    fun register(name: String): Identity

    @Throws(IOException::class, SessionException::class)
    fun create(identity: Identity, rulesVersion: Int, size: Int, fighter: Card? = null): SessionInfo

    @Throws(IOException::class, SessionException::class)
    fun join(identity: Identity, code: String, rulesVersion: Int, fighter: Card? = null): SessionInfo

    @Throws(IOException::class, SessionException::class)
    fun poll(identity: Identity, sessionId: String, afterSeq: Int): Snapshot

    /** The first move for a seat and round wins; later ones are ignored. */
    @Throws(IOException::class, SessionException::class)
    fun act(identity: Identity, sessionId: String, round: Int, move: String)

    @Throws(IOException::class, SessionException::class)
    fun check(identity: Identity, sessionId: String, round: Int, checksum: String)

    /** Asks the server to guard for everyone still missing. It agrees only after [FILL_SECONDS]. */
    @Throws(IOException::class, SessionException::class)
    fun fillMissing(identity: Identity, sessionId: String, round: Int): Boolean

    companion object {
        const val FILL_SECONDS = 30
    }
}
