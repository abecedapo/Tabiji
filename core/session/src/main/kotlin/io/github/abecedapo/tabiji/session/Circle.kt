package io.github.abecedapo.tabiji.session

import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Deal
import io.github.abecedapo.tabiji.world.Parcel
import io.github.abecedapo.tabiji.world.Sheet
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import java.io.IOException

/** Who may see something. */
enum class Audience { EVERYONE, FRIENDS, NOBODY }

/** What this player shows of themselves, and to whom. [tag] is the player ID: it never changes and always finds its owner. */
data class Me(
    val id: String = "", val tag: String = "", val handle: String? = null, val about: String = "",
    val byName: Audience = Audience.EVERYONE, val profile: Audience = Audience.FRIENDS, val presence: Audience = Audience.FRIENDS,
    /** There is a code for the day when the only device is gone. */
    val recovery: Boolean = false,
)

/** How somebody is known to this player. */
enum class Relation { NONE, FRIEND, /** This player has asked them. */ ASKED, /** They have asked this player. */ ASKS }

/** Somebody else, with everything the server lets through. A missing [card] or [idle] is private and not unknown. */
data class Person(
    val id: String, val name: String, val handle: String? = null, val tag: String? = null, val about: String = "",
    val card: Card? = null, val sheet: Sheet? = null,
    /** Seconds since their game last spoke to the server. */
    val idle: Int? = null,
    val relation: Relation = Relation.FRIEND,
    val companion: Boolean = false, val unread: Int = 0, /** What came with a request. */ val note: String = "",
)

/** Somebody waits for this player, for a party or a duel. */
data class Call(val session: String, val host: String, val name: String, val foe: String, val size: Int, val members: Int, val version: Int)

/** What a friend reached in a contest. */
data class Score(val player: String, val day: Long, val kind: String, val points: Int)

data class Message(val seq: Long, val id: String, val mine: Boolean, val text: String, /** Seconds since it was sent. */ val ago: Int)

data class Blocked(val id: String, val name: String, val handle: String?)

/** Everything about friends at once. */
data class Circle(
    val me: Me = Me(), val friends: List<Person> = emptyList(), val asks: List<Person> = emptyList(), val blocked: List<Blocked> = emptyList(),
    val calls: List<Call> = emptyList(), val scores: List<Score> = emptyList(), val trades: List<Trade> = emptyList(),
    /** The names behind the gifts, by the id of the gift. */
    val givers: Map<String, String> = emptyMap(),
)

enum class Complaint { INSULT, UNWANTED, NAME, OTHER }

/** Friends, messages, trades and parties. Every call blocks and is safe to repeat, like all the others. */
interface CircleServer {
    /** [sheet] is what the own profile shows from now on. */
    @Throws(IOException::class, SessionException::class)
    fun circle(identity: Identity, sheet: Sheet): Circle

    @Throws(IOException::class, SessionException::class)
    fun setHandle(identity: Identity, handle: String)

    @Throws(IOException::class, SessionException::class)
    fun setProfile(identity: Identity, about: String, byName: Audience, profile: Audience, presence: Audience)

    @Throws(IOException::class, SessionException::class)
    fun find(identity: Identity, text: String): List<Person>

    @Throws(IOException::class, SessionException::class)
    fun askFriendship(identity: Identity, person: String, note: String)

    @Throws(IOException::class, SessionException::class)
    fun answerFriendship(identity: Identity, person: String, yes: Boolean)

    /** Ends a friendship, or takes a request back. */
    @Throws(IOException::class, SessionException::class)
    fun endFriendship(identity: Identity, person: String)

    @Throws(IOException::class, SessionException::class)
    fun block(identity: Identity, person: String, on: Boolean)

    @Throws(IOException::class, SessionException::class)
    fun report(identity: Identity, id: String, person: String, reason: Complaint, message: String?)

    @Throws(IOException::class, SessionException::class)
    fun say(identity: Identity, id: String, person: String, text: String)

    /** Everything after [after], and marks it as read. */
    @Throws(IOException::class, SessionException::class)
    fun messages(identity: Identity, person: String, after: Long): List<Message>

    /** A gift to the friend in [Parcel.to]. */
    @Throws(IOException::class, SessionException::class)
    fun giveTo(identity: Identity, parcel: Parcel)

    @Throws(IOException::class, SessionException::class)
    fun offerTrade(identity: Identity, deal: Deal)

    /** Answers with what the trade has become, which may be something else. */
    @Throws(IOException::class, SessionException::class)
    fun endTrade(identity: Identity, trade: String, state: TradeState): TradeState

    @Throws(IOException::class, SessionException::class)
    fun enterContest(identity: Identity, day: Long, kind: String, points: Int)

    /** Calls [friends] together. With a [size] of two it begins with the second one, above that when the host says so. */
    @Throws(IOException::class, SessionException::class)
    fun openParty(identity: Identity, rulesVersion: Int, fighter: Card, foe: String, size: Int, friends: List<String>): SessionInfo

    @Throws(IOException::class, SessionException::class)
    fun joinParty(identity: Identity, session: String, rulesVersion: Int, fighter: Card): SessionInfo

    @Throws(IOException::class, SessionException::class)
    fun leaveParty(identity: Identity, session: String)

    /** Begins with everybody who is there. */
    @Throws(IOException::class, SessionException::class)
    fun startParty(identity: Identity, session: String): SessionInfo

    /** A long code to write down. The one before stops working. */
    @Throws(IOException::class, SessionException::class)
    fun makeRecovery(identity: Identity): String

    @Throws(IOException::class, SessionException::class)
    fun recover(code: String): Identity

    /** Removes this player from the server, with everything that belongs to them. There is no way back. */
    @Throws(IOException::class, SessionException::class)
    fun deleteAccount(identity: Identity)
}
