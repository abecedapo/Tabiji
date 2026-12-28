package io.github.abecedapo.tabiji.game

import io.github.abecedapo.tabiji.rules.Choice
import io.github.abecedapo.tabiji.rules.Fight
import io.github.abecedapo.tabiji.rules.FightState
import io.github.abecedapo.tabiji.rules.RULES_VERSION
import io.github.abecedapo.tabiji.rules.RoundResult
import io.github.abecedapo.tabiji.session.CoopClient
import io.github.abecedapo.tabiji.session.CoopView
import io.github.abecedapo.tabiji.session.Identity
import io.github.abecedapo.tabiji.session.SessionException
import io.github.abecedapo.tabiji.session.SessionInfo
import io.github.abecedapo.tabiji.session.SessionTransport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

enum class Screen { HOME, JOIN, LOBBY, FIGHT, DRAWINGS, ANKI }

data class PracticeFight(val state: FightState, val results: List<RoundResult> = emptyList())

data class GameState(
    val screen: Screen = Screen.HOME,
    val name: String = "",
    val online: Boolean = false,
    val busy: Boolean = false,
    val problem: String? = null,
    val coop: CoopView? = null,
    val practice: PracticeFight? = null,
    val canContinue: Boolean = false,
    /** Whether the fight explains itself. */
    val help: Boolean = false,
)

private val GameState.fightRound: Int? get() = practice?.state?.round ?: coop?.fight?.round

/** What has to survive a closed app. */
interface Memory {
    var name: String
    var identity: Identity?
    var session: SessionInfo?

    /** Whether the player has already been shown how a fight works. */
    var taught: Boolean
}

/** Everything the screens can ask for. Knows nothing about Android, so tests can drive it. */
class Controller(
    private val memory: Memory,
    private val transport: SessionTransport?,
    private val scope: CoroutineScope,
    private val network: CoroutineDispatcher,
    private val newSeed: () -> Long,
) {
    private val mutable = MutableStateFlow(
        GameState(name = memory.name, online = transport != null, canContinue = transport != null && memory.session != null, help = !memory.taught),
    )
    val state: StateFlow<GameState> = mutable.asStateFlow()

    private var client: CoopClient? = null
    private var loop: Job? = null
    private var visible = true
    private val hurry = Channel<Unit>(Channel.CONFLATED)

    fun rename(name: String) {
        val short = name.take(20)
        memory.name = short
        // The server knows the old name, so the next fight registers again.
        if (memory.session == null) memory.identity = null
        mutable.update { it.copy(name = short) }
    }

    fun open(screen: Screen) = mutable.update { it.copy(screen = screen, problem = null) }

    fun home() {
        stopLoop()
        client = null
        mutable.update {
            it.copy(screen = Screen.HOME, problem = null, busy = false, coop = null, practice = null, canContinue = transport != null && memory.session != null)
        }
    }

    fun practise() = mutable.update {
        it.copy(screen = Screen.FIGHT, coop = null, practice = PracticeFight(Fight.start(newSeed(), 1)))
    }

    fun invite() = enter { t, id -> t.create(id, RULES_VERSION, size = 2) }

    fun join(code: String) = enter { t, id -> t.join(id, code.trim().uppercase(), RULES_VERSION) }

    fun resume() {
        val info = memory.session ?: return
        val identity = memory.identity ?: return
        begin(info, identity)
    }

    fun forget() {
        memory.session = null
        home()
    }

    fun toggleHelp() {
        memory.taught = true
        mutable.update { it.copy(help = !it.help) }
    }

    fun choose(choice: Choice) {
        // The explanations stay for the first two rounds of the first fight, then only when asked for.
        if (!memory.taught && (mutable.value.fightRound ?: 0) >= 2) toggleHelp()
        val now = mutable.value
        now.practice?.let { p ->
            if (p.state.over) return
            val result = Fight.resolve(p.state, mapOf(0 to choice))
            mutable.update { it.copy(practice = PracticeFight(result.state, p.results + result)) }
            return
        }
        val active = client ?: return
        active.choose(active.view().fight.round, choice)
        mutable.update { it.copy(coop = active.view()) }
        hurry.trySend(Unit)
    }

    /** Polling stops while the app is in the background, and starts again when it returns. */
    fun setVisible(value: Boolean) {
        visible = value
        if (value) startLoop() else stopLoop()
    }

    private fun enter(call: (SessionTransport, Identity) -> SessionInfo) {
        val t = transport ?: return
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, problem = null) }
        scope.launch {
            val problem = try {
                val identity = memory.identity ?: withContext(network) { t.register(memory.name.ifBlank { "Traveller" }) }
                memory.identity = identity
                val info = withContext(network) { call(t, identity) }
                memory.session = info
                begin(info, identity)
                null
            } catch (e: SessionException) {
                if (e.reason == SessionException.Reason.NOT_ALLOWED) memory.identity = null
                explain(e.reason)
            } catch (_: IOException) {
                "No connection. Check the internet and try again."
            }
            mutable.update { it.copy(busy = false, problem = problem) }
        }
    }

    private fun begin(info: SessionInfo, identity: Identity) {
        val t = transport ?: return
        val fresh = CoopClient(t, identity, info)
        client = fresh
        mutable.update { it.copy(screen = Screen.LOBBY, coop = fresh.view(), practice = null, problem = null) }
        startLoop()
    }

    private fun startLoop() {
        val active = client ?: return
        if (!visible || loop?.isActive == true) return
        loop = scope.launch {
            var extra = 0
            while (isActive) {
                val view = withContext(network) { active.tick() }
                if (client !== active) return@launch
                mutable.update {
                    it.copy(coop = view, screen = if (view.playing && it.screen == Screen.LOBBY) Screen.FIGHT else it.screen)
                }
                // After the last round, stay a little longer so both phones can compare results.
                if (view.fight.over && ++extra > AFTERTIME) {
                    memory.session = null
                    return@launch
                }
                withTimeoutOrNull(PAUSE_MS) { hurry.receive() }
            }
        }
    }

    private fun stopLoop() {
        loop?.cancel()
        loop = null
    }

    private fun explain(reason: SessionException.Reason): String = when (reason) {
        SessionException.Reason.CODE_NOT_FOUND -> "No fight has this code. Check it with your friend."
        SessionException.Reason.SESSION_FULL -> "Two players are already in this fight. Ask for a new code."
        SessionException.Reason.OTHER_VERSION -> "Your versions differ. Both of you need the newest Tabiji."
        SessionException.Reason.TOO_MANY -> "Too many invitations in one hour. Try again later."
        SessionException.Reason.NOT_ALLOWED -> "The server no longer knows this phone. Try once more."
        SessionException.Reason.UNKNOWN -> "The server refused. Update the game, then try again."
    }

    companion object {
        const val PAUSE_MS = 1000L
        const val AFTERTIME = 15
    }
}
