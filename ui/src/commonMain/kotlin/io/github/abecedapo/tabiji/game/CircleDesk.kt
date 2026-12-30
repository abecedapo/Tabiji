package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.session.Audience
import io.github.abecedapo.tabiji.session.Call
import io.github.abecedapo.tabiji.session.Circle
import io.github.abecedapo.tabiji.session.Complaint
import io.github.abecedapo.tabiji.session.DuelRounds
import io.github.abecedapo.tabiji.session.GameServer
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.Me
import io.github.abecedapo.tabiji.session.Member
import io.github.abecedapo.tabiji.session.Message
import io.github.abecedapo.tabiji.session.Person
import io.github.abecedapo.tabiji.session.Relation
import io.github.abecedapo.tabiji.session.SessionException
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.world.Card
import io.github.abecedapo.tabiji.world.Hero
import io.github.abecedapo.tabiji.world.News
import io.github.abecedapo.tabiji.world.Result
import io.github.abecedapo.tabiji.world.Trade
import io.github.abecedapo.tabiji.world.TradeState
import io.github.abecedapo.tabiji.world.World
import io.github.abecedapo.tabiji.world.agree
import io.github.abecedapo.tabiji.world.dealt
import io.github.abecedapo.tabiji.world.offer
import io.github.abecedapo.tabiji.world.settleTrades
import io.github.abecedapo.tabiji.world.sheet
import io.github.abecedapo.tabiji.world.takeBack
import io.github.abecedapo.tabiji.world.told
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Something the player wrote that has not arrived yet. */
data class Saying(val id: String, val to: String, val text: String)

/** Friends gather for a fight, or for a way through the dark. The host sees who has come and decides when it begins. */
data class PartyRun(val info: SessionInfo, val foe: String, val members: List<Member> = emptyList(), val seat: Int = 0, /** Everybody who was called, for the host. */ val called: List<String> = emptyList(), val gone: Boolean = false) {
    val host: Boolean get() = seat == 0
}

/** What this device knows about everybody else. */
data class CircleView(
    /** Null until the server has answered once. */
    val circle: Circle? = null,
    val connected: Boolean = false,
    /** Whose page is open. */
    val person: Person? = null,
    /** What the last search has found, or null before one. */
    val found: List<Person>? = null,
    val chats: Map<String, List<Message>> = emptyMap(),
    val saying: List<Saying> = emptyList(),
    /** What a party is being called for, before anybody was asked. */
    val calling: String? = null,
    val party: PartyRun? = null,
    /** The code to write down, as long as its page is open. */
    val recovery: String? = null,
) {
    val me: Me get() = circle?.me ?: Me()
    val friends: List<Person> get() = circle?.friends.orEmpty()
    fun friend(id: String): Person? = friends.firstOrNull { it.id == id }

    /** The newest that is known about the open page. */
    val open: Person? get() = person?.let { p -> friend(p.id) ?: circle?.asks?.firstOrNull { it.id == p.id } ?: p }

    /** Trades that wait for an answer of this player. */
    val offers: List<Trade> get() = circle?.trades.orEmpty().filter { !it.mine && it.state == TradeState.OPEN }
    val asked: List<Person> get() = circle?.asks.orEmpty().filter { it.relation == Relation.ASKS }

    /** Something waits here for the player. */
    val waits: Boolean get() = asked.isNotEmpty() || offers.isNotEmpty() || circle?.calls.orEmpty().isNotEmpty() || friends.any { it.unread > 0 }
}

/** Plays right now, as far as they let others see it. */
val Person.awake: Boolean get() = (idle ?: Int.MAX_VALUE) < AWAKE

/** The circle is asked less often than the companion. */
private const val AWAKE = 60

/** Friends, messages, trades, profiles and parties. Everything in here needs the server, and nothing else in the game needs it. */
class CircleDesk internal constructor(
    private val memory: Memory,
    private val state: MutableStateFlow<GameState>,
    private val world: World,
    private val server: GameServer?,
    private val network: CoroutineDispatcher,
    private val desk: StudyDesk,
    /** Runs one request, and explains when it fails. */
    private val ask: (suspend () -> Unit) -> Unit,
    private val identity: suspend (GameServer) -> Identity,
    /** The next look at the server should come soon. */
    private val hurry: () -> Unit,
    /** The party is complete and its game begins. */
    private val begin: (SessionInfo, Identity) -> Unit,
    private val become: (Result, Boolean) -> Unit,
) {
    private val now: GameState get() = state.value
    private val view: CircleView get() = now.circle
    private fun change(change: (CircleView) -> CircleView) = state.update { it.copy(circle = change(it.circle)) }

    /** Someone who watches the page of the friends wants to see at once what happens there. */
    internal val pause: Long
        get() = when {
            now.screen == Screen.CHAT -> 2_500L
            now.screen in LIVELY -> 5_000L
            // The first look comes as soon as the server knows this player.
            view.circle == null && memory.identity == null -> 2_000L
            view.friends.isEmpty() && view.circle?.asks.orEmpty().isEmpty() -> 40_000L
            else -> 20_000L
        }

    private fun request(after: () -> Unit = {}, call: (GameServer, Identity) -> Unit) {
        val s = server ?: return
        ask {
            val me = identity(s)
            withContext(network) { call(s, me) }
            after()
            hurry()
        }
    }

    // ---- The regular talk

    private class Heard(val circle: Circle, val dealt: List<String>, val refused: List<String>, val told: Map<String, Long>, val said: List<String>, val lost: Boolean, val chat: Pair<String, List<Message>>?)

    /** One round with the server. The hero may change while it runs, so its answers are applied to the newest one. */
    internal suspend fun meet() {
        val s = server ?: return
        val hero = now.hero ?: return
        val me = memory.identity ?: return
        val chat = view.person?.id?.takeIf { now.screen == Screen.CHAT }
        val saying = view.saying
        val heard = try {
            withContext(network) { talk(s, me, hero, chat, saying) }
        } catch (_: IOException) {
            null
        } catch (_: SessionException) {
            null
        }
        if (heard == null) return change { it.copy(connected = false) }
        apply(heard)
    }

    private fun talk(s: GameServer, me: Identity, hero: Hero, chat: String?, saying: List<Saying>): Heard {
        val refused = mutableListOf<String>()
        val dealt = hero.deals.filter { !it.sent }.mapNotNull { d ->
            try {
                if (d.mine) s.offerTrade(me, d) else s.endTrade(me, d.id, TradeState.DONE)
                d.id
            } catch (e: SessionException) {
                // Too many today is no reason to give it up.
                if (e.reason != SessionException.Reason.TOO_MANY) refused += d.id
                null
            }
        }
        val told = hero.contests.filter { !it.value.sent }.mapNotNull { (kind, e) -> runCatchingRefusal { s.enterContest(me, e.day, kind, e.points) }?.let { kind to e.day } }.toMap()
        var lost = false
        val said = saying.mapNotNull { w ->
            try {
                s.say(me, w.id, w.to, w.text)
                w.id
            } catch (e: SessionException) {
                if (e.reason == SessionException.Reason.TOO_MANY) null else { lost = true; w.id }
            }
        }
        val circle = s.circle(me, world.sheet(hero, now.study.shares))
        val news = chat?.takeIf { c -> circle.friends.any { it.id == c } }?.let { c -> runCatchingRefusal { s.messages(me, c, view.chats[c]?.lastOrNull()?.seq ?: 0) }?.let { c to it } }
        return Heard(circle, dealt, refused, told, said, lost, news)
    }

    private fun <T> runCatchingRefusal(call: () -> T): T? = try { call() } catch (_: SessionException) { null }

    private fun apply(heard: Heard) {
        val hero = now.hero ?: return
        val before = view.circle
        // A game that this device plays or has played is no call any more.
        val circle = heard.circle.let { c -> c.copy(calls = c.calls.filter { it.session != memory.session?.sessionId && "fight.${it.session}" !in hero.claimed && it.session != view.party?.info?.sessionId }) }
        var result = Result(world.told(world.dealt(hero, heard.dealt), heard.told))
        fun then(next: (Hero) -> Result) { result = next(result.hero).let { Result(it.hero, result.news + it.news) } }
        // What was settled is said first, so that the things that follow have a reason.
        val ended = circle.trades.filter { t -> t.state != TradeState.OPEN && hero.deals.any { it.id == t.id } }
        then { h -> Result(h, ended.map { News.Said(when (it.state) { TradeState.DONE -> if (it.mine) "${it.name} agrees to your trade." else "The trade with ${it.name} is done."; TradeState.DECLINED -> "${it.name} does not want to trade."; else -> "The trade with ${it.name} is off." }) }) }
        then { h -> world.settleTrades(h, circle.trades) }
        heard.refused.forEach { id -> then { h -> world.takeBack(h, id).let { if (it.hero == h) it else Result(it.hero, listOf(News.Said("This trade is not possible any more.")) + it.news) } } }
        // The server has forgotten about it.
        result.hero.deals.filter { it.sent && it.id !in heard.dealt && circle.trades.none { t -> t.id == it.id } }.forEach { d -> then { h -> world.takeBack(h, d.id) } }
        if (heard.lost) then { Result(it, listOf(News.Said("Your message could not be delivered. You are not friends any more."))) }
        if (before != null) then { Result(it, changes(before, circle)) }
        become(result, result.news.isNotEmpty())
        change { v ->
            val chat = heard.chat?.let { (who, new) -> who to (v.chats[who].orEmpty() + new).distinctBy { it.seq }.sortedBy { it.seq } }
            v.copy(circle = if (chat == null) circle else circle.copy(friends = circle.friends.map { if (it.id == chat.first) it.copy(unread = 0) else it }), connected = true, chats = if (chat == null) v.chats else v.chats + chat, saying = v.saying.filter { it.id !in heard.said })
        }
        // More of what was written here waits on the server.
        if (heard.said.isNotEmpty() && heard.chat != null) hurry()
    }

    /** What is new since the last look, in words. */
    private fun changes(old: Circle, new: Circle): List<News> = buildList {
        val known = old.friends.associateBy { it.id }
        new.asks.filter { a -> a.relation == Relation.ASKS && old.asks.none { it.id == a.id && it.relation == Relation.ASKS } }.forEach { add("${it.name} would like to be your friend.") }
        new.friends.filter { it.id !in known && !it.companion }.forEach { add("${it.name} is your friend now.") }
        new.friends.filter { f -> f.unread > (known[f.id]?.unread ?: 0) && !(now.screen == Screen.CHAT && view.person?.id == f.id) }.forEach { add("${it.name} has written to you.") }
        new.trades.filter { t -> !t.mine && t.state == TradeState.OPEN && old.trades.none { it.id == t.id } }.forEach { add("${it.name} would like to trade with you.") }
        new.calls.filter { c -> old.calls.none { it.session == c.session } }.forEach { add(if (it.foe == DuelRounds.ID) "${it.name} would like to have a duel with you." else "${it.name} calls you together. It is on the page of your friends.") }
    }.map(News::Said)

    // ---- People

    fun show(person: Person) { change { it.copy(person = person) }; open(Screen.PERSON) }
    private fun open(screen: Screen) = state.update { it.copy(screen = screen, problem = null, talk = null) }

    fun find(text: String) {
        val s = server ?: return
        if (text.isBlank()) return
        ask {
            val me = identity(s)
            val found = withContext(network) { s.find(me, text.trim()) }
            change { it.copy(found = found) }
        }
    }

    fun forgetSearch() = change { it.copy(found = null) }

    /** The page shows at once what was asked for, and the next look at the server confirms it. */
    private fun relation(id: String, relation: Relation) = change { v ->
        fun Person.now() = if (this.id == id) copy(relation = relation) else this
        v.copy(person = v.person?.now(), found = v.found?.map { it.now() })
    }

    fun askFor(person: Person, note: String) = request({ relation(person.id, Relation.ASKED) }) { s, me -> s.askFriendship(me, person.id, note.trim()) }
    fun reply(person: Person, yes: Boolean) = request({ relation(person.id, if (yes) Relation.FRIEND else Relation.NONE); change { v -> v.copy(circle = v.circle?.let { c -> c.copy(asks = c.asks.filter { it.id != person.id }) }) } }) { s, me -> s.answerFriendship(me, person.id, yes) }

    /** Ends a friendship, or takes back what was asked. */
    fun end(person: Person) = request({ gone(person.id) }) { s, me -> s.endFriendship(me, person.id) }

    fun block(id: String, on: Boolean) = request({ if (on) gone(id) else change { v -> v.copy(circle = v.circle?.let { c -> c.copy(blocked = c.blocked.filter { it.id != id }) }) } }) { s, me -> s.block(me, id, on) }

    private fun gone(id: String) {
        relation(id, Relation.NONE)
        change { v -> v.copy(circle = v.circle?.let { c -> c.copy(friends = c.friends.filter { it.id != id }, asks = c.asks.filter { it.id != id }) }, chats = v.chats - id, saying = v.saying.filter { it.to != id }, found = v.found?.filter { it.id != id }) }
        if (now.screen == Screen.CHAT || now.screen == Screen.PERSON || now.screen == Screen.VISIT) open(Screen.FRIENDS)
    }

    fun report(person: Person, reason: Complaint, message: Message?, block: Boolean) = request({ if (block) gone(person.id) else state.update { it.copy(news = listOf(News.Said("Thank you. Your report has arrived.")), newsId = it.newsId + 1) } }) { s, me ->
        s.report(me, UUID.randomUUID().toString(), person.id, reason, message?.id)
        if (block) s.block(me, person.id, true)
    }

    // ---- This player

    fun handle(name: String) = request { s, me -> s.setHandle(me, name) }
    fun profile(about: String = view.me.about, byName: Audience = view.me.byName, profile: Audience = view.me.profile, presence: Audience = view.me.presence) =
        request({ change { v -> v.copy(circle = v.circle?.copy(me = v.me.copy(about = about, byName = byName, profile = profile, presence = presence))) } }) { s, me -> s.setProfile(me, about, byName, profile, presence) }

    fun makeRecovery() {
        val s = server ?: return
        ask {
            val me = identity(s)
            val code = withContext(network) { s.makeRecovery(me) }
            change { v -> v.copy(recovery = code, circle = v.circle?.copy(me = v.me.copy(recovery = true))) }
        }
    }

    // ---- Messages

    fun chat(person: Person) {
        change { it.copy(person = person) }
        open(Screen.CHAT)
        hurry()
    }

    fun say(text: String) {
        val to = view.person?.id ?: return
        val clean = text.trim().take(MESSAGE)
        if (clean.isEmpty()) return
        change { it.copy(saying = it.saying + Saying(UUID.randomUUID().toString(), to, clean)) }
        hurry()
    }

    // ---- Trades

    fun offer(person: Person, item: String, count: Int, wants: String, wanted: Int) {
        val hero = now.hero ?: return
        val result = world.offer(hero, UUID.randomUUID().toString(), person.id, person.name, item, count, wants, wanted)
        if (result.hero == hero) return
        become(result, false)
        open(Screen.PERSON)
        hurry()
    }

    fun agree(trade: Trade) {
        val hero = now.hero ?: return
        val result = world.agree(hero, trade)
        if (result.hero == hero) return
        become(result, false)
        // It is answered, whatever the server says later.
        put(trade.id, TradeState.DONE)
        hurry()
    }

    fun decline(trade: Trade) = request({ put(trade.id, TradeState.DECLINED) }) { s, me -> s.endTrade(me, trade.id, TradeState.DECLINED) }

    /** Takes an offer back. If the friend was faster, it is a trade after all. */
    fun withdraw(id: String) = request { s, me -> s.endTrade(me, id, TradeState.WITHDRAWN) }

    private fun put(id: String, state: TradeState) = change { v -> v.copy(circle = v.circle?.let { c -> c.copy(trades = c.trades.map { if (it.id == id) it.copy(state = state) else it }) }) }

    // ---- Parties

    /** Opens the page on which friends are chosen for [foe]. [with] is the one who was thought of first. */
    fun prepare(foe: String, with: Person? = null) {
        change { it.copy(calling = foe, person = with ?: it.person.takeIf { _ -> now.screen == Screen.PARTY }) }
        if (now.screen != Screen.PARTY) open(Screen.PARTY)
    }

    /** Calls friends together for a fight or for a way through the dark. With [DuelRounds.ID] it is a duel of two. */
    internal fun call(foe: String, version: Int, card: Card, friends: List<Person>) {
        val s = server ?: return
        if (friends.isEmpty()) return
        val duel = foe == DuelRounds.ID
        ask {
            val me = identity(s)
            val info = withContext(network) { s.openParty(me, version, card, foe, if (duel) 2 else minOf(PARTY, friends.size + 1), friends.map { it.id }) }
            enter(info, me, foe, friends.map { it.name })
        }
    }

    internal fun join(call: Call, version: Int, card: Card) {
        val s = server ?: return
        ask {
            val me = identity(s)
            val info = try {
                withContext(network) { s.joinParty(me, call.session, version, card) }
            } catch (e: SessionException) {
                // A call that is over disappears from the list as well.
                if (e.reason == SessionException.Reason.CODE_NOT_FOUND) hurry()
                throw e
            }
            enter(info, me, call.foe, emptyList())
        }
    }

    private fun enter(info: SessionInfo, me: Identity, foe: String, called: List<String>) {
        if (foe == DuelRounds.ID) return begin(info, me)
        change { it.copy(party = PartyRun(info, foe, seat = info.seat, called = called)) }
        open(Screen.PARTY)
        hurry()
    }

    fun start() {
        val s = server ?: return
        val party = view.party ?: return
        ask {
            val me = identity(s)
            val info = withContext(network) { s.startParty(me, party.info.sessionId) }
            change { it.copy(party = null) }
            begin(info, me)
        }
    }

    fun leaveParty() {
        val s = server ?: return
        val party = view.party ?: return
        change { it.copy(party = null) }
        open(Screen.FRIENDS)
        if (!party.gone) ask { withContext(network) { s.leaveParty(identity(s), party.info.sessionId) } }
    }

    /** Looks once a second who has come, and whether the host has begun. */
    internal suspend fun watchParty() {
        val s = server ?: return
        val party = view.party?.takeIf { !it.gone } ?: return
        val me = memory.identity ?: return
        val seen = try {
            withContext(network) { s.poll(me, party.info.sessionId, 0) }
        } catch (_: IOException) {
            return
        } catch (_: SessionException) {
            return change { v -> v.copy(party = v.party?.takeIf { it.info.sessionId == party.info.sessionId }?.copy(gone = true)) }
        }
        if (view.party?.info?.sessionId != party.info.sessionId) return
        if (seen.playing) {
            change { it.copy(party = null) }
            begin(party.info.copy(size = seen.size, seat = seen.seat, gathering = false), me)
        } else change { v -> v.copy(party = v.party?.copy(members = seen.members, seat = seen.seat)) }
    }

    companion object {
        const val MESSAGE = 280
        const val ABOUT = 140
        const val NOTE = 80

        /** The most people who can fight side by side. */
        const val PARTY = 4
        private val LIVELY = setOf(Screen.FRIENDS, Screen.PERSON, Screen.PEOPLE, Screen.TRADE, Screen.PARTY, Screen.CONTEST)
    }
}
