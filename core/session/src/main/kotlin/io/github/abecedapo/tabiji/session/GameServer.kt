package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Gift
import io.github.abecedapo.tabiji.world.Letter
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Report
import java.io.IOException

/** Everything the server says at once: the friend, and gifts from any time. */
data class Post(val letter: Letter?, val gifts: List<Gift>)

/** The save in the cloud. [data] is null when the caller already has this [revision]. */
data class CloudSave(val revision: Int, val label: String, val data: String?)

/** [stored] is false when another device saved in between. Then [revision] and [label] describe that save. */
data class PutAnswer(val stored: Boolean, val revision: Int, val label: String)

/** What a player has learned, in the cloud. [data] is null when the caller already has this [revision]. */
data class CloudStudy(val revision: Int, val data: String?)

/** [stored] is false when another device was faster. Then its work has to be joined first. */
data class StudyAnswer(val stored: Boolean, val revision: Int)

/** Friends, gifts, saves and second devices. Like the fights, every call blocks and is safe to repeat. */
interface GameServer : SessionTransport, CircleServer {
    /** A code for the friend. The same one until it is used or three days old. */
    @Throws(IOException::class, SessionException::class)
    fun inviteFriend(identity: Identity): String

    @Throws(IOException::class, SessionException::class)
    fun acceptFriend(identity: Identity, code: String)

    @Throws(IOException::class, SessionException::class)
    fun leaveFriend(identity: Identity)

    @Throws(IOException::class, SessionException::class)
    fun sync(identity: Identity, report: Report): Post

    @Throws(IOException::class, SessionException::class)
    fun sendGift(identity: Identity, parcel: Parcel)

    @Throws(IOException::class, SessionException::class)
    fun takeGift(identity: Identity, gift: String)

    /** Joins the friend who already waits at this fight, or starts to wait for them. */
    @Throws(IOException::class, SessionException::class)
    fun meet(identity: Identity, rulesVersion: Int, fighter: Card, foe: String): SessionInfo

    /** Stores the save if the cloud still has revision [base]. */
    @Throws(IOException::class, SessionException::class)
    fun putSave(identity: Identity, base: Int, label: String, data: String): PutAnswer

    @Throws(IOException::class, SessionException::class)
    fun getSave(identity: Identity, have: Int): CloudSave?

    @Throws(IOException::class, SessionException::class)
    fun putStudy(identity: Identity, base: Int, data: String): StudyAnswer

    @Throws(IOException::class, SessionException::class)
    fun getStudy(identity: Identity, have: Int): CloudStudy?

    /** Asks the friend how they remember this [card]. */
    @Throws(IOException::class, SessionException::class)
    fun askHelp(identity: Identity, id: String, card: String)

    @Throws(IOException::class, SessionException::class)
    fun answerHelp(identity: Identity, id: String, text: String)

    /** The explanation worked. */
    @Throws(IOException::class, SessionException::class)
    fun solveHelp(identity: Identity, id: String)

    /** Starts a study timer for both, or joins the one that is already running. */
    @Throws(IOException::class, SessionException::class)
    fun startTimer(identity: Identity, minutes: Int)

    @Throws(IOException::class, SessionException::class)
    fun stopTimer(identity: Identity)

    /** A code that lets one more device play this character. It works once, for ten minutes. */
    @Throws(IOException::class, SessionException::class)
    fun inviteDevice(identity: Identity): String

    @Throws(IOException::class, SessionException::class)
    fun claimDevice(code: String): Identity
}
